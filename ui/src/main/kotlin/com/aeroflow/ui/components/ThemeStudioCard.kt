package com.aeroflow.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroflow.core.model.AeroThemeId
import com.aeroflow.core.model.AnimationIntensity
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.CyberTelemetryVariant
import com.aeroflow.core.model.GlassQuality
import com.aeroflow.ui.theme.LocalAeroThemeTokens
import com.aeroflow.ui.theme.NavChromeStyle
import com.aeroflow.ui.theme.aeroThemeBackdrop
import com.aeroflow.ui.theme.hudCornerTicks
import com.aeroflow.ui.theme.resolveAeroThemeTokens

/**
 * 2-column visual gallery of live mini-preview cards for all 7 reference UI themes
 * plus the AMOLED Glass fallback, with Cyber Telemetry sub-mode selector,
 * Animation Intensity, Glass Quality, Accent Override, and Overlay Theme sync toggles.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioCard(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTokens = LocalAeroThemeTokens.current
    val themes = remember { AeroThemeId.entries }

    GlassCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(
                title = "UI Theme Studio",
                subtitle = "Live-switchable 7-theme design system"
            )

            // 2-column gallery of live mini-previews
            themes.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { themeId ->
                        ThemeMiniPreviewCard(
                            themeId = themeId,
                            cyberVariant = settings.cyberTelemetryVariant,
                            selected = settings.uiThemeId == themeId,
                            reducedMotion = settings.animationIntensity == AnimationIntensity.REDUCED,
                            onClick = {
                                onUpdateSettings { it.copy(uiThemeId = themeId) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Sub-mode selector for Cyber Telemetry
            AnimatedVisibility(visible = settings.uiThemeId == AeroThemeId.CYBER_TELEMETRY) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Cyber Telemetry Variant",
                        color = activeTokens.subtleText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CyberTelemetryVariant.entries.forEach { variant ->
                            FilterChip(
                                selected = settings.cyberTelemetryVariant == variant,
                                onClick = {
                                    onUpdateSettings { it.copy(cyberTelemetryVariant = variant) }
                                },
                                label = { Text(variant.displayName, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }

            // Animation Intensity
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Animation Intensity",
                    color = activeTokens.subtleText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimationIntensity.entries.forEach { intensity ->
                        FilterChip(
                            selected = settings.animationIntensity == intensity,
                            onClick = {
                                onUpdateSettings { it.copy(animationIntensity = intensity) }
                            },
                            label = { Text(intensity.displayName, fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Glass / Blur Quality
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Glass / Blur Quality",
                    color = activeTokens.subtleText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassQuality.entries.forEach { quality ->
                        FilterChip(
                            selected = settings.glassQuality == quality,
                            onClick = {
                                onUpdateSettings { it.copy(glassQuality = quality) }
                            },
                            label = { Text(quality.displayName, fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            ToggleRow(
                title = "Accent Override",
                subtitle = "Override the theme's signature color with your selected Accent Color",
                checked = settings.themeAccentOverrideEnabled,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(themeAccentOverrideEnabled = enabled) }
                }
            )
            ToggleRow(
                title = "Apply Theme to Floating Overlay",
                subtitle = "Sync active theme tokens into floating controls & Quick Tools",
                checked = settings.applyThemeToOverlay,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(applyThemeToOverlay = enabled) }
                }
            )
        }
    }
}

@Composable
private fun ThemeMiniPreviewCard(
    themeId: AeroThemeId,
    cyberVariant: CyberTelemetryVariant,
    selected: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preview = remember(themeId, cyberVariant) {
        resolveAeroThemeTokens(
            themeId = themeId,
            cyberVariant = cyberVariant
        )
    }
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.02f else 1.0f,
        animationSpec = if (reducedMotion) spring(stiffness = 10_000f) else spring(
            dampingRatio = 0.72f,
            stiffness = 460f
        ),
        label = "themePreviewScale_${themeId.name}"
    )
    val outerShape = RoundedCornerShape(16.dp)
    val activeBorderColor = if (selected) preview.primaryAccent else preview.cardBorder

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(outerShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = activeBorderColor,
                shape = outerShape
            )
            .clickable(onClick = onClick)
    ) {
        // Live rendered mini screen mock
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .aeroThemeBackdrop(preview)
                .padding(8.dp)
        ) {
            if (preview.navChromeStyle == NavChromeStyle.LEFT_RAIL) {
                // Obsidian Rail mini preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .width(16.dp)
                            .height(66.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black)
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEC4899))
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        MiniCardBlock(preview, heightDp = 30)
                        MiniCardBlock(preview, heightDp = 26)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    MiniCardBlock(preview, heightDp = 34)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .height(14.dp)
                                .weight(1f)
                                .clip(RoundedCornerShape(preview.pillCornerDp))
                                .background(preview.pillActiveBg)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(if (preview.navChromeStyle == NavChromeStyle.CENTER_ACTION_PILL) 18.dp else 14.dp)
                                .clip(CircleShape)
                                .background(preview.secondaryAccent)
                        )
                    }
                    // Mini bottom nav bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(preview.pillCornerDp))
                            .background(preview.navBarBg)
                            .border(0.6.dp, preview.navBarBorder, RoundedCornerShape(preview.pillCornerDp))
                    )
                }
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = preview.primaryAccent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(18.dp)
                )
            }
        }

        // Caption strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (preview.isDark) Color(0xFF0B0C10) else Color(0xFFFFFFFF))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text(
                text = themeId.displayName,
                color = if (preview.isDark) Color.White else Color(0xFF111111),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = themeId.tagline,
                color = if (preview.isDark) Color(0xFF94A3B8) else Color(0xFF64748B),
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniCardBlock(preview: com.aeroflow.ui.theme.AeroThemeTokens, heightDp: Int) {
    val shape = RoundedCornerShape(preview.cardCornerDp * 0.45f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(shape)
            .background(preview.cardTop)
            .border(preview.strokeWidthDp, preview.cardBorder, shape)
            .hudCornerTicks(preview)
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(4.dp)
                .clip(CircleShape)
                .background(preview.onSurface.copy(alpha = 0.7f))
        )
    }
}
