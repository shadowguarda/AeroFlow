package com.aeroflow.camera

import com.aeroflow.core.model.DiagnosticMetrics
import kotlin.math.roundToLong

/**
 * Computes real-time camera pipeline telemetry using a sliding timestamp window for FPS
 * and an exponential moving average (EMA) for inference latency.
 */
class CameraMetricsTracker(
    private val fpsWindowMs: Long = 1_000L,
    private val latencyEmaAlpha: Float = 0.25f
) {
    private val frameTimestamps = ArrayDeque<Long>()
    private var emaInferenceMs: Float = 0f
    private var hasLatencySample: Boolean = false
    private var droppedFrames: Long = 0L
    private var frameWidth: Int = 0
    private var frameHeight: Int = 0
    private var handsDetected: Int = 0
    private var lastLuminance: Float = 0f
    private var lastTimestampMs: Long = 0L

    /**
     * Records a processed frame timestamp and optional resolution/luminance metadata.
     */
    @Synchronized
    fun recordFrameProcessed(
        timestampMs: Long,
        width: Int = frameWidth,
        height: Int = frameHeight,
        luminance: Float = lastLuminance
    ) {
        if (lastTimestampMs > 0L && timestampMs < lastTimestampMs) {
            // Stream restarted or clock jumped backwards; clear stale window.
            frameTimestamps.clear()
        }
        frameTimestamps.addLast(timestampMs)
        pruneOldTimestamps(timestampMs)
        frameWidth = width
        frameHeight = height
        lastLuminance = luminance
        lastTimestampMs = timestampMs
    }

    /**
     * Records a measured inference duration in milliseconds and updates the EMA.
     */
    @Synchronized
    fun recordInferenceLatency(latencyMs: Long) {
        val clamped = latencyMs.coerceAtLeast(0L).toFloat()
        emaInferenceMs = if (!hasLatencySample) {
            hasLatencySample = true
            clamped
        } else {
            latencyEmaAlpha * clamped + (1f - latencyEmaAlpha) * emaInferenceMs
        }
    }

    @Synchronized
    fun recordHandsDetected(count: Int) {
        handsDetected = count.coerceAtLeast(0)
    }

    @Synchronized
    fun recordFrameDropped(count: Long = 1L) {
        if (count > 0L) {
            droppedFrames += count
        }
    }

    @Synchronized
    fun setDroppedFrames(totalDropped: Long) {
        droppedFrames = totalDropped.coerceAtLeast(0L)
    }

    /**
     * Returns the current sliding-window FPS evaluated at [nowMs].
     */
    @Synchronized
    fun currentFps(nowMs: Long = lastTimestampMs): Float {
        pruneOldTimestamps(nowMs)
        val count = frameTimestamps.size
        if (count <= 1) return count.toFloat()

        val oldest = frameTimestamps.first()
        val spanMs = (nowMs - oldest).coerceAtLeast(1L)
        return ((count - 1) * 1000f) / spanMs.toFloat()
    }

    @Synchronized
    fun currentInferenceLatencyMs(): Long = emaInferenceMs.roundToLong()

    @Synchronized
    fun currentLuminance(): Float = lastLuminance

    @Synchronized
    fun currentLightingStatus(): LightingStatus = LightingEstimator.classify(lastLuminance)

    @Synchronized
    fun isHandVisible(): Boolean = handsDetected > 0

    @Synchronized
    fun snapshot(
        nowMs: Long = lastTimestampMs,
        thermalStatus: String = "NORMAL"
    ): DiagnosticMetrics {
        val fps = currentFps(nowMs)
        return DiagnosticMetrics(
            cameraFps = fps,
            inferenceTimeMs = emaInferenceMs.roundToLong(),
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            handsDetected = handsDetected,
            droppedFrames = droppedFrames,
            thermalStatus = thermalStatus,
            timestampMs = nowMs
        )
    }

    @Synchronized
    fun reset() {
        frameTimestamps.clear()
        emaInferenceMs = 0f
        hasLatencySample = false
        droppedFrames = 0L
        frameWidth = 0
        frameHeight = 0
        handsDetected = 0
        lastLuminance = 0f
        lastTimestampMs = 0L
    }

    private fun pruneOldTimestamps(nowMs: Long) {
        val cutoff = nowMs - fpsWindowMs
        while (frameTimestamps.isNotEmpty() && frameTimestamps.first() < cutoff) {
            frameTimestamps.removeFirst()
        }
    }
}
