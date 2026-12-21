package com.aeroflow.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer

/**
 * Reusable frame buffer container produced by [BitmapFrameConverter].
 * The underlying [bitmap] is owned and reused by the converter across frames—callers
 * must consume it synchronously on the analysis thread and never recycle it.
 */
data class ConvertedFrame(
    val bitmap: Bitmap,
    val width: Int,
    val height: Int,
    val luminance: Float
)

/**
 * Converts CameraX `OUTPUT_IMAGE_FORMAT_RGBA_8888` [ImageProxy] frames into properly
 * rotated and optionally mirrored ARGB_8888 [Bitmap]s while reusing all backing buffers
 * (`ByteBuffer`, `ByteArray`, `Bitmap`, `Canvas`, `Matrix`) to eliminate per-frame allocations.
 */
class BitmapFrameConverter {
    private var sourceBitmap: Bitmap? = null
    private var outputBitmap: Bitmap? = null
    private var outputCanvas: Canvas? = null
    private var rowBuffer: ByteArray = ByteArray(0)
    private var tightRgbaBuffer: ByteArray = ByteArray(0)
    private var tightByteBuffer: ByteBuffer? = null
    private val transformMatrix = Matrix()

    /**
     * Converts [imageProxy] (RGBA_8888) into a rotated/mirrored reusable [Bitmap]
     * and computes average scene luminance [0f, 255f].
     */
    @Synchronized
    fun convert(
        imageProxy: ImageProxy,
        mirrorHorizontally: Boolean
    ): ConvertedFrame {
        val srcWidth = imageProxy.width
        val srcHeight = imageProxy.height
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees

        val srcBmp = ensureSourceBitmap(srcWidth, srcHeight)
        val plane = imageProxy.planes[0]
        val planeBuffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride

        planeBuffer.rewind()
        val luminance = copyRgbaToBitmap(
            planeBuffer = planeBuffer,
            width = srcWidth,
            height = srcHeight,
            rowStride = rowStride,
            pixelStride = pixelStride,
            destination = srcBmp
        )

        val needsTransform = rotationDegrees != 0 || mirrorHorizontally
        if (!needsTransform) {
            return ConvertedFrame(
                bitmap = srcBmp,
                width = srcWidth,
                height = srcHeight,
                luminance = luminance
            )
        }

        val swapDimensions = rotationDegrees == 90 || rotationDegrees == 270
        val outWidth = if (swapDimensions) srcHeight else srcWidth
        val outHeight = if (swapDimensions) srcWidth else srcHeight

        val outBmp = ensureOutputBitmap(outWidth, outHeight)
        val canvas = ensureOutputCanvas(outBmp)

        // Rotate into upright display orientation FIRST, then mirror horizontally in
        // display coordinates so front-camera landmarks match preview orientation
        // consistently across 0°, 90°, 180°, and 270°.
        transformMatrix.reset()
        transformMatrix.postTranslate(-srcWidth / 2f, -srcHeight / 2f)
        transformMatrix.postRotate(rotationDegrees.toFloat())
        if (mirrorHorizontally) {
            transformMatrix.postScale(-1f, 1f)
        }
        transformMatrix.postTranslate(outWidth / 2f, outHeight / 2f)

        canvas.drawBitmap(srcBmp, transformMatrix, null)

        return ConvertedFrame(
            bitmap = outBmp,
            width = outWidth,
            height = outHeight,
            luminance = luminance
        )
    }

    @Synchronized
    fun release() {
        sourceBitmap?.recycle()
        sourceBitmap = null
        outputBitmap?.recycle()
        outputBitmap = null
        outputCanvas = null
        rowBuffer = ByteArray(0)
        tightRgbaBuffer = ByteArray(0)
        tightByteBuffer = null
    }

    private fun copyRgbaToBitmap(
        planeBuffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int,
        destination: Bitmap
    ): Float {
        val expectedRowBytes = width * 4
        val totalBytes = expectedRowBytes * height

        val sourceForBitmap: ByteBuffer
        val luminance: Float

        if (rowStride == expectedRowBytes && pixelStride == 4) {
            if (tightRgbaBuffer.size < totalBytes) {
                tightRgbaBuffer = ByteArray(totalBytes)
                tightByteBuffer = ByteBuffer.wrap(tightRgbaBuffer)
            }
            planeBuffer.get(tightRgbaBuffer, 0, totalBytes)
            luminance = LightingEstimator.estimateFromArgbOrRgbaSample(
                rgbaBytes = tightRgbaBuffer,
                pixelCount = width * height
            )
            val wrapped = tightByteBuffer!!
            wrapped.position(0)
            wrapped.limit(totalBytes)
            sourceForBitmap = wrapped
        } else {
            // Strip row padding into our reusable tightly packed buffer.
            if (tightRgbaBuffer.size < totalBytes) {
                tightRgbaBuffer = ByteArray(totalBytes)
                tightByteBuffer = ByteBuffer.wrap(tightRgbaBuffer)
            }
            if (rowBuffer.size < rowStride) {
                rowBuffer = ByteArray(rowStride)
            }
            var dstOffset = 0
            for (row in 0 until height) {
                val srcRowStart = row * rowStride
                planeBuffer.position(srcRowStart)
                val remaining = minOf(rowStride, planeBuffer.remaining())
                planeBuffer.get(rowBuffer, 0, remaining)

                if (pixelStride == 4) {
                    System.arraycopy(rowBuffer, 0, tightRgbaBuffer, dstOffset, expectedRowBytes)
                } else {
                    for (col in 0 until width) {
                        val s = col * pixelStride
                        val d = dstOffset + col * 4
                        tightRgbaBuffer[d] = rowBuffer[s]
                        tightRgbaBuffer[d + 1] = rowBuffer[s + 1]
                        tightRgbaBuffer[d + 2] = rowBuffer[s + 2]
                        tightRgbaBuffer[d + 3] = rowBuffer[s + 3]
                    }
                }
                dstOffset += expectedRowBytes
            }
            luminance = LightingEstimator.estimateFromRgbaBytes(
                rgbaBytes = tightRgbaBuffer,
                pixelCount = width * height,
                sampleStride = 64
            )
            val wrapped = tightByteBuffer!!
            wrapped.position(0)
            wrapped.limit(totalBytes)
            sourceForBitmap = wrapped
        }

        destination.copyPixelsFromBuffer(sourceForBitmap)
        return luminance
    }

    private fun LightingEstimator.estimateFromArgbOrRgbaSample(
        rgbaBytes: ByteArray,
        pixelCount: Int
    ): Float = estimateFromRgbaBytes(rgbaBytes = rgbaBytes, pixelCount = pixelCount, sampleStride = 64)

    private fun ensureSourceBitmap(width: Int, height: Int): Bitmap {
        val current = sourceBitmap
        if (current != null && !current.isRecycled && current.width == width && current.height == height) {
            return current
        }
        current?.recycle()
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            sourceBitmap = it
        }
    }

    private fun ensureOutputBitmap(width: Int, height: Int): Bitmap {
        val current = outputBitmap
        if (current != null && !current.isRecycled && current.width == width && current.height == height) {
            return current
        }
        current?.recycle()
        outputCanvas = null
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            outputBitmap = it
        }
    }

    private fun ensureOutputCanvas(bitmap: Bitmap): Canvas {
        val current = outputCanvas
        if (current != null) return current
        return Canvas(bitmap).also { outputCanvas = it }
    }
}
