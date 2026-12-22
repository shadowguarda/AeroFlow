package com.aeroflow.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CursorSpringPhysicsTest {

    @Test
    fun criticallyDampedSpringConvergesToTarget() {
        var pos = 0f
        var vel = 0f
        repeat(120) {
            val res = DockSpring.stepCriticallyDamped(
                value = pos,
                velocity = vel,
                target = 100f,
                omega = 18f,
                dt = 1f / 60f
            )
            pos = res.value
            vel = res.velocity
        }
        assertEquals(100f, pos, 0.5f)
    }

    @Test
    fun oneEuroFilterSmoothsJitter() {
        val filter = OneEuroFilter1D(minCutoff = 1.5f, beta = 0.05f)
        val first = filter.filter(10f, 0.016f)
        val second = filter.filter(20f, 0.016f)
        assertEquals(10f, first, 0.01f)
        assertTrue("Expected smoothed value between 10 and 20, got $second", second in 10f..20f)
    }

    @Test
    fun pinchFreezeHoldsPositionForDuration() {
        val physics = CursorSpringPhysics(pinchFreezeMs = 150L)
        physics.snapTo(100f, 200f)
        physics.freezeForPinch(nowMs = 1000L)
        assertTrue(physics.isFrozen(1050L))
        assertTrue(physics.isFrozen(1149L))
        assertFalse(physics.isFrozen(1150L))
    }

    @Test
    fun pointerTapEchoGuardSwallowsNearbyEcho() {
        val guard = PointerTapEchoGuard(defaultAbsorbMs = 200L)
        guard.arm(rawX = 500f, rawY = 600f, nowMs = 1000L)
        assertTrue(guard.isArmed(1100L))
        assertTrue(guard.shouldSwallow(rawX = 505f, rawY = 602f, isOutside = false, nowMs = 1100L))
        assertFalse(guard.shouldSwallow(rawX = 900f, rawY = 900f, isOutside = false, nowMs = 1100L))
        guard.disarm()
        assertFalse(guard.isArmed(1100L))
    }

    @Test
    fun boundsClampKeepsCursorInsideScreen() {
        val clamped = FloatingPointerBounds.clamp(-50f, 5000f, 1080f, 2400f)
        assertEquals(0f, clamped.x, 0.01f)
        assertEquals(2400f, clamped.y, 0.01f)
    }
}
