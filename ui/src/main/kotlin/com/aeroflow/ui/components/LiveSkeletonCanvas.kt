package com.aeroflow.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.core.model.HysteresisState
import com.aeroflow.core.model.Point3D
import com.aeroflow.ui.theme.LocalAeroGlass
import kotlin.math.atan2
import kotlin.math.sqrt

private val HAND_BONE_CONNECTIONS: List<Pair<Int, Int>> = listOf(
    // Thumb
    0 to 1, 1 to 2, 2 to 3, 3 to 4,
    // Index
    0 to 5, 5 to 6, 6 to 7, 7 to 8,
    // Middle
    0 to 9, 9 to 10, 10 to 11, 11 to 12,
    // Ring
    0 to 13, 13 to 14, 14 to 15, 15 to 16,
    // Pinky
    0 to 17, 17 to 18, 18 to 19, 19 to 20,
    // Palm knuckles
    5 to 9, 9 to 13, 13 to 17
)

private val FINGERTIP_INDICES = setOf(
    HandLandmarkIndex.THUMB_TIP,
    HandLandmarkIndex.INDEX_TIP,
    HandLandmarkIndex.MIDDLE_TIP,
    HandLandmarkIndex.RING_TIP,
    HandLandmarkIndex.PINKY_TIP
)

/**
 * Draws a real 21-point hand landmark skeleton with bone lines, joints, palm normal indicator,
 * fading fingertip velocity trail, pinch-distance arc, hysteresis state badge, FPS, and p50/p95 latency.
 */
