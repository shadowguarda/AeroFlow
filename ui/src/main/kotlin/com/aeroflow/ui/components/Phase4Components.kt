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
import com.aeroflow.ui.theme.LocalAeroThemeTokens
import com.aeroflow.ui.theme.hudCornerTicks
import com.aeroflow.ui.theme.liquidGlassSurface

/**
 * Theme-aware Liquid Glass Now Playing bar with accurate ±seek buttons.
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
    val tokens = LocalAeroThemeTokens.current
    val shape = remember(tokens.cardCornerDp) { RoundedCornerShape(tokens.cardCornerDp) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(tokens = tokens, shape = shape)
            .hudCornerTicks(tokens)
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
                            Brush.linearGradient(listOf(tokens.primaryAccent, tokens.secondaryAccent))
                        } else {
                            Brush.linearGradient(listOf(tokens.pillBackground, tokens.pillBackground))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (nowPlaying.isPlaying) "II" else "▶",
                    color = if (nowPlaying.isPlaying) tokens.onAccent else tokens.onSurface,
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
                    color = tokens.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (nowPlaying.hasSession && nowPlaying.artist.isNotBlank()) {
                        nowPlaying.artist
                    } else if (!nowPlaying.listenerGranted) {
                        "Media key fallback · tap to enable metadata"
                    } else {
                        "Offline session listener active"
                    },
                    color = tokens.subtleText,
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
 * Retained for compatibility; hidden when auto-pause is removed.
 */
@Composable
fun SleepGuardResumeBadge(
    state: SleepGuardState,
    onResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAeroThemeTokens.current
    AnimatedVisibility(
        visible = state != SleepGuardState.AWAKE,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(tokens.cardCornerDp))
                .background(tokens.primaryAccent.copy(alpha = 0.14f))
                .border(1.dp, tokens.primaryAccent.copy(alpha = 0.55f), RoundedCornerShape(tokens.cardCornerDp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = state.name.replace('_', ' '),
                color = tokens.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (state == SleepGuardState.AUTO_PAUSED) {
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onResume,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Resume", color = tokens.onAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * 3-Second RAM-only Landmark Replay Debugger Card (zero video/photos saved).
 */
@Composable
fun ReplayDebuggerCard(
    frames: List<LandmarkReplayFrame>,
    misfireReason: String?,
    onTuneThreshold: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAeroThemeTokens.current
    val shape = remember(tokens.cardCornerDp) { RoundedCornerShape(tokens.cardCornerDp) }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(tokens = tokens, shape = shape)
            .hudCornerTicks(tokens)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "3s Landmark Replay (RAM-only)",
                    color = tokens.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${frames.size} normalized frames · zero video saved",
                    color = tokens.subtleText,
                    fontSize = 11.sp
                )
            }
            OutlinedButton(
                onClick = onTuneThreshold,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Tune", fontSize = 11.sp, color = tokens.primaryAccent)
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (tokens.isDark) Color(0xFF06070B) else tokens.pillBackground)
        ) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            val midY = size.height * 0.5f
            drawLine(
                color = tokens.subtleText.copy(alpha = 0.35f),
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
                        color = if (f2 >= 0.6f) tokens.primaryAccent else tokens.warning,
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
            color = if (misfireReason != null) tokens.warning else tokens.subtleText,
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
    val tokens = LocalAeroThemeTokens.current
    val shape = remember(tokens.cardCornerDp) { RoundedCornerShape(tokens.cardCornerDp) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(tokens = tokens, shape = shape)
            .hudCornerTicks(tokens)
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
                color = tokens.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = info.manufacturer.uppercase(),
                color = tokens.primaryAccent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = info.guidance,
            color = tokens.subtleText,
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
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Unrestricted", fontSize = 12.sp, color = tokens.onAccent)
                }
            }
            if (info.supportsAutostart) {
                OutlinedButton(
                    onClick = onOpenAutostart,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Autostart", fontSize = 12.sp, color = tokens.primaryAccent)
                }
            }
        }
    }
}

/**
 * Compact 6-skin Air Cursor picker using active theme tokens.
 */
@Composable
fun CursorSkinPicker(
    selectedSkin: CursorSkin,
    onSelectSkin: (CursorSkin) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAeroThemeTokens.current
    val skins = remember { CursorSkin.entries }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                    .background(if (selected) tokens.pillActiveBg else tokens.pillBackground)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) tokens.primaryAccent else tokens.cardBorder,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelectSkin(skin) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Canvas(modifier = Modifier.size(22.dp)) {
                    if (size.width <= 1f || size.height <= 1f) return@Canvas
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension * 0.34f
                    val fg = if (selected) tokens.pillActiveFg else tokens.onSurface
                    when (skin) {
                        CursorSkin.NEON_RING -> {
                            drawCircle(color = tokens.primaryAccent, radius = r, center = c, style = Stroke(width = 3.5f))
                            drawCircle(color = fg, radius = r * 0.28f, center = c)
                        }
                        CursorSkin.MINIMAL_DOT -> {
                            drawCircle(color = fg, radius = r * 0.5f, center = c)
                        }
                        CursorSkin.PRECISION_CROSSHAIR -> {
                            drawLine(fg, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 2f)
                            drawLine(fg, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 2f)
                        }
                        CursorSkin.GLASS_POINTER -> {
                            drawCircle(color = fg.copy(alpha = 0.25f), radius = r, center = c)
                            drawCircle(color = fg, radius = r, center = c, style = Stroke(width = 2f))
                        }
                        CursorSkin.CLASSIC_ARROW -> {
                            drawLine(fg, Offset(c.x - r * 0.55f, c.y - r * 0.65f), Offset(c.x - r * 0.55f, c.y + r * 0.65f), strokeWidth = 2.5f)
                            drawLine(fg, Offset(c.x - r * 0.55f, c.y - r * 0.65f), Offset(c.x + r * 0.65f, c.y + r * 0.1f), strokeWidth = 2.5f)
                        }
                        CursorSkin.CUSTOM -> {
                            drawCircle(color = tokens.secondaryAccent, radius = r * 0.8f, center = c, style = Stroke(width = 2.5f))
                            drawCircle(color = fg, radius = r * 0.32f, center = c)
                        }
                    }
                }
                Text(
                    text = label,
                    color = if (selected) tokens.pillActiveFg else tokens.subtleText,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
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
    val tokens = LocalAeroThemeTokens.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (accent) tokens.pillActiveBg else tokens.pillBackground)
            .border(
                width = 1.dp,
                color = if (accent) tokens.primaryAccent else tokens.cardBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (accent) tokens.pillActiveFg else tokens.onSurface,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
