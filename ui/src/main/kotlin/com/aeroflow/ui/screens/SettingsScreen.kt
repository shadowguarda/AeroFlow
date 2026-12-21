package com.aeroflow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.AccentColor
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.model.ThemeMode
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.components.GlassCard
import com.aeroflow.ui.components.LabeledSliderRow
import com.aeroflow.ui.components.MetricBadge
import com.aeroflow.ui.components.SectionHeader
import com.aeroflow.ui.components.StatusPill
import com.aeroflow.ui.components.ToggleRow
import com.aeroflow.ui.theme.LocalAeroGlass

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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.DARK -> "AMOLED Dark"
                            ThemeMode.LIGHT -> "Light"
                            ThemeMode.SYSTEM -> "System"
                        }
                        FilterChip(
                            selected = s.themeMode == mode,
                            onClick = { actions.onUpdateSettings { it.copy(themeMode = mode) } },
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

        // Diagnostics
        item {
            val d = state.diagnostics
            GlassCard {
                SectionHeader(
                    title = "Live Diagnostics",
                    subtitle = "Real-time measured engine telemetry",
                    trailing = {
                        StatusPill(
                            label = if (state.isCameraActive) "Camera ON" else "Camera OFF",
                            active = state.isCameraActive,
                            activeColor = glass.success,
                            inactiveColor = glass.subtleText
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricBadge("FPS", "%.1f".format(d.cameraFps), Modifier.weight(1f))
                    MetricBadge("LATENCY", "${d.inferenceTimeMs} ms", Modifier.weight(1f))
                    MetricBadge("DROPPED", "${d.droppedFrames}", Modifier.weight(1f), accent = glass.warning)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricBadge("LUMINANCE", "%.0f%%".format(state.currentLuminance * 100f), Modifier.weight(1f))
                    MetricBadge("RES", "${d.frameWidth}x${d.frameHeight}", Modifier.weight(1f))
                    MetricBadge("THERMAL", d.thermalStatus, Modifier.weight(1f), accent = glass.success)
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

        // Privacy Notice
        item {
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
