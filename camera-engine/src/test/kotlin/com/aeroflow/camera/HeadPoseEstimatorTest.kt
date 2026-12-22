package com.aeroflow.camera

import com.aeroflow.core.model.NormalizedLandmark3D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HeadPoseEstimatorTest {

    private fun buildCanonicalFace(
        noseX: Float = 0.50f,
        noseY: Float = 0.50f,
        leftEyeX: Float = 0.40f,
        leftEyeY: Float = 0.40f,
        rightEyeX: Float = 0.60f,
        rightEyeY: Float = 0.40f,
        leftCheekX: Float = 0.30f,
        rightCheekX: Float = 0.70f,
        foreheadY: Float = 0.25f,
        chinY: Float = 0.75f
    ): List<NormalizedLandmark3D> {
        val list = MutableList(468) { NormalizedLandmark3D(0.5f, 0.5f, 0f, visibility = 1f) }
        list[HeadPoseEstimator.IDX_NOSE_TIP] = NormalizedLandmark3D(noseX, noseY, -0.05f, visibility = 1f)
        list[HeadPoseEstimator.IDX_FOREHEAD] = NormalizedLandmark3D(0.50f, foreheadY, 0f, visibility = 1f)
        list[HeadPoseEstimator.IDX_CHIN] = NormalizedLandmark3D(0.50f, chinY, 0f, visibility = 1f)
        list[HeadPoseEstimator.IDX_LEFT_EYE_OUTER] = NormalizedLandmark3D(leftEyeX, leftEyeY, 0f, visibility = 1f)
        list[HeadPoseEstimator.IDX_RIGHT_EYE_OUTER] = NormalizedLandmark3D(rightEyeX, rightEyeY, 0f, visibility = 1f)
        list[HeadPoseEstimator.IDX_LEFT_CHEEK] = NormalizedLandmark3D(leftCheekX, 0.50f, 0.05f, visibility = 1f)
        list[HeadPoseEstimator.IDX_RIGHT_CHEEK] = NormalizedLandmark3D(rightCheekX, 0.50f, 0.05f, visibility = 1f)
        return list
    }

    @Test
    fun `returns null for empty or insufficient landmarks`() {
        assertNull(HeadPoseEstimator.estimate(emptyList()))
        assertNull(HeadPoseEstimator.estimate(List(100) { NormalizedLandmark3D(0.5f, 0.5f) }))
    }

    @Test
    fun `neutral centered face produces near-zero yaw pitch and roll`() {
        val pose = HeadPoseEstimator.estimate(buildCanonicalFace(), timestampMs = 1234L)
        assertNotNull(pose)
        pose!!
        assertEquals(0f, pose.yawDeg, 0.01f)
        assertEquals(0f, pose.pitchDeg, 0.01f)
        assertEquals(0f, pose.rollDeg, 0.01f)
        assertEquals(1234L, pose.timestampMs)
        assertTrue(pose.confidence > 0.8f)
    }

    @Test
    fun `yaw left and right are symmetric with opposite signs`() {
        val left = HeadPoseEstimator.estimate(buildCanonicalFace(noseX = 0.40f))!!
        val right = HeadPoseEstimator.estimate(buildCanonicalFace(noseX = 0.60f))!!

        assertTrue(left.yawDeg < -15f)
        assertTrue(right.yawDeg > 15f)
        assertEquals(abs(left.yawDeg), abs(right.yawDeg), 0.05f)
    }

    @Test
    fun `pitch up and down are symmetric with opposite signs`() {
        val up = HeadPoseEstimator.estimate(buildCanonicalFace(noseY = 0.40f))!!
        val down = HeadPoseEstimator.estimate(buildCanonicalFace(noseY = 0.60f))!!

        assertTrue(up.pitchDeg < -15f)
        assertTrue(down.pitchDeg > 15f)
        assertEquals(abs(up.pitchDeg), abs(down.pitchDeg), 0.05f)
    }

    @Test
    fun `roll tilt reflects eye line angle`() {
        val cwTilt = HeadPoseEstimator.estimate(
            buildCanonicalFace(leftEyeX = 0.40f, leftEyeY = 0.35f, rightEyeX = 0.60f, rightEyeY = 0.45f)
        )!!
        val ccwTilt = HeadPoseEstimator.estimate(
            buildCanonicalFace(leftEyeX = 0.40f, leftEyeY = 0.45f, rightEyeX = 0.60f, rightEyeY = 0.35f)
        )!!

        assertTrue(cwTilt.rollDeg > 20f)
        assertTrue(ccwTilt.rollDeg < -20f)
        assertEquals(abs(cwTilt.rollDeg), abs(ccwTilt.rollDeg), 0.05f)
    }

    @Test
    fun `neutral calibration baseline offsets relative angles`() {
        val pose = HeadPoseEstimator.estimate(
            landmarks = buildCanonicalFace(noseX = 0.60f, noseY = 0.40f),
            neutralYawDeg = 10f,
            neutralPitchDeg = -5f,
            neutralRollDeg = 2f
        )!!

        assertEquals(pose.yawDeg - 10f, pose.relativeYawDeg, 0.01f)
        assertEquals(pose.pitchDeg + 5f, pose.relativePitchDeg, 0.01f)
        assertEquals(-2f, pose.relativeRollDeg, 0.01f)
    }
}
