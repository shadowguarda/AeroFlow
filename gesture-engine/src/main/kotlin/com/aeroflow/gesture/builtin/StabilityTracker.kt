package com.aeroflow.gesture.builtin

/**
 * Result of updating the [StabilityTracker] for the current frame.
 */
data class StabilityState(
    val candidateKey: String?,
    val consecutiveFrames: Int,
    val stability: Float,
    val isStable: Boolean
)

/**
 * Requires a candidate gesture to remain consistent for [requiredFrames] consecutive frames
 * (or within a short gap tolerance) before confirming it.
 */
class StabilityTracker(
    var requiredFrames: Int = 3,
    var maxGapMs: Long = 220L
) {
    private var currentKey: String? = null
    private var count: Int = 0
    private var lastUpdateMs: Long = -1L

    fun update(candidateKey: String?, timestampMs: Long): StabilityState {
        if (candidateKey == null) {
            if (lastUpdateMs >= 0L && (timestampMs - lastUpdateMs) > maxGapMs) {
                reset()
            }
            val ratio = if (requiredFrames <= 0) 1f else (count.toFloat() / requiredFrames).coerceIn(0f, 1f)
            return StabilityState(currentKey, count, ratio, count >= requiredFrames && currentKey != null)
        }

        if (candidateKey == currentKey && (lastUpdateMs < 0L || (timestampMs - lastUpdateMs) <= maxGapMs)) {
            count++
        } else {
            currentKey = candidateKey
            count = 1
        }
        lastUpdateMs = timestampMs

        val needed = requiredFrames.coerceAtLeast(1)
        val stability = (count.toFloat() / needed).coerceIn(0f, 1f)
        return StabilityState(
            candidateKey = currentKey,
            consecutiveFrames = count,
            stability = stability,
            isStable = count >= needed
        )
    }

    fun currentStability(): Float {
        val needed = requiredFrames.coerceAtLeast(1)
        return (count.toFloat() / needed).coerceIn(0f, 1f)
    }

    fun reset() {
        currentKey = null
        count = 0
        lastUpdateMs = -1L
    }
}
