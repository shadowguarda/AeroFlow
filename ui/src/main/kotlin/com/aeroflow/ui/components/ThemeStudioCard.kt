package com.aeroflow.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.aeroflow.ui.theme.resolveAeroThemeTokens

/**
 * Lightweight, smooth UI Theme Studio using a virtualized horizontal [LazyRow]
 * so opening Settings stays instant on mid-range devices (e.g., Helio G85 / 4 GB RAM).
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
                subtitle = "Swipe & tap to switch across all 7 themes live"
            )

            // Virtualized horizontal gallery — zero eager 8-card measure storm
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                items(items = themes, key = { it.name }) { themeId ->
                    ThemeMiniPreviewCard(
                        themeId = themeId,
                        cyberVariant = settings.cyberTelemetryVariant,
                        selected = settings.uiThemeId == themeId,
                        onClick = {
                            onUpdateSettings { it.copy(uiThemeId = themeId) }
                        }
                    )
                }
            }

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

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Glass / Shader Quality",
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
                            label = {
                                Text(
                                    if (quality == GlassQuality.RICH) "Rich (AGSL)" else "Performance",
                                    fontSize = 11.sp
                                )
                            },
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
    onClick: () -> Unit
) {
    val preview = remember(themeId, cyberVariant) {
        resolveAeroThemeTokens(
            themeId = themeId,
            cyberVariant = cyberVariant
        )
    }
    val outerShape = remember { RoundedCornerShape(16.dp) }
    val bgBrush = remember(preview) {
        Brush.verticalGradient(listOf(preview.background, preview.backgroundAlt))
    }

    Column(
        modifier = Modifier
            .width(134.dp)
            .clip(outerShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) preview.primaryAccent else preview.cardBorder,
                shape = outerShape
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .background(bgBrush)
                .padding(8.dp)
        ) {
            if (preview.navChromeStyle == NavChromeStyle.LEFT_RAIL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(52.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(preview.cardTop)
                            .border(1.dp, preview.cardBorder, RoundedCornerShape(8.dp))
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .clip(RoundedCornerShape(preview.cardCornerDp * 0.4f))
                            .background(preview.cardTop)
                            .border(1.dp, preview.cardBorder, RoundedCornerShape(preview.cardCornerDp * 0.4f))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(preview.pillCornerDp))
                                .background(preview.pillActiveBg)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(preview.secondaryAccent)
                        )
                    }
                }
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = preview.primaryAccent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                )
            }
        }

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
