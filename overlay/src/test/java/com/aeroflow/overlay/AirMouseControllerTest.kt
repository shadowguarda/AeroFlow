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
                sensitivity = 1.5f,
                smoothingAlpha = 1.0f
            )
        )

        // Seed previous input
        val seed = controller.processNormalizedInput(0.50f, 0.50f)
        assertEquals(0.50f, seed.normalizedX, 0.001f)
        assertEquals(0.50f, seed.normalizedY, 0.001f)

        // Small jitter below deadZone (0.01 < 0.03)
        val afterJitter = controller.processNormalizedInput(0.51f, 0.505f)
        assertEquals(0.50f, afterJitter.normalizedX, 0.0001f)
        assertEquals(0.50f, afterJitter.normalizedY, 0.0001f)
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
    }

    @Test
    fun clamping_keepsCoordinatesWithinScreenBounds() {
        val controller = AirMouseController(
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            initialConfig = AirMouseConfig(
                deadZone = 0.0f,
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
            initialConfig = AirMouseConfig(deadZone = 0f, smoothingAlpha = 1f, sensitivity = 1f, handednessMode = HandednessMode.RIGHT_HANDED)
        )
        val leftHand = AirMouseController(
            initialConfig = AirMouseConfig(deadZone = 0f, smoothingAlpha = 1f, sensitivity = 1f, handednessMode = HandednessMode.LEFT_HANDED)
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
}
