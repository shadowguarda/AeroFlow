package com.aeroflow.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class LightingEstimatorTest {

    @Test
    fun `classify maps luminance ranges to expected statuses`() {
        assertEquals(LightingStatus.TOO_DARK, LightingEstimator.classify(0f))
        assertEquals(LightingStatus.TOO_DARK, LightingEstimator.classify(44.9f))
        assertEquals(LightingStatus.LOW, LightingEstimator.classify(45f))
        assertEquals(LightingStatus.LOW, LightingEstimator.classify(89.9f))
        assertEquals(LightingStatus.GOOD, LightingEstimator.classify(90f))
        assertEquals(LightingStatus.GOOD, LightingEstimator.classify(255f))
    }

    @Test
    fun `estimateFromRgbaBytes computes expected luma for black, mid-gray, and white frames`() {
        val black = ByteArray(16) { i -> if ((i + 1) % 4 == 0) 0xFF.toByte() else 0x00.toByte() }
        val midGray = ByteArray(16) { i -> if ((i + 1) % 4 == 0) 0xFF.toByte() else 70.toByte() }
        val white = ByteArray(16) { 0xFF.toByte() }

        val blackLum = LightingEstimator.estimateFromRgbaBytes(black, sampleStride = 1)
        val grayLum = LightingEstimator.estimateFromRgbaBytes(midGray, sampleStride = 1)
        val whiteLum = LightingEstimator.estimateFromRgbaBytes(white, sampleStride = 1)

        assertEquals(0f, blackLum, 0.5f)
        assertEquals(LightingStatus.TOO_DARK, LightingEstimator.classify(blackLum))

        assertEquals(70f, grayLum, 0.5f)
        assertEquals(LightingStatus.LOW, LightingEstimator.classify(grayLum))

        assertEquals(255f, whiteLum, 0.5f)
        assertEquals(LightingStatus.GOOD, LightingEstimator.classify(whiteLum))
    }

    @Test
    fun `estimateFromRgbaBytes respects Rec601 green dominance`() {
        val pureGreen = byteArrayOf(0x00, 0xFF.toByte(), 0x00, 0xFF.toByte())
        val pureBlue = byteArrayOf(0x00, 0x00, 0xFF.toByte(), 0xFF.toByte())

        val greenLum = LightingEstimator.estimateFromRgbaBytes(pureGreen, sampleStride = 1)
        val blueLum = LightingEstimator.estimateFromRgbaBytes(pureBlue, sampleStride = 1)

        assertEquals(0.587f * 255f, greenLum, 0.5f)
        assertEquals(0.114f * 255f, blueLum, 0.5f)
    }

    @Test
    fun `estimateFromRgbaBytes returns zero for empty or too-small buffers`() {
        assertEquals(0f, LightingEstimator.estimateFromRgbaBytes(ByteArray(0)), 0.001f)
        assertEquals(0f, LightingEstimator.estimateFromRgbaBytes(ByteArray(3)), 0.001f)
    }

    @Test
    fun `estimateFromArgbPixels computes luminance accurately`() {
        val whitePixels = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt())
        val darkPixels = intArrayOf(0xFF101010.toInt(), 0xFF101010.toInt())

        assertEquals(255f, LightingEstimator.estimateFromArgbPixels(whitePixels, sampleStride = 1), 0.5f)
        assertEquals(16f, LightingEstimator.estimateFromArgbPixels(darkPixels, sampleStride = 1), 0.5f)
    }
}
