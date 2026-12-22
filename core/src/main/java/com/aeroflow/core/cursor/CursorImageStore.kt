package com.aeroflow.core.cursor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/** Keeps the user's custom cursor image as a small private PNG. */
object CursorImageStore {
    private const val FILE_NAME = "custom_cursor.png"
    private const val MAX_EDGE_PX = 128

    fun load(context: Context): Bitmap? {
        val file = File(context.filesDir, FILE_NAME)
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }

    /** Downsamples and stores the picked image. Returns false if it cannot be decoded. */
    fun save(context: Context, uri: Uri): Boolean {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE_PX * 2) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)
                ?.use { BitmapFactory.decodeStream(it, null, options) } ?: return@runCatching false
            val scale = minOf(1f, MAX_EDGE_PX.toFloat() / maxOf(decoded.width, decoded.height))
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
            File(context.filesDir, FILE_NAME).outputStream().use {
                scaled.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }.getOrDefault(false)
    }
}
