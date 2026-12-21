package com.aeroflow.gesture.builtin

/**
 * Per-gesture cooldown and debouncing tracker.
 * Prevents duplicate triggers while a user holds a pose or finishes a motion.
 */
class CooldownTracker(
    var defaultCooldownMs: Long = 450L
) {
    private val lastTriggerTimes = HashMap<String, Long>()
    private val customCooldowns = HashMap<String, Long>()

    fun setCooldown(gestureKey: String, cooldownMs: Long) {
        customCooldowns[gestureKey] = cooldownMs.coerceAtLeast(0L)
    }

    fun getCooldown(gestureKey: String): Long {
        return customCooldowns[gestureKey] ?: defaultCooldownMs
    }

    fun canTrigger(gestureKey: String, timestampMs: Long, cooldownOverrideMs: Long? = null): Boolean {
        val last = lastTriggerTimes[gestureKey] ?: return true
        val required = (cooldownOverrideMs ?: getCooldown(gestureKey)).coerceAtLeast(0L)
        return (timestampMs - last) >= required
    }

    fun tryTrigger(gestureKey: String, timestampMs: Long, cooldownOverrideMs: Long? = null): Boolean {
        if (!canTrigger(gestureKey, timestampMs, cooldownOverrideMs)) return false
        lastTriggerTimes[gestureKey] = timestampMs
        return true
    }

    fun markTriggered(gestureKey: String, timestampMs: Long) {
        lastTriggerTimes[gestureKey] = timestampMs
    }

    fun remainingMs(gestureKey: String, timestampMs: Long, cooldownOverrideMs: Long? = null): Long {
        val last = lastTriggerTimes[gestureKey] ?: return 0L
        val required = (cooldownOverrideMs ?: getCooldown(gestureKey)).coerceAtLeast(0L)
        return (required - (timestampMs - last)).coerceAtLeast(0L)
    }

    fun reset() {
        lastTriggerTimes.clear()
    }
}
