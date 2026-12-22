package com.aeroflow.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.CursorSkin
import com.aeroflow.core.model.CustomCursorShape
import kotlinx.coroutines.delay

private val CURSOR_COLOR_SWATCHES = listOf(
    0xFF38BDF8L, // Electric Blue
    0xFF8B5CF6L, // Neon Purple
    0xFF10B981L, // Emerald
    0xFFF43F5EL, // Rose
    0xFFF59E0BL, // Amber
    0xFFFFFFFFL  // Crisp White
)

/**
 * Full AMOLED Liquid Glass Cursor Customization studio with a real-time interactive preview pad.
 * Supports all 6 [CursorSkin] presets (including desktop-style Classic Arrow and Custom Cursor),
 * color swatches, size, opacity, movement speed, sensitivity, trail, glow, click animation,
 * and auto-hide timeout — all persisted via [onUpdateSettings].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CursorSettingsCard(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    var previewX by remember { mutableFloatStateOf(0.5f) }
    var previewY by remember { mutableFloatStateOf(0.5f) }
    var pulseTrigger by remember { mutableStateOf(0) }
    var pulseProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger > 0 && settings.cursorClickAnimationEnabled) {
            pulseProgress = 0.01f
            val steps = 16
            for (i in 1..steps) {
                pulseProgress = i.toFloat() / steps.toFloat()
                delay(16L)
            }
            pulseProgress = 0f
        }
    }

    val activeColor = Color(settings.cursorColorHex)
    val previewPath = remember { Path() }
    val tokens = com.aeroflow.ui.theme.LocalAeroThemeTokens.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.cardCornerDp))
            .background(
                Brush.verticalGradient(listOf(tokens.cardTop, tokens.cardBottom))
            )
            .border(
                width = tokens.strokeWidthDp,
                color = tokens.cardBorder,
                shape = RoundedCornerShape(tokens.cardCornerDp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(title = "Cursor Settings & Live Preview")

        // Real-time interactive cursor preview pad
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (tokens.isDark) Color(0xFF050609) else Color(0xFF161922))
                .border(1.dp, tokens.cardBorder, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        previewX = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                        previewY = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0.12f, 0.88f)
                        pulseTrigger += 1
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        previewX = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                        previewY = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0.12f, 0.88f)
                    }
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                if (size.width <= 1f || size.height <= 1f) return@Canvas
                // Subtle dot grid
                val step = 28.dp.toPx().coerceAtLeast(16f)
                var gx = step
                while (gx < size.width) {
                    var gy = step
                    while (gy < size.height) {
                        drawCircle(Color(0x18FFFFFF), radius = 1.5f, center = Offset(gx, gy))
                        gy += step
                    }
                    gx += step
                }

                val cx = size.width * previewX
                val cy = size.height * previewY
                val r = (settings.cursorSizeDp * 0.55f).dp.toPx()
                val alpha = settings.cursorOpacity.coerceIn(0.2f, 1.0f)

                if (settings.cursorTrailEnabled) {
                    drawLine(
                        color = activeColor.copy(alpha = 0.35f * alpha),
                        start = Offset(size.width * 0.5f, size.height * 0.5f),
                        end = Offset(cx, cy),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                }

                if (settings.cursorClickAnimationEnabled && pulseProgress > 0f && pulseProgress < 1f) {
                    drawCircle(
                        color = activeColor.copy(alpha = (1f - pulseProgress) * 0.7f),
                        radius = r * (1f + pulseProgress * 1.6f),
                        center = Offset(cx, cy),
                        style = Stroke(width = 3f)
                    )
                }

                val fill = activeColor.copy(alpha = alpha)
                val outline = Color(0xEE050608)

                when (settings.cursorSkin) {
                    CursorSkin.NEON_RING -> {
                        if (settings.cursorGlowEnabled) {
                            drawCircle(activeColor.copy(alpha = 0.28f * alpha), radius = r * 1.25f, center = Offset(cx, cy), style = Stroke(width = 10f))
                        }
                        drawCircle(fill, radius = r * 0.85f, center = Offset(cx, cy), style = Stroke(width = 4f))
                        drawCircle(Color.White.copy(alpha = alpha), radius = r * 0.24f, center = Offset(cx, cy))
                    }
                    CursorSkin.MINIMAL_DOT -> {
                        drawCircle(fill, radius = r * 0.45f, center = Offset(cx, cy))
                        drawCircle(Color.White.copy(alpha = 0.75f * alpha), radius = r * 0.45f, center = Offset(cx, cy), style = Stroke(width = 2.5f))
                    }
                    CursorSkin.PRECISION_CROSSHAIR -> {
                        drawLine(fill, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 3f, cap = StrokeCap.Round)
                        drawLine(fill, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 3f, cap = StrokeCap.Round)
                        drawCircle(fill, radius = r * 0.22f, center = Offset(cx, cy))
                    }
                    CursorSkin.GLASS_POINTER -> {
                        drawCircle(Color(0x660B0B12), radius = r * 0.9f, center = Offset(cx, cy))
                        drawCircle(Color(0x88FFFFFF), radius = r * 0.9f, center = Offset(cx, cy), style = Stroke(width = 2.5f))
                        drawCircle(fill.copy(alpha = 0.6f * alpha), radius = r * 0.48f, center = Offset(cx, cy))
                        drawCircle(Color.White.copy(alpha = alpha), radius = r * 0.2f, center = Offset(cx, cy))
                    }
                    CursorSkin.CLASSIC_ARROW -> {
                        val s = r * 1.5f
                        previewPath.reset()
                        previewPath.moveTo(cx, cy)
                        previewPath.lineTo(cx, cy + s * 0.98f)
                        previewPath.lineTo(cx + s * 0.25f, cy + s * 0.74f)
                        previewPath.lineTo(cx + s * 0.44f, cy + s * 1.12f)
                        previewPath.lineTo(cx + s * 0.60f, cy + s * 1.04f)
                        previewPath.lineTo(cx + s * 0.41f, cy + s * 0.66f)
                        previewPath.lineTo(cx + s * 0.74f, cy + s * 0.66f)
                        previewPath.close()
                        if (settings.cursorGlowEnabled) {
                            drawPath(previewPath, color = activeColor.copy(alpha = 0.3f * alpha), style = Stroke(width = 8f, join = StrokeJoin.Round))
                        }
                        drawPath(previewPath, color = fill)
                        drawPath(previewPath, color = outline, style = Stroke(width = 3f, join = StrokeJoin.Round))
                    }
                    CursorSkin.CUSTOM -> {
                        when (settings.customCursorShape) {
                            CustomCursorShape.POINTER -> {
                                val s = r * 1.4f
                                previewPath.reset()
                                previewPath.moveTo(cx, cy)
                                previewPath.lineTo(cx + s * 0.22f, cy + s * 0.95f)
                                previewPath.lineTo(cx + s * 0.44f, cy + s * 0.56f)
                                previewPath.lineTo(cx + s * 0.88f, cy + s * 0.46f)
                                previewPath.close()
                                drawPath(previewPath, color = fill)
                                drawPath(previewPath, color = outline, style = Stroke(width = 2.5f, join = StrokeJoin.Round))
                            }
                            CustomCursorShape.DIAMOND -> {
                                previewPath.reset()
                                previewPath.moveTo(cx, cy - r)
                                previewPath.lineTo(cx + r * 0.82f, cy)
                                previewPath.lineTo(cx, cy + r)
                                previewPath.lineTo(cx - r * 0.82f, cy)
                                previewPath.close()
                                drawPath(previewPath, color = fill)
                                drawPath(previewPath, color = Color.White, style = Stroke(width = 2f))
                            }
                            CustomCursorShape.RING_DOT -> {
                                drawCircle(fill, radius = r * 0.85f, center = Offset(cx, cy), style = Stroke(width = 3.5f))
                                drawCircle(fill, radius = r * 0.28f, center = Offset(cx, cy))
                            }
                            CustomCursorShape.CROSS_CIRCLE -> {
                                drawCircle(fill, radius = r * 0.72f, center = Offset(cx, cy), style = Stroke(width = 2.5f))
                                drawLine(fill, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 2.5f)
                                drawLine(fill, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 2.5f)
                            }
                            CustomCursorShape.TRIANGLE -> {
                                previewPath.reset()
                                previewPath.moveTo(cx, cy - r * 0.95f)
                                previewPath.lineTo(cx + r * 0.88f, cy + r * 0.75f)
                                previewPath.lineTo(cx - r * 0.88f, cy + r * 0.75f)
                                previewPath.close()
                                drawPath(previewPath, color = fill)
                                drawPath(previewPath, color = Color.White, style = Stroke(width = 2f))
                            }
                        }
                    }
                }
            }
            Text(
                text = "Tap or drag to test • ${settings.cursorSkin.displayName}",
                color = Color(0x99FFFFFF),
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
            )
        }

        // All 6 cursor styles
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CursorSkin.entries.forEach { skin ->
                val selected = skin == settings.cursorSkin
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) activeColor.copy(alpha = 0.25f) else tokens.pillBackground)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) activeColor else tokens.cardBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onUpdateSettings { it.copy(cursorSkin = skin) } }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = skin.displayName,
                        color = if (selected) tokens.onSurface else tokens.subtleText,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // Custom shape selector when Custom Cursor is active
        if (settings.cursorSkin == CursorSkin.CUSTOM) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CustomCursorShape.entries.forEach { shape ->
                    val selected = shape == settings.customCursorShape
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0x448B5CF6) else Color(0x18FFFFFF))
                            .border(
                                width = 1.dp,
                                color = if (selected) Color(0xFF8B5CF6) else Color(0x26FFFFFF),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onUpdateSettings { it.copy(customCursorShape = shape) } }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = shape.displayName,
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Color picker swatches
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Color", color = Color(0xFF94A3B8), fontSize = 12.sp)
            CURSOR_COLOR_SWATCHES.forEach { hex ->
                val selected = settings.cursorColorHex == hex
                Box(
                    modifier = Modifier
                        .size(if (selected) 28.dp else 24.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) Color.White else Color(0x44FFFFFF),
                            shape = CircleShape
                        )
                        .clickable { onUpdateSettings { it.copy(cursorColorHex = hex) } }
                )
            }
        }

        // Size / Opacity / Speed / Sensitivity / Auto-Hide sliders
        LabeledSliderRow(
            title = "Cursor Size",
            valueText = "${settings.cursorSizeDp.toInt()} dp",
            value = settings.cursorSizeDp,
            valueRange = 12f..56f,
            onValueChange = { v -> onUpdateSettings { it.copy(cursorSizeDp = v) } }
        )
        LabeledSliderRow(
            title = "Opacity",
            valueText = "${(settings.cursorOpacity * 100).toInt()}%",
            value = settings.cursorOpacity,
            valueRange = 0.2f..1.0f,
            onValueChange = { v -> onUpdateSettings { it.copy(cursorOpacity = v) } }
        )
        LabeledSliderRow(
            title = "Movement Speed",
            valueText = "%.2fx".format(settings.cursorSpeed),
            value = settings.cursorSpeed,
            valueRange = 0.5f..2.5f,
            onValueChange = { v -> onUpdateSettings { it.copy(cursorSpeed = v) } }
        )
        LabeledSliderRow(
            title = "Sensitivity",
            valueText = "%.2fx".format(settings.cursorSensitivity),
            value = settings.cursorSensitivity,
            valueRange = 0.5f..2.0f,
            onValueChange = { v -> onUpdateSettings { it.copy(cursorSensitivity = v) } }
        )
        LabeledSliderRow(
            title = "Auto-Hide Duration",
            valueText = "${settings.autoHideCursorTimeoutMs / 1000}s",
            value = (settings.autoHideCursorTimeoutMs / 1000f),
            valueRange = 1f..15f,
            onValueChange = { v ->
                onUpdateSettings { it.copy(autoHideCursorTimeoutMs = v.toLong().coerceIn(1L, 15L) * 1000L) }
            }
        )

        // Toggles: Trail / Glow / Click Animation / Auto-Hide
        ToggleRow(
            title = "Cursor Swipe Trail",
            subtitle = "Fading motion ribbon behind pointer movement",
            checked = settings.cursorTrailEnabled,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(cursorTrailEnabled = enabled) } }
        )
        ToggleRow(
            title = "Glow Effect",
            subtitle = "Disable on budget GPUs for extra smoothness",
            checked = settings.cursorGlowEnabled,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(cursorGlowEnabled = enabled) } }
        )
        ToggleRow(
            title = "Click Ripple Animation",
            subtitle = "Burst ring feedback when pinch-clicking",
            checked = settings.cursorClickAnimationEnabled,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(cursorClickAnimationEnabled = enabled) } }
        )
        ToggleRow(
            title = "Auto-Hide Idle Cursor",
            subtitle = "Hide cursor after inactivity, lock screen, or keyboard open",
            checked = settings.autoHideCursorEnabled,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoHideCursorEnabled = enabled) } }
        )
    }
}
