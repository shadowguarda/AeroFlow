package com.aeroflow.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aeroflow.ui.theme.LocalAeroGlass

/**
 * Lightweight segmented glass pill tab row with 3-tier progressive fallback.
 *
 * Pattern adapted from `qpst4/XGesture` (`MiuixGlassSegmentedTabRow.kt`, commit `4a9e8e16bc5a7e2bea10947d7c7f4f8b860acf8d`, AGPL-3.0)
 * WITHOUT any `miuix` dependency.
 *
 * Progressive tiers:
 * 1. `scrollable == true`: horizontally scrollable contour pill row (avoids squeezing equal-width tabs).
 * 2. `glass == true && !scrollable`: translucent glass pill track whose surface alpha is gated by
 *    [contentUnderBar] (transparent at rest, elevated glass when content scrolls underneath).
 *    Never self-samples its own layer to avoid HWUI recursive draw loops.
 * 3. Solid contour pill fallback when `glass == false`.
 */
@Composable
fun GlassSegmentedTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    glass: Boolean = true,
    contentUnderBar: Boolean = true,
    scrollable: Boolean = false,
    height: Dp = 40.dp
) {
    if (tabs.isEmpty()) return
    val aeroGlass = LocalAeroGlass.current
    val safeSelected = selectedTabIndex.coerceIn(0, tabs.lastIndex)
    val outerShape = RoundedCornerShape(999.dp)
    val innerShape = RoundedCornerShape(999.dp)

    // Tier 1: Horizontally scrollable contour pills for overflow-prone tab sets
    if (scrollable) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(outerShape)
                .background(
                    if (glass && contentUnderBar) {
                        Color(MessageGlassMaterial.tintColor(0xE60B0B12.toInt(), 0.9f))
                    } else {
                        aeroGlass.pillBackground
                    }
                )
                .border(1.dp, aeroGlass.cardBorder, outerShape)
                .horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, label ->
                val selected = index == safeSelected
                val bgColor by animateColorAsState(
                    targetValue = if (selected) {
                        aeroGlass.ambientPurple.copy(alpha = if (aeroGlass.isDark) 0.34f else 0.18f)
                    } else {
                        Color.Transparent
                    },
                    label = "tabScrollBg"
                )
                val textColor by animateColorAsState(
                    targetValue = if (selected) {
                        if (aeroGlass.isDark) Color(MessageGlassMaterial.textColors(true).primary)
                        else MaterialTheme.colorScheme.primary
                    } else {
                        aeroGlass.subtleText
                    },
                    label = "tabScrollText"
                )
                Box(
                    modifier = Modifier
                        .height(height - 8.dp)
                        .clip(innerShape)
                        .background(bgColor)
                        .then(
                            if (selected) {
                                Modifier.border(
                                    width = 1.dp,
                                    brush = Brush.horizontalGradient(
                                        listOf(
                                            aeroGlass.ambientPurple.copy(alpha = 0.7f),
                                            aeroGlass.ambientBlue.copy(alpha = 0.7f)
                                        )
                                    ),
                                    shape = innerShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onTabSelected(index) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        return
    }

    // Tier 2 (glass gated on contentUnderBar) & Tier 3 (solid contour fallback)
    val surfaceAlpha by animateFloatAsState(
        targetValue = when {
            !glass -> 1f
            contentUnderBar -> 1f
            else -> 0.35f
        },
        label = "tabSurfaceAlpha"
    )
    val trackColor = if (aeroGlass.isDark) {
        val base = if (glass) 0xD90E1019.toInt() else 0xFF131520.toInt()
        Color(base).copy(alpha = if (glass) 0.55f + 0.35f * surfaceAlpha else 1f)
    } else {
        aeroGlass.pillBackground.copy(alpha = if (glass) 0.55f + 0.45f * surfaceAlpha else 1f)
    }

    val trackBorder = Brush.verticalGradient(
        colors = listOf(
            if (glass && contentUnderBar) aeroGlass.cardHighlightTop else aeroGlass.cardBorder,
            aeroGlass.cardBorder.copy(alpha = 0.14f)
        )
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(outerShape)
            .background(trackColor)
            .border(1.dp, trackBorder, outerShape)
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / tabs.size
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * safeSelected,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "tabIndicatorOffset"
        )

        // Sliding active pill indicator (draws behind labels, never self-samples)
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(innerShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            aeroGlass.ambientPurple.copy(alpha = if (aeroGlass.isDark) 0.42f else 0.22f),
                            aeroGlass.ambientBlue.copy(alpha = if (aeroGlass.isDark) 0.36f else 0.18f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (aeroGlass.isDark) 0.32f else 0.5f),
                            aeroGlass.ambientBlue.copy(alpha = 0.45f)
                        )
                    ),
                    shape = innerShape
                )
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            tabs.forEachIndexed { index, label ->
                val selected = index == safeSelected
                val interactionSource = remember { MutableInteractionSource() }
                val textColor by animateColorAsState(
                    targetValue = if (selected) {
                        if (aeroGlass.isDark) Color(MessageGlassMaterial.textColors(true).primary)
                        else Color(MessageGlassMaterial.textColors(false).primary)
                    } else {
                        aeroGlass.subtleText
                    },
                    label = "tabLabelColor"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(innerShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onTabSelected(index) }
                        )
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
