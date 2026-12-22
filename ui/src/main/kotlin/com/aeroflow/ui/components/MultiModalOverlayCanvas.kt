package com.aeroflow.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroflow.core.model.DiagnosticMetrics
import com.aeroflow.core.model.FaceBlendshapeState
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.core.model.HysteresisState
import com.aeroflow.core.model.OverlayLayerConfig
import com.aeroflow.core.model.Point3D
import com.aeroflow.core.model.PoseFrame
import com.aeroflow.core.model.ThermalGuardState
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.ui.theme.LocalAeroGlass
import kotlin.math.atan2
import kotlin.math.sqrt

private val HAND_BONES = listOf(
    0 to 1, 1 to 2, 2 to 3, 3 to 4,
    0 to 5, 5 to 6, 6 to 7, 7 to 8,
    0 to 9, 9 to 10, 10 to 11, 11 to 12,
    0 to 13, 13 to 14, 14 to 15, 15 to 16,
    0 to 17, 17 to 18, 18 to 19, 19 to 20,
    5 to 9, 9 to 13, 13 to 17
)

private val POSE_UPPER_BONES = listOf(
    11 to 12, // shoulders
    11 to 13, 13 to 15, // left arm
    12 to 14, 14 to 16, // right arm
    11 to 23, 12 to 24, 23 to 24, // torso
    0 to 11, 0 to 12 // neck/head hints
)

/**
 * Lightweight multi-modal overlay rendering Hand skeleton + trail + pinch arc,
 * Head Yaw/Pitch/Roll 3D-style gizmo, Pose upper-body skeleton, Face blendshape meters,
 * and FPS / p50 / p95 / Thermal HUD.
 */
