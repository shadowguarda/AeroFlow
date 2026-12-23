package com.aeroflow.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureMode
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.components.GlassCard
import com.aeroflow.ui.components.LabeledSliderRow
import com.aeroflow.ui.components.LiveSkeletonCanvas
import com.aeroflow.ui.components.MetricBadge
import com.aeroflow.ui.components.SectionHeader
import com.aeroflow.ui.components.StatusPill
import com.aeroflow.ui.theme.LocalAeroGlass

@Composable
fun CustomStudioScreen(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    onRequestExport: () -> Unit,
    onRequestImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalAeroGlass.current
    var showTester by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingGesture by remember { mutableStateOf<CustomGestureDefinition?>(null) }
    var selectedMode by remember { mutableStateOf(GestureMode.STATIC_POSE) }
    var sequenceSteps by remember { mutableIntStateOf(2) }
    var stepTimeoutMs by remember { mutableLongStateOf(1500L) }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Custom Studio",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${state.customGestures.size} custom gestures saved locally",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.subtleText
                    )
                }
                Row {
                    IconButton(onClick = onRequestExport) {
                        Icon(Icons.Rounded.Upload, contentDescription = "Export JSON")
                    }
                    IconButton(onClick = onRequestImport) {
                        Icon(Icons.Rounded.Download, contentDescription = "Import JSON")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showTester,
                    onClick = { showTester = false },
                    label = { Text("Library & Record") }
                )
                FilterChip(
                    selected = showTester,
                    onClick = { showTester = true },
                    label = { Text("Live Tester") }
                )
            }
        }

        if (showTester) {
            LiveTesterPanel(
                state = state,
                actions = actions,
                onRecordMore = { gesture ->
                    actions.onStartRecordingSample(gesture.id, gesture.mode, sequenceSteps, stepTimeoutMs)
                    showTester = false
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Recording mode selector & progress
                item(key = "studio_recorder", contentType = "hero") {
                    GlassCard(highlighted = state.recordingStatus.isRecording) {
                        SectionHeader(
                            title = "Recording Mode",
                            subtitle = "Choose how new samples are captured",
                            trailing = {
                                StatusPill(
                                    label = state.settings.trackingMode.displayName,
                                    active = true,
                                    activeColor = glass.ambientBlue
                                )
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        val sq = state.signalQualityScore.coerceIn(0f, 1f)
                        val sqColor = when {
                            sq >= 0.7f -> glass.success
                            sq >= 0.4f -> glass.warning
                            else -> glass.danger
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Signal Quality",
                                style = MaterialTheme.typography.labelMedium,
                                color = glass.subtleText
                            )
                            Text(
                                "${(sq * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = sqColor
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { sq },
                            modifier = Modifier.fillMaxWidth(),
                            color = sqColor,
                            trackColor = glass.pillBackground
                        )
                        if (!state.signalQualityHint.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                state.signalQualityHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = sqColor
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GestureMode.entries.forEach { mode ->
                                val label = when (mode) {
                                    GestureMode.STATIC_POSE -> "Static"
                                    GestureMode.DYNAMIC_MOTION -> "Dynamic"
                                    GestureMode.MULTI_STEP_SEQUENCE -> "Sequence"
                                }
                                FilterChip(
                                    selected = selectedMode == mode,
                                    onClick = { selectedMode = mode },
                                    label = { Text(label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (selectedMode == GestureMode.MULTI_STEP_SEQUENCE) {
                            Spacer(Modifier.height(8.dp))
                            LabeledSliderRow(
                                title = "Sequence Steps",
                                valueText = "$sequenceSteps steps",
                                value = sequenceSteps.toFloat(),
                                valueRange = 2f..4f,
                                steps = 1,
                                onValueChange = { sequenceSteps = it.toInt() }
                            )
                            LabeledSliderRow(
                                title = "Step Timeout",
                                valueText = "$stepTimeoutMs ms",
                                value = stepTimeoutMs.toFloat(),
                                valueRange = 500f..4000f,
                                onValueChange = { stepTimeoutMs = it.toLong() }
                            )
                        }

                        if (state.recordingStatus.isRecording) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(56.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        progress = { state.recordingStatus.progress.coerceIn(0f, 1f) },
                                        modifier = Modifier.size(54.dp),
                                        color = glass.ambientBlue,
                                        trackColor = glass.pillBackground,
                                        strokeWidth = 5.dp
                                    )
                                    Text(
                                        text = "${(state.recordingStatus.progress.coerceIn(0f, 1f) * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = state.recordingStatus.statusMessage.ifBlank {
                                            "Recording step ${state.recordingStatus.currentStep}/${state.recordingStatus.totalSteps}…"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = glass.danger
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { state.recordingStatus.progress.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = actions::onStopRecordingSample,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Stop Recording")
                            }
                        } else {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { showCreateDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("New Custom Gesture")
                            }
                        }
                    }
                }

                if (state.customGestures.isEmpty()) {
                    item(key = "studio_empty_state", contentType = "card") {
                        GlassCard {
                            Text(
                                text = "No custom gestures yet. Tap \"New Custom Gesture\" to create one and record samples using the camera.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.subtleText
                            )
                        }
                    }
                } else {
                    items(state.customGestures, key = { it.id }, contentType = { "custom_gesture" }) { gesture ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = gesture.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${gesture.mode.name.replace('_', ' ')} • ${gesture.samples.size} samples • threshold ${(gesture.threshold * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = glass.subtleText
                                    )
                                    if (gesture.description.isNotBlank()) {
                                        Text(
                                            text = gesture.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = glass.subtleText
                                        )
                                    }
                                }
                                Switch(
                                    checked = gesture.enabled,
                                    onCheckedChange = { enabled ->
                                        actions.onUpdateCustomGesture(gesture.copy(enabled = enabled))
                                    }
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        actions.onStartRecordingSample(
                                            gesture.id,
                                            gesture.mode,
                                            sequenceSteps,
                                            stepTimeoutMs
                                        )
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.FiberManualRecord,
                                        contentDescription = null,
                                        tint = glass.danger,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Record")
                                }
                                Row {
                                    IconButton(onClick = { editingGesture = gesture }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                                    }
                                    IconButton(onClick = { actions.onDuplicateCustomGesture(gesture) }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate")
                                    }
                                    IconButton(onClick = { actions.onDeleteCustomGesture(gesture.id) }) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete",
                                            tint = glass.danger
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCustomGestureDialog(
            initialMode = selectedMode,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, mode, desc, actionType ->
                actions.onCreateCustomGesture(name, mode, desc, ActionConfig(actionType = actionType))
                showCreateDialog = false
            }
        )
    }

    editingGesture?.let { gesture ->
        EditCustomGestureDialog(
            gesture = gesture,
            onDismiss = { editingGesture = null },
            onSave = { updated, newActionType ->
                actions.onUpdateCustomGesture(updated)
                actions.onUpdateCustomGestureAction(updated.id, ActionConfig(actionType = newActionType))
                editingGesture = null
            }
        )
    }
}

@Composable
private fun LiveTesterPanel(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    onRecordMore: (CustomGestureDefinition) -> Unit
) {
    val glass = LocalAeroGlass.current
    val latest = state.latestGesture
    val matchedCustom = state.customGestures.firstOrNull { g ->
        latest?.identifier?.storageKey == "custom:${g.id}"
    }
    val animatedConfidence by animateFloatAsState(
        targetValue = (latest?.confidence ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180),
        label = "matchConfidence"
    )
    val animatedStability by animateFloatAsState(
        targetValue = (latest?.stability ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180),
        label = "matchStability"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "studio_skeleton_canvas", contentType = "canvas") {
            LiveSkeletonCanvas(
                handFrames = state.handFrames,
                fps = state.diagnostics.cameraFps,
                inferenceTimeMs = state.diagnostics.inferenceTimeMs,
                gestureLabel = latest?.identifier?.displayName,
                confidence = latest?.confidence ?: 0f,
                hysteresisState = state.hysteresisState,
                fingertipTrail = state.fingertipTrail,
                pinchDistanceRatio = state.pinchDistanceRatio,
                latencyP50Ms = state.diagnostics.latencyP50Ms,
                latencyP95Ms = state.diagnostics.latencyP95Ms,
                height = 246.dp
            )
        }
        item(key = "studio_latest_match", contentType = "card") {
            GlassCard(highlighted = latest != null) {
                SectionHeader(
                    title = latest?.identifier?.displayName ?: "No Match Yet",
                    subtitle = "Assigned action: ${state.diagnostics.lastAction}",
                    trailing = {
                        StatusPill(
                            label = state.hysteresisState.name,
                            active = state.hysteresisState == com.aeroflow.core.model.HysteresisState.TRIGGERED,
                            activeColor = glass.success,
                            inactiveColor = glass.ambientBlue
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricBadge(
                        label = "CONFIDENCE",
                        value = "${(animatedConfidence * 100).toInt()}%",
                        modifier = Modifier.weight(1f),
                        accent = glass.ambientBlue
                    )
                    MetricBadge(
                        label = "STABILITY",
                        value = "${(animatedStability * 100).toInt()}%",
                        modifier = Modifier.weight(1f),
                        accent = glass.success
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Match Confidence",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.subtleText
                )
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { animatedConfidence },
                    modifier = Modifier.fillMaxWidth(),
                    color = glass.ambientBlue
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Stability",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.subtleText
                )
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { animatedStability },
                    modifier = Modifier.fillMaxWidth(),
                    color = glass.success
                )

                val seqStep = latest?.activeSequenceStep ?: 0
                val seqTotal = latest?.activeSequenceTotal ?: 0
                if (seqTotal > 0) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Multi-Step Sequence",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.subtleText
                        )
                        Text(
                            "Step $seqStep / $seqTotal",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            color = glass.ambientPurple
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (seqStep.toFloat() / seqTotal.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = glass.ambientPurple
                    )
                }

                if (matchedCustom != null) {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onRecordMore(matchedCustom) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Record More Samples for \"${matchedCustom.name}\"")
                    }
                }
            }
        }
        item(key = "studio_tips", contentType = "card") {
            GlassCard {
                SectionHeader(title = "Recent Test History")
                Spacer(Modifier.height(6.dp))
                if (state.recentHistory.isEmpty()) {
                    Text(
                        "Perform a gesture to inspect confidence and action dispatch.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.subtleText
                    )
                } else {
                    state.recentHistory.take(6).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(item.gestureName, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${(item.confidence * 100).toInt()}% • ${item.actionName}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateCustomGestureDialog(
    initialMode: GestureMode,
    onDismiss: () -> Unit,
    onCreate: (String, GestureMode, String, ActionType) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(initialMode) }
    var actionType by remember { mutableStateOf(ActionType.SINGLE_TAP) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Custom Gesture") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Gesture Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GestureMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = {
                                Text(
                                    when (m) {
                                        GestureMode.STATIC_POSE -> "Static"
                                        GestureMode.DYNAMIC_MOTION -> "Dynamic"
                                        GestureMode.MULTI_STEP_SEQUENCE -> "Seq"
                                    }
                                )
                            }
                        )
                    }
                }
                Text("Assigned Action", style = MaterialTheme.typography.labelLarge)
                LazyColumn(modifier = Modifier.heightIn(max = 150.dp)) {
                    items(ActionType.entries, key = { it.name }, contentType = { "action_row" }) { act ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { actionType = act }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = actionType == act, onClick = { actionType = act })
                            Text(act.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onCreate(name.trim(), mode, description.trim(), actionType) }
            ) {
                Text("Create")
            }
        }
    )
}

@Composable
private fun EditCustomGestureDialog(
    gesture: CustomGestureDefinition,
    onDismiss: () -> Unit,
    onSave: (CustomGestureDefinition, ActionType) -> Unit
) {
    var name by remember { mutableStateOf(gesture.name) }
    var description by remember { mutableStateOf(gesture.description) }
    var threshold by remember { mutableFloatStateOf(gesture.threshold) }
    var actionType by remember { mutableStateOf(ActionType.SINGLE_TAP) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Custom Gesture") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LabeledSliderRow(
                    title = "Match Threshold",
                    valueText = "${(threshold * 100).toInt()}%",
                    value = threshold,
                    valueRange = 0.45f..0.95f,
                    onValueChange = { threshold = it }
                )
                Text("Update Action", style = MaterialTheme.typography.labelLarge)
                LazyColumn(modifier = Modifier.heightIn(max = 140.dp)) {
                    items(ActionType.entries, key = { it.name }, contentType = { "action_row" }) { act ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { actionType = act }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = actionType == act, onClick = { actionType = act })
                            Text(act.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        gesture.copy(
                            name = name.trim(),
                            description = description.trim(),
                            threshold = threshold,
                            updatedAtMs = System.currentTimeMillis()
                        ),
                        actionType
                    )
                }
            ) {
                Text("Save")
            }
        }
    )
}
