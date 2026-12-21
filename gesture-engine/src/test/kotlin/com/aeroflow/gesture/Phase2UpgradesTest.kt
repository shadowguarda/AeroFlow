package com.aeroflow.gesture

import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.GestureSample
import com.aeroflow.core.model.HysteresisState
import com.aeroflow.core.model.Point3D
import com.aeroflow.gesture.builtin.HysteresisGate
import com.aeroflow.gesture.builtin.MotionEnergyGate
import com.aeroflow.gesture.custom.SakoeChibaDtw
import com.aeroflow.gesture.custom.StaticPoseMatcher
import com.aeroflow.gesture.filter.HandLandmarkSmoother
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class Phase2UpgradesTest {

    @Test
    fun handLandmarkSmootherReducesJitterAndTracksFastStep() {
        val smoother = HandLandmarkSmoother(minCutoff = 1.1f, beta = 0.05f)
        val rawXs = ArrayList<Float>()
        val smoothXs = ArrayList<Float>()

        for (i in 0 until 30) {
            val jitter = if (i % 2 == 0) 0.03f else -0.03f
            val frame = SyntheticHandFactory.buildHand(offsetX = 0.5f + jitter, timestampMs = i * 33L)
            rawXs.add(frame.landmarks[8].x)
            smoothXs.add(smoother.smooth(frame).landmarks[8].x)
        }
        assertTrue(stdDev(smoothXs.drop(8)) < stdDev(rawXs) * 0.6f)

        // Fast step response
        var lastX = 0f
        for (i in 30 until 55) {
            val frame = SyntheticHandFactory.buildHand(offsetX = 0.85f, timestampMs = i * 33L)
            lastX = smoother.smooth(frame).landmarks[8].x
        }
        assertTrue("Expected fast convergence near 0.85, got $lastX", lastX > 0.72f)
    }

    @Test
    fun hysteresisGateTransitionsWithoutFlicker() {
        val gate = HysteresisGate(enterThreshold = 0.72f, exitThreshold = 0.52f, cooldownMs = 400L)
        assertEquals(HysteresisState.IDLE, gate.state)

        // Enter ARMED (below required stability)
        val u1 = gate.update("OPEN_PALM", confidence = 0.80f, isStable = false, timestampMs = 100L)
        assertEquals(HysteresisState.ARMED, u1.state)
        assertFalse(u1.shouldTrigger)

        // Dip between exitThreshold and enterThreshold -> stays ARMED (no flicker to IDLE)
        val u2 = gate.update("OPEN_PALM", confidence = 0.60f, isStable = false, timestampMs = 150L)
        assertEquals(HysteresisState.ARMED, u2.state)
        assertFalse(u2.shouldTrigger)

        // Stabilize above enterThreshold -> TRIGGERED
        val u3 = gate.update("OPEN_PALM", confidence = 0.85f, isStable = true, timestampMs = 200L)
        assertEquals(HysteresisState.TRIGGERED, u3.state)
        assertTrue(u3.shouldTrigger)

        // Next frame still held -> COOLDOWN (no duplicate trigger)
        val u4 = gate.update("OPEN_PALM", confidence = 0.85f, isStable = true, timestampMs = 250L)
        assertEquals(HysteresisState.COOLDOWN, u4.state)
        assertFalse(u4.shouldTrigger)

        // Released after cooldown elapsed -> IDLE
        val u5 = gate.update(null, confidence = 0f, isStable = false, timestampMs = 650L)
        assertEquals(HysteresisState.IDLE, u5.state)
        assertFalse(u5.shouldTrigger)
    }

    @Test
    fun motionEnergyGateRejectsMicroJitterAndAcceptsSwipe() {
        val gate = MotionEnergyGate(minDisplacement = 0.045f, minMeanEnergy = 0.012f, windowSize = 5)
        // Micro-jitter around (0.5, 0.5)
        for (i in 0..5) {
            val d = if (i % 2 == 0) 0.002f else -0.002f
            assertFalse(gate.update(Point3D(0.5f + d, 0.5f - d, 0f)))
        }

        // Clear swipe displacement
        gate.reset()
        var triggered = false
        for (i in 0..4) {
            if (gate.update(Point3D(0.3f + i * 0.04f, 0.5f, 0f))) {
                triggered = true
            }
        }
        assertTrue(triggered)
    }

    @Test
    fun staticPoseMatcherComputesInverseVarianceWeights() {
        val s1 = GestureSample(
            id = "s1",
            mode = GestureMode.STATIC_POSE,
            normalizedFeatures = listOf(Point3D(1f, 0f, 0f), Point3D(0f, 0.0f, 0f)),
            recordedAtMs = 1L
        )
        val s2 = GestureSample(
            id = "s2",
            mode = GestureMode.STATIC_POSE,
            normalizedFeatures = listOf(Point3D(1f, 0f, 0f), Point3D(0f, 1.0f, 0f)),
            recordedAtMs = 2L
        )
        val def = CustomGestureDefinition(
            id = "custom_w",
            name = "Weighted",
            mode = GestureMode.STATIC_POSE,
            samples = listOf(s1, s2),
            threshold = 0.70f,
            createdAtMs = 1L,
            updatedAtMs = 2L
        )
        val matcher = StaticPoseMatcher()
        val tpl = matcher.computeWeightedTemplate(def)
        assertNotNull(tpl)
        // Feature 0 (consistent x=1f) should have strictly higher weight than feature 4 (noisy y=0f vs 1f).
        assertTrue(
            "Expected consistent feature weight (${tpl!!.weights[0]}) > noisy feature weight (${tpl.weights[4]})",
            tpl.weights[0] > tpl.weights[4]
        )
    }

    @Test
    fun sakoeChibaDtwTrimsIdleFramesAndFusesVelocity() {
        val rawWithIdle = listOf(
            floatArrayOf(0f, 0f), floatArrayOf(0f, 0f), floatArrayOf(0.001f, 0f),
            floatArrayOf(0.2f, 0f), floatArrayOf(0.5f, 0f), floatArrayOf(0.8f, 0f),
            floatArrayOf(1.0f, 0f), floatArrayOf(1.0f, 0f), floatArrayOf(1.001f, 0f)
        )
        val trimmed = SakoeChibaDtw.trimIdleFrames(rawWithIdle, minMotionThreshold = 0.015f)
        assertTrue("Expected idle frames trimmed (${trimmed.size} < ${rawWithIdle.size})", trimmed.size < rawWithIdle.size)

        val fused = SakoeChibaDtw.fusePositionAndVelocity(trimmed, velocityWeight = 0.6f)
        assertEquals(trimmed.size, fused.size)
        assertEquals(trimmed.first().size * 2, fused.first().size)

        val dtw = SakoeChibaDtw()
        val clean = listOf(
            floatArrayOf(0f, 0f), floatArrayOf(0.2f, 0f), floatArrayOf(0.5f, 0f),
            floatArrayOf(0.8f, 0f), floatArrayOf(1.0f, 0f)
        )
        val dist = dtw.distanceFused(rawWithIdle, clean)
        assertTrue("Expected small distance after trimming & fusion, got $dist", dist < 0.1f)
    }

    @Test
    fun engineExposesTrailPinchRatioAndHysteresisMetadata() = runTest {
        val engine = AeroFlowGestureEngine()
        engine.updateSettings(AppSettings(globalCooldownMs = 300L, minConfidenceThreshold = 0.72f))

        var emitted: GestureEvent? = null
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            emitted = engine.gestureEvents.first()
        }

        val palm = SyntheticHandFactory.buildHand(true, true, true, true, true, timestampMs = 1_000L)
        engine.processHandFrames(listOf(palm))
        engine.processHandFrames(listOf(palm.copy(timestampMs = 1_040L)))
        engine.processHandFrames(listOf(palm.copy(timestampMs = 1_080L)))
        job.join()

        assertNotNull(emitted)
        assertEquals(GestureIdentifier.BuiltIn(BuiltInGesture.OPEN_PALM), emitted!!.identifier)
        assertEquals(HysteresisState.TRIGGERED, emitted!!.hysteresisState)
        assertTrue(emitted!!.pinchDistanceRatio > 0f)
        assertEquals(3, engine.fingertipTrail.value.size)
        assertEquals(HysteresisState.TRIGGERED, engine.hysteresisState.value)
    }

    private fun stdDev(values: List<Float>): Float {
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return sqrt(variance).toFloat()
    }
}