@Composable
fun MultiModalOverlayCanvas(
    trackingMode: TrackingMode,
    overlayConfig: OverlayLayerConfig,
    handFrames: List<HandFrame>,
    headPose: HeadPoseState?,
    blendshapes: FaceBlendshapeState?,
    poseFrame: PoseFrame?,
    fingertipTrail: List<Point3D>,
    pinchDistanceRatio: Float,
    hysteresisState: HysteresisState,
    diagnostics: DiagnosticMetrics,
    modifier: Modifier = Modifier
) {
    val glass = LocalAeroGlass.current
    val mirror = overlayConfig.mirrorPreview

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. Fingertip velocity trail
            if (overlayConfig.showPinchAndTrails && fingertipTrail.size >= 2) {
                val n = fingertipTrail.size
                for (i in 0 until n - 1) {
                    val t = (i + 1).toFloat() / n
                    val a = fingertipTrail[i]
                    val b = fingertipTrail[i + 1]
                    val ax = (if (mirror) 1f - a.x else a.x).coerceIn(0f, 1f) * w
                    val ay = a.y.coerceIn(0f, 1f) * h
                    val bx = (if (mirror) 1f - b.x else b.x).coerceIn(0f, 1f) * w
                    val by = b.y.coerceIn(0f, 1f) * h
                    drawLine(
                        color = glass.ambientBlue.copy(alpha = t * 0.85f),
                        start = Offset(ax, ay),
                        end = Offset(bx, by),
                        strokeWidth = 2f + t * 4.5f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // 2. Hand 21-point skeleton & pinch arc
            if (overlayConfig.showSkeletonOrMesh) {
                for (hIdx in handFrames.indices) {
                    val frame = handFrames[hIdx]
                    if (!frame.isValid) continue
                    val lms = frame.landmarks
                    val boneColor = if (hIdx == 0) glass.ambientBlue else glass.ambientPurple
                    for ((s, e) in HAND_BONES) {
                        val a = lms[s]
                        val b = lms[e]
                        val ax = (if (mirror) 1f - a.x else a.x).coerceIn(0f, 1f) * w
                        val ay = a.y.coerceIn(0f, 1f) * h
                        val bx = (if (mirror) 1f - b.x else b.x).coerceIn(0f, 1f) * w
                        val by = b.y.coerceIn(0f, 1f) * h
                        drawLine(
                            color = boneColor.copy(alpha = 0.85f),
                            start = Offset(ax, ay),
                            end = Offset(bx, by),
                            strokeWidth = 3f,
                            cap = StrokeCap.Round
                        )
                    }
                    for (i in lms.indices) {
                        val lm = lms[i]
                        val px = (if (mirror) 1f - lm.x else lm.x).coerceIn(0f, 1f) * w
                        val py = lm.y.coerceIn(0f, 1f) * h
                        val isTip = i == 4 || i == 8 || i == 12 || i == 16 || i == 20
                        drawCircle(
                            color = if (isTip) Color.White else boneColor,
                            radius = if (isTip) 6f else 4f,
                            center = Offset(px, py)
                        )
                    }

                    if (overlayConfig.showPinchAndTrails && hIdx == 0) {
                        val tTip = lms[HandLandmarkIndex.THUMB_TIP]
                        val iTip = lms[HandLandmarkIndex.INDEX_TIP]
                        val tx = (if (mirror) 1f - tTip.x else tTip.x).coerceIn(0f, 1f) * w
                        val ty = tTip.y.coerceIn(0f, 1f) * h
                        val ix = (if (mirror) 1f - iTip.x else iTip.x).coerceIn(0f, 1f) * w
                        val iy = iTip.y.coerceIn(0f, 1f) * h
                        val mx = (tx + ix) * 0.5f
                        val my = (ty + iy) * 0.5f
                        val dist = sqrt((ix - tx) * (ix - tx) + (iy - ty) * (iy - ty))
                        val radius = (dist * 0.55f).coerceIn(14f, 44f)
                        val arcColor = if (pinchDistanceRatio < 0.35f) glass.success else glass.ambientPurple
                        val angle = Math.toDegrees(atan2((iy - ty).toDouble(), (ix - tx).toDouble())).toFloat() - 55f
                        drawArc(
                            color = arcColor,
                            startAngle = angle,
                            sweepAngle = 110f + (1f - pinchDistanceRatio.coerceIn(0f, 1f)) * 130f,
                            useCenter = false,
                            topLeft = Offset(mx - radius, my - radius),
                            size = Size(radius * 2f, radius * 2f),
                            style = Stroke(width = 3f, cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // 3. Pose upper-body skeleton + vertical posture guide line
            if (overlayConfig.showSkeletonOrMesh && poseFrame != null && poseFrame.isPresent && poseFrame.landmarks.size >= 25) {
                val p = poseFrame.landmarks
                val locked = hysteresisState == HysteresisState.TRIGGERED || hysteresisState == HysteresisState.ARMED
                val boneColor = if (locked) glass.success else glass.ambientBlue.copy(alpha = 0.88f)
                // Vertical posture alignment centerline between shoulders & hips
                val ls = p[11]; val rs = p[12]; val lh = p[23]; val rh = p[24]
                val sMidX = (if (mirror) 1f - (ls.x + rs.x) * 0.5f else (ls.x + rs.x) * 0.5f).coerceIn(0f, 1f) * w
                val sMidY = ((ls.y + rs.y) * 0.5f).coerceIn(0f, 1f) * h
                val hMidX = (if (mirror) 1f - (lh.x + rh.x) * 0.5f else (lh.x + rh.x) * 0.5f).coerceIn(0f, 1f) * w
                val hMidY = ((lh.y + rh.y) * 0.5f).coerceIn(0f, 1f) * h
                drawLine(
                    color = boneColor.copy(alpha = 0.45f),
                    start = Offset(sMidX, sMidY),
                    end = Offset(hMidX, hMidY),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round
                )
                for ((s, e) in POSE_UPPER_BONES) {
                    val a = p[s]
                    val b = p[e]
                    val ax = (if (mirror) 1f - a.x else a.x).coerceIn(0f, 1f) * w
                    val ay = a.y.coerceIn(0f, 1f) * h
                    val bx = (if (mirror) 1f - b.x else b.x).coerceIn(0f, 1f) * w
                    val by = b.y.coerceIn(0f, 1f) * h
                    drawLine(
                        color = boneColor,
                        start = Offset(ax, ay),
                        end = Offset(bx, by),
                        strokeWidth = if (locked) 5f else 4f,
                        cap = StrokeCap.Round
                    )
                }
                for (idx in intArrayOf(0, 11, 12, 13, 14, 15, 16, 23, 24)) {
                    val lm = p[idx]
                    val px = (if (mirror) 1f - lm.x else lm.x).coerceIn(0f, 1f) * w
                    val py = lm.y.coerceIn(0f, 1f) * h
                    drawCircle(color = if (locked) glass.success else glass.ambientBlue, radius = 9f, center = Offset(px, py), alpha = 0.35f)
                    drawCircle(color = Color.White, radius = 5.5f, center = Offset(px, py))
                }
            }

            // 4. Head Yaw/Pitch/Roll 3D-style gizmo with dead-zone ring & directional guide lines
            if (overlayConfig.showHeadGizmo && headPose != null) {
                val r = (minOf(w, h) * 0.14f).coerceIn(32f, 64f)
                val cx = w - r - 18f
                val cy = r + 42f
                val yawNorm = (headPose.relativeYawDeg / 35f).coerceIn(-1f, 1f)
                val pitchNorm = (headPose.relativePitchDeg / 25f).coerceIn(-1f, 1f)
                val headActive = kotlin.math.abs(yawNorm) > 0.32f || kotlin.math.abs(pitchNorm) > 0.32f
                val ringColor = if (headActive) glass.success else glass.ambientPurple.copy(alpha = 0.72f)
                drawCircle(
                    color = Color(0x99000000),
                    radius = r,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = ringColor,
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = if (headActive) 3f else 2f)
                )
                // Inner dead-zone ring
                drawCircle(
                    color = Color(0x44FFFFFF),
                    radius = r * 0.28f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.2f)
                )
                // Crosshair axes
                drawLine(Color(0x44FFFFFF), Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 1f)
                drawLine(Color(0x44FFFFFF), Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 1f)
                // Roll indicator bar
                val rollRad = Math.toRadians(headPose.relativeRollDeg.toDouble())
                val rx = kotlin.math.cos(rollRad).toFloat() * r * 0.7f
                val ry = kotlin.math.sin(rollRad).toFloat() * r * 0.7f
                drawLine(
                    color = glass.warning,
                    start = Offset(cx - rx, cy - ry),
                    end = Offset(cx + rx, cy + ry),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round
                )
                // Yaw/Pitch vector line + tip marker
                val vx = cx + (if (mirror) -yawNorm else yawNorm) * (r * 0.78f)
                val vy = cy + pitchNorm * (r * 0.78f)
                drawLine(
                    color = if (headActive) glass.success else glass.ambientBlue,
                    start = Offset(cx, cy),
                    end = Offset(vx, vy),
                    strokeWidth = if (headActive) 4f else 3f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = if (headActive) glass.success else Color.White, radius = 6f, center = Offset(vx, vy))
            }
        }

        // Face blendshape mini-meters (left edge)
        if (overlayConfig.showSkeletonOrMesh && blendshapes != null &&
            (trackingMode == TrackingMode.FACE_EXPRESSION || trackingMode == TrackingMode.FUSION)
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x99000000))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .width(96.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BlendMeter("BLINK L", blendshapes.leftBlink, glass.ambientBlue)
                BlendMeter("BLINK R", blendshapes.rightBlink, glass.ambientBlue)
                BlendMeter("BROW", blendshapes.browInnerUp, glass.ambientPurple)
                BlendMeter("JAW", blendshapes.jawOpen, glass.warning)
                val smile = ((blendshapes.mouthSmileLeft + blendshapes.mouthSmileRight) * 0.5f)
                BlendMeter("SMILE", smile, glass.success)
            }
        }

        // "GOT IT!" Movement Confirmation Badge (bottom-center)
        val movementLocked = hysteresisState == HysteresisState.TRIGGERED ||
            hysteresisState == HysteresisState.ARMED ||
            pinchDistanceRatio < 0.30f
        if (movementLocked) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(glass.success.copy(alpha = 0.22f))
                    .border(1.2.dp, glass.success, RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "● GOT IT • ${diagnostics.lastGesture.ifBlank { trackingMode.displayName }}",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // FPS / p50 / p95 / Thermal HUD
        if (overlayConfig.showFpsHud) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudPill(
                    text = "${trackingMode.shortCode} • ${hysteresisState.name}",
                    color = if (movementLocked) glass.success else glass.ambientBlue
                )
                val thermalColor = when (diagnostics.thermalState) {
                    ThermalGuardState.NORMAL -> glass.success
                    ThermalGuardState.WARM -> glass.warning
                    ThermalGuardState.THROTTLED, ThermalGuardState.LOW_BATTERY -> glass.danger
                }
                val lat = if (diagnostics.latencyP50Ms > 0f || diagnostics.latencyP95Ms > 0f) {
                    "%.0f FPS • %.0f/%.0fms".format(diagnostics.cameraFps, diagnostics.latencyP50Ms, diagnostics.latencyP95Ms)
                } else {
                    "%.0f FPS • %dms".format(diagnostics.cameraFps, diagnostics.inferenceTimeMs)
                }
                HudPill(text = lat, color = thermalColor)
            }
        }
    }
}

@Composable
private fun BlendMeter(label: String, value: Float, color: Color) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
            Text(
                "${(value.coerceIn(0f, 1f) * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = color
            )
        }
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = color,
            trackColor = Color(0x22FFFFFF)
        )
    }
}

@Composable
private fun HudPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xAA000000))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = color
        )
    }
}
