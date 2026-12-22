package com.aeroflow.gesture

import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.FaceBlendshapeState
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.core.model.IntentClutchMode
import com.aeroflow.core.model.NormalizedLandmark3D
import com.aeroflow.core.model.PoseFrame
import com.aeroflow.core.model.TrackingFrame
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.gesture.builtin.FaceExpressionClassifier
import com.aeroflow.gesture.builtin.HeadPoseGestureClassifier
import com.aeroflow.gesture.builtin.PoseGestureClassifier
import com.aeroflow.gesture.features.PalmOrientation
import com.aeroflow.gesture.pipeline.ContextAwareCooldownPolicy
import com.aeroflow.gesture.pipeline.IntentClutchGate
import com.aeroflow.gesture.pipeline.SignalQualityMeter
import com.aeroflow.gesture.pipeline.TemporalConfirmationWindow
import com.aeroflow.gesture.pipeline.VelocityAndAccelerationEstimator
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3MovementCatcherTest {

    @Test
    fun headPoseDetectsNodShakeTiltAndRecenters() {
        val classifier = HeadPoseGestureClassifier(yawThresholdDeg = 16f, pitchThresholdDeg = 12f, rollThresholdDeg = 16f)

        // First frame auto-calibrates neutral baseline at (10, 5, 0).
        val base = classifier.update(HeadPoseState(yawDeg = 10f, pitchDeg = 5f, rollDeg = 0f, confidence = 0.9f, timestampMs = 0L))
        assertTrue(classifier.isCalibrated)
        assertNull(base.candidate)

        // Nod down (pitch drops relative to baseline)
        var nodDown = false
        for (i in 1..15) {
            val u = classifier.update(HeadPoseState(yawDeg = 10f, pitchDeg = -20f, rollDeg = 0f, confidence = 0.9f, timestampMs = i * 33L))
            if (u.candidate?.gesture == BuiltInGesture.HEAD_NOD_DOWN) nodDown = true
        }
        assertTrue("Expected HEAD_NOD_DOWN", nodDown)

        // Recenter to current head pose (~ -20 pitch) so it becomes neutral
        classifier.recenter()
        val afterRecenter = classifier.update(HeadPoseState(yawDeg = 10f, pitchDeg = -20f, rollDeg = 0f, confidence = 0.9f, timestampMs = 600L))
        assertNull("Expected neutral after recenter", afterRecenter.candidate)

        // Shake right (yaw increases)
        var shakeRight = false
        for (i in 1..15) {
            val u = classifier.update(HeadPoseState(yawDeg = 42f, pitchDeg = -20f, rollDeg = 0f, confidence = 0.9f, timestampMs = 600L + i * 33L))
            if (u.candidate?.gesture == BuiltInGesture.HEAD_SHAKE_RIGHT) shakeRight = true
        }
        assertTrue("Expected HEAD_SHAKE_RIGHT", shakeRight)
    }

    @Test
    fun faceExpressionDistinguishesDoubleBlinkAndRespectsRefractory() {
        val classifier = FaceExpressionClassifier(blinkMinRefractoryMs = 220L, doubleBlinkMaxGapMs = 650L)

        // Natural single blink -> must NOT emit an event.
        assertNull(classifier.classify(FaceBlendshapeState(leftBlink = 0.9f, rightBlink = 0.9f, timestampMs = 100L)))
        assertNull(classifier.classify(FaceBlendshapeState(leftBlink = 0.0f, rightBlink = 0.0f, timestampMs = 180L)))

        // Too-soon second blink (< 220ms refractory) -> rejected as double blink.
        assertNull(classifier.classify(FaceBlendshapeState(leftBlink = 0.9f, rightBlink = 0.9f, timestampMs = 260L)))
        assertNull(classifier.classify(FaceBlendshapeState(leftBlink = 0.0f, rightBlink = 0.0f, timestampMs = 320L)))

        // Valid second blink after refractory window (320ms..650ms gap from 180ms = 400ms later) -> DOUBLE_BLINK.
        assertNull(classifier.classify(FaceBlendshapeState(leftBlink = 0.9f, rightBlink = 0.9f, timestampMs = 520L)))
        val doubleBlink = classifier.classify(FaceBlendshapeState(leftBlink = 0.0f, rightBlink = 0.0f, timestampMs = 580L))
        assertNotNull(doubleBlink)
        assertEquals(BuiltInGesture.DOUBLE_BLINK, doubleBlink!!.gesture)
    }

    @Test
    fun temporalConfirmationWindowRejectsOneFrameGlitches() {
        val window = TemporalConfirmationWindow(requiredFrames = 3, requiredDurationMs = 100L)
        assertFalse(window.update("SWIPE_UP", 0L).confirmed)
        assertFalse(window.update("SWIPE_UP", 60L).confirmed)
        // Glitch switches candidate -> reset
        assertFalse(window.update("NOISE", 90L).confirmed)
        assertFalse(window.update("SWIPE_UP", 120L).confirmed)
        assertFalse(window.update("SWIPE_UP", 180L).confirmed)
        assertTrue(window.update("SWIPE_UP", 240L).confirmed)
    }

    @Test
    fun intentClutchGateBlocksWhenDisengagedAndPassesWhenEngaged() {
        val gate = IntentClutchGate(mode = IntentClutchMode.PALM_FACING)
        assertFalse(gate.evaluate(palmOrientation = PalmOrientation.FACING_AWAY))
        assertTrue(gate.evaluate(palmOrientation = PalmOrientation.FACING_CAMERA))

        gate.mode = IntentClutchMode.GAZE_FORWARD
        assertFalse(gate.evaluate(headPose = HeadPoseState(yawDeg = 35f, pitchDeg = 0f, rollDeg = 0f)))
        assertTrue(gate.evaluate(headPose = HeadPoseState(yawDeg = 4f, pitchDeg = -3f, rollDeg = 0f)))

        gate.mode = IntentClutchMode.EYEBROW_HOLD
        assertFalse(gate.evaluate(blendshapes = FaceBlendshapeState(browInnerUp = 0.1f)))
        assertTrue(gate.evaluate(blendshapes = FaceBlendshapeState(browInnerUp = 0.7f)))
    }

    @Test
    fun contextAwareCooldownScalesScrollShorterThanDestructive() {
        val policy = ContextAwareCooldownPolicy(baseCooldownMs = 450L)
        val scrollCd = policy.cooldownFor(BuiltInGesture.AIR_FLICK_UP)
        val normalCd = policy.cooldownFor(BuiltInGesture.OPEN_PALM)
        val destructiveCd = policy.cooldownFor(BuiltInGesture.CLOSED_FIST)

        assertTrue("Expected scroll ($scrollCd) < normal ($normalCd)", scrollCd < normalCd)
        assertTrue("Expected normal ($normalCd) < destructive ($destructiveCd)", normalCd < destructiveCd)
    }

    @Test
    fun signalQualityMeterAndKinematicsEstimator() {
        val meter = SignalQualityMeter()
        val missing = meter.evaluateHand(null)
        assertEquals(0f, missing.score, 1e-4f)
        assertTrue(missing.hint.isNotBlank())

        val goodHand = SyntheticHandFactory.buildHand(offsetX = 0.5f, offsetY = 0.6f, scale = 0.16f)
        val goodReport = meter.evaluateHand(goodHand)
        assertTrue("Expected good score > 0.7, got ${goodReport.score}", goodReport.score > 0.7f)

        val est = VelocityAndAccelerationEstimator()
        val k0 = est.update(0.2f, 0.2f, 0L)
        assertEquals(0f, k0.speed, 1e-4f)
        val k1 = est.update(0.4f, 0.2f, 100L)
        assertTrue(k1.speed > 0.5f)
    }

    @Test
    fun poseClassifierDetectsArmRaiseAndPresenceGuard() {
        val classifier = PoseGestureClassifier(absentDebounceFrames = 2)
        val baseLandmarks = MutableList(33) { NormalizedLandmark3D(0.5f, 0.5f, 0f, visibility = 0.9f) }
        baseLandmarks[11] = NormalizedLandmark3D(0.4f, 0.45f, 0f, visibility = 0.95f) // L shoulder
        baseLandmarks[12] = NormalizedLandmark3D(0.6f, 0.45f, 0f, visibility = 0.95f) // R shoulder
        baseLandmarks[15] = NormalizedLandmark3D(0.35f, 0.20f, 0f, visibility = 0.95f) // L wrist raised
        baseLandmarks[16] = NormalizedLandmark3D(0.65f, 0.75f, 0f, visibility = 0.95f) // R wrist down

        val armUp = classifier.classify(PoseFrame(baseLandmarks, visibility = 0.95f, timestampMs = 100L, isPresent = true))
        assertEquals(BuiltInGesture.ARM_RAISE_LEFT, armUp?.gesture)

        // Two absent frames trigger POSTURE_ABSENT
        assertNull(classifier.classify(PoseFrame(emptyList(), visibility = 0f, timestampMs = 200L, isPresent = false)))
        val absent = classifier.classify(PoseFrame(emptyList(), visibility = 0f, timestampMs = 300L, isPresent = false))
        assertEquals(BuiltInGesture.POSTURE_ABSENT, absent?.gesture)

        // Returning triggers POSTURE_RETURNED
        val returned = classifier.classify(PoseFrame(baseLandmarks, visibility = 0.95f, timestampMs = 400L, isPresent = true))
        assertEquals(BuiltInGesture.POSTURE_RETURNED, returned?.gesture)
    }

    @Test
    fun engineProcessesTrackingFrameAcrossHeadMode() = runTest {
        val engine = AeroFlowGestureEngine()
        engine.updateSettings(AppSettings(globalCooldownMs = 300L, minConfidenceThreshold = 0.72f))

        var emitted: GestureEvent? = null
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            emitted = engine.gestureEvents.first()
        }

        // Neutral frame
        engine.processTrackingFrame(
            TrackingFrame(
                mode = TrackingMode.HEAD,
                headPose = HeadPoseState(yawDeg = 0f, pitchDeg = 0f, rollDeg = 0f, confidence = 0.9f, timestampMs = 0L),
                timestampMs = 0L
            )
        )
        assertTrue(engine.headCalibrated.value)

        // Nod up across several frames so OneEuro converges
        for (i in 1..15) {
            engine.processTrackingFrame(
                TrackingFrame(
                    mode = TrackingMode.HEAD,
                    headPose = HeadPoseState(yawDeg = 0f, pitchDeg = 32f, rollDeg = 0f, confidence = 0.9f, timestampMs = i * 33L),
                    timestampMs = i * 33L
                )
            )
        }
        job.join()

        assertNotNull(emitted)
        assertEquals(GestureIdentifier.BuiltIn(BuiltInGesture.HEAD_NOD_UP), emitted!!.identifier)
        assertTrue(engine.signalQualityScore.value > 0.8f)
    }
}
