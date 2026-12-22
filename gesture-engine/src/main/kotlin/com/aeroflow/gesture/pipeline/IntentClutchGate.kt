package com.aeroflow.gesture.pipeline

import com.aeroflow.core.model.FaceBlendshapeState
import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.core.model.IntentClutchMode
import com.aeroflow.gesture.features.PalmOrientation
import kotlin.math.abs

/**
 * Evaluates whether the user's intent clutch is engaged so incidental movements
 * do not accidentally trigger system actions.
 */
class IntentClutchGate(
    var mode: IntentClutchMode = IntentClutchMode.OFF,
    var gazeToleranceDeg: Float = 18f,
    var eyebrowHoldThreshold: Float = 0.45f
) {
    var clutchEngaged: Boolean = true
        private set

    fun evaluate(
        palmOrientation: PalmOrientation? = null,
        headPose: HeadPoseState? = null,
        blendshapes: FaceBlendshapeState? = null
    ): Boolean {
        clutchEngaged = when (mode) {
            IntentClutchMode.OFF -> true
            IntentClutchMode.PALM_FACING -> palmOrientation == PalmOrientation.FACING_CAMERA
            IntentClutchMode.GAZE_FORWARD -> {
                headPose != null &&
                    abs(headPose.relativeYawDeg) <= gazeToleranceDeg &&
                    abs(headPose.relativePitchDeg) <= gazeToleranceDeg
            }
            IntentClutchMode.EYEBROW_HOLD -> {
                blendshapes != null && (
                    blendshapes.browInnerUp >= eyebrowHoldThreshold ||
                        blendshapes.browOuterUpLeft >= eyebrowHoldThreshold ||
                        blendshapes.browOuterUpRight >= eyebrowHoldThreshold
                    )
            }
        }
        return clutchEngaged
    }

    fun reset() {
        clutchEngaged = (mode == IntentClutchMode.OFF)
    }
}
