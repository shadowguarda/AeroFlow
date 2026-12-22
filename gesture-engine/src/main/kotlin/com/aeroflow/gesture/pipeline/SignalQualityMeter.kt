package com.aeroflow.gesture.pipeline

import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.core.model.PoseFrame
import kotlin.math.abs

/**
 * Signal quality report surfaced in diagnostics and Custom Gesture Studio recording.
 */
data class SignalQualityReport(
    val score: Float,
    val hint: String
)

/**
 * Evaluates live tracking signal quality (`0f..1f`) and emits a human-readable hint when
 * the subject is out of frame, low visibility, too small, or excessively jittery.
 */
class SignalQualityMeter {
    private var lastX: Float? = null
    private var lastY: Float? = null

    fun evaluateHand(frame: HandFrame?): SignalQualityReport {
        if (frame == null || !frame.isValid) {
            reset()
            return SignalQualityReport(0f, "No hand detected — move hand into frame")
        }

        val wrist = frame.landmarks[0]
        val middleMcp = frame.landmarks[9]
        val palmSize = wrist.distanceTo2D(middleMcp)
        val outOfBounds = frame.landmarks.any { it.x !in 0.02f..0.98f || it.y !in 0.02f..0.98f }

        var visSum = 0f
        for (lm in frame.landmarks) visSum += lm.visibility
        val avgVis = (visSum / frame.landmarks.size).coerceIn(0f, 1f)

        val jitter = if (lastX != null && lastY != null) {
            abs(wrist.x - lastX!!) + abs(wrist.y - lastY!!)
        } else {
            0f
        }
        lastX = wrist.x
        lastY = wrist.y

        var score = (frame.handednessScore.coerceIn(0f, 1f) * 0.45f) + (avgVis * 0.35f) + 0.20f
        val hint = when {
            outOfBounds -> {
                score -= 0.35f
                "Hand near frame edge — center your hand"
            }
            palmSize < 0.07f -> {
                score -= 0.30f
                "Hand too small/far — move closer to camera"
            }
            jitter > 0.14f -> {
                score -= 0.25f
                "High motion jitter — hold steadier"
            }
            avgVis < 0.6f -> {
                score -= 0.25f
                "Low visibility — improve lighting"
            }
            else -> "Signal good"
        }
        return SignalQualityReport(score.coerceIn(0f, 1f), hint)
    }

    fun evaluateHead(headPose: HeadPoseState?): SignalQualityReport {
        if (headPose == null) {
            return SignalQualityReport(0f, "No face detected — face the camera")
        }
        val conf = headPose.confidence.coerceIn(0f, 1f)
        val hint = if (conf < 0.55f) "Low face confidence — improve lighting" else "Head tracking ready"
        return SignalQualityReport(conf, hint)
    }

    fun evaluatePose(poseFrame: PoseFrame?): SignalQualityReport {
        if (poseFrame == null || !poseFrame.isPresent) {
            return SignalQualityReport(0f, "No person detected — step into frame")
        }
        val vis = poseFrame.visibility.coerceIn(0f, 1f)
        val hint = if (vis < 0.5f) "Partial pose visible — step back slightly" else "Pose signal good"
        return SignalQualityReport(vis, hint)
    }

    fun reset() {
        lastX = null
        lastY = null
    }
}
