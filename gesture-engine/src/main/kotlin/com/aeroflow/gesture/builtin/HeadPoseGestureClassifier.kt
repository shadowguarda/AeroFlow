package com.aeroflow.gesture.builtin

import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.gesture.filter.OneEuroFilter
import kotlin.math.abs

/**
 * Result of updating [HeadPoseGestureClassifier] with a new [HeadPoseState].
 */
data class HeadPoseUpdate(
    val calibratedPose: HeadPoseState,
    val candidate: GestureCandidate?,
    val airMouseDeltaX: Float,
    val airMouseDeltaY: Float
)

/**
 * Smooths head yaw/pitch/roll with adaptive 1D [OneEuroFilter]s, maintains a neutral
 * baseline ("Center Head" via [recenter]) with gentle drift compensation while stationary,
 * and classifies `HEAD_NOD_UP`, `HEAD_NOD_DOWN`, `HEAD_SHAKE_LEFT`, `HEAD_SHAKE_RIGHT`,
 * `HEAD_TILT_LEFT`, and `HEAD_TILT_RIGHT`.
 */
class HeadPoseGestureClassifier(
    var yawThresholdDeg: Float = 18f,
    var pitchThresholdDeg: Float = 14f,
    var rollThresholdDeg: Float = 18f,
    var driftCompensationAlpha: Float = 0.015f,
    var driftDeadZoneDeg: Float = 4.5f,
    var airMouseSensitivity: Float = 0.04f
) {
    private val yawFilter = OneEuroFilter(minCutoff = 1.4f, beta = 0.05f, dCutoff = 1.0f)
    private val pitchFilter = OneEuroFilter(minCutoff = 1.4f, beta = 0.05f, dCutoff = 1.0f)
    private val rollFilter = OneEuroFilter(minCutoff = 1.4f, beta = 0.05f, dCutoff = 1.0f)

    var neutralYawDeg: Float = 0f
        private set
    var neutralPitchDeg: Float = 0f
        private set
    var neutralRollDeg: Float = 0f
        private set

    var isCalibrated: Boolean = false
        private set

    private var lastSmoothedYaw: Float = 0f
    private var lastSmoothedPitch: Float = 0f
    private var lastSmoothedRoll: Float = 0f
    private var hasSample: Boolean = false

    fun recenter() {
        if (!hasSample) return
        neutralYawDeg = lastSmoothedYaw
        neutralPitchDeg = lastSmoothedPitch
        neutralRollDeg = lastSmoothedRoll
        isCalibrated = true
    }

    fun update(rawPose: HeadPoseState): HeadPoseUpdate {
        val ts = rawPose.timestampMs
        val sYaw = yawFilter.filter(rawPose.yawDeg, ts)
        val sPitch = pitchFilter.filter(rawPose.pitchDeg, ts)
        val sRoll = rollFilter.filter(rawPose.rollDeg, ts)

        lastSmoothedYaw = sYaw
        lastSmoothedPitch = sPitch
        lastSmoothedRoll = sRoll
        hasSample = true

        // Auto-calibrate neutral baseline on the very first valid reading.
        if (!isCalibrated) {
            neutralYawDeg = sYaw
            neutralPitchDeg = sPitch
            neutralRollDeg = sRoll
            isCalibrated = true
        }

        var relYaw = sYaw - neutralYawDeg
        var relPitch = sPitch - neutralPitchDeg
        var relRoll = sRoll - neutralRollDeg

        // Gentle slow drift compensation while the head stays near neutral.
        if (abs(relYaw) < driftDeadZoneDeg && abs(relPitch) < driftDeadZoneDeg) {
            neutralYawDeg += (sYaw - neutralYawDeg) * driftCompensationAlpha
            neutralPitchDeg += (sPitch - neutralPitchDeg) * driftCompensationAlpha
            neutralRollDeg += (sRoll - neutralRollDeg) * driftCompensationAlpha
            relYaw = sYaw - neutralYawDeg
            relPitch = sPitch - neutralPitchDeg
            relRoll = sRoll - neutralRollDeg
        }

        val calibrated = rawPose.copy(
            yawDeg = sYaw,
            pitchDeg = sPitch,
            rollDeg = sRoll,
            neutralYawDeg = neutralYawDeg,
            neutralPitchDeg = neutralPitchDeg,
            neutralRollDeg = neutralRollDeg
        )

        val absYaw = abs(relYaw)
        val absPitch = abs(relPitch)
        val absRoll = abs(relRoll)

        val candidate = when {
            absPitch >= pitchThresholdDeg && absPitch >= absYaw && absPitch >= absRoll -> {
                val conf = (0.74f + ((absPitch - pitchThresholdDeg) / 25f)).coerceIn(0.74f, 0.96f)
                if (relPitch > 0f) {
                    GestureCandidate(BuiltInGesture.HEAD_NOD_UP, conf)
                } else {
                    GestureCandidate(BuiltInGesture.HEAD_NOD_DOWN, conf)
                }
            }
            absYaw >= yawThresholdDeg && absYaw >= absRoll -> {
                val conf = (0.74f + ((absYaw - yawThresholdDeg) / 30f)).coerceIn(0.74f, 0.96f)
                if (relYaw < 0f) {
                    GestureCandidate(BuiltInGesture.HEAD_SHAKE_LEFT, conf)
                } else {
                    GestureCandidate(BuiltInGesture.HEAD_SHAKE_RIGHT, conf)
                }
            }
            absRoll >= rollThresholdDeg -> {
                val conf = (0.74f + ((absRoll - rollThresholdDeg) / 25f)).coerceIn(0.74f, 0.95f)
                if (relRoll < 0f) {
                    GestureCandidate(BuiltInGesture.HEAD_TILT_LEFT, conf)
                } else {
                    GestureCandidate(BuiltInGesture.HEAD_TILT_RIGHT, conf)
                }
            }
            else -> null
        }

        // Continuous head Air Mouse normalized delta outside a small dead zone.
        val deadZone = 3.0f
        val deltaX = if (absYaw > deadZone) (relYaw / 25f).coerceIn(-1f, 1f) * airMouseSensitivity else 0f
        val deltaY = if (absPitch > deadZone) (-relPitch / 20f).coerceIn(-1f, 1f) * airMouseSensitivity else 0f

        return HeadPoseUpdate(
            calibratedPose = calibrated,
            candidate = candidate,
            airMouseDeltaX = deltaX,
            airMouseDeltaY = deltaY
        )
    }

    fun reset() {
        yawFilter.reset()
        pitchFilter.reset()
        rollFilter.reset()
        neutralYawDeg = 0f
        neutralPitchDeg = 0f
        neutralRollDeg = 0f
        isCalibrated = false
        hasSample = false
    }
}
