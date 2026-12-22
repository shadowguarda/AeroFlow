package com.aeroflow.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.AccentColor
import com.aeroflow.core.model.AeroThemeId
import com.aeroflow.core.model.AnimationIntensity
import com.aeroflow.core.model.CyberTelemetryVariant
import com.aeroflow.core.model.GlassQuality

enum class NavChromeStyle {
    FLOATING_PILL,
    LEFT_RAIL,
    CENTER_ACTION_PILL,
    HUD_HAIRLINE,
    PAPER_BAR
}

enum class CardStyle {
    GLASS,
    BOTANICAL_FROST,
    TELEMETRY_HUD,
    CLAY_SOFT,
    SOLAR_EDITORIAL,
    BENTO_RIM,
    BAUHAUS_INK
}

/**
 * Immutable design-token bundle controlling every surface, stroke, ambient layer,
 * navigation chrome, typography pairing, and spring preset for AeroFlow's 7+1 UI themes.
 */
@Immutable
data class AeroThemeTokens(
    val id: AeroThemeId,
    val cyberVariant: CyberTelemetryVariant,
    val isDark: Boolean,
    val navChromeStyle: NavChromeStyle,
    val cardStyle: CardStyle,
    val animationIntensity: AnimationIntensity,
    val glassQuality: GlassQuality,
    // Palette
    val background: Color,
    val backgroundAlt: Color,
    val surface: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val cardBorder: Color,
    val cardHighlightTop: Color,
    val onBackground: Color,
    val onSurface: Color,
    val subtleText: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val onAccent: Color,
    val pillBackground: Color,
    val pillActiveBg: Color,
    val pillActiveFg: Color,
    val navBarBg: Color,
    val navBarBorder: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    // Geometry & Strokes
    val cardCornerDp: Dp,
    val pillCornerDp: Dp,
    val strokeWidthDp: Dp,
    // Decorative hints (lightweight drawBehind only — zero stacked blurs)
    val showCornerTicks: Boolean = false,
    val showGridOverlay: Boolean = false,
    val showSolarOrb: Boolean = false,
    val showClayBevel: Boolean = false,
    val fontFamily: FontFamily = FontFamily.SansSerif,
    val monoMicroLabels: Boolean = false,
    // Spring motion preset
    val springDamping: Float = 0.78f,
    val springStiffness: Float = 420f
)

