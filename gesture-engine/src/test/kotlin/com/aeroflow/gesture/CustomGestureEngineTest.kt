package com.aeroflow.gesture

import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.GestureMode
import com.aeroflow.gesture.custom.GestureTemplateBuilder
import com.aeroflow.gesture.custom.MultiStepSequenceFsm
import com.aeroflow.gesture.custom.SakoeChibaDtw
import com.aeroflow.gesture.custom.StaticPoseMatcher
import com.aeroflow.gesture.features.GestureFeatureVector
import com.aeroflow.gesture.features.HandLandmarkNormalizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomGestureEngineTest {

    private val normalizer = HandLandmarkNormalizer()
    private val builder = GestureTemplateBuilder(normalizer)

    @Test
    fun staticPoseMatcherExactPerturbedWrongAndMargin() {
        val rockFrame = SyntheticHandFactory.buildHand(false, true, false, false, true)
        val peaceFrame = SyntheticHandFactory.buildHand(false, true, true, false, false)
        val fistFrame = SyntheticHandFactory.buildHand(false, false, false, false, false)

        val rockDef = CustomGestureDefinition(
            id = "rock",
            name = "My Rock",
            mode = GestureMode.STATIC_POSE,
            samples = listOf(builder.buildStaticSample(listOf(rockFrame))),
            threshold = 0.80f,
            createdAtMs = 1L,
            updatedAtMs = 1L
        )
        val peaceDef = CustomGestureDefinition(
            id = "peace",
            name = "My Peace",
            mode = GestureMode.STATIC_POSE,
            samples = listOf(builder.buildStaticSample(listOf(peaceFrame))),
            threshold = 0.80f,
            createdAtMs = 1L,
            updatedAtMs = 1L
        )

        val matcher = StaticPoseMatcher(minMargin = 0.05f)
        val defs = listOf(rockDef, peaceDef)

        // Exact match
        val rockVec = GestureFeatureVector.fromNormalizedPoints(normalizer.normalize(rockFrame).points).values
        val exactMatch = matcher.match(rockVec, defs)
        assertNotNull(exactMatch)
        assertEquals("rock", exactMatch!!.definition.id)
        assertTrue(exactMatch.confidence > 0.95f)

        // Slightly perturbed match
        val perturbed = rockVec.copyOf().also { arr ->
            for (i in arr.indices) arr[i] += if (i % 2 == 0) 0.02f else -0.02f
        }
        val perturbedMatch = matcher.match(perturbed, defs)
        assertNotNull(perturbedMatch)
        assertEquals("rock", perturbedMatch!!.definition.id)

        // Wrong pose rejected
        val fistVec = GestureFeatureVector.fromNormalizedPoints(normalizer.normalize(fistFrame).points).values
        assertNull(matcher.match(fistVec, defs))

        // Duplicate identical definitions rejected due to margin
        val rockDup = rockDef.copy(id = "rock_dup")
        assertNull(matcher.match(rockVec, listOf(rockDef, rockDup)))
    }

    @Test
    fun sakoeChibaDtwIdenticalTimeWarpedReversedAndBandEnforcement() {
        val dtw = SakoeChibaDtw(bandRatio = 0.25f)
        val base = List(12) { i -> floatArrayOf(i / 11f, 0f) }
        val warped = listOf(
            floatArrayOf(0f, 0f), floatArrayOf(0.05f, 0f), floatArrayOf(0.15f, 0f),
            floatArrayOf(0.3f, 0f), floatArrayOf(0.5f, 0f), floatArrayOf(0.75f, 0f),
            floatArrayOf(0.9f, 0f), floatArrayOf(1f, 0f)
        )
        val reversed = base.reversed()

        val dIdentical = dtw.distance(base, base)
        val dWarped = dtw.distance(base, warped)
        val dReversed = dtw.distance(base, reversed)

        assertEquals(0f, dIdentical, 1e-5f)
        assertTrue("Expected warped ($dWarped) < reversed ($dReversed)", dWarped < dReversed)
        assertTrue(dReversed > 0.3f)

        // Early abandon returns infinity
        val abandoned = dtw.distance(base, reversed, earlyAbandonThreshold = 0.05f)
        assertTrue(abandoned.isInfinite())
    }

    @Test
    fun multiStepFsmValidTimeoutAndOutOfOrderReset() {
        val step1 = StaticPoseMatcher.pointsToFloatArray(
            normalizer.normalize(SyntheticHandFactory.buildHand(false, true, false, false, false)).points
        )
        val step2 = StaticPoseMatcher.pointsToFloatArray(
            normalizer.normalize(SyntheticHandFactory.buildHand(false, true, true, false, false)).points
        )
        val step3 = StaticPoseMatcher.pointsToFloatArray(
            normalizer.normalize(SyntheticHandFactory.buildHand(false, false, false, false, false)).points
        )

        val fsm = MultiStepSequenceFsm("combo", listOf(step1, step2, step3), stepMatchThreshold = 0.90f, stepTimeoutMs = 500L)

        // Valid sequence
        assertFalse(fsm.update(step1, 100L).completed)
        assertEquals(1, fsm.currentStepIndex)
        assertFalse(fsm.update(step2, 300L).completed)
        assertEquals(2, fsm.currentStepIndex)
        val done = fsm.update(step3, 500L)
        assertTrue(done.completed)
        assertEquals(0, fsm.currentStepIndex)

        // Timeout expiry resets
        fsm.update(step1, 1_000L)
        val timedOut = fsm.update(step2, 2_000L)
        assertTrue(timedOut.timedOut)
        assertEquals(0, fsm.currentStepIndex)

        // Out-of-order step resets
        fsm.update(step1, 3_000L)
        val outOfOrder = fsm.update(step3, 3_100L)
        assertTrue(outOfOrder.resetOutOfOrder)
        assertEquals(0, fsm.currentStepIndex)
    }

    @Test
    fun gestureEngineEmitsEventsAndUpdatesAirMouse() = runTest {
        val engine = AeroFlowGestureEngine()
        engine.updateSettings(AppSettings(airMouseEnabled = true, globalCooldownMs = 300L, minConfidenceThreshold = 0.72f))

        var received: GestureEvent? = null
        val job = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            received = engine.gestureEvents.first()
        }

        val palm = SyntheticHandFactory.buildHand(true, true, true, true, true, timestampMs = 1_000L)
        engine.processHandFrames(listOf(palm))
        engine.processHandFrames(listOf(palm.copy(timestampMs = 1_040L)))
        engine.processHandFrames(listOf(palm.copy(timestampMs = 1_080L)))
        job.join()

        assertNotNull(received)
        assertEquals(GestureIdentifier.BuiltIn(BuiltInGesture.OPEN_PALM), received!!.identifier)
        assertTrue(engine.airMouseState.value.active)
        assertTrue(engine.recentHistory.value.isNotEmpty())
        assertEquals(1f, engine.stabilityMeter.value, 1e-4f)

        engine.reset()
        assertFalse(engine.airMouseState.value.active)
        assertTrue(engine.recentHistory.value.isEmpty())
    }
}
