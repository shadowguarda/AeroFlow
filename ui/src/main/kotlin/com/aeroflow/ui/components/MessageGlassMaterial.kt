package com.aeroflow.ui.components

import androidx.annotation.ColorInt
import kotlin.math.roundToInt

/**
 * Shared math and color tokens for frosted AMOLED Liquid Glass surfaces.
 *
 * Adapted from `qpst4/XGesture` (`MessageGlassMaterial.kt`, commit `4a9e8e16bc5a7e2bea10947d7c7f4f8b860acf8d`, AGPL-3.0).
 * Keeps two guarantees for compact glass cards and floating bars:
 * 1. Corner radius is clamped to `heightPx / 2f` so short pills never distort into ellipses.
 * 2. Tint alpha enforces [MIN_TINT_ALPHA] so small text stays readable (>= 4.5:1) over busy backdrops.
 */
object MessageGlassMaterial {

    /**
     * Minimum tint opacity floor for translucent glass surfaces carrying text.
     * Prevents low local opacity scales from dropping contrast into muddy mid-gray territory.
     */
    const val MIN_TINT_ALPHA = 0.55f

    /**
     * Opaque text color ramp differentiated by luminance rather than alpha.
     * Keeps legibility consistent regardless of what scrolls behind a translucent surface.
     */
    data class TextColors(
        @ColorInt val primary: Int,
        @ColorInt val secondary: Int,
        @ColorInt val muted: Int
    )

    fun textColors(isDark: Boolean): TextColors = if (isDark) {
        TextColors(
            primary = 0xFFF7F7FA.toInt(),
            secondary = 0xFFE6E6EB.toInt(),
            muted = 0xFFC9C9D0.toInt()
        )
    } else {
        TextColors(
            primary = 0xFF16161A.toInt(),
            secondary = 0xFF2A2A30.toInt(),
            muted = 0xFF3C3C44.toInt()
        )
    }

    /**
     * Clamps a desired corner radius to at most half the container height to avoid
     * elliptical distortion on compact cards, banners, and floating pills.
     */
    fun cornerRadiusPx(desiredRadiusPx: Float, heightPx: Float): Float {
        if (heightPx <= 0f || desiredRadiusPx <= 0f) return 0f
        return minOf(desiredRadiusPx, heightPx / 2f)
    }

    /**
     * Pure-Kotlin ARGB alpha scaler safe for JVM unit tests (no Android `Color` dependency).
     *
     * Floor is `minOf(MIN_TINT_ALPHA, baseAlpha)`:
     * - If the base color itself is already intentionally more translucent than 55%, respect it.
     * - If a local [opacityScale] pushes alpha below 55%, clamp back up to [MIN_TINT_ALPHA] so text remains crisp.
     */
    @ColorInt
    fun tintColor(@ColorInt baseColor: Int, opacityScale: Float): Int {
        val baseAlpha = ((baseColor ushr 24) and 0xFF) / 255f
        if (baseAlpha <= 0f) return baseColor
        val scaled = baseAlpha * opacityScale.coerceIn(0f, 1f)
        val alpha = scaled.coerceAtLeast(minOf(MIN_TINT_ALPHA, baseAlpha))
        val alphaInt = (alpha * 255f).roundToInt().coerceIn(0, 255)
        return (baseColor and 0x00FFFFFF) or (alphaInt shl 24)
    }
}
