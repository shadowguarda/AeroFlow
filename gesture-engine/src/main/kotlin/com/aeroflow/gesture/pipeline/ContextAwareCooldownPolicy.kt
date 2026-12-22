package com.aeroflow.gesture.pipeline

import com.aeroflow.core.model.BuiltInGesture

/**
 * Provides context-aware cooldown durations:
 * - Shorter cooldown for rapid Reels/Shorts scroll & flick actions
 * - Standard cooldown for poses and general gestures
 * - Longer cooldown for destructive or disruptive actions (e.g., Back/Home/Screenshot/Posture)
 */
class ContextAwareCooldownPolicy(
    var baseCooldownMs: Long = 450L,
    var scrollCooldownMultiplier: Float = 0.55f,
    var destructiveCooldownMultiplier: Float = 1.85f
) {
    fun cooldownFor(gesture: BuiltInGesture, overrideBaseMs: Long? = null): Long {
        val base = (overrideBaseMs ?: baseCooldownMs).coerceAtLeast(100L)
        return when (gesture) {
            // Rapid scroll / flick / head-scroll gestures
            BuiltInGesture.AIR_FLICK_UP,
            BuiltInGesture.AIR_FLICK_DOWN,
            BuiltInGesture.SWIPE_UP,
            BuiltInGesture.SWIPE_DOWN,
            BuiltInGesture.HEAD_NOD_UP,
            BuiltInGesture.HEAD_NOD_DOWN ->
                (base * scrollCooldownMultiplier).toLong().coerceAtLeast(180L)

            // Disruptive / navigation / state-change gestures
            BuiltInGesture.CLOSED_FIST,
            BuiltInGesture.THUMB_DOWN,
            BuiltInGesture.POSTURE_ABSENT,
            BuiltInGesture.POSTURE_RETURNED,
            BuiltInGesture.LONG_BLINK,
            BuiltInGesture.DOUBLE_BLINK ->
                (base * destructiveCooldownMultiplier).toLong().coerceAtLeast(600L)

            else -> base
        }
    }

    fun isDestructiveGesture(gesture: BuiltInGesture): Boolean {
        return gesture == BuiltInGesture.CLOSED_FIST ||
            gesture == BuiltInGesture.THUMB_DOWN ||
            gesture == BuiltInGesture.POSTURE_ABSENT ||
            gesture == BuiltInGesture.LONG_BLINK
    }
}
