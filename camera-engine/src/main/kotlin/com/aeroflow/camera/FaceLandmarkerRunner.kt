package com.aeroflow.camera

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.aeroflow.core.model.FaceBlendshapeState
import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.core.model.NormalizedLandmark3D
import com.aeroflow.core.util.AeroFlowConstants
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Callback payload emitted by [FaceLandmarkerRunner] after asynchronous LIVE_STREAM inference.
 */
data class FaceDetectionBundle(
    val headPose: HeadPoseState?,
    val blendshapes: FaceBlendshapeState?,
    val faceLandmarks: List<NormalizedLandmark3D>,
    val inferenceTimeMs: Long,
    val timestampMs: Long,
    val frameWidth: Int,
    val frameHeight: Int
)

/**
 * Lifecycle-safe wrapper around MediaPipe [FaceLandmarker] (`tasks-vision:1.5.0`)
 * running in [RunningMode.LIVE_STREAM] with `face_landmarker.task`.
 *
 * Sets `setOutputFaceBlendshapes(outputBlendshapes)` ONLY when blendshapes are explicitly
 * enabled (or in `FACE_EXPRESSION` mode) to minimize CPU/GPU overhead on mid-range SoCs.
 * Follows the same safe GPU delegate probe + automatic CPU fallback pattern as [HandLandmarkerRunner].
 */
