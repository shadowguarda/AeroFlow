package com.aeroflow.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.AccentColor
import com.aeroflow.core.model.AppIconVariant
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.model.ThemeMode
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.components.CursorSkinPicker
import com.aeroflow.ui.components.GlassCard
import com.aeroflow.ui.components.LabeledSliderRow
import com.aeroflow.ui.components.MetricBadge
import com.aeroflow.ui.components.ReplayDebuggerCard
import com.aeroflow.ui.components.SectionHeader
import com.aeroflow.ui.components.StatusPill
import com.aeroflow.ui.components.ToggleRow
import com.aeroflow.ui.components.VendorBatterySurvivalCard
import com.aeroflow.ui.theme.LocalAeroGlass

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    onRequestExport: () -> Unit,
    onRequestImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalAeroGlass.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val s = state.settings

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Theme, tracking tuning, diagnostics, and backup",
                style = MaterialTheme.typography.bodyMedium,
                color = glass.subtleText
            )
        }

        // Theme & Accent
        item {
            GlassCard {
                SectionHeader(title = "Appearance", subtitle = "AMOLED-first true black dark mode")
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val (label, swatchColor) = when (mode) {
                            ThemeMode.DARK -> "AMOLED Dark" to Color(0xFF000000)
                            ThemeMode.LIGHT -> "Light" to Color(0xFFF2F4F8)
                            ThemeMode.SYSTEM -> "System" to Color(0xFF64748B)
                            ThemeMode.MIDNIGHT_OCEAN -> "Midnight Ocean" to Color(0xFF38BDF8)
                            ThemeMode.CYBERPUNK_NEON -> "Cyberpunk Neon" to Color(0xFFEC4899)
                            ThemeMode.OBSIDIAN_ROSE -> "Obsidian Rose" to Color(0xFFFB7185)
                            ThemeMode.EMERALD_FOREST -> "Emerald Forest" to Color(0xFF10B981)
                            ThemeMode.SOLAR_DUSK -> "Solar Dusk" to Color(0xFFF59E0B)
                        }
                        FilterChip(
                            selected = s.themeMode == mode,
                            onClick = { actions.onUpdateSettings { it.copy(themeMode = mode) } },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(1.dp, Color(0x66FFFFFF), CircleShape)
                                )
                            },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Accent Color", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccentColor.entries.forEach { color ->
                        val selected = s.accentColor == color
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(color.hex))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable {
                                    actions.onUpdateSettings { it.copy(accentColor = color) }
                                }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("App Icon", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    "Some launchers may take a few seconds to refresh after switching icons.",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.subtleText
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppIconVariant.entries.chunked(2).forEach { rowVariants ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowVariants.forEach { variant ->
                                AppIconVariantCard(
                                    variant = variant,
                                    selected = s.appIconVariant == variant,
                                    onClick = {
                                        actions.onUpdateSettings { it.copy(appIconVariant = variant) }
                                        actions.onAppIconChanged(variant)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    title = "Haptic Feedback",
                    subtitle = "Subtle vibration ticks on gesture triggers and pinch clicks",
                    checked = s.hapticsEnabled,
                    onCheckedChange = { enabled ->
                        actions.onUpdateSettings { it.copy(hapticsEnabled = enabled, hapticFeedbackEnabled = enabled) }
                        actions.onHapticsToggled(enabled)
                    }
                )
            }
        }

        // Camera & Preset
        item {
            GlassCard {
                SectionHeader(title = "Camera & Performance")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PerformancePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = s.performancePreset == preset,
                            onClick = { actions.onSelectPreset(preset) },
                            label = { Text(preset.displayName.replace("Battery Saver", "Saver")) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    title = "Front Camera",
                    subtitle = if (s.useFrontCamera) "Using front-facing camera" else "Using rear camera",
                    checked = s.useFrontCamera,
                    onCheckedChange = { v -> actions.onUpdateSettings { it.copy(useFrontCamera = v) } }
                )
                ToggleRow(
                    title = "Mirror Hand Coordinates",
                    subtitle = "Natural left/right orientation for front camera",
                    checked = s.mirrorCamera,
                    onCheckedChange = { v -> actions.onUpdateSettings { it.copy(mirrorCamera = v) } }
                )
                ToggleRow(
                    title = "Experimental Gestures",
                    subtitle = "Enable air snap & two-hand zoom",
                    checked = s.enableExperimentalGestures,
                    onCheckedChange = { v -> actions.onUpdateSettings { it.copy(enableExperimentalGestures = v) } }
                )
            }
        }

        // Tracking & Tuning Sliders
        item {
            GlassCard {
                SectionHeader(title = "Gesture Tuning")
                Spacer(Modifier.height(6.dp))
                LabeledSliderRow(
                    title = "Confidence Threshold",
                    valueText = "${(s.minConfidenceThreshold * 100).toInt()}%",
                    value = s.minConfidenceThreshold,
                    valueRange = 0.45f..0.95f,
                    onValueChange = { v -> actions.onUpdateSettings { it.copy(minConfidenceThreshold = v) } }
                )
                LabeledSliderRow(
                    title = "Global Sensitivity",
                    valueText = "%.2fx".format(s.globalSensitivity),
                    value = s.globalSensitivity,
                    valueRange = 0.5f..2.0f,
                    onValueChange = { v -> actions.onUpdateSettings { it.copy(globalSensitivity = v) } }
                )
                LabeledSliderRow(
                    title = "Global Cooldown",
                    valueText = "${s.globalCooldownMs} ms",
                    value = s.globalCooldownMs.toFloat(),
                    valueRange = 100f..1500f,
                    onValueChange = { v -> actions.onUpdateSettings { it.copy(globalCooldownMs = v.toLong()) } }
                )
                LabeledSliderRow(
                    title = "Smoothing Alpha",
                    valueText = "%.2f".format(s.smartScrollConfig.smoothingAlpha),
                    value = s.smartScrollConfig.smoothingAlpha,
                    valueRange = 0.05f..0.9f,
                    onValueChange = { v ->
                        actions.onUpdateSettings {
                            it.copy(smartScrollConfig = it.smartScrollConfig.copy(smoothingAlpha = v))
                        }
                    }
                )
                LabeledSliderRow(
                    title = "Dead Zone",
                    valueText = "%.3f".format(s.smartScrollConfig.deadZone),
                    value = s.smartScrollConfig.deadZone,
                    valueRange = 0.0f..0.2f,
                    onValueChange = { v ->
                        actions.onUpdateSettings {
                            it.copy(smartScrollConfig = it.smartScrollConfig.copy(deadZone = v))
                        }
                    }
                )
            }
        }

        // Air Mouse & Smart Scroll
        item {
            GlassCard {
                SectionHeader(title = "Air Mouse & Smart Scroll")
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    title = "Air Mouse Mode",
                    checked = s.airMouseEnabled,
                    onCheckedChange = { v -> actions.onUpdateSettings { it.copy(airMouseEnabled = v) } }
                )
                LabeledSliderRow(
                    title = "Dwell Click Delay",
                    valueText = "${s.airMouseDwellClickMs} ms",
                    value = s.airMouseDwellClickMs.toFloat(),
                    valueRange = 300f..2000f,
                    onValueChange = { v -> actions.onUpdateSettings { it.copy(airMouseDwellClickMs = v.toLong()) } }
                )
                LabeledSliderRow(
                    title = "Cursor Size",
                    valueText = "${s.overlayConfig.cursorSizeDp.toInt()} dp",
                    value = s.overlayConfig.cursorSizeDp,
                    valueRange = 14f..40f,
                    onValueChange = { v ->
                        actions.onUpdateSettings { it.copy(overlayConfig = it.overlayConfig.copy(cursorSizeDp = v)) }
                    }
                )
                ToggleRow(
                    title = "Smart Scroll",
                    checked = s.smartScrollConfig.enabled,
                    onCheckedChange = { v ->
                        actions.onUpdateSettings { it.copy(smartScrollConfig = it.smartScrollConfig.copy(enabled = v)) }
                    }
                )
                LabeledSliderRow(
                    title = "Scroll Speed",
                    valueText = "%.2fx".format(s.smartScrollConfig.speedMultiplier),
                    value = s.smartScrollConfig.speedMultiplier,
                    valueRange = 0.4f..2.5f,
                    onValueChange = { v ->
                        actions.onUpdateSettings { it.copy(smartScrollConfig = it.smartScrollConfig.copy(speedMultiplier = v)) }
                    }
                )
                ToggleRow(
                    title = "Invert Scroll Direction",
                    checked = s.smartScrollConfig.invertDirection,
                    onCheckedChange = { v ->
                        actions.onUpdateSettings { it.copy(smartScrollConfig = it.smartScrollConfig.copy(invertDirection = v)) }
                    }
                )
            }
        }

        // Overlay / Floating Panel
        item {
            GlassCard {
                SectionHeader(title = "Floating Panel & Overlay")
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    title = "Enable Floating Panel",
                    checked = s.overlayConfig.enabled,
                    onCheckedChange = { v ->
                        actions.onUpdateSettings { it.copy(overlayConfig = it.overlayConfig.copy(enabled = v)) }
                    }
                )
                ToggleRow(
                    title = "Show Skeleton Overlay",
                    checked = s.overlayConfig.showSkeleton,
                    onCheckedChange = { v ->
                        actions.onUpdateSettings { it.copy(overlayConfig = it.overlayConfig.copy(showSkeleton = v)) }
                    }
                )
                ToggleRow(
                    title = "Show FPS Badge",
                    checked = s.overlayConfig.showFpsBadge,
                    onCheckedChange = { v ->
                        actions.onUpdateSettings { it.copy(overlayConfig = it.overlayConfig.copy(showFpsBadge = v)) }
                    }
                )
                LabeledSliderRow(
                    title = "Overlay Opacity",
                    valueText = "${(s.overlayConfig.opacity * 100).toInt()}%",
                    value = s.overlayConfig.opacity,
                    valueRange = 0.2f..1.0f,
                    onValueChange = { v ->
                        actions.onUpdateSettings { it.copy(overlayConfig = it.overlayConfig.copy(opacity = v)) }
                    }
                )
                LabeledSliderRow(
                    title = "Bubble Size",
                    valueText = "${s.overlayConfig.bubbleSizeDp.toInt()} dp",
                    value = s.overlayConfig.bubbleSizeDp,
                    valueRange = 36f..72f,
                    onValueChange = { v ->
                        actions.onUpdateSettings { it.copy(overlayConfig = it.overlayConfig.copy(bubbleSizeDp = v)) }
                    }
                )
            }
        }

        // Phase 3 Multi-Modal Defaults
        item {
            GlassCard {
                SectionHeader(
                    title = "Multi-Modal Tracking",
                    subtitle = "Head pose, eye expressions, intent clutch & safety"
                )
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    title = "Face Blendshapes",
                    subtitle = "Enable eye blinks, winks, brow raise & smile detection",
                    checked = s.faceBlendshapesEnabled,
                    onCheckedChange = { enabled ->
                        actions.onUpdateSettings { it.copy(faceBlendshapesEnabled = enabled) }
                        actions.onFaceBlendshapesToggled(enabled)
                    }
                )
                Spacer(Modifier.height(6.dp))
                Text("Intent Clutch", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.aeroflow.core.model.IntentClutchMode.entries.forEach { clutch ->
                        FilterChip(
                            selected = s.intentClutchMode == clutch,
                            onClick = {
                                actions.onUpdateSettings { it.copy(intentClutchMode = clutch) }
                                actions.onIntentClutchChanged(clutch)
                            },
                            label = {
                                Text(
                                    when (clutch) {
                                        com.aeroflow.core.model.IntentClutchMode.OFF -> "Off"
                                        com.aeroflow.core.model.IntentClutchMode.PALM_FACING -> "Palm"
                                        com.aeroflow.core.model.IntentClutchMode.GAZE_FORWARD -> "Gaze"
                                        com.aeroflow.core.model.IntentClutchMode.EYEBROW_HOLD -> "Brow"
                                    }
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                LabeledSliderRow(
                    title = "Blink Refractory Cooldown",
                    valueText = "${s.blinkMinRefractoryMs} ms",
                    value = s.blinkMinRefractoryMs.toFloat(),
                    valueRange = 150f..600f,
                    onValueChange = { v ->
                        val ms = v.toLong()
                        actions.onUpdateSettings { it.copy(blinkMinRefractoryMs = ms) }
                        actions.onBlinkRefractoryChanged(ms)
                    }
                )
            }
        }

        // Live Monitor & PiP
        item {
            GlassCard {
                SectionHeader(
                    title = "Live Monitor & PiP",
                    subtitle = "Floating mini-monitor and native Picture-in-Picture"
                )
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    title = "Floating Mini-Monitor",
                    subtitle = "Draggable camera preview overlay on top of other apps",
                    checked = s.floatingMonitorEnabled,
                    onCheckedChange = { enabled ->
                        actions.onUpdateSettings { it.copy(floatingMonitorEnabled = enabled) }
                        actions.onFloatingMonitorToggled(enabled)
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Small", "Medium", "Large").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = s.floatingMonitorSizeIndex == idx,
                            onClick = {
                                actions.onUpdateSettings { it.copy(floatingMonitorSizeIndex = idx) }
                                actions.onFloatingMonitorSizeChanged(idx)
                            },
                            label = { Text(label) }
                        )
                    }
                }
                LabeledSliderRow(
                    title = "Mini-Monitor Opacity",
                    valueText = "${(s.floatingMonitorOpacity * 100).toInt()}%",
                    value = s.floatingMonitorOpacity,
                    valueRange = 0.3f..1.0f,
                    onValueChange = { v ->
                        actions.onUpdateSettings { it.copy(floatingMonitorOpacity = v) }
                        actions.onFloatingMonitorOpacityChanged(v)
                    }
                )
                ToggleRow(
                    title = "Auto-Enter PiP",
                    subtitle = "Automatically shrink Live Monitor into PiP on Home gesture",
                    checked = s.pipAutoEnterEnabled,
                    onCheckedChange = { enabled ->
                        actions.onUpdateSettings { it.copy(pipAutoEnterEnabled = enabled) }
                        actions.onPipAutoEnterToggled(enabled)
                    }
                )
            }
        }

        // Thermal & Battery Guard
        item {
            GlassCard {
                SectionHeader(
                    title = "Thermal & Battery Guard",
                    subtitle = "Protects Helio G85 temperature and battery life"
                )
                Spacer(Modifier.height(6.dp))
                ToggleRow(
                    title = "Enable Thermal Guard",
                    subtitle = "Slows secondary Fusion cadence when warm or low battery",
                    checked = s.thermalGuardEnabled,
                    onCheckedChange = { enabled ->
                        actions.onUpdateSettings { it.copy(thermalGuardEnabled = enabled) }
                        actions.onThermalGuardToggled(enabled)
                    }
                )
                LabeledSliderRow(
                    title = "Low Battery Threshold",
                    valueText = "${s.lowBatteryThresholdPct}%",
                    value = s.lowBatteryThresholdPct.toFloat(),
                    valueRange = 5f..40f,
                    onValueChange = { v ->
                        val pct = v.toInt()
                        actions.onUpdateSettings { it.copy(lowBatteryThresholdPct = pct) }
                        actions.onLowBatteryThresholdChanged(pct)
                    }
                )
            }
        }

        // Diagnostics
        item {
            val d = state.diagnostics
            GlassCard {
                SectionHeader(
                    title = "Live Diagnostics",
                    subtitle = "Real-time measured engine telemetry",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                label = if (d.gpuDelegateActive) "GPU" else "CPU",
                                active = d.gpuDelegateActive,
                                activeColor = glass.ambientPurple,
                                inactiveColor = glass.ambientBlue
                            )
                            StatusPill(
                                label = if (state.isCameraActive) "Camera ON" else "Camera OFF",
                                active = state.isCameraActive,
                                activeColor = glass.success,
                                inactiveColor = glass.subtleText
                            )
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricBadge("FPS", "%.1f".format(d.cameraFps), Modifier.weight(1f))
                    MetricBadge("P50", "%.0f ms".format(d.latencyP50Ms), Modifier.weight(1f), accent = glass.ambientBlue)
                    MetricBadge("P95", "%.0f ms".format(d.latencyP95Ms), Modifier.weight(1f), accent = glass.ambientPurple)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricBadge("LATENCY", "${d.inferenceTimeMs} ms", Modifier.weight(1f))
                    MetricBadge("DROPPED", "${d.droppedFrames}", Modifier.weight(1f), accent = glass.warning)
                    MetricBadge("LUM", "%.0f%%".format(state.currentLuminance * 100f), Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricBadge("RES", "${d.frameWidth}x${d.frameHeight}", Modifier.weight(1f))
                    MetricBadge("THERMAL", d.thermalStatus, Modifier.weight(1f), accent = glass.success)
                    MetricBadge(
                        "EXPOSURE",
                        if (d.exposureCompensationActive) "BOOST" else "AUTO",
                        Modifier.weight(1f),
                        accent = if (d.exposureCompensationActive) glass.warning else glass.subtleText
                    )
                }
            }
        }

        // Calibration & Backup
        item {
            GlassCard {
                SectionHeader(title = "Setup & Backup")
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = actions::onOpenCalibrationWizard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Run Calibration Wizard")
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRequestExport,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = onRequestImport,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Import JSON")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = glass.danger),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Delete All Custom Gesture Data")
                }
            }
        }

        // Phase 4 & Cursor Upgrade: Full Cursor Studio with Live Preview
        item(key = "phase4_cursor_studio") {
            com.aeroflow.ui.components.CursorSettingsCard(
                settings = state.settings,
                onUpdateSettings = actions::onUpdateSettings
            )
        }

        // Phase 4: Display Effects & Media Seek
        item(key = "phase4_cursor_glass") {
            val currentSettings = state.settings
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Effects & Media Seek")
                    ToggleRow(
                        title = "Optional GPU Blur",
                        subtitle = "Off by default to keep mid-range GPUs cool & battery lean",
                        checked = currentSettings.optionalBlurEnabled,
                        onCheckedChange = actions::onToggleOptionalBlur
                    )
                    LabeledSliderRow(
                        title = "Media Seek Step",
                        valueText = "${currentSettings.mediaSeekStepSeconds}s",
                        value = currentSettings.mediaSeekStepSeconds.toFloat(),
                        valueRange = 5f..30f,
                        onValueChange = { raw ->
                            val snapped = ((raw / 5f).toInt() * 5).coerceIn(5, 30)
                            actions.onSetMediaSeekStepSeconds(snapped)
                        }
                    )
                }
            }
        }

        // Phase 4: Sleep & Away Auto-Pause Guard
        item(key = "phase4_sleep_guard") {
            val currentSettings = state.settings
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "Sleep & Away Guard")
                    ToggleRow(
                        title = "Auto-Pause on Closed Eyes / Away",
                        subtitle = "Uses eye-closure blendshapes & away timer to pause tracking",
                        checked = currentSettings.sleepGuardEnabled,
                        onCheckedChange = actions::onToggleSleepGuard
                    )
                    LabeledSliderRow(
                        title = "Eyes-Closed Timeout",
                        valueText = "${currentSettings.sleepEyesClosedTimeoutMs / 1000}s",
                        value = (currentSettings.sleepEyesClosedTimeoutMs / 1000f),
                        valueRange = 4f..15f,
                        onValueChange = { raw ->
                            actions.onSetSleepTimeoutMs(raw.toLong().coerceIn(4L, 15L) * 1000L)
                        }
                    )
                }
            }
        }

        // Phase 4: 3-Second RAM-only Landmark Replay Debugger
        item(key = "phase4_replay_debugger") {
            ReplayDebuggerCard(
                frames = state.replayFrames,
                misfireReason = state.lastMisfireReason,
                onTuneThreshold = actions::onTuneThresholdFromReplay
            )
        }

        // Phase 4: Vendor Battery Survival
        state.vendorBatteryInfo?.let { batteryInfo ->
            item(key = "phase4_vendor_battery") {
                VendorBatterySurvivalCard(
                    info = batteryInfo,
                    onOpenUnrestrictedBattery = actions::onOpenUnrestrictedBattery,
                    onOpenAutostart = actions::onOpenAutostartSettings
                )
            }
        }

        // Privacy Notice
        item(key = "privacy_notice") {
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = glass.success
                    )
                    Column {
                        Text(
                            text = "100% on-device. Zero cloud APIs.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Camera frames are processed in memory and never recorded, stored, or transmitted anywhere.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.subtleText
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete All Custom Gesture Data?") },
            text = {
                Text("This permanently deletes all recorded custom gestures and local gesture history. Built-in gestures and profiles remain safe.")
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        actions.onDeleteAllCustomGestureData()
                        showDeleteConfirm = false
                    }
                ) {
                    Text("Delete", color = glass.danger)
                }
            }
        )
    }
}

@Composable
private fun AppIconVariantCard(
    variant: AppIconVariant,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalAeroGlass.current
    val shape = RoundedCornerShape(14.dp)
    val previewBrush = when (variant) {
        AppIconVariant.DEFAULT -> Brush.radialGradient(
            listOf(Color(0xFF38BDF8), Color(0xFF000000))
        )
        AppIconVariant.AMOLED_DARK -> Brush.radialGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFF000000))
        )
        AppIconVariant.NEON_GLASS -> Brush.linearGradient(
            listOf(Color(0xFF8B5CF6), Color(0xFF38BDF8))
        )
        AppIconVariant.MINIMAL_MONO -> Brush.linearGradient(
            listOf(Color(0xFFE2E8F0), Color(0xFF111114))
        )
    }

    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) glass.ambientBlue.copy(alpha = 0.14f) else glass.pillBackground)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) glass.ambientBlue else glass.cardBorder,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(previewBrush)
                .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = variant.displayName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (selected) "Active" else "Tap to apply",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) glass.ambientBlue else glass.subtleText,
                maxLines = 1
            )
        }
    }
}
