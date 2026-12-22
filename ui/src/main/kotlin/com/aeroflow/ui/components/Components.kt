package com.aeroflow.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.remember
import com.aeroflow.ui.theme.hudCornerTicks
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aeroflow.ui.theme.LocalAeroGlass

/**
 * Lightweight Liquid Glass-style card using translucent gradients, a 1dp luminous top-edge hairline
 * border, and an optional subtle top ambient glow. Zero GPU blur overhead when optionalBlurEnabled is false.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    cornerRadius: Dp = 22.dp,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = LocalAeroGlass.current
    val tokens = com.aeroflow.ui.theme.LocalAeroThemeTokens.current
    val effectiveCorner = if (cornerRadius == 22.dp) tokens.cardCornerDp else cornerRadius
    val shape = remember(effectiveCorner) { RoundedCornerShape(effectiveCorner) }
    val borderBrush = remember(tokens, glass, highlighted) {
        if (highlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    tokens.primaryAccent.copy(alpha = 0.88f),
                    tokens.secondaryAccent.copy(alpha = 0.55f),
                    tokens.cardBorder.copy(alpha = 0.35f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    tokens.cardHighlightTop,
                    tokens.cardBorder,
                    tokens.cardBorder.copy(alpha = if (tokens.cardStyle == com.aeroflow.ui.theme.CardStyle.BAUHAUS_INK || tokens.cardStyle == com.aeroflow.ui.theme.CardStyle.TELEMETRY_HUD) 1f else 0.25f)
                )
            )
        }
    }
    val bgBrush = remember(tokens, highlighted) {
        if (highlighted && tokens.isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    tokens.primaryAccent.copy(alpha = 0.14f),
                    tokens.cardTop,
                    tokens.cardBottom
                )
            )
        } else if (highlighted && tokens.cardStyle == com.aeroflow.ui.theme.CardStyle.SOLAR_EDITORIAL) {
            Brush.verticalGradient(
                colors = listOf(Color(0xFF1A1A1A), Color(0xFF101010))
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(tokens.cardTop, tokens.cardBottom)
            )
        }
    }

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    val animModifier = if (tokens.animationIntensity == com.aeroflow.core.model.AnimationIntensity.REDUCED) {
        Modifier
    } else {
        Modifier.animateContentSize(
            animationSpec = spring(
                dampingRatio = tokens.springDamping,
                stiffness = tokens.springStiffness
            )
        )
    }

    Column(
        modifier = modifier
            .then(animModifier)
            .clip(shape)
            .background(bgBrush)
            .border(tokens.strokeWidthDp, borderBrush, shape)
            .hudCornerTicks(tokens)
            .then(clickableModifier)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun StatusPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = LocalAeroGlass.current.success,
    inactiveColor: Color = LocalAeroGlass.current.warning,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    val glass = LocalAeroGlass.current
    val tint = if (active) activeColor else inactiveColor
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(tint.copy(alpha = if (glass.isDark) 0.14f else 0.11f))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(tint.copy(alpha = 0.6f), tint.copy(alpha = 0.25f))
                ),
                shape = shape
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(tint)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MetricBadge(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    val glass = LocalAeroGlass.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(glass.pillBackground)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(glass.cardHighlightTop.copy(alpha = 0.24f), glass.cardBorder.copy(alpha = 0.1f))
                ),
                shape = shape
            )
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = glass.subtleText,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val glass = LocalAeroGlass.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.subtleText
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val glass = LocalAeroGlass.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 7.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            val iconShape = RoundedCornerShape(11.dp)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(iconShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                glass.ambientPurple.copy(alpha = 0.2f),
                                glass.ambientBlue.copy(alpha = 0.16f)
                            )
                        )
                    )
                    .border(1.dp, glass.cardBorder, iconShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) glass.ambientBlue else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.subtleText
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun LabeledSliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
