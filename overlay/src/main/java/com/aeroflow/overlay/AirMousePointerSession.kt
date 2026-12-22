package com.aeroflow.overlay

import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AirMouseState
import com.aeroflow.core.model.CursorConfig

/**
 * Maps user settings onto the pointer physics. Speed scales cursor travel; sensitivity shrinks
 * the dead zones so smaller hand movements register. The engine already One-Euro filters the
 * fingertip, so no second lerp (which would discard part of each movement) is applied.
 */
fun CursorConfig.toAirMouseConfig(): AirMouseConfig {
    val c = sanitized()
    return AirMouseConfig(
        sensitivity = 1.4f,
        speedMultiplier = c.movementSpeed,
        deadZone = 0.003f / c.sensitivity,
        stickyDeadZoneRadius = 0.008f / c.sensitivity,
        smoothingAlpha = 1.0f,
        doublePinchWindowMs = 300L
    )
}

/**
 * Turns raw fingertip states into relative mouse movement plus click and drag actions.
 * Losing the hand acts like lifting a mouse: the pointer stays where it was.
 */
class AirMousePointerSession(private val controller: AirMouseController) {

    data class Frame(val state: AirMouseState, val actions: List<AirMouseAction>)

    fun onState(input: AirMouseState): Frame {
        if (!input.active) {
            val end = cancel()
            return Frame(output(input, pinching = false), listOfNotNull(end))
        }
        val time = input.lastUpdatedMs
        val held = controller.isPinching && input.isPinching
        // While held, move first so the drag uses this frame. Otherwise handle the pinch first,
        // so a click lands where the pointer was before the fingers moved.
        if (held) controller.processNormalizedInput(input.cursorX, input.cursorY, time)
        val action = controller.processPinchState(input.isPinching, time)
        if (!held) controller.processNormalizedInput(input.cursorX, input.cursorY, time)
        val actions = if (action is AirMouseAction.None) emptyList() else listOf(action)
        return Frame(output(input, input.isPinching), actions)
    }

    /** Ends any drag in progress (hand lost, pause, or Air Mouse switched off). */
    fun cancel(): AirMouseAction.DragEnd? {
        val end = if (controller.isDragging) {
            AirMouseAction.DragEnd(
                controller.currentScreenX,
                controller.currentScreenY,
                controller.currentNormalizedX,
                controller.currentNormalizedY
            )
        } else {
            null
        }
        controller.liftInput()
        return end
    }

    private fun output(input: AirMouseState, pinching: Boolean) = input.copy(
        cursorX = controller.currentNormalizedX,
        cursorY = controller.currentNormalizedY,
        isPinching = pinching,
        isDragging = controller.isDragging
    )

    companion object {
        private val TOUCH_ACTIONS = setOf(
            ActionType.SINGLE_TAP,
            ActionType.DOUBLE_TAP,
            ActionType.LONG_PRESS,
            ActionType.DRAG,
            ActionType.RELEASE,
            ActionType.PINCH_CLICK
        )

        /** True when a mapped pinch gesture would duplicate the pointer's own click or drag. */
        fun ownsGesture(gestureName: String, actionType: ActionType): Boolean =
            gestureName.contains("PINCH") && actionType in TOUCH_ACTIONS
    }
}
