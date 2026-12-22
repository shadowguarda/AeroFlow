package com.aeroflow.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aeroflow.core.model.AccentColor
import com.aeroflow.core.model.ThemeMode

@Immutable
data class AeroGlassTokens(
    val isDark: Boolean,
    val background: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val cardBorder: Color,
    val cardHighlightTop: Color,
    val accentBorder: Color,
    val ambientPurple: Color,
    val ambientBlue: Color,
    val subtleText: Color,
    val pillBackground: Color,
    val floatingBarBackground: Color,
    val optionalBlurEnabled: Boolean,
    val success: Color,
    val warning: Color,
    val danger: Color
)

val LocalAeroGlass = staticCompositionLocalOf {
    AeroGlassTokens(
        isDark = true,
        background = Color(0xFF000000),
        cardTop = Color(0xEC131520),
        cardBottom = Color(0xEE08090F),
        cardBorder = Color(0x1FFFFFFF),
        cardHighlightTop = Color(0x4DFFFFFF),
        accentBorder = Color(0x9938BDF8),
        ambientPurple = Color(0xFF8B5CF6),
        ambientBlue = Color(0xFF38BDF8),
        subtleText = Color(0xFFA2ABC0),
        pillBackground = Color(0x1AFFFFFF),
        floatingBarBackground = Color(0xE60B0B12),
        optionalBlurEnabled = false,
        success = Color(0xFF10B981),
        warning = Color(0xFFF59E0B),
        danger = Color(0xFFF43F5E)
    )
}

private val AeroTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.35).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFamily = FontFamily.SansSerif
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontFamily = FontFamily.Monospace
    )
)

