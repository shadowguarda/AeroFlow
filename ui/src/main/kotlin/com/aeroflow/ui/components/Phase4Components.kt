package com.aeroflow.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroflow.core.model.CursorSkin
import com.aeroflow.core.model.LandmarkReplayFrame
import com.aeroflow.core.model.MediaNowPlaying
import com.aeroflow.core.model.SleepGuardState
import com.aeroflow.core.model.VendorBatteryInfo
import com.aeroflow.ui.theme.LocalAeroGlass

private val PurpleAccent = Color(0xFF8B5CF6)
private val BlueAccent = Color(0xFF38BDF8)
private val GlassCardTop = Color(0xFF151622)
private val GlassCardBottom = Color(0xFF0A0B10)
private val TopEdgeStroke = Color(0x38FFFFFF)

/**
 * Compact AMOLED Liquid Glass Now Playing bar with accurate ±seek buttons.
 * Falls back cleanly to media keys when Notification Listener access is not granted.
 */
@Composable
fun NowPlayingMiniBar(
    nowPlaying: MediaNowPlaying,
    seekStepSeconds: Int,
    onPlayPause: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(GlassCardTop, GlassCardBottom)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(TopEdgeStroke, Color(0x12FFFFFF))),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (nowPlaying.isPlaying) {
                            Brush.linearGradient(listOf(PurpleAccent, BlueAccent))
                        } else {
                            Brush.linearGradient(listOf(Color(0xFF232535), Color(0xFF171823)))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (nowPlaying.isPlaying) "II" else "▶",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (nowPlaying.hasSession && nowPlaying.title.isNotBlank()) {
                        nowPlaying.title
                    } else if (nowPlaying.listenerGranted) {
                        "No active media session"
                    } else {
                        "Media Controls Ready"
                    },
                    color = Color(0xFFF8FAFC),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (nowPlaying.hasSession && nowPlaying.artist.isNotBlank()) {
                        nowPlaying.artist
                    } else if (!nowPlaying.listenerGranted) {
                        "Media key fallback · tap to enable live metadata"
                    } else {
                        "Offline session listener active"
                    },
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (!nowPlaying.listenerGranted) {
                        Modifier.clickable(onClick = onOpenListenerSettings)
                    } else {
                        Modifier
                    }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniGlassActionChip(label = "-${seekStepSeconds}s", onClick = onSeekBackward)
                MiniGlassActionChip(
                    label = if (nowPlaying.isPlaying) "Pause" else "Play",
                    accent = true,
                    onClick = onPlayPause
                )
                MiniGlassActionChip(label = "+${seekStepSeconds}s", onClick = onSeekForward)
            }
        }
    }
}

/**
 * Visible badge shown when Sleep & Away Guard detects closing eyes, away state, or auto-pause.
 */
@Composable
fun SleepGuardResumeBadge(
    state: SleepGuardState,
    onResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = state != SleepGuardState.AWAKE,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        val (title, subtitle, accentColor) = when (state) {
            SleepGuardState.EYES_CLOSING -> Triple(
                "Eyes Closing Detected",
                "Sleep Guard will auto-pause soon if eyes stay closed",
                Color(0xFFF59E0B)
            )
            SleepGuardState.AWAY -> Triple(
                "User Away",
                "No face/hand detected — preparing to pause",
                BlueAccent
            )
            SleepGuardState.AUTO_PAUSED -> Triple(
                "Auto-Paused by Sleep Guard",
                "Tracking paused to save battery & prevent misfires",
                PurpleAccent
            )
            SleepGuardState.AWAKE -> Triple("", "", Color.Transparent)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(accentColor.copy(alpha = 0.14f))
                .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    maxLines = 2
                )
            }
            if (state == SleepGuardState.AUTO_PAUSED) {
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onResume,
                    colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Resume", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * 3-Second RAM-only Landmark Replay Debugger Card (zero video/photos saved).
 * Shows confidence sparkline, latest misfire reason, and one-tap "Tune Threshold".
 */
@Composable
fun ReplayDebuggerCard(
    frames: List<LandmarkReplayFrame>,
    misfireReason: String?,
    onTuneThreshold: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(GlassCardTop, GlassCardBottom)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(TopEdgeStroke, Color(0x12FFFFFF))),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "3s Landmark Replay (RAM-only)",
                    color = Color(0xFFF8FAFC),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${frames.size} normalized frames · zero video/images saved",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
            OutlinedButton(
                onClick = onTuneThreshold,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Tune Threshold", fontSize = 11.sp, color = BlueAccent)
            }
        }

        // Confidence sparkline with zero allocations inside draw block
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF06070B))
        ) {
            val midY = size.height * 0.5f
            drawLine(
                color = Color(0x33FFFFFF),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.5f,
                pathEffect = dashEffect
            )
            val count = frames.size
            if (count >= 2) {
                val stepX = size.width / (count - 1).coerceAtLeast(1)
                var i = 0
                while (i < count - 1) {
                    val f1 = frames[i].confidence.coerceIn(0f, 1f)
                    val f2 = frames[i + 1].confidence.coerceIn(0f, 1f)
                    val x1 = i * stepX
                    val y1 = size.height * (1f - f1)
                    val x2 = (i + 1) * stepX
                    val y2 = size.height * (1f - f2)
                    drawLine(
                        color = if (f2 >= 0.6f) BlueAccent else Color(0xFFF59E0B),
                        start = Offset(x1, y1),
                        end = Offset(x2, y2),
                        strokeWidth = 3f
                    )
                    i++
                }
            }
        }

        Text(
            text = misfireReason?.let { "Last misfire: $it" }
                ?: "No recent misfires detected in the last 3 seconds",
            color = if (misfireReason != null) Color(0xFFFCD34D) else Color(0xFF94A3B8),
            fontSize = 11.sp
        )
    }
}