fun resolveAeroThemeTokens(
    themeId: AeroThemeId,
    cyberVariant: CyberTelemetryVariant = CyberTelemetryVariant.DARK_HOLO,
    accentOverride: AccentColor = AccentColor.CYAN,
    accentOverrideEnabled: Boolean = false,
    animationIntensity: AnimationIntensity = AnimationIntensity.FULL,
    glassQuality: GlassQuality = GlassQuality.PERFORMANCE
): AeroThemeTokens {
    val rich = glassQuality == GlassQuality.RICH
    val base = when (themeId) {
        AeroThemeId.BOTANICAL_GLASS -> AeroThemeTokens(
            id = themeId,
            cyberVariant = cyberVariant,
            isDark = false,
            navChromeStyle = NavChromeStyle.FLOATING_PILL,
            cardStyle = CardStyle.BOTANICAL_FROST,
            animationIntensity = animationIntensity,
            glassQuality = glassQuality,
            background = Color(0xFFE8E6E1),
            backgroundAlt = Color(0xFF9EB08E),
            surface = Color(0xFFECEAE4),
            cardTop = if (rich) Color(0xCCF3F2EC) else Color(0xEDF0EFE8),
            cardBottom = if (rich) Color(0xC85B7349) else Color(0xE8D8DFD0),
            cardBorder = Color(0x52FFFFFF),
            cardHighlightTop = Color(0xB8FFFFFF),
            onBackground = Color(0xFF1A2216),
            onSurface = Color(0xFF161D12),
            subtleText = Color(0xFF4A5842),
            primaryAccent = Color(0xFF2D4722),
            secondaryAccent = Color(0xFF6B8E55),
            onAccent = Color(0xFFFFFFFF),
            pillBackground = Color(0x22161D12),
            pillActiveBg = Color(0xFF111111),
            pillActiveFg = Color(0xFFFFFFFF),
            navBarBg = Color(0xEBEEECE6),
            navBarBorder = Color(0x66FFFFFF),
            success = Color(0xFF2E6B30),
            warning = Color(0xFFB4690E),
            danger = Color(0xFFC23934),
            cardCornerDp = 24.dp,
            pillCornerDp = 28.dp,
            strokeWidthDp = 1.dp,
            springDamping = 0.82f,
            springStiffness = 380f
        )

        AeroThemeId.CYBER_TELEMETRY -> when (cyberVariant) {
            CyberTelemetryVariant.WHITE_BLUEPRINT -> AeroThemeTokens(
                id = themeId,
                cyberVariant = cyberVariant,
                isDark = false,
                navChromeStyle = NavChromeStyle.HUD_HAIRLINE,
                cardStyle = CardStyle.TELEMETRY_HUD,
                animationIntensity = animationIntensity,
                glassQuality = glassQuality,
                background = Color(0xFFF9FAF8),
                backgroundAlt = Color(0xFFECEDE9),
                surface = Color(0xFFFFFFFF),
                cardTop = Color(0xF8FFFFFF),
                cardBottom = Color(0xF2F4F5F2),
                cardBorder = Color(0xFF111111),
                cardHighlightTop = Color(0xFF111111),
                onBackground = Color(0xFF111111),
                onSurface = Color(0xFF111111),
                subtleText = Color(0xFF525252),
                primaryAccent = Color(0xFF111111),
                secondaryAccent = Color(0xFFE04428),
                onAccent = Color(0xFFFFFFFF),
                pillBackground = Color(0x12111111),
                pillActiveBg = Color(0xFF111111),
                pillActiveFg = Color(0xFFFFFFFF),
                navBarBg = Color(0xF7FFFFFF),
                navBarBorder = Color(0xFF111111),
                success = Color(0xFF15803D),
                warning = Color(0xFFD97706),
                danger = Color(0xFFDC2626),
                cardCornerDp = 6.dp,
                pillCornerDp = 8.dp,
                strokeWidthDp = 1.dp,
                showCornerTicks = true,
                showGridOverlay = true,
                fontFamily = FontFamily.Monospace,
                monoMicroLabels = true,
                springDamping = 0.90f,
                springStiffness = 620f
            )
            CyberTelemetryVariant.COBALT_GRID -> AeroThemeTokens(
                id = themeId,
                cyberVariant = cyberVariant,
                isDark = false,
                navChromeStyle = NavChromeStyle.HUD_HAIRLINE,
                cardStyle = CardStyle.TELEMETRY_HUD,
                animationIntensity = animationIntensity,
                glassQuality = glassQuality,
                background = Color(0xFFF7FAFF),
                backgroundAlt = Color(0xFFEBF2FF),
                surface = Color(0xFFFFFFFF),
                cardTop = Color(0xF8FFFFFF),
                cardBottom = Color(0xF0F1F6FF),
                cardBorder = Color(0xFF1D4ED8),
                cardHighlightTop = Color(0xFF1D4ED8),
                onBackground = Color(0xFF0F2557),
                onSurface = Color(0xFF0F2557),
                subtleText = Color(0xFF3B5CA8),
                primaryAccent = Color(0xFF1D4ED8),
                secondaryAccent = Color(0xFF0EA5E9),
                onAccent = Color(0xFFFFFFFF),
                pillBackground = Color(0x161D4ED8),
                pillActiveBg = Color(0xFF1D4ED8),
                pillActiveFg = Color(0xFFFFFFFF),
                navBarBg = Color(0xF7F7FAFF),
                navBarBorder = Color(0xFF1D4ED8),
                success = Color(0xFF047857),
                warning = Color(0xFFB45309),
                danger = Color(0xFFBE123C),
                cardCornerDp = 6.dp,
                pillCornerDp = 8.dp,
                strokeWidthDp = 1.dp,
                showCornerTicks = true,
                showGridOverlay = true,
                fontFamily = FontFamily.Monospace,
                monoMicroLabels = true,
                springDamping = 0.90f,
                springStiffness = 620f
            )
            CyberTelemetryVariant.DARK_HOLO -> AeroThemeTokens(
                id = themeId,
                cyberVariant = cyberVariant,
                isDark = true,
                navChromeStyle = NavChromeStyle.HUD_HAIRLINE,
                cardStyle = CardStyle.TELEMETRY_HUD,
                animationIntensity = animationIntensity,
                glassQuality = glassQuality,
                background = Color(0xFF050608),
                backgroundAlt = Color(0xFF0B0E12),
                surface = Color(0xFF0A0C10),
                cardTop = Color(0xE60D1117),
                cardBottom = Color(0xEB07090C),
                cardBorder = Color(0x4AD4F5E6),
                cardHighlightTop = Color(0xFFD4F5E6),
                onBackground = Color(0xFFF2FBF7),
                onSurface = Color(0xFFF2FBF7),
                subtleText = Color(0xFF8AA89C),
                primaryAccent = Color(0xFFD4F5E6),
                secondaryAccent = Color(0xFFC4B5FD),
                onAccent = Color(0xFF050608),
                pillBackground = Color(0x18D4F5E6),
                pillActiveBg = Color(0xFFD4F5E6),
                pillActiveFg = Color(0xFF050608),
                navBarBg = Color(0xF007090C),
                navBarBorder = Color(0x52D4F5E6),
                success = Color(0xFF34D399),
                warning = Color(0xFFFBBF24),
                danger = Color(0xFFFB7185),
                cardCornerDp = 6.dp,
                pillCornerDp = 8.dp,
                strokeWidthDp = 1.dp,
                showCornerTicks = true,
                showGridOverlay = true,
                fontFamily = FontFamily.Monospace,
                monoMicroLabels = true,
                springDamping = 0.88f,
                springStiffness = 580f
            )
        }

        AeroThemeId.OBSIDIAN_RAIL -> AeroThemeTokens(
            id = themeId,
            cyberVariant = cyberVariant,
            isDark = true,
            navChromeStyle = NavChromeStyle.LEFT_RAIL,
            cardStyle = CardStyle.GLASS,
            animationIntensity = animationIntensity,
            glassQuality = glassQuality,
            background = Color(0xFF000000),
            backgroundAlt = Color(0xFF7B9399),
            surface = Color(0xFF1E2629),
            cardTop = if (rich) Color(0xB82D3B40) else Color(0xDE222D31),
            cardBottom = if (rich) Color(0xC41A2326) else Color(0xE8161E21),
            cardBorder = Color(0x38FFFFFF),
            cardHighlightTop = Color(0x66FFFFFF),
            onBackground = Color(0xFFF6F9FA),
            onSurface = Color(0xFFF6F9FA),
            subtleText = Color(0xFFB5C7CC),
            primaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFF9ED2DE),
            onAccent = Color(0xFF0B0E10),
            pillBackground = Color(0x1EFFFFFF),
            pillActiveBg = Color(0xFFFFFFFF),
            pillActiveFg = Color(0xFF000000),
            navBarBg = Color(0xFF000000),
            navBarBorder = Color(0x22FFFFFF),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFFB7185),
            cardCornerDp = 20.dp,
            pillCornerDp = 24.dp,
            strokeWidthDp = 1.dp,
            springDamping = 0.78f,
            springStiffness = 460f
        )

        AeroThemeId.TACTILE_CLAY -> AeroThemeTokens(
            id = themeId,
            cyberVariant = cyberVariant,
            isDark = false,
            navChromeStyle = NavChromeStyle.FLOATING_PILL,
            cardStyle = CardStyle.CLAY_SOFT,
            animationIntensity = animationIntensity,
            glassQuality = glassQuality,
            background = Color(0xFFC9D4D1),
            backgroundAlt = Color(0xFFDAE2DF),
            surface = Color(0xFFE9E6DD),
            cardTop = Color(0xFFF4F1E8),
            cardBottom = Color(0xFFE0DDD3),
            cardBorder = Color(0x99FFFFFF),
            cardHighlightTop = Color(0xEEFFFFFF),
            onBackground = Color(0xFF2B3533),
            onSurface = Color(0xFF2B3533),
            subtleText = Color(0xFF60706D),
            primaryAccent = Color(0xFFC87D4B),
            secondaryAccent = Color(0xFF6D918A),
            onAccent = Color(0xFFFFFFFF),
            pillBackground = Color(0x182B3533),
            pillActiveBg = Color(0xFFDA9865),
            pillActiveFg = Color(0xFFFFFFFF),
            navBarBg = Color(0xF0EEECE3),
            navBarBorder = Color(0xAAFFFFFF),
            success = Color(0xFF3D7A63),
            warning = Color(0xFFC87D4B),
            danger = Color(0xFFB84A42),
            cardCornerDp = 24.dp,
            pillCornerDp = 28.dp,
            strokeWidthDp = 1.5.dp,
            showClayBevel = true,
            springDamping = 0.68f,
            springStiffness = 340f
        )

        AeroThemeId.SOLAR_MINIMAL -> AeroThemeTokens(
            id = themeId,
            cyberVariant = cyberVariant,
            isDark = false,
            navChromeStyle = NavChromeStyle.FLOATING_PILL,
            cardStyle = CardStyle.SOLAR_EDITORIAL,
            animationIntensity = animationIntensity,
            glassQuality = glassQuality,
            background = Color(0xFFF3ECE4),
            backgroundAlt = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            cardTop = Color(0xFFFFFFFF),
            cardBottom = Color(0xFFF7F2EC),
            cardBorder = Color(0x18171717),
            cardHighlightTop = Color(0xCCFFFFFF),
            onBackground = Color(0xFF171717),
            onSurface = Color(0xFF171717),
            subtleText = Color(0xFF6E675F),
            primaryAccent = Color(0xFF171717),
            secondaryAccent = Color(0xFFFF7A21),
            onAccent = Color(0xFFFFFFFF),
            pillBackground = Color(0x12171717),
            pillActiveBg = Color(0xFF171717),
            pillActiveFg = Color(0xFFFFFFFF),
            navBarBg = Color(0xF5FFFFFF),
            navBarBorder = Color(0x1F171717),
            success = Color(0xFF15803D),
            warning = Color(0xFFEA580C),
            danger = Color(0xFFDC2626),
            cardCornerDp = 26.dp,
            pillCornerDp = 30.dp,
            strokeWidthDp = 1.dp,
            showSolarOrb = true,
            springDamping = 0.80f,
            springStiffness = 440f
        )

        AeroThemeId.FROSTED_BENTO -> AeroThemeTokens(
            id = themeId,
            cyberVariant = cyberVariant,
            isDark = false,
            navChromeStyle = NavChromeStyle.CENTER_ACTION_PILL,
            cardStyle = CardStyle.BENTO_RIM,
            animationIntensity = animationIntensity,
            glassQuality = glassQuality,
            background = Color(0xFFEFEAE2),
            backgroundAlt = Color(0xFFD5CCC0),
            surface = Color(0xFFF5F1EB),
            cardTop = if (rich) Color(0xCCFFFFFF) else Color(0xEDF8F5EF),
            cardBottom = if (rich) Color(0xB8E6DFD4) else Color(0xE8EAE3D8),
            cardBorder = Color(0x88FFFFFF),
            cardHighlightTop = Color(0xEEFFFFFF),
            onBackground = Color(0xFF2D2B26),
            onSurface = Color(0xFF2D2B26),
            subtleText = Color(0xFF6D675D),
            primaryAccent = Color(0xFF4C4A40),
            secondaryAccent = Color(0xFF8C8170),
            onAccent = Color(0xFFFFFFFF),
            pillBackground = Color(0x184C4A40),
            pillActiveBg = Color(0xFF4C4A40),
            pillActiveFg = Color(0xFFFFFFFF),
            navBarBg = Color(0xECF4F0E9),
            navBarBorder = Color(0xAAFFFFFF),
            success = Color(0xFF3E6E4E),
            warning = Color(0xFFB5722B),
            danger = Color(0xFFB0413E),
            cardCornerDp = 24.dp,
            pillCornerDp = 30.dp,
            strokeWidthDp = 1.dp,
            springDamping = 0.78f,
            springStiffness = 400f
        )

        AeroThemeId.BAUHAUS_PAPER -> AeroThemeTokens(
            id = themeId,
            cyberVariant = cyberVariant,
            isDark = false,
            navChromeStyle = NavChromeStyle.PAPER_BAR,
            cardStyle = CardStyle.BAUHAUS_INK,
            animationIntensity = animationIntensity,
            glassQuality = glassQuality,
            background = Color(0xFFF6F4EE),
            backgroundAlt = Color(0xFFE6E1D7),
            surface = Color(0xFFF6F4EE),
            cardTop = Color(0xFFFAF8F3),
            cardBottom = Color(0xFFF0EDE4),
            cardBorder = Color(0xFF111111),
            cardHighlightTop = Color(0xFF111111),
            onBackground = Color(0xFF111111),
            onSurface = Color(0xFF111111),
            subtleText = Color(0xFF55524B),
            primaryAccent = Color(0xFF111111),
            secondaryAccent = Color(0xFF777777),
            onAccent = Color(0xFFF6F4EE),
            pillBackground = Color(0xFFE6E1D7),
            pillActiveBg = Color(0xFF111111),
            pillActiveFg = Color(0xFFF6F4EE),
            navBarBg = Color(0xFFF6F4EE),
            navBarBorder = Color(0xFF111111),
            success = Color(0xFF1E5631),
            warning = Color(0xFF9A5B13),
            danger = Color(0xFF9E1B1B),
            cardCornerDp = 14.dp,
            pillCornerDp = 18.dp,
            strokeWidthDp = 1.25.dp,
            springDamping = 0.92f,
            springStiffness = 560f
        )

        AeroThemeId.AMOLED_GLASS -> AeroThemeTokens(
            id = themeId,
            cyberVariant = cyberVariant,
            isDark = true,
            navChromeStyle = NavChromeStyle.FLOATING_PILL,
            cardStyle = CardStyle.GLASS,
            animationIntensity = animationIntensity,
            glassQuality = glassQuality,
            background = Color(0xFF000000),
            backgroundAlt = Color(0xFF06070C),
            surface = Color(0xFF06070C),
            cardTop = if (rich) Color(0xCC151826) else Color(0xEC131520),
            cardBottom = if (rich) Color(0xD6080910) else Color(0xEE08090F),
            cardBorder = Color(0x22FFFFFF),
            cardHighlightTop = Color(0x4DFFFFFF),
            onBackground = Color(0xFFF7F7FA),
            onSurface = Color(0xFFF7F7FA),
            subtleText = Color(0xFFA2ABC0),
            primaryAccent = Color(0xFF38BDF8),
            secondaryAccent = Color(0xFF8B5CF6),
            onAccent = Color(0xFF001419),
            pillBackground = Color(0x1AFFFFFF),
            pillActiveBg = Color(0x3838BDF8),
            pillActiveFg = Color(0xFFFFFFFF),
            navBarBg = Color(0xEB0B0B12),
            navBarBorder = Color(0x2EFFFFFF),
            success = Color(0xFF10B981),
            warning = Color(0xFFF59E0B),
            danger = Color(0xFFF43F5E),
            cardCornerDp = 22.dp,
            pillCornerDp = 28.dp,
            strokeWidthDp = 1.dp,
            springDamping = 0.78f,
            springStiffness = 440f
        )
    }

    return if (accentOverrideEnabled) {
        val overrideColor = Color(accentOverride.hex)
        base.copy(primaryAccent = overrideColor)
    } else {
        base
    }
}

