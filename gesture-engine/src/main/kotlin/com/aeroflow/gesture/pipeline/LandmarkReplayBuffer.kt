package com.aeroflow.gesture.pipeline

import com.aeroflow.core.model.LandmarkReplayFrame

/**
 * RAM-only thread-safe circular buffer holding up to [windowMs] (default 3 seconds)
 * and [maxFrames] (default 90 frames) of normalized [LandmarkReplayFrame] snapshots.
 *
 * Strictly stores normalized landmark coordinates, confidence scores, state labels,
 * and optional misfire reasons — zero video, photo, or bitmap data is ever retained.
 */
class LandmarkReplayBuffer(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxFrames: Int = DEFAULT_MAX_FRAMES
) {
    private val lock = Any()
    private val buffer = ArrayDeque<LandmarkReplayFrame>(maxFrames.coerceAtLeast(1))

    init {
        require(windowMs > 0L) { "windowMs must be positive" }
        require(maxFrames > 0) { "maxFrames must be positive" }
    }

    /**
     * Records a compact normalized landmark frame and evicts expired or overflow frames.
     */
    fun record(frame: LandmarkReplayFrame) {
        synchronized(lock) {
            pruneLocked(frame.timestampMs)
            buffer.addLast(frame)
            while (buffer.size > maxFrames) {
                buffer.removeFirst()
            }
        }
    }

    /**
     * Returns an immutable snapshot of frames within [windowMs] of [nowMs].
     */
    fun snapshot(nowMs: Long = System.currentTimeMillis()): List<LandmarkReplayFrame> {
        synchronized(lock) {
            pruneLocked(nowMs)
            return buffer.toList()
        }
    }

    /**
     * Returns the most recent frame with a non-blank [LandmarkReplayFrame.misfireReason], or null.
     */
    fun latestMisfire(): LandmarkReplayFrame? {
        synchronized(lock) {
            for (i in buffer.size - 1 downTo 0) {
                val frame = buffer[i]
                if (!frame.misfireReason.isNullOrBlank()) {
                    return frame
                }
            }
            return null
        }
    }

    /**
     * Returns the current number of buffered frames.
     */
    val size: Int
        get() = synchronized(lock) { buffer.size }

    /**
     * Immediately clears all buffered landmark frames from RAM.
     */
    fun clear() {
        synchronized(lock) {
            buffer.clear()
        }
    }

    private fun pruneLocked(referenceMs: Long) {
        while (buffer.isNotEmpty() && referenceMs - buffer.first().timestampMs > windowMs) {
            buffer.removeFirst()
        }
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 3_000L
        const val DEFAULT_MAX_FRAMES = 90
    }
}
