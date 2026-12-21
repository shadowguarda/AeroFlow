package com.aeroflow.gesture

import com.aeroflow.gesture.builtin.CooldownTracker
import com.aeroflow.gesture.builtin.StabilityTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CooldownAndStabilityTest {

    @Test
    fun cooldownEnforcesDefaultAndPerGestureOverrides() {
        val cooldown = CooldownTracker(defaultCooldownMs = 400L)
        cooldown.setCooldown("slow_gesture", 1_000L)

        assertTrue(cooldown.tryTrigger("fast", 1_000L))
        assertFalse(cooldown.tryTrigger("fast", 1_200L))
        assertEquals(200L, cooldown.remainingMs("fast", 1_200L))
        assertTrue(cooldown.tryTrigger("fast", 1_400L))

        assertTrue(cooldown.tryTrigger("slow_gesture", 1_000L))
        assertFalse(cooldown.tryTrigger("slow_gesture", 1_800L))
        assertTrue(cooldown.tryTrigger("slow_gesture", 2_000L))

        cooldown.reset()
        assertTrue(cooldown.canTrigger("slow_gesture", 2_010L))
    }

    @Test
    fun stabilityTrackerConfirmsAfterRequiredFramesAndResetsOnSwitch() {
        val stability = StabilityTracker(requiredFrames = 3, maxGapMs = 200L)

        val s1 = stability.update("OPEN_PALM", 0L)
        assertFalse(s1.isStable)
        assertEquals(1f / 3f, s1.stability, 1e-4f)

        val s2 = stability.update("OPEN_PALM", 50L)
        assertFalse(s2.isStable)

        val s3 = stability.update("OPEN_PALM", 100L)
        assertTrue(s3.isStable)
        assertEquals(1f, s3.stability, 1e-4f)

        val switched = stability.update("CLOSED_FIST", 140L)
        assertFalse(switched.isStable)
        assertEquals(1, switched.consecutiveFrames)
        assertEquals("CLOSED_FIST", switched.candidateKey)

        // Long gap clears state
        val afterGap = stability.update(null, 500L)
        assertEquals(0, afterGap.consecutiveFrames)
        assertEquals(0f, afterGap.stability, 1e-4f)
    }
}
