package com.aeroflow.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.AppProfile
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.InstalledAppInfo
import com.aeroflow.ui.components.GlassCard
import com.aeroflow.ui.components.StatusPill
import com.aeroflow.ui.components.ToggleRow
import com.aeroflow.ui.theme.LocalAeroGlass

@Composable
fun ProfilesScreen(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    onRequestExport: () -> Unit,
    onRequestImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalAeroGlass.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<AppProfile?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Profiles",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Auto-switch gestures per app",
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
                    IconButton(onClick = actions::onResetStarterProfiles) {
                        Icon(Icons.Rounded.Restore, contentDescription = "Reset starter templates")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Create Profile")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.profiles, key = { it.id }) { profile ->
                val isActive = state.activeProfile?.id == profile.id
                GlassCard(highlighted = isActive) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (profile.isDefault) {
                                    StatusPill(
                                        label = "Default",
                                        active = true,
                                        activeColor = MaterialTheme.colorScheme.primary
                                    )
                                } else if (isActive) {
                                    StatusPill(
                                        label = "Active",
                                        active = true,
                                        activeColor = glass.success,
                                        icon = Icons.Rounded.CheckCircle
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (profile.targetPackages.isEmpty()) {
                                    "Applies everywhere when no app profile matches"
                                } else {
                                    "${profile.targetPackages.size} app(s): ${profile.targetPackages.take(2).joinToString(", ")}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.subtleText
                            )
                            Text(
                                text = "${profile.mappings.size} gesture mappings",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Switch(
                            checked = profile.enabled,
                            onCheckedChange = { enabled ->
                                actions.onUpdateProfile(profile.copy(enabled = enabled, updatedAtMs = System.currentTimeMillis()))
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
                            onClick = { actions.onSelectActiveProfile(profile.id) }
                        ) {
                            Text(if (isActive) "Selected" else "Use Now")
                        }
                        Row {
                            IconButton(onClick = { editingProfile = profile }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit profile")
                            }
                            IconButton(onClick = { actions.onDuplicateProfile(profile) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate profile")
                            }
                            if (!profile.isDefault) {
                                IconButton(onClick = { actions.onDeleteProfile(profile.id) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete profile",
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

    if (showCreateDialog) {
        ProfileEditorDialog(
            title = "New App Profile",
            initialName = "",
            initialPackages = emptyList(),
            initialSmartScroll = true,
            initialAirMouse = false,
            installedApps = state.installedApps,
            onDismiss = { showCreateDialog = false },
            onSave = { name, packages, _, _ ->
                actions.onCreateProfile(name, packages)
                showCreateDialog = false
            }
        )
    }

    editingProfile?.let { profile ->
        ProfileEditorDialog(
            title = "Edit ${profile.name}",
            initialName = profile.name,
            initialPackages = profile.targetPackages,
            initialSmartScroll = profile.smartScrollEnabled,
            initialAirMouse = profile.airMouseEnabled,
            installedApps = state.installedApps,
            onDismiss = { editingProfile = null },
            onSave = { name, packages, smartScroll, airMouse ->
                actions.onUpdateProfile(
                    profile.copy(
                        name = name,
                        targetPackages = if (profile.isDefault) emptyList() else packages,
                        smartScrollEnabled = smartScroll,
                        airMouseEnabled = airMouse,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                editingProfile = null
            }
        )
    }
}

@Composable
private fun ProfileEditorDialog(
    title: String,
    initialName: String,
    initialPackages: List<String>,
    initialSmartScroll: Boolean,
    initialAirMouse: Boolean,
    installedApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onSave: (String, List<String>, Boolean, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var packageInput by remember { mutableStateOf(initialPackages.joinToString(", ")) }
    var smartScroll by remember { mutableStateOf(initialSmartScroll) }
    var airMouse by remember { mutableStateOf(initialAirMouse) }
    var selectedPackages by remember { mutableStateOf(initialPackages.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = packageInput,
                    onValueChange = {
                        packageInput = it
                        selectedPackages = it.split(",").map { s -> s.trim() }.filter { s -> s.isNotEmpty() }.toSet()
                    },
                    label = { Text("Package Names (comma separated)") },
                    modifier = Modifier.fillMaxWidth()
                )
                ToggleRow(
                    title = "Smart Scroll",
                    checked = smartScroll,
                    onCheckedChange = { smartScroll = it }
                )
                ToggleRow(
                    title = "Air Mouse",
                    checked = airMouse,
                    onCheckedChange = { airMouse = it }
                )
                if (installedApps.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Apps, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Installed Apps", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 170.dp)) {
                        items(installedApps, key = { it.packageName }) { app ->
                            val checked = app.packageName in selectedPackages
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val next = if (checked) selectedPackages - app.packageName else selectedPackages + app.packageName
                                        selectedPackages = next
                                        packageInput = next.joinToString(", ")
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        val next = if (isChecked) selectedPackages + app.packageName else selectedPackages - app.packageName
                                        selectedPackages = next
                                        packageInput = next.joinToString(", ")
                                    }
                                )
                                Column {
                                    Text(app.label, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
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
                    val pkgs = packageInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    onSave(name.trim(), pkgs, smartScroll, airMouse)
                }
            ) {
                Text("Save")
            }
        }
    )
}
