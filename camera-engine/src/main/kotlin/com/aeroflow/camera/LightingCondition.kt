package com.aeroflow.camera

/**
 * Scene lighting classification used by the Calibration Wizard and diagnostics UI
 * to guide users when ambient brightness affects hand landmark accuracy.
 */
enum class LightingStatus(val displayName: String) {
    TOO_DARK("Too Dark"),
    LOW("Low Light"),
    GOOD("Good")
}

/**
 * Computes average perceptual luminance (Rec. 601) from RGBA frame buffers
 * without allocating per frame.
 */
object LightingEstimator {
    const val TOO_DARK_THRESHOLD: Float = 45f
    const val LOW_LIGHT_THRESHOLD: Float = 90f

    /**
     * Classifies an average luminance value in [0f, 255f].
     */
    fun classify(averageLuminance: Float): LightingStatus {
        return when {
            averageLuminance < TOO_DARK_THRESHOLD -> LightingStatus.TOO_DARK
            averageLuminance < LOW_LIGHT_THRESHOLD -> LightingStatus.LOW
            else -> LightingStatus.GOOD
        }
    }

    /**
     * Estimates average luminance [0f, 255f] from an RGBA_8888 byte array using
     * strided pixel sampling to keep CPU overhead negligible on mid-range SoCs.
     */
    fun estimateFromRgbaBytes(
        rgbaBytes: ByteArray,
        pixelCount: Int = rgbaBytes.size / 4,
        sampleStride: Int = 64
    ): Float {
        if (rgbaBytes.size < 4 || pixelCount <= 0) return 0f
        val safeStride = sampleStride.coerceAtLeast(1)
        val maxPixels = minOf(pixelCount, rgbaBytes.size / 4)

        var sum = 0.0
        var samples = 0
        var pixelIndex = 0
        while (pixelIndex < maxPixels) {
            val offset = pixelIndex * 4
            val r = rgbaBytes[offset].toInt() and 0xFF
            val g = rgbaBytes[offset + 1].toInt() and 0xFF
            val b = rgbaBytes[offset + 2].toInt() and 0xFF
            // Rec. 601 luma weights
            sum += 0.299 * r + 0.587 * g + 0.114 * b
            samples++
            pixelIndex += safeStride
        }
        return if (samples == 0) 0f else (sum / samples).toFloat().coerceIn(0f, 255f)
    }

    /**
     * Estimates average luminance [0f, 255f] from an ARGB_8888 pixel IntArray.
     */
    fun estimateFromArgbPixels(
        pixels: IntArray,
        pixelCount: Int = pixels.size,
        sampleStride: Int = 64
    ): Float {
        if (pixels.isEmpty() || pixelCount <= 0) return 0f
        val safeStride = sampleStride.coerceAtLeast(1)
        val maxPixels = minOf(pixelCount, pixels.size)

        var sum = 0.0
        var samples = 0
        var i = 0
        while (i < maxPixels) {
            val color = pixels[i]
            val r = (color ushr 16) and 0xFF
            val g = (color ushr 8) and 0xFF
            val b = color and 0xFF
            sum += 0.299 * r + 0.587 * g + 0.114 * b
            samples++
            i += safeStride
        }
        return if (samples == 0) 0f else (sum / samples).toFloat().coerceIn(0f, 255f)
    }
}