val LocalAeroThemeTokens = staticCompositionLocalOf {
    resolveAeroThemeTokens(AeroThemeId.AMOLED_GLASS)
}

/**
 * Lightweight GPU-friendly backdrop renderer using [drawBehind] gradients and vector geometry.
 * Zero stacked real-time blurs — keeps mid-range devices (e.g., Helio G85 / 4 GB RAM) smooth.
 */
fun Modifier.aeroThemeBackdrop(tokens: AeroThemeTokens): Modifier = drawBehind {
    if (size.width <= 1f || size.height <= 1f) return@drawBehind
    when (tokens.id) {
        AeroThemeId.BOTANICAL_GLASS -> {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFECEAE4), Color(0xFFCAD4BF), Color(0xFF566E43))
                )
            )
        }
        AeroThemeId.CYBER_TELEMETRY -> {
            drawRect(color = tokens.background)
            if (tokens.showGridOverlay) {
                val step = 28.dp.toPx().coerceAtLeast(16f)
                val gridColor = tokens.cardBorder.copy(alpha = if (tokens.isDark) 0.14f else 0.10f)
                var x = step
                while (x < size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = step
                while (y < size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
            }
        }
        AeroThemeId.OBSIDIAN_RAIL -> {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF9EB4BA), Color(0xFF738B92), Color(0xFF54686F))
                )
            )
        }
        AeroThemeId.TACTILE_CLAY -> {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFDCE4E1), Color(0xFFC5D0CD))
                )
            )
        }
        AeroThemeId.SOLAR_MINIMAL -> {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFF6EFE7), Color(0xFFEDE3D8))
                )
            )
            if (tokens.showSolarOrb) {
                val orbCenter = Offset(size.width * 0.78f, size.height * 0.22f)
                val orbRadius = (size.minDimension * 0.56f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xAAFF7A21),
                            Color(0x44FF9647),
                            Color.Transparent
                        ),
                        center = orbCenter,
                        radius = orbRadius
                    ),
                    radius = orbRadius,
                    center = orbCenter
                )
            }
        }
        AeroThemeId.FROSTED_BENTO -> {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFF5F1EB), Color(0xFFE5DDD1), Color(0xFFD4CBBF)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )
        }
        AeroThemeId.BAUHAUS_PAPER -> {
            drawRect(color = Color(0xFFF6F4EE))
        }
        AeroThemeId.AMOLED_GLASS -> {
            drawRect(color = Color(0xFF000000))
        }
    }
}

