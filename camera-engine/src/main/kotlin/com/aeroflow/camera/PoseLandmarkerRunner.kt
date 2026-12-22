package com.aeroflow.camera

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.aeroflow.core.model.NormalizedLandmark3D
import com.aeroflow.core.model.PoseFrame
import com.aeroflow.core.util.AeroFlowConstants
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Callback payload emitted by [PoseLandmarkerRunner] after asynchronous LIVE_STREAM inference.
 */
data class PoseDetectionBundle(
    val poseFrame: PoseFrame,
    val inferenceTimeMs: Long,
    val timestampMs: Long,
    val frameWidth: Int,
    val frameHeight: Int
)

/**
 * Lifecycle-safe wrapper around MediaPipe [PoseLandmarker] (`tasks-vision:1.5.0`)
 * running in [RunningMode.LIVE_STREAM] with `pose_landmarker_lite.task`.
 *
 * Follows the same safe GPU delegate probe + automatic CPU fallback pattern as [HandLandmarkerRunner].
 */
class PoseLandmarkerRunner(
    private val context: Context,
    private val onResult: (PoseDetectionBundle) -> Unit,
    private val onError: (String, Throwable?) -> Unit
) {
    private val lock = Any()
    private val isClosed = AtomicBoolean(false)
    private val gpuFallbackInProgress = AtomicBoolean(false)

    @Volatile
    private var poseLandmarker: PoseLandmarker? = null

    @Volatile
    private var activeDelegate: Delegate = Delegate.CPU

    @Volatile
    private var gpuFallbackTriggered: Boolean = false

    @Volatile
    private var gpuFrameCount: Int = 0

    @Volatile
    private var gpuInferenceEmaMs: Float = 0f

    @Volatile
    private var lastFrameWidth: Int = 0

    @Volatile
    private var lastFrameHeight: Int = 0

    private val lastTimestampSubmittedMs = AtomicLong(0L)

    val isGpuDelegateActive: Boolean
        get() = activeDelegate == Delegate.GPU && poseLandmarker != null && !isClosed.get()

    val isReady: Boolean
        get() = poseLandmarker != null && !isClosed.get()

    fun initialize(preferGpuDelegate: Boolean = false) {
        synchronized(lock) {
            isClosed.set(false)
            gpuFallbackInProgress.set(false)
            gpuFallbackTriggered = false
            gpuFrameCount = 0
            gpuInferenceEmaMs = 0f
            closeInternal()
            poseLandmarker = createWithFallback(preferGpuDelegate)
        }
    }

    fun detectAsync(bitmap: Bitmap, frameTimestampMs: Long): Boolean {
        if (isClosed.get() || gpuFallbackInProgress.get()) return false
        val landmarker = synchronized(lock) { poseLandmarker } ?: return false

        val safeTimestampMs = ensureMonotonicTimestamp(frameTimestampMs)
        lastFrameWidth = bitmap.width
        lastFrameHeight = bitmap.height

        return try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            landmarker.detectAsync(mpImage, safeTimestampMs)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "PoseLandmarker detectAsync failed", t)
            if (activeDelegate == Delegate.GPU && !gpuFallbackTriggered) {
                fallbackToCpu("GPU detectAsync error: ${t.message ?: t.javaClass.simpleName}")
            } else {
                onError("Pose detection failed: ${t.message ?: t.javaClass.simpleName}", t)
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
            poseLandmarker?.close()
        } catch (t: Throwable) {
            Log.w(TAG, "Error while closing PoseLandmarker", t)
        } finally {
            poseLandmarker = null
            lastTimestampSubmittedMs.set(0L)
        }
    }

    private fun createWithFallback(preferGpuDelegate: Boolean): PoseLandmarker {
        if (preferGpuDelegate && !gpuFallbackTriggered) {
            try {
                val gpu = buildLandmarker(Delegate.GPU)
                activeDelegate = Delegate.GPU
                Log.i(TAG, "PoseLandmarker initialized with GPU delegate")
                return gpu
            } catch (t: Throwable) {
                gpuFallbackTriggered = true
                Log.w(TAG, "PoseLandmarker GPU delegate unavailable; falling back to CPU", t)
            }
        }
        val cpu = buildLandmarker(Delegate.CPU)
        activeDelegate = Delegate.CPU
        Log.i(TAG, "PoseLandmarker initialized with CPU delegate")
        return cpu
    }

    private fun fallbackToCpu(reason: String) {
        if (isClosed.get() || !gpuFallbackInProgress.compareAndSet(false, true)) return
        try {
            synchronized(lock) {
                if (isClosed.get() || activeDelegate != Delegate.GPU) return
                Log.w(TAG, "PoseLandmarker falling back from GPU to CPU: $reason")
                gpuFallbackTriggered = true
                closeInternal()
                poseLandmarker = buildLandmarker(Delegate.CPU)
                activeDelegate = Delegate.CPU
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to recreate PoseLandmarker on CPU delegate", t)
            onError("Pose CPU fallback failed: ${t.message ?: t.javaClass.simpleName}", t)
        } finally {
            gpuFallbackInProgress.set(false)
        }
    }

    private fun buildLandmarker(delegate: Delegate): PoseLandmarker {
        val baseOptions = BaseOptions.builder()
            .setDelegate(delegate)
            .setModelAssetPath(AeroFlowConstants.POSE_LANDMARKER_MODEL_ASSET)
            .build()

        val options = PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumPoses(1)
            .setMinPoseDetectionConfidence(0.5f)
            .setMinPosePresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setResultListener { result, input ->
                handleResult(result, input)
            }
            .setErrorListener { error ->
                Log.e(TAG, "PoseLandmarker LIVE_STREAM error", error)
                if (delegate == Delegate.GPU && !gpuFallbackTriggered) {
                    fallbackToCpu("GPU runtime error: ${error.message ?: error.javaClass.simpleName}")
                } else {
                    onError(error.message ?: "MediaPipe pose landmarker error", error)
                }
            }
            .build()

        return PoseLandmarker.createFromOptions(context, options)
    }

    private fun handleResult(result: PoseLandmarkerResult, input: MPImage) {
        if (isClosed.get()) return

        val finishMs = SystemClock.uptimeMillis()
        val resultTimestampMs = result.timestampMs()
        val inferenceMs = (finishMs - resultTimestampMs).coerceAtLeast(0L)
        val width = input.width.takeIf { it > 0 } ?: lastFrameWidth
        val height = input.height.takeIf { it > 0 } ?: lastFrameHeight

        val landmarks = result.landmarks().firstOrNull()?.map { lm ->
            NormalizedLandmark3D(
                x = lm.x(),
                y = lm.y(),
                z = lm.z(),
                visibility = lm.visibility().orElse(1f),
                presence = lm.presence().orElse(1f)
            )
        } ?: emptyList()

        val meanVisibility = if (landmarks.isEmpty()) {
            0f
        } else {
            landmarks.sumOf { it.visibility.toDouble() }.toFloat() / landmarks.size
        }

        val poseFrame = PoseFrame(
            landmarks = landmarks,
            visibility = meanVisibility.coerceIn(0f, 1f),
            timestampMs = resultTimestampMs,
            isPresent = landmarks.isNotEmpty() && meanVisibility >= PRESENCE_VISIBILITY_THRESHOLD
        )

        onResult(
            PoseDetectionBundle(
                poseFrame = poseFrame,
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
        private const val TAG = "PoseLandmarkerRunner"
        private const val GPU_EMA_ALPHA = 0.25f
        private const val PRESENCE_VISIBILITY_THRESHOLD = 0.35f
    }
}