@Composable
fun AeroFlowTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentColor: AccentColor = AccentColor.CYAN,
    optionalBlurEnabled: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
        else -> true
    }

    val (colorScheme, glassTokens) = remember(themeMode, accentColor, optionalBlurEnabled, isDark) {
        val accent = Color(accentColor.hex)
        val palette = when (themeMode) {
            ThemeMode.MIDNIGHT_OCEAN -> ThemePalette(
                bg = Color(0xFF030816),
                surface = Color(0xFF071127),
                cardTop = Color(if (optionalBlurEnabled) 0xCC0D1D3B else 0xEC0C1A34),
                cardBottom = Color(if (optionalBlurEnabled) 0xD6050C1F else 0xEE060D1E),
                ambientA = Color(0xFF38BDF8),
                ambientB = Color(0xFF2DD4BF),
                border = Color(0x2838BDF8),
                highlight = Color(0x557DD3FC),
                subtle = Color(0xFF93B4D4)
            )
            ThemeMode.CYBERPUNK_NEON -> ThemePalette(
                bg = Color(0xFF04000A),
                surface = Color(0xFF0D0418),
                cardTop = Color(if (optionalBlurEnabled) 0xCC1B082D else 0xEC160726),
                cardBottom = Color(if (optionalBlurEnabled) 0xD60A0214 else 0xEE0B0215),
                ambientA = Color(0xFFEC4899),
                ambientB = Color(0xFF22D3EE),
                border = Color(0x30EC4899),
                highlight = Color(0x6622D3EE),
                subtle = Color(0xFFC4A7D7)
            )
            ThemeMode.OBSIDIAN_ROSE -> ThemePalette(
                bg = Color(0xFF0A0609),
                surface = Color(0xFF140C12),
                cardTop = Color(if (optionalBlurEnabled) 0xCC21131D else 0xEC1C1018),
                cardBottom = Color(if (optionalBlurEnabled) 0xD60E080C else 0xEE0F080C),
                ambientA = Color(0xFFFB7185),
                ambientB = Color(0xFFA78BFA),
                border = Color(0x26FB7185),
                highlight = Color(0x4DFDA4AF),
                subtle = Color(0xFFC2ABB6)
            )
            ThemeMode.EMERALD_FOREST -> ThemePalette(
                bg = Color(0xFF040D0A),
                surface = Color(0xFF081812),
                cardTop = Color(if (optionalBlurEnabled) 0xCC0D241B else 0xEC0B2018),
                cardBottom = Color(if (optionalBlurEnabled) 0xD605120D else 0xEE05110C),
                ambientA = Color(0xFF10B981),
                ambientB = Color(0xFF34D399),
                border = Color(0x2610B981),
                highlight = Color(0x4D6EE7B7),
                subtle = Color(0xFF9ABFB0)
            )
            ThemeMode.SOLAR_DUSK -> ThemePalette(
                bg = Color(0xFF0D0704),
                surface = Color(0xFF180E08),
                cardTop = Color(if (optionalBlurEnabled) 0xCC26160B else 0xEC21130A),
                cardBottom = Color(if (optionalBlurEnabled) 0xD6120904 else 0xEE120A05),
                ambientA = Color(0xFFF59E0B),
                ambientB = Color(0xFFFB923C),
                border = Color(0x28F59E0B),
                highlight = Color(0x4DFCD34D),
                subtle = Color(0xFFC7B29B)
            )
            else -> ThemePalette(
                bg = Color(0xFF000000),
                surface = Color(0xFF06070C),
                cardTop = Color(if (optionalBlurEnabled) 0xCC151826 else 0xEC131520),
                cardBottom = Color(if (optionalBlurEnabled) 0xD6080910 else 0xEE08090F),
                ambientA = Color(0xFF8B5CF6),
                ambientB = Color(0xFF38BDF8),
                border = Color(0x20FFFFFF),
                highlight = Color(0x4DFFFFFF),
                subtle = Color(0xFFA2ABC0)
            )
        }

        val scheme = if (isDark) {
            darkColorScheme(
                primary = accent,
                onPrimary = Color(0xFF001419),
                primaryContainer = accent.copy(alpha = 0.22f),
                onPrimaryContainer = Color.White,
                secondary = palette.ambientA,
                onSecondary = Color.White,
                tertiary = palette.ambientB,
                onTertiary = Color(0xFF001419),
                background = palette.bg,
                onBackground = Color(0xFFF7F7FA),
                surface = palette.surface,
                onSurface = Color(0xFFF7F7FA),
                surfaceVariant = palette.cardTop,
                onSurfaceVariant = palette.subtle,
                outline = palette.border,
                error = Color(0xFFF43F5E),
                onError = Color.White
            )
        } else {
            lightColorScheme(
                primary = accent,
                onPrimary = Color.White,
                primaryContainer = accent.copy(alpha = 0.14f),
                onPrimaryContainer = Color(0xFF0B1220),
                secondary = Color(0xFF7C3AED),
                onSecondary = Color.White,
                tertiary = Color(0xFF0284C7),
                onTertiary = Color.White,
                background = Color(0xFFF2F4F8),
                onBackground = Color(0xFF0F172A),
                surface = Color(0xFFFFFFFF),
                onSurface = Color(0xFF0F172A),
                surfaceVariant = Color(0xFFE7ECF3),
                onSurfaceVariant = Color(0xFF334155),
                outline = Color(0x1F0F172A),
                error = Color(0xFFE11D48),
                onError = Color.White
            )
        }

        val tokens = if (isDark) {
            AeroGlassTokens(
                isDark = true,
                background = palette.bg,
                cardTop = palette.cardTop,
                cardBottom = palette.cardBottom,
                cardBorder = palette.border,
                cardHighlightTop = palette.highlight,
                accentBorder = palette.ambientB.copy(alpha = 0.62f),
                ambientPurple = palette.ambientA,
                ambientBlue = palette.ambientB,
                subtleText = palette.subtle,
                pillBackground = Color(0x1AFFFFFF),
                floatingBarBackground = palette.surface.copy(alpha = 0.92f),
                optionalBlurEnabled = optionalBlurEnabled,
                success = Color(0xFF10B981),
                warning = Color(0xFFF59E0B),
                danger = Color(0xFFF43F5E)
            )
        } else {
            AeroGlassTokens(
                isDark = false,
                background = Color(0xFFF2F4F8),
                cardTop = Color(if (optionalBlurEnabled) 0xE6FFFFFF else 0xF7FFFFFF),
                cardBottom = Color(if (optionalBlurEnabled) 0xDDF2F6FC else 0xECF4F7FC),
                cardBorder = Color(0x1A0F172A),
                cardHighlightTop = Color(0x88FFFFFF),
                accentBorder = Color(0xFF7C3AED).copy(alpha = 0.45f),
                ambientPurple = Color(0xFF7C3AED),
                ambientBlue = Color(0xFF0284C7),
                subtleText = Color(0xFF475569),
                pillBackground = Color(0x100F172A),
                floatingBarBackground = Color(0xEBFFFFFF),
                optionalBlurEnabled = optionalBlurEnabled,
                success = Color(0xFF059669),
                warning = Color(0xFFD97706),
                danger = Color(0xFFE11D48)
            )
        }
        scheme to tokens
    }

    CompositionLocalProvider(LocalAeroGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AeroTypography,
            content = content
        )
    }
}

private data class ThemePalette(
    val bg: Color,
    val surface: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val ambientA: Color,
    val ambientB: Color,
    val border: Color,
    val highlight: Color,
    val subtle: Color
)
