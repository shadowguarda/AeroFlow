package com.aeroflow.gesture

import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.gesture.builtin.DynamicMotionClassifier
import com.aeroflow.gesture.builtin.StaticPoseClassifier
import com.aeroflow.gesture.features.HandFeatureExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class StaticPoseAndMotionClassifierTest {

    private val extractor = HandFeatureExtractor()
    private val staticClassifier = StaticPoseClassifier()

    @Test
    fun classifiesAllBuiltInStaticPoses() {
        val cases = listOf(
            BuiltInGesture.OPEN_PALM to SyntheticHandFactory.buildHand(true, true, true, true, true),
            BuiltInGesture.CLOSED_FIST to SyntheticHandFactory.buildHand(false, false, false, false, false),
            BuiltInGesture.ONE_FINGER_UP to SyntheticHandFactory.buildHand(false, true, false, false, false),
            BuiltInGesture.TWO_FINGERS_UP to SyntheticHandFactory.buildHand(false, true, true, false, false),
            BuiltInGesture.THREE_FINGERS_UP to SyntheticHandFactory.buildHand(false, true, true, true, false),
            BuiltInGesture.FOUR_FINGERS_UP to SyntheticHandFactory.buildHand(false, true, true, true, true),
            BuiltInGesture.THUMB_UP to SyntheticHandFactory.buildHand(true, false, false, false, false, thumbDirY = -1f),
            BuiltInGesture.THUMB_DOWN to SyntheticHandFactory.buildHand(true, false, false, false, false, thumbDirY = 1f),
            BuiltInGesture.ROCK_SIGN to SyntheticHandFactory.buildHand(false, true, false, false, true),
            BuiltInGesture.CALL_ME to SyntheticHandFactory.buildHand(true, false, false, false, true),
            BuiltInGesture.OK_SIGN to SyntheticHandFactory.buildHand(false, false, true, true, true, pinchThumbIndex = true),
            BuiltInGesture.PINCH to SyntheticHandFactory.buildHand(false, false, false, false, false, pinchThumbIndex = true)
        )

        for ((expected, frame) in cases) {
            val features = extractor.extract(frame)
            val result = staticClassifier.classify(features)
            assertNotNull("Expected $expected, got null", result)
            assertEquals("Mismatch for $expected", expected, result!!.gesture)
            assertTrue("Low confidence for $expected: ${result.confidence}", result.confidence >= 0.72f)
        }
    }

    @Test
    fun detectsHorizontalAndVerticalSwipes() {
        val motion = DynamicMotionClassifier()
        val ext = HandFeatureExtractor()

        // Swipe right
        var foundRight = false
        for (i in 0..5) {
            val f = SyntheticHandFactory.buildHand(offsetX = 0.25f + i * 0.06f, offsetY = 0.6f, timestampMs = i * 40L)
            val cands = motion.classify(ext.extract(f))
            if (cands.any { it.gesture == BuiltInGesture.SWIPE_RIGHT }) foundRight = true
        }
        assertTrue("Expected SWIPE_RIGHT", foundRight)

        // Swipe up (decreasing Y)
        motion.reset()
        ext.reset()
        var foundUp = false
        for (i in 0..5) {
            val f = SyntheticHandFactory.buildHand(offsetX = 0.5f, offsetY = 0.85f - i * 0.06f, timestampMs = i * 40L)
            val cands = motion.classify(ext.extract(f))
            if (cands.any { it.gesture == BuiltInGesture.SWIPE_UP }) foundUp = true
        }
        assertTrue("Expected SWIPE_UP", foundUp)
    }

    @Test
    fun detectsWaveAndPushForward() {
        val motion = DynamicMotionClassifier()
        val ext = HandFeatureExtractor()

        val xs = listOf(0.3f, 0.42f, 0.52f, 0.40f, 0.30f, 0.44f, 0.55f, 0.42f)
        var foundWave = false
        xs.forEachIndexed { idx, x ->
            val f = SyntheticHandFactory.buildHand(offsetX = x, offsetY = 0.6f, timestampMs = idx * 60L)
            if (motion.classify(ext.extract(f)).any { it.gesture == BuiltInGesture.WAVE }) {
                foundWave = true
            }
        }
        assertTrue("Expected WAVE gesture", foundWave)

        motion.reset()
        ext.reset()
        var foundPush = false
        for (i in 0..5) {
            val f = SyntheticHandFactory.buildHand(scale = 0.08f + i * 0.02f, timestampMs = i * 50L)
            if (motion.classify(ext.extract(f)).any { it.gesture == BuiltInGesture.PUSH_FORWARD }) {
                foundPush = true
            }
        }
        assertTrue("Expected PUSH_FORWARD gesture", foundPush)
    }

    @Test
    fun detectsCircleClockwiseAndHoldStill() {
        val motion = DynamicMotionClassifier(holdStillDurationMs = 400L)
        val ext = HandFeatureExtractor()

        var foundCircle = false
        val steps = 16
        for (i in 0..steps) {
            val angle = (2.0 * PI * i / steps).toFloat()
            val x = 0.5f + 0.12f * cos(angle)
            val y = 0.5f + 0.12f * sin(angle)
            val f = SyntheticHandFactory.buildHand(offsetX = x, offsetY = y, timestampMs = i * 45L)
            if (motion.classify(ext.extract(f)).any { it.gesture == BuiltInGesture.CIRCLE_CLOCKWISE }) {
                foundCircle = true
            }
        }
        assertTrue("Expected CIRCLE_CLOCKWISE", foundCircle)

        motion.reset()
        ext.reset()
        var foundHold = false
        for (i in 0..10) {
            val f = SyntheticHandFactory.buildHand(offsetX = 0.5f, offsetY = 0.6f, timestampMs = i * 60L)
            if (motion.classify(ext.extract(f)).any { it.gesture == BuiltInGesture.HOLD_STILL }) {
                foundHold = true
            }
        }
        assertTrue("Expected HOLD_STILL", foundHold)
    }

    @Test
    fun detectsTwoHandZoomIn() {
        val motion = DynamicMotionClassifier()
        val extA = HandFeatureExtractor()
        val extB = HandFeatureExtractor()

        val fA0 = extA.extract(SyntheticHandFactory.buildHand(offsetX = 0.42f, timestampMs = 0L, handIndex = 0))
        val fB0 = extB.extract(SyntheticHandFactory.buildHand(offsetX = 0.58f, timestampMs = 0L, handIndex = 1))
        motion.classify(fA0, fB0, includeExperimental = true)

        val fA1 = extA.extract(SyntheticHandFactory.buildHand(offsetX = 0.30f, timestampMs = 100L, handIndex = 0))
        val fB1 = extB.extract(SyntheticHandFactory.buildHand(offsetX = 0.70f, timestampMs = 100L, handIndex = 1))
        val cands = motion.classify(fA1, fB1, includeExperimental = true)
        assertTrue("Expected TWO_HAND_ZOOM_IN", cands.any { it.gesture == BuiltInGesture.TWO_HAND_ZOOM_IN })
    }
}
