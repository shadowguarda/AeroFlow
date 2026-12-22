package com.aeroflow.gesture.builtin

import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.PoseFrame

/**
 * Classifies upper-body gestures and presence/posture guard events from MediaPipe PoseLandmarker Lite
 * landmarks (indices: 11=left shoulder, 12=right shoulder, 15=left wrist, 16=right wrist).
 */
class PoseGestureClassifier(
    var armRaiseMarginY: Float = 0.06f,
    var leanTiltThresholdY: Float = 0.08f,
    var shrugLiftThresholdY: Float = 0.045f,
    var absentDebounceFrames: Int = 3
) {
    private var wasPresent: Boolean = true
    private var consecutiveAbsentFrames: Int = 0
    private var baselineShoulderY: Float? = null

    fun classify(frame: PoseFrame): GestureCandidate? {
        // Presence / Posture Guard transitions.
        if (!frame.isPresent || frame.landmarks.size < 17) {
            consecutiveAbsentFrames++
            if (wasPresent && consecutiveAbsentFrames >= absentDebounceFrames) {
                wasPresent = false
                return GestureCandidate(BuiltInGesture.POSTURE_ABSENT, 0.90f)
            }
            return null
        }

        consecutiveAbsentFrames = 0
        if (!wasPresent) {
            wasPresent = true
            return GestureCandidate(BuiltInGesture.POSTURE_RETURNED, 0.90f)
        }

        val leftShoulder = frame.landmarks[11]
        val rightShoulder = frame.landmarks[12]
        val leftWrist = frame.landmarks[15]
        val rightWrist = frame.landmarks[16]

        // Arm raises (image coordinates: smaller y = higher).
        if (leftWrist.visibility > 0.4f && leftWrist.y < leftShoulder.y - armRaiseMarginY) {
            return GestureCandidate(BuiltInGesture.ARM_RAISE_LEFT, 0.86f)
        }
        if (rightWrist.visibility > 0.4f && rightWrist.y < rightShoulder.y - armRaiseMarginY) {
            return GestureCandidate(BuiltInGesture.ARM_RAISE_RIGHT, 0.86f)
        }

        // Shoulder shrug relative to slow baseline.
        val avgShoulderY = (leftShoulder.y + rightShoulder.y) * 0.5f
        val prevBaseline = baselineShoulderY
        if (prevBaseline == null) {
            baselineShoulderY = avgShoulderY
        } else {
            val lift = prevBaseline - avgShoulderY
            if (lift >= shrugLiftThresholdY) {
                return GestureCandidate(BuiltInGesture.SHOULDER_SHRUG, 0.82f)
            }
            baselineShoulderY = prevBaseline + (avgShoulderY - prevBaseline) * 0.08f
        }

        // Torso lean based on shoulder slope.
        val shoulderSlopeY = leftShoulder.y - rightShoulder.y
        if (shoulderSlopeY > leanTiltThresholdY) {
            return GestureCandidate(BuiltInGesture.LEAN_LEFT, 0.82f)
        }
        if (shoulderSlopeY < -leanTiltThresholdY) {
            return GestureCandidate(BuiltInGesture.LEAN_RIGHT, 0.82f)
        }

        return null
    }

    fun reset() {
        wasPresent = true
        consecutiveAbsentFrames = 0
        baselineShoulderY = null
    }
}
