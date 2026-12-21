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
    val accentBorder: Color,
    val subtleText: Color,
    val pillBackground: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

val LocalAeroGlass = staticCompositionLocalOf {
    AeroGlassTokens(
        isDark = true,
        background = Color(0xFF000000),
        cardTop = Color(0xFF141821),
        cardBottom = Color(0xFF0B0D12),
        cardBorder = Color(0x28FFFFFF),
        accentBorder = Color(0x6600BCD4),
        subtleText = Color(0xFF9AA3B2),
        pillBackground = Color(0x1FFFFFFF),
        success = Color(0xFF10B981),
        warning = Color(0xFFF59E0B),
        danger = Color(0xFFF43F5E)
    )
}

private val AeroTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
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
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val accent = Color(accentColor.hex)
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF001419),
            primaryContainer = accent.copy(alpha = 0.18f),
            onPrimaryContainer = Color.White,
            secondary = accent.copy(alpha = 0.8f),
            onSecondary = Color(0xFF001419),
            background = Color(0xFF000000),
            onBackground = Color(0xFFF3F6FA),
            surface = Color(0xFF080A0E),
            onSurface = Color(0xFFF3F6FA),
            surfaceVariant = Color(0xFF141821),
            onSurfaceVariant = Color(0xFFA2ABB8),
            outline = Color(0x33FFFFFF),
            error = Color(0xFFF43F5E),
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.14f),
            onPrimaryContainer = Color(0xFF0B1220),
            secondary = accent.copy(alpha = 0.85f),
            onSecondary = Color.White,
            background = Color(0xFFF3F5F9),
            onBackground = Color(0xFF0F172A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFE7ECF3),
            onSurfaceVariant = Color(0xFF475569),
            outline = Color(0x1F0F172A),
            error = Color(0xFFE11D48),
            onError = Color.White
        )
    }

    val glassTokens = if (isDark) {
        AeroGlassTokens(
            isDark = true,
            background = Color(0xFF000000),
            cardTop = Color(0xE6141923),
            cardBottom = Color(0xE60A0D13),
            cardBorder = Color(0x26FFFFFF),
            accentBorder = accent.copy(alpha = 0.45f),
            subtleText = Color(0xFF9AA3B2),
            pillBackground = Color(0x1AFFFFFF),
            success = Color(0xFF10B981),
            warning = Color(0xFFF59E0B),
            danger = Color(0xFFF43F5E)
        )
    } else {
        AeroGlassTokens(
            isDark = false,
            background = Color(0xFFF3F5F9),
            cardTop = Color(0xF2FFFFFF),
            cardBottom = Color(0xE6F4F7FC),
            cardBorder = Color(0x1A0F172A),
            accentBorder = accent.copy(alpha = 0.45f),
            subtleText = Color(0xFF5A6577),
            pillBackground = Color(0x0F0F172A),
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
