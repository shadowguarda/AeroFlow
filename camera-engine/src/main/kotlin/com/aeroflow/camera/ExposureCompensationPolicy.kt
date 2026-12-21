package com.aeroflow.camera

/**
 * Pure Kotlin hysteresis controller for gentle CameraX exposure compensation in low light.
 *
 * When [LightingStatus.TOO_DARK] or [LightingStatus.LOW] persists for [lowLightTriggerFrames],
 * gently steps exposure index toward `+1` (clamped to `[minIndex, maxIndex]`). When good
 * lighting persists for [goodLightResetFrames], resets exposure compensation back to `0`.
 */
class ExposureCompensationPolicy(
    private val lowLightTriggerFrames: Int = DEFAULT_LOW_LIGHT_TRIGGER_FRAMES,
    private val goodLightResetFrames: Int = DEFAULT_GOOD_LIGHT_RESET_FRAMES
) {
    private var consecutiveLowLightFrames: Int = 0
    private var consecutiveGoodLightFrames: Int = 0
    private var activeIndex: Int = 0

    val currentIndex: Int
        get() = activeIndex

    val isCompensationActive: Boolean
        get() = activeIndex != 0

    /**
     * Evaluates a new [luminance] observation against the camera's supported exposure range.
     * Returns the desired new exposure compensation index if it should change, or `null` otherwise.
     */
    fun update(
        luminance: Float,
        supported: Boolean,
        minIndex: Int,
        maxIndex: Int
    ): Int? {
        if (!supported || minIndex >= maxIndex) {
            return null
        }

        val status = LightingEstimator.classify(luminance)
        val isLowLight = status == LightingStatus.TOO_DARK || status == LightingStatus.LOW

        if (isLowLight) {
            consecutiveLowLightFrames++
            consecutiveGoodLightFrames = 0
            if (activeIndex == 0 && consecutiveLowLightFrames >= lowLightTriggerFrames) {
                val target = 1.coerceIn(minIndex, maxIndex)
                if (target != activeIndex) {
                    activeIndex = target
                    return target
                }
            }
        } else {
            consecutiveGoodLightFrames++
            consecutiveLowLightFrames = 0
            if (activeIndex != 0 && consecutiveGoodLightFrames >= goodLightResetFrames) {
                val target = 0.coerceIn(minIndex, maxIndex)
                if (target != activeIndex) {
                    activeIndex = target
                    return target
                }
            }
        }
        return null
    }

    fun reset() {
        consecutiveLowLightFrames = 0
        consecutiveGoodLightFrames = 0
        activeIndex = 0
    }

    companion object {
        const val DEFAULT_LOW_LIGHT_TRIGGER_FRAMES: Int = 8
        const val DEFAULT_GOOD_LIGHT_RESET_FRAMES: Int = 12
    }
}
