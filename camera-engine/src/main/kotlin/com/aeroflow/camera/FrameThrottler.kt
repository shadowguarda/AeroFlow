package com.aeroflow.camera

import com.aeroflow.core.model.PerformancePreset

/**
 * Enforces minimum frame intervals matching each [PerformancePreset] target FPS
 * to prevent CPU saturation and thermal throttling on mid-range devices (e.g. Helio G85).
 */
class FrameThrottler(
    initialPreset: PerformancePreset = PerformancePreset.BALANCED
) {
    @Volatile
    private var minIntervalMs: Long = intervalForPreset(initialPreset)

    @Volatile
    private var lastAcceptedTimestampMs: Long = UNSET_TIMESTAMP

    @Volatile
    private var droppedCount: Long = 0L

    val currentIntervalMs: Long
        get() = minIntervalMs

    val totalDroppedFrames: Long
        get() = droppedCount

    fun updatePreset(preset: PerformancePreset) {
        minIntervalMs = intervalForPreset(preset)
    }

    /**
     * Returns true if a frame captured at [timestampMs] should be processed, or false if it
     * arrives before the preset's minimum interval has elapsed (incrementing [totalDroppedFrames]).
     */
    @Synchronized
    fun shouldProcess(timestampMs: Long): Boolean {
        val last = lastAcceptedTimestampMs
        if (last == UNSET_TIMESTAMP) {
            lastAcceptedTimestampMs = timestampMs
            return true
        }
        val elapsed = timestampMs - last
        if (elapsed < 0L) {
            // Clock reset / stream restart; accept frame and re-anchor.
            lastAcceptedTimestampMs = timestampMs
            return true
        }
        if (elapsed >= minIntervalMs) {
            lastAcceptedTimestampMs = timestampMs
            return true
        }
        droppedCount++
        return false
    }

    @Synchronized
    fun recordDroppedFrame() {
        droppedCount++
    }

    @Synchronized
    fun reset() {
        lastAcceptedTimestampMs = UNSET_TIMESTAMP
        droppedCount = 0L
    }

    companion object {
        private const val UNSET_TIMESTAMP = Long.MIN_VALUE

        /**
         * Converts a [PerformancePreset] into its minimum inter-frame interval in milliseconds.
         */
        fun intervalForPreset(preset: PerformancePreset): Long {
            val fps = preset.targetFps.coerceAtLeast(1)
            return (1000L / fps).coerceAtLeast(1L)
        }
    }
}
