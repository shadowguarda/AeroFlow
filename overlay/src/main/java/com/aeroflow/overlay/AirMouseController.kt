package com.aeroflow.overlay

import kotlin.math.hypot
import kotlin.math.pow

enum class HandednessMode {
    RIGHT_HANDED,
    LEFT_HANDED
}

data class AirMouseConfig(
    val sensitivity: Float = 1.4f,
    val deadZone: Float = 0.015f,
    val accelerationExponent: Float = 1.4f,
    val smoothingAlpha: Float = 0.35f,
    val handednessMode: HandednessMode = HandednessMode.RIGHT_HANDED,
    val doublePinchWindowMs: Long = 450L,
    val dragHoldThresholdMs: Long = 280L
)

sealed class AirMouseAction {
    data object None : AirMouseAction()

    data class Move(
        val screenX: Float,
        val screenY: Float,
        val normalizedX: Float,
        val normalizedY: Float
    ) : AirMouseAction()

    data class Click(
        val screenX: Float,
        val screenY: Float,
        val normalizedX: Float,
        val normalizedY: Float
    ) : AirMouseAction()

    data class DoubleClick(
        val screenX: Float,
        val screenY: Float,
        val normalizedX: Float,
        val normalizedY: Float
    ) : AirMouseAction()

    data class DragStart(
        val screenX: Float,
        val screenY: Float,
        val normalizedX: Float,
        val normalizedY: Float
    ) : AirMouseAction()

    data class DragMove(
        val screenX: Float,
        val screenY: Float,
        val normalizedX: Float,
        val normalizedY: Float
    ) : AirMouseAction()

    data class DragEnd(
        val screenX: Float,
        val screenY: Float,
        val normalizedX: Float,
        val normalizedY: Float
    ) : AirMouseAction()

    data class TwoFingerScroll(
        val deltaX: Float,
        val deltaY: Float
    ) : AirMouseAction()
}

/**
 * Pure Kotlin Air Mouse coordinate transformer and pinch interaction state machine.
 *
 * Converts normalized hand coordinates `(0f..1f, 0f..1f)` into smooth, clamped screen coordinates
 * with a dead zone, nonlinear acceleration curve, optional left/right-handed mirroring,
 * pinch-to-click, double-pinch double-click, pinch-and-hold drag, and two-finger scroll delta.
 */
