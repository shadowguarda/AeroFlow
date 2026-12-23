package com.aeroflow.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.model.ThermalGuardState
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.components.GlassCard
import com.aeroflow.ui.components.LiveSkeletonCanvas
import com.aeroflow.ui.components.MetricBadge
import com.aeroflow.ui.components.NowPlayingMiniBar
import com.aeroflow.ui.components.SectionHeader
import com.aeroflow.ui.components.StatusPill
import com.aeroflow.ui.components.ToggleRow
import com.aeroflow.ui.theme.LocalAeroGlass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    onNavigateToProfiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalAeroGlass.current
    var showSkeleton by remember { mutableStateOf(true) }
    val activeProfileName = state.activeProfile?.name ?: state.diagnostics.activeProfileName
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val enabled = state.settings.masterEnabled
    val isLowLight = enabled && state.diagnostics.lowLightDetected
    val isThermalGuarded = enabled && (
        state.diagnostics.thermalState == ThermalGuardState.THROTTLED ||
            state.diagnostics.thermalState == ThermalGuardState.LOW_BATTERY
        )
    val heroColor = when {
        !enabled -> glass.subtleText
        isThermalGuarded -> glass.danger
        isLowLight -> glass.warning
        else -> glass.ambientBlue
    }
    val heroLabel = when {
        !enabled -> "STOPPED"
        isThermalGuarded -> "THERMAL GUARD"
        isLowLight -> "LOW LIGHT"
        else -> "TRACKING"
    }
    val infiniteTransition = rememberInfiniteTransition(label = "heroPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (enabled) 1.16f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item(key = "home_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "AeroFlow",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Offline Air-Gesture Control",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.subtleText
                    )
                }
                StatusPill(
                    label = activeProfileName,
                    active = true,
                    activeColor = glass.ambientBlue,
                    icon = Icons.Rounded.Apps,
                    onClick = onNavigateToProfiles
                )
            }
        }

        // Phase 4: Now Playing Mini Bar with accurate ±seek
        item(key = "now_playing_bar") {
            NowPlayingMiniBar(
                nowPlaying = state.mediaNowPlaying,
                seekStepSeconds = state.settings.mediaSeekStepSeconds,
                onPlayPause = actions::onMediaPlayPause,
                onSeekBackward = { actions.onMediaSeekBySeconds(-state.settings.mediaSeekStepSeconds) },
                onSeekForward = { actions.onMediaSeekBySeconds(state.settings.mediaSeekStepSeconds) },
                onOpenListenerSettings = actions::onOpenNotificationListenerSettings
            )
        }

        // Phase 4: Ring Launcher & Quick Tools triggers
        item(key = "phase4_quick_triggers") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = actions::onOpenRingLauncher,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Ring Launcher", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = actions::onToggleQuickTools,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Quick Tools", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Master On/Off Card with Pulsing Hero Status Ring
        item(key = "home_master_toggle", contentType = "hero") {
            GlassCard(highlighted = enabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.size(54.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (enabled) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .scale(pulseScale)
                                        .clip(CircleShape)
                                        .border(1.5.dp, heroColor.copy(alpha = 0.4f), CircleShape)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(heroColor.copy(alpha = if (enabled) 0.2f else 0.08f))
                                    .border(1.5.dp, heroColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = heroColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (enabled) "Engine Active" else "Engine Paused",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                StatusPill(
                                    label = heroLabel,
                                    active = enabled && !isLowLight,
                                    activeColor = glass.ambientBlue,
                                    inactiveColor = heroColor
                                )
                            }
                            Text(
                                text = if (enabled) {
                                    "Tracking ${state.diagnostics.handsDetected} hand(s) • ${state.settings.performancePreset.displayName}"
                                } else {
                                    "Tap switch to start offline hand tracking"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.subtleText
                            )
                        }
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = actions::onToggleMaster
                    )
                }
            }
        }

        // Subtle low-light hint banner
        if (isLowLight) {
            item(key = "home_status_banner", contentType = "banner") {
                GlassCard(
                    highlighted = false,
                    contentPadding = 12.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = glass.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (state.diagnostics.exposureCompensationActive) {
                                "Low light detected — auto exposure boost active. Move closer to a light source for best tracking."
                            } else {
                                "Low light detected. Move closer to a light source for steadier hand recognition."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.warning
                        )
                    }
                }
            }
        }

        // Mode Switcher Carousel (Hand | Head | Face/Eye | Pose | Fusion) + Model Status + Recenter
        item(key = "home_quick_metrics", contentType = "metrics") {
            GlassCard(contentPadding = 14.dp) {
                SectionHeader(
                    title = "Tracking Mode",
                    subtitle = state.settings.trackingMode.description,
                    trailing = {
                        OutlinedButton(
                            onClick = actions::onRecenterNeutralPose,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CenterFocusStrong,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Recenter", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrackingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.settings.trackingMode == mode,
                            onClick = { actions.onTrackingModeChanged(mode) },
                            label = { Text("${mode.shortCode} • ${mode.displayName.substringBefore(" ")}") }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill("Hand Model", state.modelAssetStatus.handReady, activeColor = glass.success, inactiveColor = glass.warning)
                    StatusPill("Face Model", state.modelAssetStatus.faceReady, activeColor = glass.success, inactiveColor = glass.warning)
                    StatusPill("Pose Model", state.modelAssetStatus.poseReady, activeColor = glass.success, inactiveColor = glass.warning)
                }
                Spacer(Modifier.height(8.dp))
                val uptimeSec = (state.diagnostics.sessionUptimeMs / 1000L).coerceAtLeast(0L)
                val uptimeLabel = "%d:%02d".format(uptimeSec / 60L, uptimeSec % 60L)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricBadge("UPTIME", uptimeLabel, Modifier.weight(1f))
                    MetricBadge("BATTERY", "${state.diagnostics.batteryPercent}%", Modifier.weight(1f), accent = if (state.diagnostics.batteryPercent <= state.settings.lowBatteryThresholdPct) glass.danger else glass.success)
                    MetricBadge("FPS", "%.1f".format(state.diagnostics.cameraFps), Modifier.weight(1f), accent = glass.ambientBlue)
                }
            }
        }

        // Embedded Live Monitor Card (shared single-stream preview + expand to fullscreen)
        item(key = "home_live_monitor", contentType = "monitor") {
            EmbeddedLiveMonitorCard(
                state = state,
                actions = actions
            )
        }

        // Permission status pills
        item(key = "home_active_profile", contentType = "section") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Permissions",
                    subtitle = if (state.permissions.allGranted) "All ready" else "Tap any pill to grant"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        label = "Camera",
                        active = state.permissions.cameraGranted,
                        icon = Icons.Rounded.CameraAlt,
                        onClick = actions::onRequestCameraPermission
                    )
                    StatusPill(
                        label = "Accessibility",
                        active = state.permissions.accessibilityEnabled,
                        icon = Icons.Rounded.AccessibilityNew,
                        onClick = actions::onOpenAccessibilitySettings
                    )
                    StatusPill(
                        label = "Overlay",
                        active = state.permissions.overlayGranted,
                        icon = Icons.Rounded.Layers,
                        onClick = actions::onRequestOverlayPermission
                    )
                    StatusPill(
                        label = "Notifications",
                        active = state.permissions.notificationsGranted,
                        icon = Icons.Rounded.Notifications,
                        onClick = actions::onRequestNotificationPermission
                    )
                }
            }
        }

        // Live hand/gesture readout + skeleton toggle
        item(key = "home_quick_actions", contentType = "card") {
            GlassCard {
                SectionHeader(
                    title = "Live Hand Monitor",
                    subtitle = state.latestGesture?.let {
                        "Last: ${it.identifier.displayName} (${(it.confidence * 100).toInt()}%)"
                    } ?: "Waiting for hand gesture…",
                    trailing = {
                        TextButton(onClick = { showSkeleton = !showSkeleton }) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (showSkeleton) "Hide" else "Show")
                        }
                    }
                )
                AnimatedVisibility(visible = showSkeleton) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        LiveSkeletonCanvas(
                            handFrames = state.handFrames,
                            fps = state.diagnostics.cameraFps,
                            inferenceTimeMs = state.diagnostics.inferenceTimeMs,
                            gestureLabel = state.latestGesture?.identifier?.displayName,
                            confidence = state.latestGesture?.confidence ?: 0f,
                            hysteresisState = state.hysteresisState,
                            fingertipTrail = state.fingertipTrail,
                            pinchDistanceRatio = state.pinchDistanceRatio,
                            latencyP50Ms = state.diagnostics.latencyP50Ms,
                            latencyP95Ms = state.diagnostics.latencyP95Ms,
                            height = 196.dp
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricBadge(
                        label = "FPS",
                        value = "%.1f".format(state.diagnostics.cameraFps),
                        modifier = Modifier.weight(1f)
                    )
                    MetricBadge(
                        label = "LATENCY",
                        value = "${state.diagnostics.inferenceTimeMs} ms",
                        modifier = Modifier.weight(1f)
                    )
                    MetricBadge(
                        label = "SESSION",
                        value = "${state.sessionGestureCount}",
                        modifier = Modifier.weight(1f),
                        accent = glass.success
                    )
                }
            }
        }

        // 3-way performance preset switcher
        item(key = "home_media_controls", contentType = "card") {
            GlassCard {
                SectionHeader(
                    title = "Performance Preset",
                    subtitle = state.settings.performancePreset.description
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PerformancePreset.entries.forEach { preset ->
                        val selected = state.settings.performancePreset == preset
                        val shape = RoundedCornerShape(14.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    else glass.pillBackground
                                )
                                .border(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else glass.cardBorder,
                                    shape
                                )
                                .clickable { actions.onSelectPreset(preset) }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = preset.displayName.replace("Battery Saver", "Saver"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${preset.minFps}-${preset.maxFps} FPS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.subtleText
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Toggles
        item(key = "home_vendor_battery", contentType = "card") {
            GlassCard {
                SectionHeader(title = "Quick Toggles")
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    title = "Air Mouse",
                    subtitle = "Control an on-screen cursor with your index finger",
                    icon = Icons.Rounded.Mouse,
                    checked = state.settings.airMouseEnabled,
                    onCheckedChange = { enabled ->
                        actions.onUpdateSettings { it.copy(airMouseEnabled = enabled) }
                    }
                )
                ToggleRow(
                    title = "Smart Scroll",
                    subtitle = "Hands-free scrolling & Reels/Shorts flicks",
                    icon = Icons.Rounded.SwapVert,
                    checked = state.settings.smartScrollConfig.enabled,
                    onCheckedChange = { enabled ->
                        actions.onUpdateSettings {
                            it.copy(smartScrollConfig = it.smartScrollConfig.copy(enabled = enabled))
                        }
                    }
                )
                ToggleRow(
                    title = "Floating Panel",
                    subtitle = "Compact overlay bubble and gesture badge",
                    icon = Icons.Rounded.Bolt,
                    checked = state.settings.overlayConfig.enabled,
                    onCheckedChange = { enabled ->
                        actions.onUpdateSettings {
                            it.copy(overlayConfig = it.overlayConfig.copy(enabled = enabled))
                        }
                    }
                )
            }
        }

        // Recent Gestures
        item(key = "home_replay_debugger", contentType = "card") {
            GlassCard {
                SectionHeader(
                    title = "Recent Gestures",
                    subtitle = "${state.recentHistory.size} recorded locally",
                    trailing = {
                        if (state.recentHistory.isNotEmpty()) {
                            TextButton(onClick = actions::onClearHistory) {
                                Text("Clear")
                            }
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                if (state.recentHistory.isEmpty()) {
                    Text(
                        text = "No gestures triggered yet. Enable the engine and perform a gesture.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.subtleText
                    )
                } else {
                    state.recentHistory.take(8).forEachIndexed { idx, item ->
                        if (idx > 0) Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(glass.pillBackground)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.gestureName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "→ ${item.actionName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${(item.confidence * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = glass.success
                                )
                                Text(
                                    text = timeFormat.format(Date(item.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.subtleText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
