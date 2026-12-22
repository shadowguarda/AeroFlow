package com.aeroflow.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirMouseControllerTest {

    @Test
    fun deadZone_suppressesTinyJitter() {
        val controller = AirMouseController(
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            initialConfig = AirMouseConfig(
                deadZone = 0.03f,
                stickyDeadZoneRadius = 0.03f,
                sensitivity = 1.5f,
                smoothingAlpha = 1.0f
            )
        )

        // Seed previous input
        val seed = controller.processNormalizedInput(0.50f, 0.50f, timestampMs = 100L)
        assertEquals(0.50f, seed.normalizedX, 0.001f)
        assertEquals(0.50f, seed.normalizedY, 0.001f)

        // Small jitter below deadZone (0.01 < 0.03)
        val afterJitter = controller.processNormalizedInput(0.51f, 0.505f, timestampMs = 133L)
        assertEquals(0.50f, afterJitter.normalizedX, 0.0001f)
        assertEquals(0.50f, afterJitter.normalizedY, 0.0001f)
    }

    @Test
    fun stickyDeadZone_locksMicroJitterAndBreaksFreePastRadius() {
        val controller = AirMouseController(
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            initialConfig = AirMouseConfig(
                deadZone = 0.008f,
                stickyDeadZoneRadius = 0.035f,
                sensitivity = 1.2f,
                smoothingAlpha = 1.0f
            )
        )

        // Seed anchor at (0.50, 0.50)
        controller.processNormalizedInput(0.50f, 0.50f, timestampMs = 100L)

        // Oscillating micro-jitter inside sticky radius (0.02 < 0.035) stays locked
        val jitter1 = controller.processNormalizedInput(0.52f, 0.50f, timestampMs = 120L)
        val jitter2 = controller.processNormalizedInput(0.49f, 0.51f, timestampMs = 140L)
        assertEquals(0.50f, jitter1.normalizedX, 0.0001f)
        assertEquals(0.50f, jitter2.normalizedX, 0.0001f)
        assertEquals(0.50f, jitter2.normalizedY, 0.0001f)

        // Deliberate movement past sticky radius (0.06 >= 0.035) breaks free cleanly
        val moved = controller.processNormalizedInput(0.56f, 0.50f, timestampMs = 160L)
        assertTrue("Cursor should move once sticky radius is broken", moved.normalizedX > 0.50f)
    }

    @Test
    fun pinchCursorFreezeWindow_locksCoordinatesFor150msAndResumesCleanly() {
        val controller = AirMouseController(
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            initialConfig = AirMouseConfig(
                deadZone = 0.0f,
                stickyDeadZoneRadius = 0.0f,
                sensitivity = 1.5f,
                smoothingAlpha = 1.0f,
                pinchFreezeWindowMs = 150L
            )
        )

        // Move cursor to establish position
        controller.processNormalizedInput(0.50f, 0.50f, timestampMs = 1000L)
        val beforePinch = controller.processNormalizedInput(0.55f, 0.50f, timestampMs = 1020L)
        val frozenX = beforePinch.normalizedX
        val frozenY = beforePinch.normalizedY

        // Trigger pinch down at t = 1050ms -> frozen until t = 1200ms
        controller.processPinchState(pinchingNow = true, timestampMs = 1050L)
        assertTrue(controller.isCursorFrozen(1050L))
        assertTrue(controller.isCursorFrozen(1199L))
        assertFalse(controller.isCursorFrozen(1200L))

        // Hand drifts during freeze window (t = 1100ms, 1150ms) -> cursor X/Y stays locked!
        val drift1 = controller.processNormalizedInput(0.62f, 0.58f, timestampMs = 1100L)
        val drift2 = controller.processNormalizedInput(0.65f, 0.60f, timestampMs = 1150L)
        assertEquals(frozenX, drift1.normalizedX, 0.0001f)
        assertEquals(frozenY, drift1.normalizedY, 0.0001f)
        assertEquals(frozenX, drift2.normalizedX, 0.0001f)
        assertEquals(frozenY, drift2.normalizedY, 0.0001f)

        // After freeze window expires (t = 1220ms), deliberate movement resumes cleanly
        val afterUnfreeze = controller.processNormalizedInput(0.75f, 0.60f, timestampMs = 1220L)
        assertTrue(
            "Cursor should resume moving after freeze window expires",
            afterUnfreeze.normalizedX > frozenX
        )
    }

    @Test
    fun accelerationCurve_scalesFasterMovesHigher() {
        val slowFactor = AirMouseController.computeAccelerationFactor(
            effectiveMagnitude = 0.01f,
            sensitivity = 1.2f,
            exponent = 1.5f
        )
        val fastFactor = AirMouseController.computeAccelerationFactor(
            effectiveMagnitude = 0.15f,
            sensitivity = 1.2f,
            exponent = 1.5f
        )
        assertTrue("Expected fast factor ($fastFactor) > slow factor ($slowFactor)", fastFactor > slowFactor)

        // Velocity normalization: same distance in shorter dtMs => higher acceleration
        val slowVel = AirMouseController.computeAccelerationFactor(
            effectiveMagnitude = 0.08f,
            sensitivity = 1.2f,
            exponent = 1.5f,
            dtMs = 66L
        )
        val fastVel = AirMouseController.computeAccelerationFactor(
            effectiveMagnitude = 0.08f,
            sensitivity = 1.2f,
            exponent = 1.5f,
            dtMs = 16L
        )
        assertTrue("Expected fast velocity factor ($fastVel) > slow velocity factor ($slowVel)", fastVel > slowVel)
    }

    @Test
    fun clamping_keepsCoordinatesWithinScreenBounds() {
        val controller = AirMouseController(
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            initialConfig = AirMouseConfig(
                deadZone = 0.0f,
                stickyDeadZoneRadius = 0.0f,
                sensitivity = 4.0f,
                accelerationExponent = 1.8f,
                smoothingAlpha = 1.0f
            )
        )

        controller.processNormalizedInput(0.0f, 0.0f)
        val farRight = controller.processNormalizedInput(1.0f, 1.0f)
        assertEquals(1.0f, farRight.normalizedX, 0.0001f)
        assertEquals(1.0f, farRight.normalizedY, 0.0001f)
        assertEquals(1080f, farRight.screenX, 0.01f)
        assertEquals(2400f, farRight.screenY, 0.01f)

        val farLeft = controller.processNormalizedInput(-0.5f, -0.5f)
        assertEquals(0.0f, farLeft.normalizedX, 0.0001f)
        assertEquals(0.0f, farLeft.normalizedY, 0.0001f)
        assertEquals(0.0f, farLeft.screenX, 0.01f)
        assertEquals(0.0f, farLeft.screenY, 0.01f)
    }

    @Test
    fun handednessMirroring_invertsXForLeftHandedMode() {
        assertEquals(0.25f, AirMouseController.applyHandednessMirror(0.25f, HandednessMode.RIGHT_HANDED), 0.0001f)
        assertEquals(0.75f, AirMouseController.applyHandednessMirror(0.25f, HandednessMode.LEFT_HANDED), 0.0001f)

        val rightHand = AirMouseController(
            initialConfig = AirMouseConfig(
                deadZone = 0f,
                stickyDeadZoneRadius = 0f,
                smoothingAlpha = 1f,
                sensitivity = 1f,
                handednessMode = HandednessMode.RIGHT_HANDED
            )
        )
        val leftHand = AirMouseController(
            initialConfig = AirMouseConfig(
                deadZone = 0f,
                stickyDeadZoneRadius = 0f,
                smoothingAlpha = 1f,
                sensitivity = 1f,
                handednessMode = HandednessMode.LEFT_HANDED
            )
        )

        rightHand.processNormalizedInput(0.4f, 0.5f)
        val rightMove = rightHand.processNormalizedInput(0.6f, 0.5f)

        leftHand.processNormalizedInput(0.4f, 0.5f)
        val leftMove = leftHand.processNormalizedInput(0.6f, 0.5f)

        assertTrue(rightMove.normalizedX > 0.5f)
        assertTrue(leftMove.normalizedX < 0.5f)
    }

    @Test
    fun pinchStateMachine_emitsClickDoubleClickAndDrag() {
        val controller = AirMouseController(
            initialConfig = AirMouseConfig(
                doublePinchWindowMs = 450L,
                dragHoldThresholdMs = 300L
            )
        )

        // Single click
        assertTrue(controller.processPinchState(true, 1000L) is AirMouseAction.None)
        assertTrue(controller.processPinchState(false, 1100L) is AirMouseAction.Click)

        // Quick second pinch -> DoubleClick
        assertTrue(controller.processPinchState(true, 1250L) is AirMouseAction.None)
        assertTrue(controller.processPinchState(false, 1320L) is AirMouseAction.DoubleClick)

        // Sustained pinch -> DragStart -> DragMove -> DragEnd
        assertTrue(controller.processPinchState(true, 3000L) is AirMouseAction.None)
        assertTrue(controller.processPinchState(true, 3350L) is AirMouseAction.DragStart)
        assertTrue(controller.isDragging)
        assertTrue(controller.processPinchState(true, 3500L) is AirMouseAction.DragMove)
        assertTrue(controller.processPinchState(false, 3600L) is AirMouseAction.DragEnd)
        assertFalse(controller.isDragging)
    }

    @Test
    fun twoFingerScroll_computesPixelDelta() {
        val controller = AirMouseController(
            screenWidthPx = 1000,
            screenHeightPx = 2000,
            initialConfig = AirMouseConfig(deadZone = 0.01f, sensitivity = 1.0f)
        )

        assertNull(controller.processTwoFingerScroll(0.5f, 0.5f))
        val scroll = controller.processTwoFingerScroll(0.5f, 0.6f)
        assertNotNull(scroll)
        assertEquals(0f, scroll!!.deltaX, 0.1f)
        assertEquals(200f, scroll.deltaY, 0.5f)
    }

    @Test
    fun cursorStyles_includeAllSelectableVariants() {
        val styles = CursorStyle.entries.map { it.name }.toSet()
        assertEquals(
            setOf("ARROW", "COMET", "GLASS", "DOT", "CROSSHAIR", "RING", "NEON", "CUSTOM"),
            styles
        )
    }
}
