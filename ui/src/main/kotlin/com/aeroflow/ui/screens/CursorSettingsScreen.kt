package com.aeroflow.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.aeroflow.core.cursor.CursorImageStore
import com.aeroflow.core.cursor.CursorPainter
import com.aeroflow.core.model.CursorConfig
import com.aeroflow.core.model.CursorStyle
import com.aeroflow.core.model.hsvToArgb
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.components.GlassCard
import com.aeroflow.ui.components.LabeledSliderRow
import com.aeroflow.ui.components.SectionHeader
import com.aeroflow.ui.components.ToggleRow
import com.aeroflow.ui.theme.LocalAeroGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CursorSettingsScreen(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val glass = LocalAeroGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = state.settings
    val cursor = settings.cursorConfig.sanitized()

    fun update(transform: (CursorConfig) -> CursorConfig) {
        actions.onUpdateSettings { it.copy(cursorConfig = transform(it.cursorConfig)) }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { CursorImageStore.save(context, uri) }
                if (saved) {
                    update {
                        it.copy(style = CursorStyle.CUSTOM, customImageRevision = System.currentTimeMillis())
                    }
                }
            }
        }
    }

    // The preview stays pinned above the scrolling controls.
    Column(modifier = modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            TextButton(onClick = onBack) { Text("‹ Settings") }
            Text("Cursor Settings", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            CursorPreview(
                config = cursor,
                sizeDp = settings.overlayConfig.cursorSizeDp,
                color = (cursor.colorArgb ?: settings.accentColor.hex).toInt()
            )
            Text(
                "Drag to move, tap to click. Sensitivity and auto-hide apply to the live pointer.",
                style = MaterialTheme.typography.labelMedium,
                color = glass.subtleText
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GlassCard {
                    SectionHeader(title = "Air Mouse")
                    ToggleRow(
                        title = "Air Mouse Mode",
                        subtitle = "Move your index finger; pinch to click, hold the pinch to drag",
                        checked = settings.airMouseEnabled,
                        onCheckedChange = { v -> actions.onUpdateSettings { it.copy(airMouseEnabled = v) } }
                    )
                    ToggleRow(
                        title = "Overlay",
                        subtitle = if (state.permissions.overlayGranted) {
                            "Required to show the pointer over apps"
                        } else {
                            "Grant 'Display over other apps' first"
                        },
                        checked = settings.overlayConfig.enabled && settings.overlayConfig.showCursor,
                        onCheckedChange = { v ->
                            actions.onUpdateSettings {
                                it.copy(
                                    overlayConfig = it.overlayConfig.copy(
                                        enabled = v || it.overlayConfig.enabled,
                                        showCursor = v
                                    )
                                )
                            }
                        }
                    )
                    if (!state.permissions.overlayGranted) {
                        OutlinedButton(onClick = actions::onRequestOverlayPermission) {
                            Text("Grant overlay permission")
                        }
                    }
                }
            }
            item {
                GlassCard {
                    SectionHeader(title = "Style")
                    CursorStyle.entries.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { style ->
                                FilterChip(
                                    selected = cursor.style == style,
                                    onClick = {
                                        if (style == CursorStyle.CUSTOM && cursor.customImageRevision == 0L) {
                                            pickImage.launch("image/*")
                                        } else {
                                            update { it.copy(style = style) }
                                        }
                                    },
                                    label = { Text(style.displayName) }
                                )
                            }
                        }
                    }
                    OutlinedButton(onClick = { pickImage.launch("image/*") }) {
                        Text("Choose custom image")
                    }
                    Text(
                        "A transparent PNG works best. The top-left corner is the click point.",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.subtleText
                    )
                }
            }
            item {
                GlassCard {
                    SectionHeader(title = "Color")
                    ColorPicker(
                        selected = cursor.colorArgb,
                        onSelect = { argb -> update { it.copy(colorArgb = argb) } }
                    )
                }
            }
            item {
                GlassCard {
                    SectionHeader(title = "Size & Motion")
                    LabeledSliderRow(
                        title = "Cursor Size",
                        valueText = "${settings.overlayConfig.cursorSizeDp.toInt()} dp",
                        value = settings.overlayConfig.cursorSizeDp,
                        valueRange = 14f..40f,
                        onValueChange = { v ->
                            actions.onUpdateSettings {
                                it.copy(overlayConfig = it.overlayConfig.copy(cursorSizeDp = v))
                            }
                        }
                    )
                    LabeledSliderRow(
                        title = "Opacity",
                        valueText = "${(cursor.opacity * 100).toInt()}%",
                        value = cursor.opacity,
                        valueRange = CursorConfig.MIN_OPACITY..1f,
                        onValueChange = { v -> update { it.copy(opacity = v) } }
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Text(
                            "Android 12+ caps the on-screen pointer at 80% of this so touches still work.",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.subtleText
                        )
                    }
                    LabeledSliderRow(
                        title = "Movement Speed",
                        valueText = "%.1fx".format(cursor.movementSpeed),
                        value = cursor.movementSpeed,
                        valueRange = CursorConfig.MIN_SPEED..CursorConfig.MAX_SPEED,
                        onValueChange = { v -> update { it.copy(movementSpeed = v) } }
                    )
                    LabeledSliderRow(
                        title = "Sensitivity (small movements)",
                        valueText = "%.1fx".format(cursor.sensitivity),
                        value = cursor.sensitivity,
                        valueRange = CursorConfig.MIN_SENSITIVITY..CursorConfig.MAX_SENSITIVITY,
                        onValueChange = { v -> update { it.copy(sensitivity = v) } }
                    )
                }
            }
            item {
                GlassCard {
                    SectionHeader(title = "Effects")
                    ToggleRow(
                        title = "Trail",
                        checked = cursor.trailEnabled,
                        onCheckedChange = { v -> update { it.copy(trailEnabled = v) } }
                    )
                    ToggleRow(
                        title = "Glow",
                        checked = cursor.glowEnabled,
                        onCheckedChange = { v -> update { it.copy(glowEnabled = v) } }
                    )
                    ToggleRow(
                        title = "Click Animation",
                        checked = cursor.clickAnimationEnabled,
                        onCheckedChange = { v -> update { it.copy(clickAnimationEnabled = v) } }
                    )
                    LabeledSliderRow(
                        title = "Auto-hide after",
                        valueText = if (cursor.autoHideMs == 0L) "Never" else "${cursor.autoHideMs / 1000} s",
                        value = (cursor.autoHideMs / 1000L).toFloat(),
                        valueRange = 0f..15f,
                        onValueChange = { v -> update { it.copy(autoHideMs = v.toLong() * 1000L) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun CursorPreview(config: CursorConfig, sizeDp: Float, color: Int) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val glass = LocalAeroGlass.current
    val scope = rememberCoroutineScope()
    val painter = remember(density) { CursorPainter(density) }
    val custom = remember(config.customImageRevision) { CursorImageStore.load(context) }
    var position by remember { mutableStateOf<Offset?>(null) }
    val trail = remember { mutableStateListOf<Offset>() }
    val pulse = remember { Animatable(0f) }
    val latest by rememberUpdatedState(config)
    val shape = RoundedCornerShape(18.dp)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(shape)
            .background(Color.Black)
            .border(1.dp, glass.cardBorder, shape)
            .clipToBounds()
            .graphicsLayer { alpha = latest.opacity }
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    position = tap
                    if (latest.clickAnimationEnabled) {
                        scope.launch {
                            pulse.snapTo(0f)
                            pulse.animateTo(1f, tween(260))
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { trail.clear() },
                    onDragCancel = { trail.clear() }
                ) { change, drag ->
                    change.consume()
                    val from = position ?: Offset(size.width / 2f, size.height / 2f)
                    val gain = latest.movementSpeed / 1.5f
                    val next = Offset(
                        (from.x + drag.x * gain).coerceIn(0f, size.width.toFloat()),
                        (from.y + drag.y * gain).coerceIn(0f, size.height.toFloat())
                    )
                    position = next
                    trail.add(next)
                    while (trail.size > 14) trail.removeAt(0)
                }
            }
    ) {
        val at = position ?: Offset(size.width / 2f, size.height / 2f)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            if (config.trailEnabled) {
                trail.forEachIndexed { index, point ->
                    painter.drawTrailDot(
                        native, point.x, point.y, sizeDp, color, (index + 1f) / trail.size
                    )
                }
            }
            painter.draw(
                native, at.x, at.y, sizeDp, color, config.style,
                glow = config.glowEnabled,
                pulse = pulse.value,
                custom = custom
            )
        }
    }
}

@Composable
private fun ColorPicker(selected: Long?, onSelect: (Long?) -> Unit) {
    val start = remember {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV((selected ?: 0xFF38BDF8L).toInt(), hsv)
        hsv
    }
    var hue by remember { mutableStateOf(start[0]) }
    var saturation by remember { mutableStateOf(start[1]) }
    var brightness by remember { mutableStateOf(start[2]) }

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("App accent") })
        listOf(0xFFFFFFFFL, 0xFF38BDF8L, 0xFF8B5CF6L, 0xFF10B981L, 0xFFF59E0BL, 0xFFF43F5EL).forEach { argb ->
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        if (selected == argb) 3.dp else 1.dp,
                        MaterialTheme.colorScheme.onSurface,
                        CircleShape
                    )
                    .clickable { onSelect(argb) }
            )
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .height(14.dp)
            .clip(CircleShape)
            .background(Color(hsvToArgb(hue, saturation, brightness)))
    )
    LabeledSliderRow(
        title = "Hue",
        valueText = "${hue.toInt()}°",
        value = hue,
        valueRange = 0f..359f,
        onValueChange = { hue = it; onSelect(hsvToArgb(it, saturation, brightness)) }
    )
    LabeledSliderRow(
        title = "Saturation",
        valueText = "${(saturation * 100).toInt()}%",
        value = saturation,
        valueRange = 0f..1f,
        onValueChange = { saturation = it; onSelect(hsvToArgb(hue, it, brightness)) }
    )
    LabeledSliderRow(
        title = "Brightness",
        valueText = "${(brightness * 100).toInt()}%",
        value = brightness,
        valueRange = 0.2f..1f,
        onValueChange = { brightness = it; onSelect(hsvToArgb(hue, saturation, it)) }
    )
}
