package com.aeroflow.camera

import com.aeroflow.core.model.DiagnosticMetrics
import com.aeroflow.core.model.ThermalGuardState
import com.aeroflow.core.model.TrackingMode
import kotlin.math.roundToLong

/**
 * Computes real-time camera pipeline telemetry using a sliding timestamp window for FPS
 * and an exponential moving average (EMA) for inference latency.
 */
class CameraMetricsTracker(
    private val fpsWindowMs: Long = 1_000L,
    private val latencyEmaAlpha: Float = 0.25f,
    private val latencyWindowSize: Int = DEFAULT_LATENCY_WINDOW_SIZE
) {
    private val safeWindowSize = latencyWindowSize.coerceAtLeast(1)
    private val frameTimestamps = ArrayDeque<Long>()
    private val latencySamples = LongArray(safeWindowSize)
    private val latencyScratch = LongArray(safeWindowSize)
    private var latencyWriteIndex: Int = 0
    private var latencySampleCount: Int = 0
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
     * Records a measured inference duration in milliseconds and updates both the EMA
     * and the bounded circular percentile buffer without allocating.
     */
    @Synchronized
    fun recordInferenceLatency(latencyMs: Long) {
        val clampedLong = latencyMs.coerceAtLeast(0L)
        val clamped = clampedLong.toFloat()
        emaInferenceMs = if (!hasLatencySample) {
            hasLatencySample = true
            clamped
        } else {
            latencyEmaAlpha * clamped + (1f - latencyEmaAlpha) * emaInferenceMs
        }
        latencySamples[latencyWriteIndex] = clampedLong
        latencyWriteIndex = (latencyWriteIndex + 1) % safeWindowSize
        if (latencySampleCount < safeWindowSize) {
            latencySampleCount++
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

    /**
     * Computes the median (p50) inference latency from the circular sample buffer.
     */
    @Synchronized
    fun currentLatencyP50Ms(): Float = computePercentile(0.50f)

    /**
     * Computes the 95th-percentile (p95) inference latency from the circular sample buffer.
     */
    @Synchronized
    fun currentLatencyP95Ms(): Float = computePercentile(0.95f)

    @Synchronized
    fun currentLatencySampleCount(): Int = latencySampleCount

    @Synchronized
    fun currentLuminance(): Float = lastLuminance

    @Synchronized
    fun currentLightingStatus(): LightingStatus = LightingEstimator.classify(lastLuminance)

    @Synchronized
    fun isLowLightDetected(): Boolean {
        val status = LightingEstimator.classify(lastLuminance)
        return status == LightingStatus.TOO_DARK || status == LightingStatus.LOW
    }

    @Synchronized
    fun isHandVisible(): Boolean = handsDetected > 0

    @Synchronized
    fun snapshot(
        nowMs: Long = lastTimestampMs,
        thermalStatus: String = "NORMAL",
        gpuDelegateActive: Boolean = false,
        lowLightDetected: Boolean = isLowLightDetected(),
        exposureCompensationActive: Boolean = false,
        activeTrackingMode: TrackingMode = TrackingMode.HAND,
        secondaryCadenceDivisor: Int = 1,
        thermalState: ThermalGuardState = ThermalGuardState.NORMAL,
        batteryPercent: Int = 100,
        sessionUptimeMs: Long = 0L
    ): DiagnosticMetrics {
        val fps = currentFps(nowMs)
        val p50 = computePercentile(0.50f)
        val p95 = computePercentile(0.95f)
        return DiagnosticMetrics(
            cameraFps = fps,
            inferenceTimeMs = emaInferenceMs.roundToLong(),
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            handsDetected = handsDetected,
            droppedFrames = droppedFrames,
            thermalStatus = thermalStatus,
            timestampMs = nowMs,
            latencyP50Ms = p50,
            latencyP95Ms = p95,
            gpuDelegateActive = gpuDelegateActive,
            lowLightDetected = lowLightDetected,
            exposureCompensationActive = exposureCompensationActive,
            activeTrackingMode = activeTrackingMode,
            secondaryCadenceDivisor = secondaryCadenceDivisor,
            thermalState = thermalState,
            batteryPercent = batteryPercent,
            sessionUptimeMs = sessionUptimeMs
        )
    }

    @Synchronized
    fun reset() {
        frameTimestamps.clear()
        latencySamples.fill(0L)
        latencyScratch.fill(0L)
        latencyWriteIndex = 0
        latencySampleCount = 0
        emaInferenceMs = 0f
        hasLatencySample = false
        droppedFrames = 0L
        frameWidth = 0
        frameHeight = 0
        handsDetected = 0
        lastLuminance = 0f
        lastTimestampMs = 0L
    }

    private fun computePercentile(percentile: Float): Float {
        val count = latencySampleCount
        if (count == 0) return 0f
        System.arraycopy(latencySamples, 0, latencyScratch, 0, count)
        java.util.Arrays.sort(latencyScratch, 0, count)
        val p = percentile.coerceIn(0f, 1f)
        val rawIndex = (p * (count - 1))
        val lower = rawIndex.toInt().coerceIn(0, count - 1)
        val upper = (lower + 1).coerceAtMost(count - 1)
        val frac = rawIndex - lower
        return latencyScratch[lower] + (latencyScratch[upper] - latencyScratch[lower]) * frac
    }

    private fun pruneOldTimestamps(nowMs: Long) {
        val cutoff = nowMs - fpsWindowMs
        while (frameTimestamps.isNotEmpty() && frameTimestamps.first() < cutoff) {
            frameTimestamps.removeFirst()
        }
    }

    companion object {
        const val DEFAULT_LATENCY_WINDOW_SIZE: Int = 60
    }
}
