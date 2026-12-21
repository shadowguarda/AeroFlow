package com.aeroflow.gesture.builtin

import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.gesture.features.HandFeatures
import kotlin.math.abs

/**
 * Ranked classification candidate emitted by built-in classifiers.
 */
data class GestureCandidate(
    val gesture: BuiltInGesture,
    val confidence: Float,
    val metadata: Map<String, String> = emptyMap()
)

/**
 * Classifies static hand poses from normalized [HandFeatures] using deterministic
 * finger-extension, joint-angle, pinch-distance, and orientation rules.
 */
class StaticPoseClassifier {

    fun classify(features: HandFeatures): GestureCandidate? {
        val f = features.fingerStates
        val pts = features.normalized.points
        val pinchRatio = features.pinchRatio

        // 1. OK Sign: thumb + index close together, middle/ring/pinky extended.
        if (pinchRatio < 0.40f && f.middleExtended && f.ringExtended && f.pinkyExtended) {
            val conf = (0.86f + (0.40f - pinchRatio).coerceIn(0f, 0.25f) * 0.4f).coerceIn(0f, 0.98f)
            return GestureCandidate(BuiltInGesture.OK_SIGN, conf)
        }

        // 2. Pinch: thumb + index close together, other fingers NOT all extended.
        if (features.isPinching || pinchRatio < 0.36f) {
            val conf = (0.82f + (0.38f - pinchRatio).coerceIn(0f, 0.30f) * 0.5f).coerceIn(0f, 0.98f)
            return GestureCandidate(
                BuiltInGesture.PINCH,
                conf,
                mapOf("pinchRatio" to "%.3f".format(pinchRatio))
            )
        }

        // 3. Thumb Up / Thumb Down: thumb extended, all four fingers curled.
        if (f.thumbExtended && f.fourFingerCount == 0) {
            val thumbDirY = pts[HandLandmarkIndex.THUMB_TIP].y - pts[HandLandmarkIndex.THUMB_MCP].y
            val thumbDirX = abs(pts[HandLandmarkIndex.THUMB_TIP].x - pts[HandLandmarkIndex.THUMB_MCP].x)
            if (abs(thumbDirY) > thumbDirX * 0.85f) {
                val verticality = (abs(thumbDirY) / (abs(thumbDirY) + thumbDirX + 1e-4f)).coerceIn(0f, 1f)
                val conf = (0.76f + verticality * 0.2f).coerceIn(0f, 0.97f)
                // In image coordinates, negative Y is upward.
                return if (thumbDirY < 0f) {
                    GestureCandidate(BuiltInGesture.THUMB_UP, conf)
                } else {
                    GestureCandidate(BuiltInGesture.THUMB_DOWN, conf)
                }
            }
        }

        // 4. Open Palm: all 5 fingers extended.
        if (f.thumbExtended && f.fourFingerCount == 4) {
            return GestureCandidate(BuiltInGesture.OPEN_PALM, 0.92f)
        }

        // 5. Four Fingers Up: four fingers extended, thumb tucked.
        if (!f.thumbExtended && f.fourFingerCount == 4) {
            return GestureCandidate(BuiltInGesture.FOUR_FINGERS_UP, 0.88f)
        }

        // 6. Three Fingers Up: index + middle + ring extended, pinky curled.
        if (f.indexExtended && f.middleExtended && f.ringExtended && !f.pinkyExtended) {
            return GestureCandidate(BuiltInGesture.THREE_FINGERS_UP, 0.87f)
        }

        // 7. Rock Sign: index + pinky extended, middle + ring curled.
        if (f.indexExtended && !f.middleExtended && !f.ringExtended && f.pinkyExtended) {
            return GestureCandidate(BuiltInGesture.ROCK_SIGN, 0.86f)
        }

        // 8. Call Me (Shaka): thumb + pinky extended, index + middle + ring curled.
        if (f.thumbExtended && !f.indexExtended && !f.middleExtended && !f.ringExtended && f.pinkyExtended) {
            return GestureCandidate(BuiltInGesture.CALL_ME, 0.86f)
        }

        // 9. Two Fingers Up (Peace): index + middle extended, ring + pinky curled.
        if (f.indexExtended && f.middleExtended && !f.ringExtended && !f.pinkyExtended) {
            val spread = pts[HandLandmarkIndex.INDEX_TIP].distanceTo(pts[HandLandmarkIndex.MIDDLE_TIP])
            val conf = if (spread > 0.25f) 0.91f else 0.83f
            return GestureCandidate(BuiltInGesture.TWO_FINGERS_UP, conf)
        }

        // 10. One Finger Up (Pointing Index): index extended, middle + ring + pinky curled.
        if (f.indexExtended && !f.middleExtended && !f.ringExtended && !f.pinkyExtended) {
            return GestureCandidate(BuiltInGesture.ONE_FINGER_UP, 0.90f)
        }

        // 11. Closed Fist: all fingers curled.
        if (!f.thumbExtended && f.fourFingerCount == 0) {
            val avgTipDist = (1..4).sumOf { features.normalized.fingertipDistances[it].toDouble() }.toFloat() / 4f
            val conf = if (avgTipDist < 1.15f) 0.92f else 0.80f
            return GestureCandidate(BuiltInGesture.CLOSED_FIST, conf)
        }

        return null
    }
}