class FaceLandmarkerRunner(
    private val context: Context,
    private val onResult: (FaceDetectionBundle) -> Unit,
    private val onError: (String, Throwable?) -> Unit
) {
    private val lock = Any()
    private val isClosed = AtomicBoolean(false)
    private val gpuFallbackInProgress = AtomicBoolean(false)

    @Volatile
    private var faceLandmarker: FaceLandmarker? = null

    @Volatile
    private var activeDelegate: Delegate = Delegate.CPU

    @Volatile
    private var gpuFallbackTriggered: Boolean = false

    @Volatile
    private var gpuFrameCount: Int = 0

    @Volatile
    private var gpuInferenceEmaMs: Float = 0f

    @Volatile
    private var outputBlendshapesEnabled: Boolean = false

    @Volatile
    private var preferGpu: Boolean = false

    @Volatile
    private var lastFrameWidth: Int = 0

    @Volatile
    private var lastFrameHeight: Int = 0

    private val lastTimestampSubmittedMs = AtomicLong(0L)

    val isGpuDelegateActive: Boolean
        get() = activeDelegate == Delegate.GPU && faceLandmarker != null && !isClosed.get()

    val isReady: Boolean
        get() = faceLandmarker != null && !isClosed.get()

    val currentBlendshapesEnabled: Boolean
        get() = outputBlendshapesEnabled

    fun initialize(
        outputBlendshapes: Boolean,
        preferGpuDelegate: Boolean = false
    ) {
        synchronized(lock) {
            isClosed.set(false)
            gpuFallbackInProgress.set(false)
            gpuFallbackTriggered = false
            gpuFrameCount = 0
            gpuInferenceEmaMs = 0f
            outputBlendshapesEnabled = outputBlendshapes
            preferGpu = preferGpuDelegate
            closeInternal()
            faceLandmarker = createWithFallback(outputBlendshapes, preferGpuDelegate)
        }
    }

    fun reconfigure(
        outputBlendshapes: Boolean,
        preferGpuDelegate: Boolean = preferGpu
    ) {
        if (faceLandmarker != null &&
            outputBlendshapes == outputBlendshapesEnabled &&
            preferGpuDelegate == preferGpu
        ) {
            return
        }
        initialize(outputBlendshapes, preferGpuDelegate)
    }

    fun detectAsync(bitmap: Bitmap, frameTimestampMs: Long): Boolean {
        if (isClosed.get() || gpuFallbackInProgress.get()) return false
        val landmarker = synchronized(lock) { faceLandmarker } ?: return false

        val safeTimestampMs = ensureMonotonicTimestamp(frameTimestampMs)
        lastFrameWidth = bitmap.width
        lastFrameHeight = bitmap.height

        return try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            landmarker.detectAsync(mpImage, safeTimestampMs)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "FaceLandmarker detectAsync failed", t)
            if (activeDelegate == Delegate.GPU && !gpuFallbackTriggered) {
                fallbackToCpu("GPU detectAsync error: ${t.message ?: t.javaClass.simpleName}")
            } else {
                onError("Face detection failed: ${t.message ?: t.javaClass.simpleName}", t)
            }
            false
        }
    }

    fun close() {
        synchronized(lock) {
            isClosed.set(true)
            gpuFallbackInProgress.set(false)
            closeInternal()
        }
    }

    private fun closeInternal() {
        try {
            faceLandmarker?.close()
        } catch (t: Throwable) {
            Log.w(TAG, "Error while closing FaceLandmarker", t)
        } finally {
            faceLandmarker = null
            lastTimestampSubmittedMs.set(0L)
        }
    }

    private fun createWithFallback(
        outputBlendshapes: Boolean,
        preferGpuDelegate: Boolean
    ): FaceLandmarker {
        if (preferGpuDelegate && !gpuFallbackTriggered) {
            try {
                val gpu = buildLandmarker(outputBlendshapes, Delegate.GPU)
                activeDelegate = Delegate.GPU
                Log.i(TAG, "FaceLandmarker initialized with GPU delegate (blendshapes=$outputBlendshapes)")
                return gpu
            } catch (t: Throwable) {
                gpuFallbackTriggered = true
                Log.w(TAG, "FaceLandmarker GPU delegate unavailable; falling back to CPU", t)
            }
        }
        val cpu = buildLandmarker(outputBlendshapes, Delegate.CPU)
        activeDelegate = Delegate.CPU
        Log.i(TAG, "FaceLandmarker initialized with CPU delegate (blendshapes=$outputBlendshapes)")
        return cpu
    }

    private fun fallbackToCpu(reason: String) {
        if (isClosed.get() || !gpuFallbackInProgress.compareAndSet(false, true)) return
        try {
            synchronized(lock) {
                if (isClosed.get() || activeDelegate != Delegate.GPU) return
                Log.w(TAG, "FaceLandmarker falling back from GPU to CPU: $reason")
                gpuFallbackTriggered = true
                closeInternal()
                faceLandmarker = buildLandmarker(outputBlendshapesEnabled, Delegate.CPU)
                activeDelegate = Delegate.CPU
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to recreate FaceLandmarker on CPU delegate", t)
            onError("Face CPU fallback failed: ${t.message ?: t.javaClass.simpleName}", t)
        } finally {
            gpuFallbackInProgress.set(false)
        }
    }

    private fun buildLandmarker(
        outputBlendshapes: Boolean,
        delegate: Delegate
    ): FaceLandmarker {
        val baseOptions = BaseOptions.builder()
            .setDelegate(delegate)
            .setModelAssetPath(AeroFlowConstants.FACE_LANDMARKER_MODEL_ASSET)
            .build()

        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumFaces(1)
            .setMinFaceDetectionConfidence(0.5f)
            .setMinFacePresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setOutputFaceBlendshapes(outputBlendshapes)
            .setOutputFacialTransformationMatrixes(false)
            .setResultListener { result, input ->
                handleResult(result, input)
            }
            .setErrorListener { error ->
                Log.e(TAG, "FaceLandmarker LIVE_STREAM error", error)
                if (delegate == Delegate.GPU && !gpuFallbackTriggered) {
                    fallbackToCpu("GPU runtime error: ${error.message ?: error.javaClass.simpleName}")
                } else {
                    onError(error.message ?: "MediaPipe face landmarker error", error)
                }
            }
            .build()

        return FaceLandmarker.createFromOptions(context, options)
    }

    private fun handleResult(result: FaceLandmarkerResult, input: MPImage) {
        if (isClosed.get()) return

        val finishMs = SystemClock.uptimeMillis()
        val resultTimestampMs = result.timestampMs()
        val inferenceMs = (finishMs - resultTimestampMs).coerceAtLeast(0L)
        val width = input.width.takeIf { it > 0 } ?: lastFrameWidth
        val height = input.height.takeIf { it > 0 } ?: lastFrameHeight

        val landmarks = result.faceLandmarks().firstOrNull()?.map { lm ->
            NormalizedLandmark3D(
                x = lm.x(),
                y = lm.y(),
                z = lm.z(),
                visibility = lm.visibility().orElse(1f),
                presence = lm.presence().orElse(1f)
            )
        } ?: emptyList()

        val headPose = HeadPoseEstimator.estimate(
            landmarks = landmarks,
            timestampMs = resultTimestampMs
        )

        val blendshapes = if (outputBlendshapesEnabled) {
            extractBlendshapes(result, resultTimestampMs)
        } else {
            null
        }

        onResult(
            FaceDetectionBundle(
                headPose = headPose,
                blendshapes = blendshapes,
                faceLandmarks = landmarks,
                inferenceTimeMs = inferenceMs,
                timestampMs = resultTimestampMs,
                frameWidth = width,
                frameHeight = height
            )
        )

        if (activeDelegate == Delegate.GPU && !gpuFallbackTriggered) {
            val count = ++gpuFrameCount
            val sample = inferenceMs.toFloat()
            gpuInferenceEmaMs = if (count == 1) sample else GPU_EMA_ALPHA * sample + (1f - GPU_EMA_ALPHA) * gpuInferenceEmaMs
            if (HandLandmarkerRunner.shouldFallbackFromGpu(count, gpuInferenceEmaMs)) {
                fallbackToCpu("Sustained GPU latency ${gpuInferenceEmaMs.toInt()}ms EMA exceeded 120ms")
            }
        }
    }

    private fun extractBlendshapes(
        result: FaceLandmarkerResult,
        timestampMs: Long
    ): FaceBlendshapeState? {
        val categories = result.faceBlendshapes().orElse(null)?.firstOrNull() ?: return null
        if (categories.isEmpty()) return null

        var leftBlink = 0f
        var rightBlink = 0f
        var browInnerUp = 0f
        var browOuterUpLeft = 0f
        var browOuterUpRight = 0f
        var jawOpen = 0f
        var mouthSmileLeft = 0f
        var mouthSmileRight = 0f

        for (category in categories) {
            val score = category.score()
            when (category.categoryName()) {
                "eyeBlinkLeft" -> leftBlink = score
                "eyeBlinkRight" -> rightBlink = score
                "browInnerUp" -> browInnerUp = score
                "browOuterUpLeft" -> browOuterUpLeft = score
                "browOuterUpRight" -> browOuterUpRight = score
                "jawOpen" -> jawOpen = score
                "mouthSmileLeft" -> mouthSmileLeft = score
                "mouthSmileRight" -> mouthSmileRight = score
            }
        }

        return FaceBlendshapeState(
            leftBlink = leftBlink,
            rightBlink = rightBlink,
            browInnerUp = browInnerUp,
            browOuterUpLeft = browOuterUpLeft,
            browOuterUpRight = browOuterUpRight,
            jawOpen = jawOpen,
            mouthSmileLeft = mouthSmileLeft,
            mouthSmileRight = mouthSmileRight,
            timestampMs = timestampMs
        )
    }

    private fun ensureMonotonicTimestamp(candidateMs: Long): Long {
        while (true) {
            val prev = lastTimestampSubmittedMs.get()
            val next = if (candidateMs <= prev) prev + 1L else candidateMs
            if (lastTimestampSubmittedMs.compareAndSet(prev, next)) {
                return next
            }
        }
    }

    companion object {
        private const val TAG = "FaceLandmarkerRunner"
        private const val GPU_EMA_ALPHA = 0.25f
    }
}
