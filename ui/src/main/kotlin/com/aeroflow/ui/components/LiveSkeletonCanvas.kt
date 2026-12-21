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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.ui.theme.LocalAeroGlass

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
 * handedness, confidence, FPS, and inference latency overlays.
 */
@Composable
fun LiveSkeletonCanvas(
    handFrames: List<HandFrame>,
    fps: Float,
    inferenceTimeMs: Long,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    gestureLabel: String? = null,
    confidence: Float = 0f
) {
    val glass = LocalAeroGlass.current
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(16.dp)
    val primaryFrame = handFrames.firstOrNull { it.isValid }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(if (glass.isDark) Color(0xFF05070B) else Color(0xFF0F172A))
            .border(1.dp, if (primaryFrame != null) glass.accentBorder else glass.cardBorder, shape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val w = size.width
            val h = size.height

            // Subtle reference grid
            val gridColor = Color(0x14FFFFFF)
            for (i in 1..3) {
                val x = w * i / 4f
                val y = h * i / 4f
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }

            handFrames.filter { it.isValid }.forEachIndexed { handIdx, frame ->
                val boneColor = if (handIdx == 0) primary.copy(alpha = 0.85f) else Color(0xFF818CF8).copy(alpha = 0.8f)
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
                val normalLen = kotlin.math.sqrt(nx * nx + ny * ny).coerceAtLeast(1e-4f)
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
                        isWrist -> Color(0xFF10B981)
                        else -> boneColor
                    }
                    drawCircle(color = color, radius = radius, center = pt)
                }
            }
        }

        // Top telemetry row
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
            OverlayChip(text = handText, color = if (primaryFrame != null) primary else Color(0xFF94A3B8))
            OverlayChip(
                text = "%.1f FPS • %d ms".format(fps, inferenceTimeMs),
                color = Color(0xFFE2E8F0)
            )
        }

        if (primaryFrame == null) {
            Text(
                text = "Raise your hand in front of the camera",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8),
                modifier = Modifier.align(Alignment.Center)
            )
        } else if (!gestureLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
            ) {
                val confPct = (confidence * 100).toInt()
                OverlayChip(
                    text = if (confPct > 0) "$gestureLabel ($confPct%)" else gestureLabel,
                    color = Color(0xFF10B981)
                )
            }
        }
    }
}

@Composable
private fun OverlayChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x99000000))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = color
        )
    }
}