/**
 * Draws lightweight L-shaped corner registration ticks for [AeroThemeId.CYBER_TELEMETRY].
 */
fun Modifier.hudCornerTicks(tokens: AeroThemeTokens): Modifier = if (!tokens.showCornerTicks) {
    this
} else {
    drawBehind {
        if (size.width <= 4f || size.height <= 4f) return@drawBehind
        val len = 10.dp.toPx()
        val sw = 1.6.dp.toPx()
        val c = tokens.primaryAccent.copy(alpha = 0.78f)
        val w = size.width
        val h = size.height
        // Top-left
        drawLine(c, Offset(0f, 0f), Offset(len, 0f), sw)
        drawLine(c, Offset(0f, 0f), Offset(0f, len), sw)
        // Top-right
        drawLine(c, Offset(w, 0f), Offset(w - len, 0f), sw)
        drawLine(c, Offset(w, 0f), Offset(w, len), sw)
        // Bottom-left
        drawLine(c, Offset(0f, h), Offset(len, h), sw)
        drawLine(c, Offset(0f, h), Offset(0f, h - len), sw)
        // Bottom-right
        drawLine(c, Offset(w, h), Offset(w - len, h), sw)
        drawLine(c, Offset(w, h), Offset(w, h - len), sw)
    }
}

@Suppress("unused")
private fun Size.minSide(): Float = minOf(width, height)
