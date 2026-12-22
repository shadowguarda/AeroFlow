package com.aeroflow.camera

import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.core.model.NormalizedLandmark3D
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Pure Kotlin geometric head-pose estimator derived from canonical MediaPipe
 * FaceLandmarker anchor landmarks (nose tip, chin, forehead, cheeks, eye corners).
 *
 * Returns angles in degrees:
 * - [HeadPoseState.yawDeg]: negative = turned left, positive = turned right (in landmark coords)
 * - [HeadPoseState.pitchDeg]: negative = tilted up, positive = tilted down
 * - [HeadPoseState.rollDeg]: negative = tilted CCW, positive = tilted CW
 */
object HeadPoseEstimator {
    const val IDX_NOSE_TIP = 1
    const val IDX_FOREHEAD = 10
    const val IDX_CHIN = 152
    const val IDX_LEFT_EYE_OUTER = 33
    const val IDX_RIGHT_EYE_OUTER = 263
    const val IDX_LEFT_CHEEK = 234
    const val IDX_RIGHT_CHEEK = 454

    private const val MIN_REQUIRED_LANDMARKS = 455
    private const val MAX_ANGLE_DEG = 90f
    private const val EPSILON = 1e-5f

    /**
     * Estimates head pose in degrees from a single face's normalized landmark list.
     * Returns `null` if insufficient landmarks are present or facial span is degenerate.
     */
    fun estimate(
        landmarks: List<NormalizedLandmark3D>,
        timestampMs: Long = 0L,
        neutralYawDeg: Float = 0f,
        neutralPitchDeg: Float = 0f,
        neutralRollDeg: Float = 0f
    ): HeadPoseState? {
        if (landmarks.size < MIN_REQUIRED_LANDMARKS) return null

        val nose = landmarks[IDX_NOSE_TIP]
        val forehead = landmarks[IDX_FOREHEAD]
        val chin = landmarks[IDX_CHIN]
        val leftEye = landmarks[IDX_LEFT_EYE_OUTER]
        val rightEye = landmarks[IDX_RIGHT_EYE_OUTER]
        val leftCheek = landmarks[IDX_LEFT_CHEEK]
        val rightCheek = landmarks[IDX_RIGHT_CHEEK]

        val faceWidth = hypot(rightCheek.x - leftCheek.x, rightCheek.y - leftCheek.y)
        val faceHeight = hypot(chin.x - forehead.x, chin.y - forehead.y)
        if (faceWidth < EPSILON || faceHeight < EPSILON) return null

        // Roll: angle of the line connecting left outer eye corner -> right outer eye corner.
        val eyeDx = rightEye.x - leftEye.x
        val eyeDy = rightEye.y - leftEye.y
        val rollRad = atan2(eyeDy.toDouble(), eyeDx.toDouble())
        val rollDeg = Math.toDegrees(rollRad).toFloat().coerceIn(-MAX_ANGLE_DEG, MAX_ANGLE_DEG)

        // Yaw: horizontal offset of the nose tip relative to the midpoint of both cheeks.
        // Normalized by half-face-width and mapped via atan2 for smooth saturation.
        val cheekMidX = (leftCheek.x + rightCheek.x) * 0.5f
        val halfWidth = (faceWidth * 0.5f).coerceAtLeast(EPSILON)
        val yawRatio = ((nose.x - cheekMidX) / halfWidth).coerceIn(-2f, 2f)
        val yawDeg = Math.toDegrees(atan2(yawRatio.toDouble(), 1.0)).toFloat()
            .coerceIn(-MAX_ANGLE_DEG, MAX_ANGLE_DEG)

        // Pitch: vertical offset of the nose tip relative to the midpoint of forehead and chin.
        // Positive when nose drops toward chin (looking down); negative when raised (looking up).
        val verticalMidY = (forehead.y + chin.y) * 0.5f
        val halfHeight = (faceHeight * 0.5f).coerceAtLeast(EPSILON)
        val pitchRatio = ((nose.y - verticalMidY) / halfHeight).coerceIn(-2f, 2f)
        val pitchDeg = Math.toDegrees(atan2(pitchRatio.toDouble(), 1.0)).toFloat()
            .coerceIn(-MAX_ANGLE_DEG, MAX_ANGLE_DEG)

        // Confidence heuristically reflects landmark visibility/presence & non-tiny face span.
        val avgVisibility = (
            nose.visibility + forehead.visibility + chin.visibility +
                leftEye.visibility + rightEye.visibility + leftCheek.visibility + rightCheek.visibility
            ) / 7f
        val sizeFactor = (faceWidth / 0.18f).coerceIn(0.25f, 1f)
        val confidence = (avgVisibility * sizeFactor).coerceIn(0f, 1f)

        return HeadPoseState(
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            rollDeg = rollDeg,
            neutralYawDeg = neutralYawDeg,
            neutralPitchDeg = neutralPitchDeg,
            neutralRollDeg = neutralRollDeg,
            confidence = confidence,
            timestampMs = timestampMs
        )
    }
}
