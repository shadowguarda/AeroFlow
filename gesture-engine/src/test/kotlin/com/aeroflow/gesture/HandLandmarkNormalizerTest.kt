package com.aeroflow.gesture

import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.core.model.Handedness
import com.aeroflow.core.model.NormalizedLandmark3D
import com.aeroflow.gesture.features.HandLandmarkNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class HandLandmarkNormalizerTest {

    private val normalizer = HandLandmarkNormalizer(mirrorLeftToRight = true)

    @Test
    fun translationAndScaleInvariance() {
        val base = SyntheticHandFactory.buildHand(offsetX = 0.3f, offsetY = 0.5f, scale = 0.10f)
        val shiftedScaled = SyntheticHandFactory.buildHand(offsetX = 0.72f, offsetY = 0.85f, scale = 0.24f)

        val n1 = normalizer.normalize(base)
        val n2 = normalizer.normalize(shiftedScaled)

        assertEquals(0f, n1.points[HandLandmarkIndex.WRIST].x, 1e-5f)
        assertEquals(0f, n1.points[HandLandmarkIndex.WRIST].y, 1e-5f)
        assertEquals(1f, n1.points[HandLandmarkIndex.MIDDLE_MCP].distanceTo(n1.points[HandLandmarkIndex.WRIST]), 1e-4f)

        for (i in 0 until HandLandmarkIndex.LANDMARK_COUNT) {
            assertEquals("x mismatch at $i", n1.points[i].x, n2.points[i].x, 1e-4f)
            assertEquals("y mismatch at $i", n1.points[i].y, n2.points[i].y, 1e-4f)
            assertEquals("z mismatch at $i", n1.points[i].z, n2.points[i].z, 1e-4f)
        }
    }

    @Test
    fun leftHandMirroringFlipsX() {
        val right = SyntheticHandFactory.buildHand(handedness = Handedness.RIGHT)
        val left = SyntheticHandFactory.buildHand(handedness = Handedness.LEFT)

        val nr = normalizer.normalize(right)
        val nl = normalizer.normalize(left)

        assertEquals(nr.points[HandLandmarkIndex.INDEX_TIP].x, -nl.points[HandLandmarkIndex.INDEX_TIP].x, 1e-5f)
        assertEquals(nr.points[HandLandmarkIndex.INDEX_TIP].y, nl.points[HandLandmarkIndex.INDEX_TIP].y, 1e-5f)
    }

    @Test
    fun palmNormalIsUnitLength() {
        val frame = SyntheticHandFactory.buildHand()
        val n = normalizer.normalize(frame)
        val len = sqrt(
            n.palmNormal.x * n.palmNormal.x +
                n.palmNormal.y * n.palmNormal.y +
                n.palmNormal.z * n.palmNormal.z
        )
        assertEquals(1f, len, 1e-4f)
        assertTrue("Expected z component dominant for flat palm", abs(n.palmNormal.z) > 0.9f)
    }

    @Test
    fun degenerateZeroScaleHandDoesNotProduceNaN() {
        val collapsed = List(HandLandmarkIndex.LANDMARK_COUNT) { NormalizedLandmark3D(0.5f, 0.5f, 0f) }
        val result = normalizer.normalize(collapsed, Handedness.RIGHT)
        assertTrue(result.palmSize >= HandLandmarkNormalizer.MIN_PALM_SIZE)
        assertTrue(result.points.all { it.x.isFinite() && it.y.isFinite() && it.z.isFinite() })
    }

    @Test
    fun normalizeIntoMatchesAllocatingNormalize() {
        val frame = SyntheticHandFactory.buildHand()
        val n = normalizer.normalize(frame)
        val buffer = FloatArray(HandLandmarkIndex.LANDMARK_COUNT * 3)
        normalizer.normalizeInto(frame.landmarks, frame.handedness, buffer)

        assertEquals(n.points[8].x, buffer[8 * 3], 1e-5f)
        assertEquals(n.points[8].y, buffer[8 * 3 + 1], 1e-5f)
        assertEquals(n.points[8].z, buffer[8 * 3 + 2], 1e-5f)
    }
}
