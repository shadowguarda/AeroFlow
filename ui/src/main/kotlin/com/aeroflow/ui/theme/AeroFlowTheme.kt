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
    uiThemeId: com.aeroflow.core.model.AeroThemeId = com.aeroflow.core.model.AeroThemeId.AMOLED_GLASS,
    cyberVariant: com.aeroflow.core.model.CyberTelemetryVariant = com.aeroflow.core.model.CyberTelemetryVariant.DARK_HOLO,
    animationIntensity: com.aeroflow.core.model.AnimationIntensity = com.aeroflow.core.model.AnimationIntensity.FULL,
    glassQuality: com.aeroflow.core.model.GlassQuality = com.aeroflow.core.model.GlassQuality.PERFORMANCE,
    accentOverrideEnabled: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useSevenTheme = uiThemeId != com.aeroflow.core.model.AeroThemeId.AMOLED_GLASS

    val (resolvedTokens, colorScheme, glassTokens) = remember(
        themeMode, accentColor, optionalBlurEnabled, systemDark,
        uiThemeId, cyberVariant, animationIntensity, glassQuality, accentOverrideEnabled
    ) {
        val tokens = if (useSevenTheme) {
            resolveAeroThemeTokens(
                themeId = uiThemeId,
                cyberVariant = cyberVariant,
                accentOverride = accentColor,
                accentOverrideEnabled = accentOverrideEnabled,
                animationIntensity = animationIntensity,
                glassQuality = glassQuality
            )
        } else {
            val isDark = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
                else -> true
            }
            val legacyBase = resolveAeroThemeTokens(
                themeId = if (isDark) com.aeroflow.core.model.AeroThemeId.AMOLED_GLASS else com.aeroflow.core.model.AeroThemeId.BAUHAUS_PAPER,
                cyberVariant = cyberVariant,
                accentOverride = accentColor,
                accentOverrideEnabled = true,
                animationIntensity = animationIntensity,
                glassQuality = if (optionalBlurEnabled) com.aeroflow.core.model.GlassQuality.RICH else glassQuality
            )
            when (themeMode) {
                ThemeMode.MIDNIGHT_OCEAN -> legacyBase.copy(
                    isDark = true,
                    background = Color(0xFF030816),
                    surface = Color(0xFF071127),
                    cardTop = Color(0xEC0C1A34),
                    cardBottom = Color(0xEE060D1E),
                    primaryAccent = Color(0xFF38BDF8),
                    secondaryAccent = Color(0xFF2DD4BF)
                )
                ThemeMode.CYBERPUNK_NEON -> legacyBase.copy(
                    isDark = true,
                    background = Color(0xFF04000A),
                    surface = Color(0xFF0D0418),
                    cardTop = Color(0xEC160726),
                    cardBottom = Color(0xEE0B0215),
                    primaryAccent = Color(0xFFEC4899),
                    secondaryAccent = Color(0xFF22D3EE)
                )
                ThemeMode.OBSIDIAN_ROSE -> legacyBase.copy(
                    isDark = true,
                    background = Color(0xFF0A0609),
                    surface = Color(0xFF140C12),
                    cardTop = Color(0xEC1C1018),
                    cardBottom = Color(0xEE0F080C),
                    primaryAccent = Color(0xFFFB7185),
                    secondaryAccent = Color(0xFFA78BFA)
                )
                ThemeMode.EMERALD_FOREST -> legacyBase.copy(
                    isDark = true,
                    background = Color(0xFF040D0A),
                    surface = Color(0xFF081812),
                    cardTop = Color(0xEC0B2018),
                    cardBottom = Color(0xEE05110C),
                    primaryAccent = Color(0xFF10B981),
                    secondaryAccent = Color(0xFF34D399)
                )
                ThemeMode.SOLAR_DUSK -> legacyBase.copy(
                    isDark = true,
                    background = Color(0xFF0D0704),
                    surface = Color(0xFF180E08),
                    cardTop = Color(0xEC21130A),
                    cardBottom = Color(0xEE120A05),
                    primaryAccent = Color(0xFFF59E0B),
                    secondaryAccent = Color(0xFFFB923C)
                )
                else -> legacyBase
            }
        }

        val scheme = if (tokens.isDark) {
            darkColorScheme(
                primary = tokens.primaryAccent,
                onPrimary = tokens.onAccent,
                primaryContainer = tokens.primaryAccent.copy(alpha = 0.22f),
                onPrimaryContainer = tokens.onSurface,
                secondary = tokens.secondaryAccent,
                onSecondary = tokens.onAccent,
                tertiary = tokens.primaryAccent,
                onTertiary = tokens.onAccent,
                background = tokens.background,
                onBackground = tokens.onBackground,
                surface = tokens.surface,
                onSurface = tokens.onSurface,
                surfaceVariant = tokens.cardTop,
                onSurfaceVariant = tokens.subtleText,
                outline = tokens.cardBorder,
                error = tokens.danger,
                onError = Color.White
            )
        } else {
            lightColorScheme(
                primary = tokens.primaryAccent,
                onPrimary = tokens.onAccent,
                primaryContainer = tokens.primaryAccent.copy(alpha = 0.14f),
                onPrimaryContainer = tokens.onSurface,
                secondary = tokens.secondaryAccent,
                onSecondary = Color.White,
                tertiary = tokens.primaryAccent,
                onTertiary = Color.White,
                background = tokens.background,
                onBackground = tokens.onBackground,
                surface = tokens.surface,
                onSurface = tokens.onSurface,
                surfaceVariant = tokens.cardTop,
                onSurfaceVariant = tokens.subtleText,
                outline = tokens.cardBorder,
                error = tokens.danger,
                onError = Color.White
            )
        }

        val glass = AeroGlassTokens(
            isDark = tokens.isDark,
            background = tokens.background,
            cardTop = tokens.cardTop,
            cardBottom = tokens.cardBottom,
            cardBorder = tokens.cardBorder,
            cardHighlightTop = tokens.cardHighlightTop,
            accentBorder = tokens.primaryAccent.copy(alpha = if (tokens.isDark) 0.65f else 0.45f),
            ambientPurple = tokens.secondaryAccent,
            ambientBlue = tokens.primaryAccent,
            subtleText = tokens.subtleText,
            pillBackground = tokens.pillBackground,
            floatingBarBackground = tokens.navBarBg,
            optionalBlurEnabled = optionalBlurEnabled || glassQuality == com.aeroflow.core.model.GlassQuality.RICH,
            success = tokens.success,
            warning = tokens.warning,
            danger = tokens.danger
        )
        Triple(tokens, scheme, glass)
    }

    CompositionLocalProvider(
        LocalAeroGlass provides glassTokens,
        LocalAeroThemeTokens provides resolvedTokens
    ) {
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
