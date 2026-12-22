package com.aeroflow.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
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
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val accent = Color(accentColor.hex)
    val ambientPurple = Color(0xFF8B5CF6)
    val ambientBlue = Color(0xFF38BDF8)

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF001419),
            primaryContainer = accent.copy(alpha = 0.22f),
            onPrimaryContainer = Color.White,
            secondary = ambientPurple,
            onSecondary = Color.White,
            tertiary = ambientBlue,
            onTertiary = Color(0xFF001419),
            background = Color(0xFF000000),
            onBackground = Color(0xFFF7F7FA),
            surface = Color(0xFF06070C),
            onSurface = Color(0xFFF7F7FA),
            surfaceVariant = Color(0xFF131520),
            onSurfaceVariant = Color(0xFFB5BDD0),
            outline = Color(0x30FFFFFF),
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

    val glassTokens = if (isDark) {
        AeroGlassTokens(
            isDark = true,
            background = Color(0xFF000000),
            cardTop = Color(if (optionalBlurEnabled) 0xCC151826 else 0xEC131520),
            cardBottom = Color(if (optionalBlurEnabled) 0xD6080910 else 0xEE08090F),
            cardBorder = Color(0x20FFFFFF),
            cardHighlightTop = Color(0x4DFFFFFF),
            accentBorder = ambientBlue.copy(alpha = 0.6f),
            ambientPurple = ambientPurple,
            ambientBlue = ambientBlue,
            subtleText = Color(0xFFA2ABC0),
            pillBackground = Color(0x1AFFFFFF),
            floatingBarBackground = Color(0xE60B0B12),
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

    CompositionLocalProvider(LocalAeroGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AeroTypography,
            content = content
        )
    }
}