/**
 * OEM Battery Survival Card with safe one-tap intents to Unrestricted Battery & Autostart.
 */
@Composable
fun VendorBatterySurvivalCard(
    info: VendorBatteryInfo,
    onOpenUnrestrictedBattery: () -> Unit,
    onOpenAutostart: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(GlassCardTop, GlassCardBottom)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(TopEdgeStroke, Color(0x12FFFFFF))),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Battery Survival · ${info.oemFamily}",
                color = Color(0xFFF8FAFC),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = info.manufacturer.uppercase(),
                color = BlueAccent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = info.guidance,
            color = Color(0xFF94A3B8),
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (info.supportsUnrestrictedBattery) {
                Button(
                    onClick = onOpenUnrestrictedBattery,
                    colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Unrestricted", fontSize = 12.sp, color = Color.White)
                }
            }
            if (info.supportsAutostart) {
                OutlinedButton(
                    onClick = onOpenAutostart,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Autostart", fontSize = 12.sp, color = BlueAccent)
                }
            }
        }
    }
}

/**
 * 4-skin Air Cursor picker with lightweight vector previews (zero draw allocations).
 */
@Composable
fun CursorSkinPicker(
    selectedSkin: CursorSkin,
    onSelectSkin: (CursorSkin) -> Unit,
    modifier: Modifier = Modifier
) {
    val skins = remember { CursorSkin.entries }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        skins.forEach { skin ->
            val selected = skin == selectedSkin
            val label = when (skin) {
                CursorSkin.NEON_RING -> "Neon"
                CursorSkin.MINIMAL_DOT -> "Dot"
                CursorSkin.PRECISION_CROSSHAIR -> "Cross"
                CursorSkin.GLASS_POINTER -> "Glass"
                CursorSkin.CLASSIC_ARROW -> "Arrow"
                CursorSkin.CUSTOM -> "Custom"
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) PurpleAccent.copy(alpha = 0.22f) else Color(0xFF101119)
                    )
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) PurpleAccent else Color(0x26FFFFFF),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelectSkin(skin) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Canvas(modifier = Modifier.size(26.dp)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension * 0.34f
                    when (skin) {
                        CursorSkin.NEON_RING -> {
                            drawCircle(color = BlueAccent, radius = r, center = c, style = Stroke(width = 4f))
                            drawCircle(color = Color.White, radius = r * 0.28f, center = c)
                        }
                        CursorSkin.MINIMAL_DOT -> {
                            drawCircle(color = Color.White, radius = r * 0.5f, center = c)
                        }
                        CursorSkin.PRECISION_CROSSHAIR -> {
                            drawLine(BlueAccent, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 2.5f)
                            drawLine(BlueAccent, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 2.5f)
                            drawCircle(color = PurpleAccent, radius = r * 0.3f, center = c, style = Stroke(width = 2f))
                        }
                        CursorSkin.GLASS_POINTER -> {
                            drawCircle(color = Color(0x44FFFFFF), radius = r, center = c)
                            drawCircle(color = Color(0xCCFFFFFF), radius = r, center = c, style = Stroke(width = 2.5f))
                        }
                        CursorSkin.CLASSIC_ARROW -> {
                            drawLine(Color.White, Offset(c.x - r * 0.6f, c.y - r * 0.7f), Offset(c.x - r * 0.6f, c.y + r * 0.7f), strokeWidth = 3f)
                            drawLine(Color.White, Offset(c.x - r * 0.6f, c.y - r * 0.7f), Offset(c.x + r * 0.7f, c.y + r * 0.1f), strokeWidth = 3f)
                        }
                        CursorSkin.CUSTOM -> {
                            drawCircle(color = PurpleAccent, radius = r * 0.85f, center = c, style = Stroke(width = 3f))
                            drawCircle(color = BlueAccent, radius = r * 0.35f, center = c)
                        }
                    }
                }
                Text(
                    text = label,
                    color = if (selected) Color.White else Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun MiniGlassActionChip(
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (accent) PurpleAccent.copy(alpha = 0.28f) else Color(0x1AFFFFFF))
            .border(
                width = 1.dp,
                color = if (accent) PurpleAccent else Color(0x28FFFFFF),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