@Composable
fun LiveSkeletonCanvas(
    handFrames: List<HandFrame>,
    fps: Float,
    inferenceTimeMs: Long,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    gestureLabel: String? = null,
    confidence: Float = 0f,
    hysteresisState: HysteresisState = HysteresisState.IDLE,
    fingertipTrail: List<Point3D> = emptyList(),
    pinchDistanceRatio: Float = 1f,
    latencyP50Ms: Float = 0f,
    latencyP95Ms: Float = 0f
) {
    val glass = LocalAeroGlass.current
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(16.dp)
    val primaryFrame = handFrames.firstOrNull { it.isValid }
    val borderBrush = if (primaryFrame != null) {
        Brush.verticalGradient(
            listOf(glass.ambientBlue.copy(alpha = 0.7f), glass.ambientPurple.copy(alpha = 0.45f))
        )
    } else {
        Brush.verticalGradient(
            listOf(glass.cardHighlightTop, glass.cardBorder)
        )
    }

    val hysteresisColor = when (hysteresisState) {
        HysteresisState.IDLE -> Color(0xFF94A3B8)
        HysteresisState.ARMED -> glass.ambientBlue
        HysteresisState.TRIGGERED -> glass.success
        HysteresisState.COOLDOWN -> glass.warning
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(if (glass.isDark) Color(0xFF04050A) else Color(0xFF0F172A))
            .border(1.dp, borderBrush, shape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val w = size.width
            val h = size.height

            // Subtle reference grid
            val gridColor = Color(0x12FFFFFF)
            for (i in 1..3) {
                val x = w * i / 4f
                val y = h * i / 4f
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }

            // Fingertip velocity trail (fading electric-blue -> purple polyline)
            if (fingertipTrail.size >= 2) {
                val mirror = primaryFrame?.isMirrored ?: true
                val count = fingertipTrail.size
                for (i in 0 until count - 1) {
                    val t = (i + 1).toFloat() / count.toFloat()
                    val a = fingertipTrail[i]
                    val b = fingertipTrail[i + 1]
                    val ax = (if (mirror) 1f - a.x else a.x).coerceIn(0f, 1f) * w
                    val ay = a.y.coerceIn(0f, 1f) * h
                    val bx = (if (mirror) 1f - b.x else b.x).coerceIn(0f, 1f) * w
                    val by = b.y.coerceIn(0f, 1f) * h
                    val segColor = lerpColor(
                        glass.ambientPurple.copy(alpha = t * 0.55f),
                        glass.ambientBlue.copy(alpha = t * 0.9f),
                        t
                    )
                    drawLine(
                        color = segColor,
                        start = Offset(ax, ay),
                        end = Offset(bx, by),
                        strokeWidth = 2f + t * 5f,
                        cap = StrokeCap.Round
                    )
                }
            }

            handFrames.filter { it.isValid }.forEachIndexed { handIdx, frame ->
                val boneColor = if (handIdx == 0) primary.copy(alpha = 0.88f) else glass.ambientPurple.copy(alpha = 0.82f)
                val pts = frame.landmarks.map { lm ->
                    val px = (if (frame.isMirrored) 1f - lm.x else lm.x).coerceIn(0f, 1f) * w
                    val py = lm.y.coerceIn(0f, 1f) * h
                    Offset(px, py)
                }

                // Draw bones
                HAND_BONE_CONNECTIONS.forEach { (start, end) ->
                    drawLine(
                        color = boneColor,
                        start = pts[start],
                        end = pts[end],
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round
                    )
                }

                // Pinch-distance arc between thumb tip (4) and index tip (8)
                if (handIdx == 0) {
                    val thumbPt = pts[HandLandmarkIndex.THUMB_TIP]
                    val indexPt = pts[HandLandmarkIndex.INDEX_TIP]
                    val midX = (thumbPt.x + indexPt.x) * 0.5f
                    val midY = (thumbPt.y + indexPt.y) * 0.5f
                    val dx = indexPt.x - thumbPt.x
                    val dy = indexPt.y - thumbPt.y
                    val dist = sqrt(dx * dx + dy * dy)
                    val pinchCloseness = (1f - pinchDistanceRatio.coerceIn(0f, 1f))
                    val arcColor = when {
                        pinchDistanceRatio < 0.35f -> glass.success
                        pinchDistanceRatio < 0.6f -> glass.ambientBlue
                        else -> glass.ambientPurple.copy(alpha = 0.65f)
                    }
                    val arcRadius = (dist * 0.55f).coerceIn(14f, 44f)
                    val startAngle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() - 55f
                    drawLine(
                        color = arcColor.copy(alpha = 0.45f),
                        start = thumbPt,
                        end = indexPt,
                        strokeWidth = 2f + pinchCloseness * 2.5f,
                        cap = StrokeCap.Round
                    )
                    drawArc(
                        color = arcColor,
                        startAngle = startAngle,
                        sweepAngle = 110f + pinchCloseness * 140f,
                        useCenter = false,
                        topLeft = Offset(midX - arcRadius, midY - arcRadius),
                        size = Size(arcRadius * 2f, arcRadius * 2f),
                        style = Stroke(width = 3f, cap = StrokeCap.Round)
                    )
                }

                // Draw palm normal indicator from palm centroid
                val wrist = frame.landmarks[HandLandmarkIndex.WRIST]
                val indexMcp = frame.landmarks[HandLandmarkIndex.INDEX_MCP]
                val pinkyMcp = frame.landmarks[HandLandmarkIndex.PINKY_MCP]
                val cx = (pts[0].x + pts[5].x + pts[9].x + pts[13].x + pts[17].x) / 5f
                val cy = (pts[0].y + pts[5].y + pts[9].y + pts[13].y + pts[17].y) / 5f

                val ux = indexMcp.x - wrist.x
                val uy = indexMcp.y - wrist.y
                val vx = pinkyMcp.x - wrist.x
                val vy = pinkyMcp.y - wrist.y
                val nx = (uy * (pinkyMcp.z - wrist.z)) - ((indexMcp.z - wrist.z) * vy)
                val ny = ((indexMcp.z - wrist.z) * vx) - (ux * (pinkyMcp.z - wrist.z))
                val normalLen = sqrt(nx * nx + ny * ny).coerceAtLeast(1e-4f)
                val drawDirX = (if (frame.isMirrored) -nx else nx) / normalLen
                val drawDirY = ny / normalLen
                drawLine(
                    color = Color(0xFFF59E0B),
                    start = Offset(cx, cy),
                    end = Offset(cx + drawDirX * 36f, cy + drawDirY * 36f),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = Color(0xFFF59E0B), radius = 4f, center = Offset(cx, cy))

                // Draw joints
                pts.forEachIndexed { idx, pt ->
                    val isTip = idx in FINGERTIP_INDICES
                    val isWrist = idx == HandLandmarkIndex.WRIST
                    val radius = when {
                        isTip -> 6.5f
                        isWrist -> 7f
                        else -> 4.5f
                    }
                    val color = when {
                        isTip -> Color.White
                        isWrist -> glass.success
                        else -> boneColor
                    }
                    drawCircle(color = color, radius = radius, center = pt)
                }
            }
        }

        // Top telemetry row: handedness + FPS + p50/p95 latency
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val handText = if (primaryFrame != null) {
                "${primaryFrame.handedness.name} • ${(primaryFrame.handednessScore * 100).toInt()}%"
            } else {
                "NO HAND"
            }
            OverlayChip(text = handText, color = if (primaryFrame != null) glass.ambientBlue else Color(0xFF94A3B8))

            val latencyText = if (latencyP50Ms > 0f || latencyP95Ms > 0f) {
                "%.1f FPS • p50 %.0f / p95 %.0f ms".format(fps, latencyP50Ms, latencyP95Ms)
            } else {
                "%.1f FPS • %d ms".format(fps, inferenceTimeMs)
            }
            OverlayChip(text = latencyText, color = Color(0xFFE2E8F0))
        }

        // Bottom row: Hysteresis badge + matched gesture
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OverlayChip(text = hysteresisState.name, color = hysteresisColor)
            if (primaryFrame != null && !gestureLabel.isNullOrBlank()) {
                val confPct = (confidence * 100).toInt()
                OverlayChip(
                    text = if (confPct > 0) "$gestureLabel ($confPct%)" else gestureLabel,
                    color = glass.success
                )
            } else if (primaryFrame != null) {
                OverlayChip(
                    text = "PINCH %.2f".format(pinchDistanceRatio),
                    color = if (pinchDistanceRatio < 0.35f) glass.success else glass.ambientPurple
                )
            }
        }

        if (primaryFrame == null) {
            Text(
                text = "Raise your hand in front of the camera",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8),
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}

@Composable
private fun OverlayChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xA6000000))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = color
        )
    }
}
