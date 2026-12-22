package com.aeroflow.overlay

import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AirMouseState
import com.aeroflow.core.model.CursorConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AirMousePointerSessionTest {

    private fun session(config: CursorConfig = CursorConfig()) =
        AirMousePointerSession(AirMouseController(initialConfig = config.toAirMouseConfig()))

    private fun state(x: Float, t: Long, pinch: Boolean = false, active: Boolean = true) =
        AirMouseState(active = active, cursorX = x, cursorY = 0.5f, isPinching = pinch, lastUpdatedMs = t)

    @Test
    fun movementIsRelative_andLiftingKeepsPosition() {
        val s = session()
        assertEquals(0.5f, s.onState(state(0.2f, 100L)).state.cursorX, 0.001f)
        val moved = s.onState(state(0.3f, 160L)).state.cursorX
        assertTrue(moved > 0.5f)
        s.onState(state(0f, 200L, active = false))
        assertEquals(moved, s.onState(state(0.9f, 300L)).state.cursorX, 0.001f)
    }

    @Test
    fun higherSpeedTravelsFarther() {
        fun travel(speed: Float): Float {
            val s = session(CursorConfig(movementSpeed = speed))
            s.onState(state(0.4f, 100L))
            return s.onState(state(0.45f, 160L)).state.cursorX - 0.5f
        }
        assertTrue(travel(2.5f) > travel(0.8f))
    }

    @Test
    fun shortPinchClicks() {
        val s = session()
        s.onState(state(0.5f, 1000L))
        assertTrue(s.onState(state(0.5f, 1050L, pinch = true)).actions.isEmpty())
        assertTrue(s.onState(state(0.5f, 1120L)).actions.single() is AirMouseAction.Click)
    }

    @Test
    fun heldPinchDrags_andHandLossReleases() {
        val s = session()
        s.onState(state(0.5f, 1000L))
        s.onState(state(0.5f, 1050L, pinch = true))
        assertTrue(s.onState(state(0.5f, 1400L, pinch = true)).actions.single() is AirMouseAction.DragStart)
        assertTrue(s.onState(state(0.6f, 1460L, pinch = true)).actions.single() is AirMouseAction.DragMove)
        assertTrue(s.onState(state(0.6f, 1500L, active = false)).actions.single() is AirMouseAction.DragEnd)
    }

    @Test
    fun pinchTapMappingsAreSuppressedButOthersAreNot() {
        assertTrue(AirMousePointerSession.ownsGesture("PINCH", ActionType.PINCH_CLICK))
        assertFalse(AirMousePointerSession.ownsGesture("PINCH", ActionType.HOME))
        assertFalse(AirMousePointerSession.ownsGesture("OPEN_PALM", ActionType.SINGLE_TAP))
    }
}
