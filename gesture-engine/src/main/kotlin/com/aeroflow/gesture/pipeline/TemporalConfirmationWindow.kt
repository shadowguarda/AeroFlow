package com.aeroflow.gesture.pipeline

/**
 * Result of stepping a [TemporalConfirmationWindow].
 */
data class TemporalConfirmationResult(
    val confirmed: Boolean,
    val key: String?,
    val consecutiveFrames: Int,
    val elapsedMs: Long
)

/**
 * Requires consistent gesture evidence across [requiredFrames] (typically 2–4 for flicks)
 * and at least [requiredDurationMs] (typically 120–250 ms for holds) before confirming.
 * Rejects 1-frame tracking glitches cleanly.
 */
class TemporalConfirmationWindow(
    var requiredFrames: Int = 2,
    var requiredDurationMs: Long = 0L,
    var maxGapMs: Long = 250L
) {
    private var currentKey: String? = null
    private var frameCount: Int = 0
    private var firstSeenMs: Long = -1L
    private var lastSeenMs: Long = -1L

    fun update(candidateKey: String?, timestampMs: Long): TemporalConfirmationResult {
        if (candidateKey == null) {
            if (lastSeenMs >= 0L && (timestampMs - lastSeenMs) > maxGapMs) {
                reset()
            }
            return TemporalConfirmationResult(
                confirmed = false,
                key = currentKey,
                consecutiveFrames = frameCount,
                elapsedMs = elapsedMs(timestampMs)
            )
        }

        if (candidateKey == currentKey && (lastSeenMs < 0L || (timestampMs - lastSeenMs) <= maxGapMs)) {
            frameCount++
        } else {
            currentKey = candidateKey
            frameCount = 1
            firstSeenMs = timestampMs
        }
        lastSeenMs = timestampMs

        val elapsed = (timestampMs - firstSeenMs).coerceAtLeast(0L)
        val confirmed = frameCount >= requiredFrames.coerceAtLeast(1) && elapsed >= requiredDurationMs.coerceAtLeast(0L)
        return TemporalConfirmationResult(
            confirmed = confirmed,
            key = currentKey,
            consecutiveFrames = frameCount,
            elapsedMs = elapsed
        )
    }

    private fun elapsedMs(nowMs: Long): Long {
        return if (firstSeenMs >= 0L) (nowMs - firstSeenMs).coerceAtLeast(0L) else 0L
    }

    fun reset() {
        currentKey = null
        frameCount = 0
        firstSeenMs = -1L
        lastSeenMs = -1L
    }
}
