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
    val stickyDeadZoneRadius: Float = 0.022f,
    val accelerationExponent: Float = 1.4f,
    val smoothingAlpha: Float = 0.35f,
    val handednessMode: HandednessMode = HandednessMode.RIGHT_HANDED,
    val pinchFreezeWindowMs: Long = DEFAULT_PINCH_FREEZE_WINDOW_MS,
    val doublePinchWindowMs: Long = 450L,
    val dragHoldThresholdMs: Long = 280L,
    val speedMultiplier: Float = 1.0f
) {
    companion object {
        const val MIN_PINCH_FREEZE_WINDOW_MS = 120L
        const val DEFAULT_PINCH_FREEZE_WINDOW_MS = 150L
        const val MAX_PINCH_FREEZE_WINDOW_MS = 180L
    }
}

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
 * with:
 * - **Sticky dead zone** (suppresses micro-jitter around an anchor until movement breaks free)
 * - **Velocity-based nonlinear acceleration curve**
 * - **Anti-jitter pinch cursor X/Y freeze window** (default 150 ms, clamped 120–180 ms)
 * - **Left/right-handed mirroring**
 * - **Pinch-to-click, double-pinch double-click, pinch-and-hold drag, and two-finger scroll delta**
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
    private var prevInputTimestampMs: Long = 0L

    // Sticky dead-zone anchor state
    private var isStickyLocked: Boolean = true
    private var stickyAnchorX: Float = 0.5f
    private var stickyAnchorY: Float = 0.5f

    // Anti-jitter pinch cursor freeze state
    private var pinchFrozenUntilMs: Long = Long.MIN_VALUE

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
     * Returns true while the anti-jitter pinch freeze window is active at [timestampMs].
     */
    fun isCursorFrozen(timestampMs: Long): Boolean {
        return pinchFrozenUntilMs != Long.MIN_VALUE && timestampMs < pinchFrozenUntilMs
    }

    /**
     * Triggers the configurable 120–180 ms cursor freeze window (default 150 ms)
     * so pinch clicks/taps never drift off-target.
     */
    fun freezeForPinch(timestampMs: Long) {
        val windowMs = if (config.pinchFreezeWindowMs <= 0L) {
            0L
        } else {
            config.pinchFreezeWindowMs.coerceIn(
                AirMouseConfig.MIN_PINCH_FREEZE_WINDOW_MS,
                AirMouseConfig.MAX_PINCH_FREEZE_WINDOW_MS
            )
        }
        if (windowMs > 0L) {
            pinchFrozenUntilMs = timestampMs + windowMs
        }
    }

    /**
     * Converts raw normalized hand coordinates into an accelerated, smoothed, clamped cursor position.
     *
     * Respects the anti-jitter pinch freeze window when [timestampMs] is provided and inside
     * the active freeze window, updating the internal baseline so movement resumes cleanly without
     * snapping once the window expires.
     */
    fun processNormalizedInput(
        rawX: Float,
        rawY: Float,
        timestampMs: Long = 0L
    ): AirMouseAction.Move {
        val mirroredX = applyHandednessMirror(rawX.coerceIn(0f, 1f), config.handednessMode)
        val clampedY = rawY.coerceIn(0f, 1f)

        if (!hasPreviousInput) {
            hasPreviousInput = true
            prevInputX = mirroredX
            prevInputY = clampedY
            prevInputTimestampMs = timestampMs
            stickyAnchorX = mirroredX
            stickyAnchorY = clampedY
            isStickyLocked = true
            return currentMove()
        }

        val dx = mirroredX - prevInputX
        val dy = clampedY - prevInputY
        val dtMs = if (timestampMs > prevInputTimestampMs) timestampMs - prevInputTimestampMs else 0L
        prevInputX = mirroredX
        prevInputY = clampedY
        prevInputTimestampMs = timestampMs

        // Keep cursor X/Y locked during anti-jitter pinch freeze window
        if (timestampMs > 0L && isCursorFrozen(timestampMs)) {
            stickyAnchorX = mirroredX
            stickyAnchorY = clampedY
            return currentMove()
        }

        val stickyRadius = config.stickyDeadZoneRadius.coerceAtLeast(config.deadZone.coerceAtLeast(0f))
        val distFromAnchor = hypot(mirroredX - stickyAnchorX, clampedY - stickyAnchorY)
        val frameMagnitude = hypot(dx, dy)

        if (isStickyLocked) {
            if (distFromAnchor < stickyRadius) {
                return currentMove()
            }
            // Movement broke the sticky dead-zone radius: unlock smoothly.
            isStickyLocked = false
        } else if (frameMagnitude < config.deadZone.coerceAtLeast(0f)) {
            // Re-anchor when the hand comes to rest inside the fine dead zone.
            stickyAnchorX = mirroredX
            stickyAnchorY = clampedY
            isStickyLocked = true
            return currentMove()
        }

        // Remove dead-zone offset smoothly so crossing the threshold does not jump.
        val effectiveMag = (frameMagnitude - config.deadZone).coerceAtLeast(0f)
        if (effectiveMag <= 0f || frameMagnitude <= 0f) {
            return currentMove()
        }
        val scale = effectiveMag / frameMagnitude
        val adjDx = dx * scale
        val adjDy = dy * scale

        val acceleratedFactor = computeAccelerationFactor(
            effectiveMagnitude = effectiveMag,
            sensitivity = config.sensitivity,
            exponent = config.accelerationExponent,
            dtMs = dtMs
        ) * config.speedMultiplier.coerceIn(0.25f, 4.0f)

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
     * Automatically engages the anti-jitter cursor X/Y freeze window on pinch-down.
     */
    fun processPinchState(pinchingNow: Boolean, timestampMs: Long): AirMouseAction {
        val sx = currentScreenX
        val sy = currentScreenY
        val nx = currentNormalizedX
        val ny = currentNormalizedY

        if (pinchingNow && !isPinching) {
            // Pinch down -> freeze cursor briefly so tap/click lands accurately on target.
            isPinching = true
            isDragging = false
            pinchDownTimestampMs = timestampMs
            freezeForPinch(timestampMs)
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

    /** Forgets the input baseline and pinch, but keeps the pointer where it is. */
    fun liftInput() {
        hasPreviousInput = false
        isPinching = false
        isDragging = false
        isStickyLocked = true
        pinchFrozenUntilMs = Long.MIN_VALUE
    }

    fun reset() {
        currentNormalizedX = 0.5f
        currentNormalizedY = 0.5f
        isPinching = false
        isDragging = false
        hasPreviousInput = false
        prevInputTimestampMs = 0L
        isStickyLocked = true
        stickyAnchorX = 0.5f
        stickyAnchorY = 0.5f
        pinchFrozenUntilMs = Long.MIN_VALUE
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
         * Velocity-based nonlinear acceleration curve:
         * Small slow movements stay near base sensitivity for precision,
         * fast movements scale up smoothly to traverse the screen effortlessly.
         * When [dtMs] > 0, normalizes speed to a ~60 FPS frame equivalent (~16.67 ms).
         */
        fun computeAccelerationFactor(
            effectiveMagnitude: Float,
            sensitivity: Float,
            exponent: Float,
            dtMs: Long = 0L
        ): Float {
            val safeSens = sensitivity.coerceIn(0.25f, 5.0f)
            val safeExp = exponent.coerceIn(1.0f, 2.5f)
            val perFrameMagnitude = if (dtMs > 0L) {
                val frameRatio = (dtMs.toFloat() / 16.67f).coerceIn(0.5f, 6.0f)
                effectiveMagnitude / frameRatio
            } else {
                effectiveMagnitude
            }
            // Normalize velocity against a reference fast-swipe delta (~0.10 of frame width).
            val normalizedSpeed = (perFrameMagnitude / 0.10f).coerceIn(0.15f, 3.0f)
            return (safeSens * normalizedSpeed.pow(safeExp - 1f)).coerceIn(0.25f, 8.0f)
        }
    }
}
