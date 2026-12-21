package com.aeroflow.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExposureCompensationPolicyTest {

    @Test
    fun `does nothing when exposure compensation is unsupported or range is empty`() {
        val policy = ExposureCompensationPolicy(lowLightTriggerFrames = 2, goodLightResetFrames = 2)

        assertNull(policy.update(luminance = 10f, supported = false, minIndex = -2, maxIndex = 2))
        assertNull(policy.update(luminance = 10f, supported = true, minIndex = 0, maxIndex = 0))
        assertFalse(policy.isCompensationActive)
    }

    @Test
    fun `bumps exposure toward +1 when low light persists and resets when bright`() {
        val policy = ExposureCompensationPolicy(lowLightTriggerFrames = 3, goodLightResetFrames = 2)

        assertNull(policy.update(luminance = 30f, supported = true, minIndex = -3, maxIndex = 3))
        assertNull(policy.update(luminance = 40f, supported = true, minIndex = -3, maxIndex = 3))
        assertEquals(1, policy.update(luminance = 50f, supported = true, minIndex = -3, maxIndex = 3))
        assertTrue(policy.isCompensationActive)

        // Further low-light frames stay at +1 without re-emitting.
        assertNull(policy.update(luminance = 35f, supported = true, minIndex = -3, maxIndex = 3))

        // Good light must persist for goodLightResetFrames before resetting to 0.
        assertNull(policy.update(luminance = 150f, supported = true, minIndex = -3, maxIndex = 3))
        assertEquals(0, policy.update(luminance = 160f, supported = true, minIndex = -3, maxIndex = 3))
        assertFalse(policy.isCompensationActive)
    }

    @Test
    fun `clamps target index to camera range`() {
        val policy = ExposureCompensationPolicy(lowLightTriggerFrames = 1, goodLightResetFrames = 1)
        // Range [-2, 0] cannot step to +1 so stays at 0.
        assertNull(policy.update(luminance = 20f, supported = true, minIndex = -2, maxIndex = 0))
        assertFalse(policy.isCompensationActive)
    }

    @Test
    fun `reset clears hysteresis counters and active index`() {
        val policy = ExposureCompensationPolicy(lowLightTriggerFrames = 2, goodLightResetFrames = 2)
        assertNull(policy.update(luminance = 25f, supported = true, minIndex = -2, maxIndex = 2))
        assertEquals(1, policy.update(luminance = 25f, supported = true, minIndex = -2, maxIndex = 2))

        policy.reset()
        assertFalse(policy.isCompensationActive)
        assertEquals(0, policy.currentIndex)
    }
}
