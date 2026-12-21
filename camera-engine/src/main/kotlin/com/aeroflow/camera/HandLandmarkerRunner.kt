package com.aeroflow.camera

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.Handedness
import com.aeroflow.core.model.NormalizedLandmark3D
import com.aeroflow.core.model.Point3D
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Callback payload emitted by [HandLandmarkerRunner] after asynchronous LIVE_STREAM inference.
 */
data class HandDetectionBundle(
    val frames: List<HandFrame>,
    val inferenceTimeMs: Long,
    val timestampMs: Long,
    val frameWidth: Int,
    val frameHeight: Int,
    val averageLuminance: Float
)

/**
 * Lifecycle-safe wrapper around MediaPipe [HandLandmarker] (`com.google.mediapipe:tasks-vision:1.5.0`)
 * running in [RunningMode.LIVE_STREAM] mode.
 *
 * Delegate strategy:
 * - Defaults to [Delegate.CPU] for broad stability on mid-range SoCs (e.g. MediaTek Helio G85).
 * - If [HandLandmarkerConfig.preferGpuDelegate] is `true`, attempts [Delegate.GPU] first and
 *   cleanly falls back to [Delegate.CPU] if GPU initialization throws on unsupported drivers.
 */
class HandLandmarkerRunner(
    private val context: Context,
    private val onResult: (HandDetectionBundle) -> Unit,
    private val onError: (String, Throwable?) -> Unit
) {
    private val lock = Any()
    private val isClosed = AtomicBoolean(false)

    @Volatile
    private var handLandmarker: HandLandmarker? = null

    @Volatile
    private var activeConfig: HandLandmarkerConfig = HandLandmarkerConfig()

    @Volatile
    private var activeDelegate: Delegate = Delegate.CPU

    @Volatile
    private var isMirrored: Boolean = true

    @Volatile
    private var lastFrameWidth: Int = 0

    @Volatile
    private var lastFrameHeight: Int = 0

    @Volatile
    private var lastFrameLuminance: Float = 0f

    private val lastTimestampSubmittedMs = AtomicLong(0L)

    val currentConfig: HandLandmarkerConfig
        get() = activeConfig

    val currentDelegate: Delegate
        get() = activeDelegate

    val isReady: Boolean
        get() = handLandmarker != null && !isClosed.get()

    /**
     * Initializes or safely recreates the underlying [HandLandmarker] for [config].
     */
    fun initialize(config: HandLandmarkerConfig, mirrored: Boolean = true) {
        synchronized(lock) {
            isClosed.set(false)
            isMirrored = mirrored
            activeConfig = config
            closeInternal()

            val created = createWithFallback(config)
            handLandmarker = created
        }
    }

    /**
     * Safely closes and recreates the [HandLandmarker] when presets or thresholds change.
     */
    fun reconfigure(config: HandLandmarkerConfig, mirrored: Boolean = isMirrored) {
        if (config == activeConfig && mirrored == isMirrored && handLandmarker != null) {
            return
        }
        initialize(config, mirrored)
    }

    /**
     * Submits a frame bitmap for asynchronous LIVE_STREAM hand landmark detection.
     * Returns `true` if the frame was accepted by MediaPipe, or `false` if skipped.
     */
    fun detectAsync(
        bitmap: Bitmap,
        frameTimestampMs: Long,
        luminance: Float,
        mirrored: Boolean = isMirrored
    ): Boolean {
        if (isClosed.get()) return false

        val landmarker = synchronized(lock) { handLandmarker } ?: return false

        // MediaPipe LIVE_STREAM requires strictly monotonically increasing timestamps.
        val safeTimestampMs = ensureMonotonicTimestamp(frameTimestampMs)
        isMirrored = mirrored
        lastFrameWidth = bitmap.width
        lastFrameHeight = bitmap.height
        lastFrameLuminance = luminance

        return try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            landmarker.detectAsync(mpImage, safeTimestampMs)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "HandLandmarker detectAsync failed", t)
            onError("Hand detection failed: ${t.message ?: t.javaClass.simpleName}", t)
            false
        }
    }

    /**
     * Releases all MediaPipe native resources immediately without leaking memory.
     */
    fun close() {
        synchronized(lock) {
            isClosed.set(true)
            closeInternal()
        }
    }

    private fun closeInternal() {
        try {
            handLandmarker?.close()
        } catch (t: Throwable) {
            Log.w(TAG, "Error while closing HandLandmarker", t)
        } finally {
            handLandmarker = null
            lastTimestampSubmittedMs.set(0L)
        }
    }

    private fun createWithFallback(config: HandLandmarkerConfig): HandLandmarker {
        if (config.preferGpuDelegate) {
            try {
                val gpu = buildLandmarker(config, Delegate.GPU)
                activeDelegate = Delegate.GPU
                Log.i(TAG, "HandLandmarker initialized with GPU delegate")
                return gpu
            } catch (t: Throwable) {
                Log.w(TAG, "GPU delegate unavailable; falling back to CPU delegate", t)
            }
        }
        val cpu = buildLandmarker(config, Delegate.CPU)
        activeDelegate = Delegate.CPU
        Log.i(TAG, "HandLandmarker initialized with CPU delegate")
        return cpu
    }

    private fun buildLandmarker(
        config: HandLandmarkerConfig,
        delegate: Delegate
    ): HandLandmarker {
        val baseOptions = BaseOptions.builder()
            .setDelegate(delegate)
            .setModelAssetPath(config.modelAssetPath)
            .build()

        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumHands(config.numHands.coerceIn(1, 2))
            .setMinHandDetectionConfidence(config.minHandDetectionConfidence)
            .setMinHandPresenceConfidence(config.minHandPresenceConfidence)
            .setMinTrackingConfidence(config.minTrackingConfidence)
            .setResultListener { result, input ->
                handleResult(result, input)
            }
            .setErrorListener { error ->
                Log.e(TAG, "MediaPipe LIVE_STREAM error", error)
                onError(error.message ?: "MediaPipe hand landmarker error", error)
            }
            .build()

        return HandLandmarker.createFromOptions(context, options)
    }

    private fun handleResult(result: HandLandmarkerResult, input: MPImage) {
        if (isClosed.get()) return

        val finishMs = SystemClock.uptimeMillis()
        val resultTimestampMs = result.timestampMs()
        val inferenceMs = (finishMs - resultTimestampMs).coerceAtLeast(0L)
        val width = input.width.takeIf { it > 0 } ?: lastFrameWidth
        val height = input.height.takeIf { it > 0 } ?: lastFrameHeight
        val luminance = lastFrameLuminance
        val mirrored = isMirrored

        val frames = convertResultToHandFrames(
            result = result,
            timestampMs = resultTimestampMs,
            inferenceTimeMs = inferenceMs,
            frameWidth = width,
            frameHeight = height,
            isMirrored = mirrored
        )

        onResult(
            HandDetectionBundle(
                frames = frames,
                inferenceTimeMs = inferenceMs,
                timestampMs = resultTimestampMs,
                frameWidth = width,
                frameHeight = height,
                averageLuminance = luminance
            )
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
        private const val TAG = "HandLandmarkerRunner"

        /**
         * Converts a MediaPipe [HandLandmarkerResult] into `:core`'s [HandFrame] models.
         */
        fun convertResultToHandFrames(
            result: HandLandmarkerResult,
            timestampMs: Long,
            inferenceTimeMs: Long,
            frameWidth: Int,
            frameHeight: Int,
            isMirrored: Boolean
        ): List<HandFrame> {
            val allLandmarks = result.landmarks()
            if (allLandmarks.isEmpty()) return emptyList()

            val allWorldLandmarks = result.worldLandmarks()
            val allHandedness = result.handedness()

            return allLandmarks.mapIndexed { handIndex, landmarkList ->
                val normalized = landmarkList.map { lm ->
                    NormalizedLandmark3D(
                        x = lm.x(),
                        y = lm.y(),
                        z = lm.z(),
                        visibility = lm.visibility().orElse(1f),
                        presence = lm.presence().orElse(1f)
                    )
                }

                val world = allWorldLandmarks.getOrNull(handIndex)?.map { wlm ->
                    Point3D(x = wlm.x(), y = wlm.y(), z = wlm.z())
                } ?: emptyList()

                val topCategory = allHandedness.getOrNull(handIndex)?.firstOrNull()
                val handedness = parseHandedness(topCategory?.categoryName())
                val score = topCategory?.score() ?: 0f

                HandFrame(
                    landmarks = normalized,
                    worldLandmarks = world,
                    handedness = handedness,
                    handednessScore = score,
                    timestampMs = timestampMs,
                    inferenceTimeMs = inferenceTimeMs,
                    frameWidth = frameWidth,
                    frameHeight = frameHeight,
                    isMirrored = isMirrored,
                    handIndex = handIndex
                )
            }
        }

        private fun parseHandedness(categoryName: String?): Handedness {
            return when (categoryName?.trim()?.lowercase()) {
                "left" -> Handedness.LEFT
                "right" -> Handedness.RIGHT
                else -> Handedness.UNKNOWN
            }
        }
    }
}
