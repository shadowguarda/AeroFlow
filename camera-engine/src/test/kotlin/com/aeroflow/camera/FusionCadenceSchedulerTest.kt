package com.aeroflow.camera

import com.aeroflow.core.model.ThermalGuardState
import com.aeroflow.core.model.TrackingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FusionCadenceSchedulerTest {

    @Test
    fun `single tracking modes only run their active tracker`() {
        val scheduler = FusionCadenceScheduler()

        val hand = scheduler.nextDecision(TrackingMode.HAND, ThermalGuardState.NORMAL)
        assertTrue(hand.runHand)
        assertFalse(hand.runFace)
        assertFalse(hand.runPose)
        assertEquals(1, hand.secondaryDivisor)

        val head = scheduler.nextDecision(TrackingMode.HEAD, ThermalGuardState.NORMAL)
        assertFalse(head.runHand)
        assertTrue(head.runFace)
        assertFalse(head.runPose)

        val face = scheduler.nextDecision(TrackingMode.FACE_EXPRESSION, ThermalGuardState.NORMAL)
        assertFalse(face.runHand)
        assertTrue(face.runFace)
        assertFalse(face.runPose)

        val pose = scheduler.nextDecision(TrackingMode.POSE, ThermalGuardState.NORMAL)
        assertFalse(pose.runHand)
        assertFalse(pose.runFace)
        assertTrue(pose.runPose)
    }

    @Test
    fun `fusion runs hand every frame and face every 2 frames when NORMAL`() {
        val scheduler = FusionCadenceScheduler()
        val decisions = (0 until 6).map {
            scheduler.nextDecision(TrackingMode.FUSION, ThermalGuardState.NORMAL)
        }

        assertTrue(decisions.all { it.runHand && !it.runPose && it.secondaryDivisor == 2 })
        assertEquals(listOf(true, false, true, false, true, false), decisions.map { it.runFace })
    }

    @Test
    fun `fusion steps secondary divisor to 3 when WARM`() {
        val scheduler = FusionCadenceScheduler()
        val decisions = (0 until 6).map {
            scheduler.nextDecision(TrackingMode.FUSION, ThermalGuardState.WARM)
        }

        assertTrue(decisions.all { it.runHand && it.secondaryDivisor == 3 })
        assertEquals(listOf(true, false, false, true, false, false), decisions.map { it.runFace })
    }

    @Test
    fun `fusion steps secondary divisor to 4 when THROTTLED or LOW_BATTERY`() {
        val scheduler = FusionCadenceScheduler()
        val throttled = (0 until 8).map {
            scheduler.nextDecision(TrackingMode.FUSION, ThermalGuardState.THROTTLED)
        }
        assertTrue(throttled.all { it.runHand && it.secondaryDivisor == 4 })
        assertEquals(listOf(true, false, false, false, true, false, false, false), throttled.map { it.runFace })

        scheduler.reset()
        val lowBat = (0 until 4).map {
            scheduler.nextDecision(TrackingMode.FUSION, ThermalGuardState.LOW_BATTERY)
        }
        assertTrue(lowBat.all { it.runHand && it.secondaryDivisor == 4 })
        assertEquals(listOf(true, false, false, false), lowBat.map { it.runFace })
    }
}
