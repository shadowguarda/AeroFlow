package com.aeroflow.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.GestureCategory
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.components.GlassCard
import com.aeroflow.ui.components.LabeledSliderRow
import com.aeroflow.ui.components.StatusPill
import com.aeroflow.ui.theme.LocalAeroGlass
import java.util.UUID

@Composable
fun GesturesScreen(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    modifier: Modifier = Modifier
) {
    val glass = LocalAeroGlass.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<GestureCategory?>(null) }
    var editingGesture by remember { mutableStateOf<BuiltInGesture?>(null) }

    val activeProfile = state.activeProfile
    val mappingByGesture = remember(activeProfile) {
        activeProfile?.mappings
            ?.filter { it.gesture is GestureIdentifier.BuiltIn }
            ?.associateBy { (it.gesture as GestureIdentifier.BuiltIn).gesture }
            ?: emptyMap()
    }

    val filtered = remember(query, selectedCategory) {
        BuiltInGesture.entries.filter { g ->
            val catOk = selectedCategory == null || g.category == selectedCategory
            val qOk = query.isBlank() ||
                g.displayName.contains(query, ignoreCase = true) ||
                g.description.contains(query, ignoreCase = true)
            catOk && qOk
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Text(
                text = "Gesture Library",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Active profile: ${activeProfile?.name ?: "Global Default"} • Tap edit to remap",
                style = MaterialTheme.typography.bodyMedium,
                color = glass.subtleText
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search gestures…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All (${BuiltInGesture.entries.size})") }
                )
                GestureCategory.entries.forEach { cat ->
                    val label = when (cat) {
                        GestureCategory.STATIC_POSE -> "Static"
                        GestureCategory.DYNAMIC_MOTION -> "Dynamic"
                        GestureCategory.ADVANCED -> "Advanced"
                        GestureCategory.HEAD -> "Head"
                        GestureCategory.FACE -> "Face / Eye"
                        GestureCategory.POSE -> "Pose"
                    }
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(label) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it.name }, contentType = { "gesture_row" }) { gesture ->
                val mapping = mappingByGesture[gesture]
                val isEnabled = mapping?.enabled ?: gesture.defaultEnabled
                GlassCard(
                    contentPadding = 14.dp,
                    onClick = { editingGesture = gesture }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = gesture.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (gesture.experimental) {
                                    StatusPill(
                                        label = "Experimental",
                                        active = false,
                                        inactiveColor = glass.warning,
                                        icon = Icons.Rounded.Science
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = gesture.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.subtleText
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(
                                    label = mapping?.action?.actionType?.displayName ?: "Unassigned",
                                    active = mapping != null,
                                    activeColor = MaterialTheme.colorScheme.primary,
                                    inactiveColor = glass.subtleText
                                )
                                if (mapping != null) {
                                    Text(
                                        text = "${mapping.cooldownMs}ms • ${(mapping.minConfidence * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.subtleText
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { editingGesture = gesture }) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Remap gesture",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Switch(
                                checked = isEnabled,
                                onCheckedChange = { checked ->
                                    if (activeProfile != null && mapping != null) {
                                        actions.onUpsertProfileMapping(
                                            activeProfile.id,
                                            mapping.copy(enabled = checked)
                                        )
                                    } else {
                                        actions.onToggleBuiltInGesture(gesture, checked)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    editingGesture?.let { gesture ->
        val existing = mappingByGesture[gesture]
        RemapGestureDialog(
            gesture = gesture,
            existing = existing,
            onDismiss = { editingGesture = null },
            onSave = { actionType, sensitivity, minConfidence, cooldownMs ->
                val profileId = activeProfile?.id ?: "default"
                val newMapping = GestureMapping(
                    id = existing?.id ?: "map_${gesture.name.lowercase()}_${UUID.randomUUID().toString().take(6)}",
                    gesture = GestureIdentifier.BuiltIn(gesture),
                    action = ActionConfig(actionType = actionType),
                    enabled = existing?.enabled ?: true,
                    sensitivity = sensitivity,
                    minConfidence = minConfidence,
                    cooldownMs = cooldownMs,
                    profileId = profileId
                )
                actions.onUpsertProfileMapping(profileId, newMapping)
                editingGesture = null
            },
            onRemove = existing?.let { m ->
                {
                    actions.onRemoveProfileMapping(activeProfile?.id ?: "default", m.id)
                    editingGesture = null
                }
            }
        )
    }
}

@Composable
private fun RemapGestureDialog(
    gesture: BuiltInGesture,
    existing: GestureMapping?,
    onDismiss: () -> Unit,
    onSave: (ActionType, Float, Float, Long) -> Unit,
    onRemove: (() -> Unit)?
) {
    var selectedAction by remember { mutableStateOf(existing?.action?.actionType ?: ActionType.NONE) }
    var sensitivity by remember { mutableFloatStateOf(existing?.sensitivity ?: 1.0f) }
    var minConfidence by remember { mutableFloatStateOf(existing?.minConfidence ?: 0.72f) }
    var cooldownMs by remember { mutableLongStateOf(existing?.cooldownMs ?: 450L) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remap ${gesture.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledSliderRow(
                    title = "Sensitivity",
                    valueText = "%.2fx".format(sensitivity),
                    value = sensitivity,
                    valueRange = 0.5f..2.0f,
                    onValueChange = { sensitivity = it }
                )
                LabeledSliderRow(
                    title = "Min Confidence",
                    valueText = "${(minConfidence * 100).toInt()}%",
                    value = minConfidence,
                    valueRange = 0.4f..0.95f,
                    onValueChange = { minConfidence = it }
                )
                LabeledSliderRow(
                    title = "Cooldown",
                    valueText = "$cooldownMs ms",
                    value = cooldownMs.toFloat(),
                    valueRange = 100f..1500f,
                    onValueChange = { cooldownMs = it.toLong() }
                )
                Text(
                    text = "Action",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    items(ActionType.entries, key = { it.name }, contentType = { "action_row" }) { action ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedAction = action }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedAction == action,
                                onClick = { selectedAction = action }
                            )
                            Column {
                                Text(action.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    action.category.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row {
                if (onRemove != null) {
                    TextButton(onClick = onRemove) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(selectedAction, sensitivity, minConfidence, cooldownMs) }) {
                Text("Save")
            }
        }
    )
}
