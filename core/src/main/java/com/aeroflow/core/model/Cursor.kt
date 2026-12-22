package com.aeroflow.core.model

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class CursorStyle(val displayName: String) {
    ARROW("Classic Mouse Arrow"),
    COMET("Aero Comet"),
    GLASS("Glass Pointer"),
    DOT("Minimal Dot"),
    CROSSHAIR("Precision Crosshair"),
    RING("Ring"),
    NEON("Neon Ring"),
    CUSTOM("Custom Cursor")
}

/**
 * Persisted pointer appearance and motion. Cursor size stays in [OverlayConfig.cursorSizeDp].
 * A null [colorArgb] follows the app accent color. [autoHideMs] of 0 never hides.
 */
@Serializable
data class CursorConfig(
    val style: CursorStyle = CursorStyle.ARROW,
    val colorArgb: Long? = null,
    val opacity: Float = 0.92f,
    val movementSpeed: Float = 1.5f,
    val sensitivity: Float = 1.0f,
    val trailEnabled: Boolean = false,
    val glowEnabled: Boolean = true,
    val clickAnimationEnabled: Boolean = true,
    val autoHideMs: Long = 5000L,
    val customImageRevision: Long = 0L
) {
    /** Clamps values that may come from an edited backup file. */
    fun sanitized(): CursorConfig = copy(
        opacity = opacity.finiteOr(0.92f).coerceIn(MIN_OPACITY, 1f),
        movementSpeed = movementSpeed.finiteOr(1.5f).coerceIn(MIN_SPEED, MAX_SPEED),
        sensitivity = sensitivity.finiteOr(1f).coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY),
        autoHideMs = autoHideMs.coerceIn(0L, MAX_AUTO_HIDE_MS)
    )

    private fun Float.finiteOr(fallback: Float) = if (isNaN() || isInfinite()) fallback else this

    companion object {
        const val MIN_OPACITY = 0.2f
        const val MIN_SPEED = 0.5f
        const val MAX_SPEED = 3.0f
        const val MIN_SENSITIVITY = 0.5f
        const val MAX_SENSITIVITY = 2.0f
        const val MAX_AUTO_HIDE_MS = 15_000L
    }
}

/** HSV to opaque ARGB (hue 0..360, saturation and value 0..1). */
fun hsvToArgb(hue: Float, saturation: Float, value: Float): Long {
    val h = ((hue % 360f) + 360f) % 360f / 60f
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs(h % 2f - 1f))
    val (r, g, b) = when (h.toInt()) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = v - c
    fun channel(f: Float): Long = ((f + m) * 255f + 0.5f).toLong().coerceIn(0L, 255L)
    return 0xFF000000L or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}