class AirMouseController(
    screenWidthPx: Int = 1080,
    screenHeightPx: Int = 2400,
    initialConfig: AirMouseConfig = AirMouseConfig()
) {
    private var screenWidth: Int = screenWidthPx.coerceAtLeast(1)
    private var screenHeight: Int = screenHeightPx.coerceAtLeast(1)
    private var config: AirMouseConfig = initialConfig

    var currentNormalizedX: Float = 0.5f
        private set

    var currentNormalizedY: Float = 0.5f
        private set

    val currentScreenX: Float
        get() = (currentNormalizedX * screenWidth).coerceIn(0f, screenWidth.toFloat())

    val currentScreenY: Float
        get() = (currentNormalizedY * screenHeight).coerceIn(0f, screenHeight.toFloat())

    var isPinching: Boolean = false
        private set

    var isDragging: Boolean = false
        private set

    private var hasPreviousInput: Boolean = false
    private var prevInputX: Float = 0.5f
    private var prevInputY: Float = 0.5f

    private var pinchDownTimestampMs: Long = 0L
    private var lastClickTimestampMs: Long = -10_000L

    private var hasPreviousScrollMid: Boolean = false
    private var prevScrollMidX: Float = 0.5f
    private var prevScrollMidY: Float = 0.5f

    fun updateScreenSize(widthPx: Int, heightPx: Int) {
        screenWidth = widthPx.coerceAtLeast(1)
        screenHeight = heightPx.coerceAtLeast(1)
    }

    fun updateConfig(newConfig: AirMouseConfig) {
        config = newConfig
    }

    fun getConfig(): AirMouseConfig = config

    /**
     * Converts raw normalized hand coordinates into an accelerated, smoothed, clamped cursor position.
     */
    fun processNormalizedInput(rawX: Float, rawY: Float): AirMouseAction.Move {
        val mirroredX = applyHandednessMirror(rawX.coerceIn(0f, 1f), config.handednessMode)
        val clampedY = rawY.coerceIn(0f, 1f)

        if (!hasPreviousInput) {
            hasPreviousInput = true
            prevInputX = mirroredX
            prevInputY = clampedY
            return currentMove()
        }

        val dx = mirroredX - prevInputX
        val dy = clampedY - prevInputY
        prevInputX = mirroredX
        prevInputY = clampedY

        val magnitude = hypot(dx, dy)
        if (magnitude < config.deadZone.coerceAtLeast(0f)) {
            return currentMove()
        }

        // Remove dead-zone offset smoothly so small movements past threshold do not jump.
        val effectiveMag = (magnitude - config.deadZone).coerceAtLeast(0f)
        val scale = if (magnitude > 0f) effectiveMag / magnitude else 0f
        val adjDx = dx * scale
        val adjDy = dy * scale

        val acceleratedFactor = computeAccelerationFactor(
            effectiveMagnitude = effectiveMag,
            sensitivity = config.sensitivity,
            exponent = config.accelerationExponent
        )

        val targetX = (currentNormalizedX + adjDx * acceleratedFactor).coerceIn(0f, 1f)
        val targetY = (currentNormalizedY + adjDy * acceleratedFactor).coerceIn(0f, 1f)

        val alpha = config.smoothingAlpha.coerceIn(0.05f, 1.0f)
        currentNormalizedX = (currentNormalizedX + (targetX - currentNormalizedX) * alpha).coerceIn(0f, 1f)
        currentNormalizedY = (currentNormalizedY + (targetY - currentNormalizedY) * alpha).coerceIn(0f, 1f)

        return currentMove()
    }

    /**
     * Directly sets cursor normalized coordinates (clamped), applying optional handedness mirroring.
     */
    fun setDirectNormalizedPosition(rawX: Float, rawY: Float, applyMirror: Boolean = false): AirMouseAction.Move {
        val x = if (applyMirror) {
            applyHandednessMirror(rawX.coerceIn(0f, 1f), config.handednessMode)
        } else {
            rawX.coerceIn(0f, 1f)
        }
        val y = rawY.coerceIn(0f, 1f)
        val alpha = config.smoothingAlpha.coerceIn(0.05f, 1.0f)
        currentNormalizedX = (currentNormalizedX + (x - currentNormalizedX) * alpha).coerceIn(0f, 1f)
        currentNormalizedY = (currentNormalizedY + (y - currentNormalizedY) * alpha).coerceIn(0f, 1f)
        return currentMove()
    }

    /**
     * Updates pinch gesture state and emits Click, DoubleClick, DragStart, DragMove, or DragEnd.
     */
    fun processPinchState(pinchingNow: Boolean, timestampMs: Long): AirMouseAction {
        val sx = currentScreenX
        val sy = currentScreenY
        val nx = currentNormalizedX
        val ny = currentNormalizedY

        if (pinchingNow && !isPinching) {
            // Pinch down
            isPinching = true
            isDragging = false
            pinchDownTimestampMs = timestampMs
            return AirMouseAction.None
        }

        if (pinchingNow && isPinching) {
            // Held pinch
            val heldMs = timestampMs - pinchDownTimestampMs
            if (!isDragging && heldMs >= config.dragHoldThresholdMs) {
                isDragging = true
                return AirMouseAction.DragStart(sx, sy, nx, ny)
            }
            return if (isDragging) {
                AirMouseAction.DragMove(sx, sy, nx, ny)
            } else {
                AirMouseAction.None
            }
        }

        if (!pinchingNow && isPinching) {
            // Pinch release
            isPinching = false
            if (isDragging) {
                isDragging = false
                return AirMouseAction.DragEnd(sx, sy, nx, ny)
            }
            val sinceLastClick = timestampMs - lastClickTimestampMs
            return if (sinceLastClick in 1L..config.doublePinchWindowMs) {
                lastClickTimestampMs = -10_000L
                AirMouseAction.DoubleClick(sx, sy, nx, ny)
            } else {
                lastClickTimestampMs = timestampMs
                AirMouseAction.Click(sx, sy, nx, ny)
            }
        }

        return AirMouseAction.None
    }

    /**
     * Computes two-finger scroll delta in screen pixels from normalized midpoint coordinates.
     */
    fun processTwoFingerScroll(midXNormalized: Float, midYNormalized: Float): AirMouseAction.TwoFingerScroll? {
        val x = applyHandednessMirror(midXNormalized.coerceIn(0f, 1f), config.handednessMode)
        val y = midYNormalized.coerceIn(0f, 1f)

        if (!hasPreviousScrollMid) {
            hasPreviousScrollMid = true
            prevScrollMidX = x
            prevScrollMidY = y
            return null
        }

        val dxNorm = x - prevScrollMidX
        val dyNorm = y - prevScrollMidY
        prevScrollMidX = x
        prevScrollMidY = y

        if (hypot(dxNorm, dyNorm) < config.deadZone * 0.5f) {
            return null
        }

        val gain = config.sensitivity.coerceIn(0.4f, 4.0f)
        return AirMouseAction.TwoFingerScroll(
            deltaX = dxNorm * screenWidth * gain,
            deltaY = dyNorm * screenHeight * gain
        )
    }

    fun endTwoFingerScroll() {
        hasPreviousScrollMid = false
    }

    fun reset() {
        currentNormalizedX = 0.5f
        currentNormalizedY = 0.5f
        isPinching = false
        isDragging = false
        hasPreviousInput = false
        hasPreviousScrollMid = false
        lastClickTimestampMs = -10_000L
    }

    private fun currentMove(): AirMouseAction.Move = AirMouseAction.Move(
        screenX = currentScreenX,
        screenY = currentScreenY,
        normalizedX = currentNormalizedX,
        normalizedY = currentNormalizedY
    )

    companion object {
        fun applyHandednessMirror(normalizedX: Float, mode: HandednessMode): Float {
            return when (mode) {
                HandednessMode.RIGHT_HANDED -> normalizedX.coerceIn(0f, 1f)
                HandednessMode.LEFT_HANDED -> (1f - normalizedX).coerceIn(0f, 1f)
            }
        }

        /**
         * Nonlinear acceleration curve:
         * Small slow movements stay near base sensitivity for precision,
         * fast movements scale up smoothly to traverse the screen effortlessly.
         */
        fun computeAccelerationFactor(
            effectiveMagnitude: Float,
            sensitivity: Float,
            exponent: Float
        ): Float {
            val safeSens = sensitivity.coerceIn(0.25f, 5.0f)
            val safeExp = exponent.coerceIn(1.0f, 2.5f)
            // Normalize magnitude against a reference fast-swipe delta (~0.10 of frame width).
            val normalizedSpeed = (effectiveMagnitude / 0.10f).coerceIn(0.15f, 3.0f)
            return (safeSens * normalizedSpeed.pow(safeExp - 1f)).coerceIn(0.25f, 8.0f)
        }
    }
}
