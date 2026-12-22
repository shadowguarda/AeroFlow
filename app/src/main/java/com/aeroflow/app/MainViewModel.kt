package com.aeroflow.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aeroflow.accessibility.ActionMappingResolver
import com.aeroflow.accessibility.ServiceBridge
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.AppIconVariant
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.GestureHistoryItem
import com.aeroflow.ui.InstalledAppInfo
import com.aeroflow.ui.PermissionStatus
import com.aeroflow.ui.RecordingStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Owns [AeroFlowUiState] and connects all UI intents to real repositories, engines,
 * permission states, installed app metadata, and custom gesture recording.
 */
class MainViewModel(
    private val container: AeroFlowContainer
) : ViewModel() {

    private val appIconCache = ConcurrentHashMap<String, Drawable?>()

    private val appIconLoader: (String) -> Drawable? = { pkg ->
        appIconCache.getOrPut(pkg) {
            runCatching {
                container.appContext.packageManager.getApplicationIcon(pkg)
            }.getOrNull()
        }
    }

    private val _uiState = MutableStateFlow(AeroFlowUiState(appIconLoader = appIconLoader))
    val uiState: StateFlow<AeroFlowUiState> = _uiState.asStateFlow()

    private var recordingJob: Job? = null
    private val capturedBursts = mutableListOf<List<HandFrame>>()
    private var latestSettings: AppSettings = AppSettings()
    private var latestProfiles: List<AppProfile> = emptyList()
    private var latestCustomGestures: List<CustomGestureDefinition> = emptyList()
    private var latestHistoryItems: List<GestureHistoryItem> = emptyList()
    private var sessionCount: Int = 0

    init {
        refreshPermissions()
        loadInstalledApps()

        viewModelScope.launch {
            container.settingsRepository.observeSettings().collect { settings ->
                latestSettings = settings
                _uiState.update { state ->
                    state.copy(
                        settings = settings,
                        activeProfile = resolveActiveProfile(settings, latestProfiles, ServiceBridge.foregroundPackage.value)
                    )
                }
            }
        }

        viewModelScope.launch {
            container.profileRepository.observeProfiles().collect { profiles ->
                latestProfiles = profiles
                _uiState.update { state ->
                    state.copy(
                        profiles = profiles,
                        activeProfile = resolveActiveProfile(latestSettings, profiles, ServiceBridge.foregroundPackage.value)
                    )
                }
            }
        }

        viewModelScope.launch {
            container.customGestureRepository.observeCustomGestures().collect { defs ->
                latestCustomGestures = defs
                _uiState.update { it.copy(customGestures = defs) }
            }
        }

        viewModelScope.launch {
            container.historyRepository.observeRecent(limit = 50).collect { entities ->
                latestHistoryItems = entities.map { e ->
                    GestureHistoryItem(
                        id = e.id,
                        timestampMs = e.timestampMs,
                        gestureName = e.gestureName,
                        confidence = e.confidence,
                        actionName = e.actionName,
                        appPackage = e.appPackage
                    )
                }
                _uiState.update { it.copy(recentHistory = latestHistoryItems) }
            }
        }

        viewModelScope.launch {
            container.cameraTracker.isRunning.collect { running ->
                _uiState.update { it.copy(isCameraActive = running) }
            }
        }

        viewModelScope.launch {
            container.cameraTracker.luminance.collect { lum ->
                _uiState.update { it.copy(currentLuminance = lum) }
            }
        }

        viewModelScope.launch {
            container.cameraTracker.handFrames.collect { frames ->
                _uiState.update { it.copy(handFrames = frames) }
            }
        }

        viewModelScope.launch {
            container.cameraTracker.metrics.collect { metrics ->
                _uiState.update { it.copy(diagnostics = metrics) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.gestureEvents.collect { event: GestureEvent ->
                sessionCount += 1
                _uiState.update {
                    it.copy(
                        latestGesture = event,
                        sessionGestureCount = sessionCount
                    )
                }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.hysteresisState.collect { hState ->
                _uiState.update { it.copy(hysteresisState = hState) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.fingertipTrail.collect { trail ->
                _uiState.update { it.copy(fingertipTrail = trail) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.pinchDistanceRatio.collect { ratio ->
                _uiState.update { it.copy(pinchDistanceRatio = ratio) }
            }
        }

        viewModelScope.launch {
            container.cameraTracker.modelAssetStatus.collect { status ->
                _uiState.update { it.copy(modelAssetStatus = status) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.headPoseState.collect { pose ->
                _uiState.update { it.copy(headPoseState = pose) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.faceBlendshapeState.collect { bs ->
                _uiState.update { it.copy(faceBlendshapeState = bs) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.poseFrame.collect { pose ->
                _uiState.update { it.copy(poseFrame = pose) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.signalQualityScore.collect { score ->
                _uiState.update { it.copy(signalQualityScore = score) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.signalQualityHint.collect { hint ->
                _uiState.update { it.copy(signalQualityHint = hint) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.clutchEngaged.collect { engaged ->
                _uiState.update { it.copy(clutchEngaged = engaged) }
            }
        }

        viewModelScope.launch {
            ServiceBridge.isConnected.collect { connected ->
                _uiState.update { state ->
                    state.copy(permissions = state.permissions.copy(accessibilityEnabled = connected))
                }
            }
        }

        viewModelScope.launch {
            ServiceBridge.foregroundPackage.collect { pkg ->
                _uiState.update { state ->
                    state.copy(
                        activeProfile = resolveActiveProfile(latestSettings, latestProfiles, pkg)
                    )
                }
            }
        }

        viewModelScope.launch {
            container.statusMessages.collect { message ->
                showBanner(message)
            }
        }

        // Phase 4 state streams
        _uiState.update {
            it.copy(
                vendorBatteryInfo = container.vendorBatteryInfo,
                notificationListenerGranted = com.aeroflow.accessibility.MediaSessionController
                    .isListenerAccessGranted(container.appContext)
            )
        }

        viewModelScope.launch {
            container.mediaSessionController.nowPlaying.collect { media ->
                _uiState.update {
                    it.copy(
                        mediaNowPlaying = media,
                        notificationListenerGranted = media.listenerGranted
                    )
                }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.sleepGuardState.collect { guardState ->
                _uiState.update { it.copy(sleepGuardState = guardState) }
            }
        }

        viewModelScope.launch {
            container.gestureEngine.lastMisfireReason.collect { reason ->
                _uiState.update {
                    it.copy(
                        lastMisfireReason = reason,
                        replayFrames = container.gestureEngine.getReplaySnapshot()
                    )
                }
            }
        }
    }

    fun refreshPermissions() {
        val ctx = container.appContext
        val cameraGranted = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val overlayGranted = Settings.canDrawOverlays(ctx)
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val accessibilityEnabled = ServiceBridge.isConnected.value

        _uiState.update {
            it.copy(
                permissions = PermissionStatus(
                    cameraGranted = cameraGranted,
                    accessibilityEnabled = accessibilityEnabled,
                    overlayGranted = overlayGranted,
                    notificationsGranted = notificationsGranted
                )
            )
        }
    }

    private fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = container.appContext.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = runCatching {
                pm.queryIntentActivities(launcherIntent, 0)
                    .mapNotNull { info ->
                        val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                        val label = info.loadLabel(pm).toString().ifBlank { pkg }
                        InstalledAppInfo(packageName = pkg, label = label)
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.label.lowercase() }
            }.getOrDefault(emptyList())

            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(installedApps = apps) }
            }
        }
    }

    fun toggleMaster(enabled: Boolean) {
        if (enabled && !_uiState.value.permissions.cameraGranted) {
            showBanner("Grant Camera permission before starting gesture control.")
            return
        }
        viewModelScope.launch {
            container.settingsRepository.updateSettings { it.copy(masterEnabled = enabled) }
            if (enabled) {
                GestureControlService.start(container.appContext)
                showBanner("AeroFlow started — on-device camera active.")
            } else {
                GestureControlService.stop(container.appContext)
                showBanner("AeroFlow stopped — camera released.")
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings(transform)
        }
    }

    fun selectPreset(preset: PerformancePreset) {
        updateSettings { it.copy(performancePreset = preset) }
        showBanner("Preset: ${preset.displayName}")
    }

    fun upsertProfileMapping(profileId: String, mapping: GestureMapping) {
        viewModelScope.launch {
            val target = container.profileRepository.getProfileById(profileId) ?: return@launch
            val updatedMappings = target.mappings.toMutableList()
            val existingIndex = updatedMappings.indexOfFirst {
                it.id == mapping.id || it.gesture.storageKey == mapping.gesture.storageKey
            }
            if (existingIndex >= 0) {
                updatedMappings[existingIndex] = mapping
            } else {
                updatedMappings.add(mapping)
            }
            container.profileRepository.upsertProfile(
                target.copy(mappings = updatedMappings, updatedAtMs = System.currentTimeMillis())
            )
        }
    }

    fun removeProfileMapping(profileId: String, mappingId: String) {
        viewModelScope.launch {
            val target = container.profileRepository.getProfileById(profileId) ?: return@launch
            val updatedMappings = target.mappings.filterNot { it.id == mappingId }
            container.profileRepository.upsertProfile(
                target.copy(mappings = updatedMappings, updatedAtMs = System.currentTimeMillis())
            )
        }
    }

    fun toggleBuiltInGesture(gesture: BuiltInGesture, enabled: Boolean) {
        val active = _uiState.value.activeProfile ?: return
        val key = GestureIdentifier.BuiltIn(gesture).storageKey
        val existing = active.mappings.firstOrNull { it.gesture.storageKey == key }
        if (existing != null) {
            upsertProfileMapping(active.id, existing.copy(enabled = enabled))
        } else if (enabled) {
            upsertProfileMapping(
                active.id,
                GestureMapping(
                    id = "map_${UUID.randomUUID().toString().take(8)}",
                    gesture = GestureIdentifier.BuiltIn(gesture),
                    action = ActionConfig(actionType = com.aeroflow.core.model.ActionType.NONE),
                    enabled = true,
                    profileId = active.id
                )
            )
        }
    }

    fun createCustomGesture(
        name: String,
        mode: GestureMode,
        description: String,
        action: ActionConfig
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            showBanner("Gesture name cannot be empty.")
            return
        }
        val now = System.currentTimeMillis()
        val id = "custom_${UUID.randomUUID().toString().take(8)}"
        val def = CustomGestureDefinition(
            id = id,
            name = trimmed,
            mode = mode,
            description = description.trim(),
            createdAtMs = now,
            updatedAtMs = now
        )
        viewModelScope.launch {
            container.customGestureRepository.upsert(def)
            updateCustomGestureAction(id, action)
            showBanner("Created \"$trimmed\". Tap Record to add samples.")
        }
    }

    fun updateCustomGesture(definition: CustomGestureDefinition) {
        viewModelScope.launch {
            container.customGestureRepository.upsert(
                definition.copy(updatedAtMs = System.currentTimeMillis())
            )
        }
    }

    fun duplicateCustomGesture(definition: CustomGestureDefinition) {
        val now = System.currentTimeMillis()
        val copy = definition.copy(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = "${definition.name} (Copy)",
            createdAtMs = now,
            updatedAtMs = now
        )
        viewModelScope.launch {
            container.customGestureRepository.upsert(copy)
            showBanner("Duplicated \"${definition.name}\".")
        }
    }

    fun deleteCustomGesture(id: String) {
        viewModelScope.launch {
            container.customGestureRepository.delete(id)
            showBanner("Custom gesture deleted.")
        }
    }

    fun updateCustomGestureAction(gestureId: String, action: ActionConfig) {
        val active = _uiState.value.activeProfile ?: return
        val def = latestCustomGestures.firstOrNull { it.id == gestureId } ?: return
        val identifier = GestureIdentifier.Custom(def.id, def.name)
        val existing = active.mappings.firstOrNull { it.gesture.storageKey == identifier.storageKey }
        val mapping = existing?.copy(action = action) ?: GestureMapping(
            id = "map_${UUID.randomUUID().toString().take(8)}",
            gesture = identifier,
            action = action,
            enabled = true,
            profileId = active.id
        )
        upsertProfileMapping(active.id, mapping)
    }

    fun startRecordingSample(
        gestureId: String,
        mode: GestureMode,
        steps: Int,
        stepTimeoutMs: Long
    ) {
        if (!_uiState.value.isCameraActive) {
            showBanner("Start AeroFlow first so the camera can capture hand frames.")
            return
        }
        stopRecordingSample()
        capturedBursts.clear()

        val totalSteps = if (mode == GestureMode.MULTI_STEP_SEQUENCE) steps.coerceIn(2, 4) else 1
        val stepDurationMs = when (mode) {
            GestureMode.STATIC_POSE -> 1600L
            GestureMode.DYNAMIC_MOTION -> 2200L
            GestureMode.MULTI_STEP_SEQUENCE -> stepTimeoutMs.coerceIn(1200L, 4000L)
        }

        recordingJob = viewModelScope.launch {
            try {
                for (stepIndex in 1..totalSteps) {
                    val stepFrames = mutableListOf<HandFrame>()
                    val collector = launch {
                        container.cameraTracker.handFrames.collect { frames ->
                            frames.firstOrNull { it.isValid }?.let { stepFrames.add(it) }
                        }
                    }

                    val tickMs = 100L
                    val ticks = (stepDurationMs / tickMs).toInt().coerceAtLeast(1)
                    for (t in 0..ticks) {
                        val overallProgress = ((stepIndex - 1) + t.toFloat() / ticks) / totalSteps
                        _uiState.update {
                            it.copy(
                                recordingStatus = RecordingStatus(
                                    isRecording = true,
                                    targetGestureId = gestureId,
                                    mode = mode,
                                    currentStep = stepIndex,
                                    totalSteps = totalSteps,
                                    progress = overallProgress.coerceIn(0f, 1f),
                                    statusMessage = if (totalSteps > 1) {
                                        "Hold step $stepIndex of $totalSteps…"
                                    } else {
                                        "Capturing ${mode.name.lowercase().replace('_', ' ')} (${stepFrames.size} frames)…"
                                    }
                                )
                            )
                        }
                        delay(tickMs)
                    }
                    collector.cancel()

                    if (stepFrames.isEmpty()) {
                        showBanner("No hand detected in step $stepIndex. Try better lighting.")
                        return@launch
                    }
                    capturedBursts.add(stepFrames)
                }

                val targetDef = container.customGestureRepository.getById(gestureId) ?: return@launch
                val sample = when (mode) {
                    GestureMode.STATIC_POSE ->
                        container.templateBuilder.buildStaticSample(capturedBursts.first())
                    GestureMode.DYNAMIC_MOTION -> {
                        val burst = capturedBursts.first()
                        if (burst.size < 2) {
                            showBanner("Need at least 2 hand frames for dynamic motion.")
                            return@launch
                        }
                        container.templateBuilder.buildDynamicSample(burst)
                    }
                    GestureMode.MULTI_STEP_SEQUENCE ->
                        container.templateBuilder.buildMultiStepSample(capturedBursts)
                }

                container.customGestureRepository.upsert(
                    targetDef.copy(
                        samples = targetDef.samples + sample,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                if (latestSettings.hapticsEnabled) {
                    container.overlayManager.hapticFeedbackHelper.tickRecordingCapture()
                }
                showBanner("Saved sample #${targetDef.samples.size + 1} for \"${targetDef.name}\".")
            } finally {
                _uiState.update { it.copy(recordingStatus = RecordingStatus()) }
            }
        }
    }

    fun stopRecordingSample() {
        recordingJob?.cancel()
        recordingJob = null
        _uiState.update { it.copy(recordingStatus = RecordingStatus()) }
    }

    fun createProfile(name: String, packages: List<String>) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            showBanner("Profile name cannot be empty.")
            return
        }
        val profile = AppProfile(
            id = "profile_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            targetPackages = packages.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            isDefault = false,
            enabled = true,
            updatedAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            container.profileRepository.upsertProfile(profile)
            showBanner("Created profile \"$trimmed\".")
        }
    }

    fun updateProfile(profile: AppProfile) {
        viewModelScope.launch {
            container.profileRepository.upsertProfile(
                profile.copy(updatedAtMs = System.currentTimeMillis())
            )
        }
    }

    fun duplicateProfile(profile: AppProfile) {
        val copy = profile.copy(
            id = "profile_${UUID.randomUUID().toString().take(8)}",
            name = "${profile.name} (Copy)",
            isDefault = false,
            updatedAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            container.profileRepository.upsertProfile(copy)
            showBanner("Duplicated \"${profile.name}\".")
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            container.profileRepository.deleteProfile(profileId)
            showBanner("Profile deleted.")
        }
    }

    fun selectActiveProfile(profileId: String) {
        updateSettings { it.copy(activeProfileId = profileId) }
    }

    fun resetStarterProfiles() {
        viewModelScope.launch {
            container.profileRepository.resetDefaults()
            showBanner("Starter profiles restored.")
        }
    }

    fun exportBackupJson(): String {
        return container.backupManager.exportToJson(
            settings = latestSettings,
            customGestures = latestCustomGestures,
            profiles = latestProfiles
        )
    }

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            val result = container.backupManager.importFromJson(
                rawJson = json,
                settingsRepository = container.settingsRepository,
                customGestureRepository = container.customGestureRepository,
                profileRepository = container.profileRepository
            )
            result.onSuccess { summary ->
                showBanner(
                    "Imported ${summary.importedGestures} gestures, ${summary.importedProfiles} profiles."
                )
            }.onError { msg, _ ->
                showBanner("Import failed: $msg")
            }
        }
    }

    fun deleteAllCustomGestureData() {
        viewModelScope.launch {
            container.backupManager.deleteAllCustomGestureData(
                customGestureRepository = container.customGestureRepository,
                historyRepository = container.historyRepository
            )
            showBanner("All custom gesture data deleted.")
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.historyRepository.clear()
            showBanner("Gesture history cleared.")
        }
    }

    fun openCalibrationWizard() {
        _uiState.update { it.copy(showCalibrationWizard = true) }
    }

    fun closeCalibrationWizard(completed: Boolean) {
        _uiState.update { it.copy(showCalibrationWizard = false) }
        if (completed) {
            updateSettings { it.copy(onboardingCompleted = true) }
            showBanner("Calibration complete.")
        }
    }

    fun setAppIconVariant(variant: AppIconVariant) {
        updateSettings { it.copy(appIconVariant = variant) }
        runCatching {
            AppIconManager.applyVariant(container.appContext, variant)
            showBanner("App icon set to ${variant.displayName}. Your launcher may take a few seconds to refresh.")
        }.onFailure {
            showBanner("Failed to switch app icon: ${it.message ?: "unknown error"}")
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        updateSettings { it.copy(hapticsEnabled = enabled) }
        container.overlayManager.setHapticsEnabled(enabled)
    }

    fun setTrackingMode(mode: com.aeroflow.core.model.TrackingMode) {
        updateSettings { it.copy(trackingMode = mode) }
        showBanner("Tracking mode: ${mode.displayName}")
    }

    fun recenterNeutralPose() {
        container.gestureEngine.recenterHead()
        showBanner("Neutral head pose recentered.")
    }

    fun setLiveMonitorFullscreen(open: Boolean) {
        _uiState.update { it.copy(isLiveMonitorFullscreen = open) }
    }

    fun toggleCameraFacing() {
        updateSettings { it.copy(useFrontCamera = !it.useFrontCamera) }
    }

    fun updateOverlayLayerConfig(config: com.aeroflow.core.model.OverlayLayerConfig) {
        updateSettings { it.copy(liveMonitorOverlayConfig = config) }
    }

    fun applyHandsFreePreset(preset: com.aeroflow.ui.HandsFreePresetType) {
        val now = System.currentTimeMillis()
        val profile = when (preset) {
            com.aeroflow.ui.HandsFreePresetType.COOKING ->
                com.aeroflow.accessibility.HandsFreePresets.cookingEatingProfile(now)
            com.aeroflow.ui.HandsFreePresetType.READING ->
                com.aeroflow.accessibility.HandsFreePresets.readingProfile(now)
            com.aeroflow.ui.HandsFreePresetType.WORKOUT ->
                com.aeroflow.accessibility.HandsFreePresets.workoutProfile(now)
        }
        viewModelScope.launch {
            container.profileRepository.upsertProfile(profile)
            updateSettings {
                it.copy(
                    activeProfileId = profile.id,
                    trackingMode = profile.preferredTrackingMode ?: it.trackingMode
                )
            }
            showBanner("Applied ${profile.name} preset (${profile.preferredTrackingMode?.displayName ?: "Hand"}).")
        }
    }

    fun setFloatingMonitorEnabled(enabled: Boolean) {
        updateSettings { it.copy(floatingMonitorEnabled = enabled) }
    }

    fun setFloatingMonitorOpacity(opacity: Float) {
        updateSettings { it.copy(floatingMonitorOpacity = opacity.coerceIn(0.35f, 1f)) }
    }

    fun setFloatingMonitorSize(sizeIndex: Int) {
        updateSettings { it.copy(floatingMonitorSizeIndex = sizeIndex.coerceIn(0, 2)) }
    }

    fun setPipAutoEnterEnabled(enabled: Boolean) {
        updateSettings { it.copy(pipAutoEnterEnabled = enabled) }
    }

    fun setFaceBlendshapesEnabled(enabled: Boolean) {
        updateSettings { it.copy(faceBlendshapesEnabled = enabled) }
    }

    fun setIntentClutchMode(mode: com.aeroflow.core.model.IntentClutchMode) {
        updateSettings { it.copy(intentClutchMode = mode) }
    }

    fun setThermalGuardEnabled(enabled: Boolean) {
        updateSettings { it.copy(thermalGuardEnabled = enabled) }
    }

    fun setLowBatteryThresholdPct(pct: Int) {
        updateSettings { it.copy(lowBatteryThresholdPct = pct.coerceIn(5, 50)) }
    }

    fun setBlinkMinRefractoryMs(ms: Long) {
        updateSettings { it.copy(blinkMinRefractoryMs = ms.coerceIn(100L, 600L)) }
    }

    // Phase 4 actions
    fun mediaPlayPause() {
        container.mediaSessionController.playPause()
    }

    fun mediaSeekBySeconds(seconds: Int) {
        container.mediaSessionController.seekBySeconds(seconds)
    }

    fun resumeFromSleepGuard() {
        container.gestureEngine.resumeFromSleepGuard()
        container.setServicePaused(false)
        showBanner("Resumed from Sleep Guard.")
    }

    fun tuneThresholdFromReplay() {
        updateSettings { s ->
            val next = (s.minConfidenceThreshold + 0.05f).coerceIn(0.45f, 0.90f)
            s.copy(minConfidenceThreshold = next)
        }
        showBanner("Confidence threshold tightened (+0.05) to reduce misfires.")
    }

    fun refreshReplaySnapshot() {
        _uiState.update { it.copy(replayFrames = container.gestureEngine.getReplaySnapshot()) }
    }

    fun clearReplayBuffer() {
        container.gestureEngine.clearReplayBuffer()
        _uiState.update { it.copy(replayFrames = emptyList(), lastMisfireReason = null) }
    }

    fun openUnrestrictedBattery() {
        val ctx = container.appContext
        val opened = com.aeroflow.accessibility.VendorBatterySurvival.launchFirstAvailable(
            ctx,
            listOf(
                com.aeroflow.accessibility.VendorBatterySurvival.buildUnrestrictedBatteryIntent(ctx),
                com.aeroflow.accessibility.VendorBatterySurvival.buildBatteryOptimizationSettingsIntent(),
                com.aeroflow.accessibility.VendorBatterySurvival.buildAppDetailsIntent(ctx)
            )
        )
        if (!opened) showBanner("Could not open battery settings on this device.")
    }

    fun openAutostartSettings() {
        val ctx = container.appContext
        val opened = com.aeroflow.accessibility.VendorBatterySurvival.launchFirstAvailable(
            ctx,
            com.aeroflow.accessibility.VendorBatterySurvival.buildAutostartIntents(ctx)
        )
        if (!opened) showBanner("Autostart screen unavailable on this OEM build.")
    }

    fun openNotificationListenerSettings() {
        val intent = com.aeroflow.accessibility.MediaSessionController
            .buildNotificationListenerSettingsIntent()
        runCatching { container.appContext.startActivity(intent) }
            .onFailure { showBanner("Could not open Notification Access settings.") }
    }

    fun openRingLauncher() {
        if (!container.overlayManager.canDrawOverlays()) {
            showBanner("Grant 'Display over other apps' permission to launch Ring Launcher.")
            return
        }
        if (container.overlayManager.isRingLauncherShowing.value) {
            container.overlayManager.hideRingLauncher()
        } else {
            container.overlayManager.showRingLauncher(slices = latestSettings.ringLauncherSlices)
        }
    }

    fun toggleQuickTools() {
        if (!container.overlayManager.canDrawOverlays()) {
            showBanner("Grant 'Display over other apps' permission to open Quick Tools.")
            return
        }
        container.overlayManager.toggleQuickTools()
    }

    fun selectCursorSkin(skin: com.aeroflow.core.model.CursorSkin) {
        updateSettings { it.copy(cursorSkin = skin) }
    }

    fun setOptionalBlurEnabled(enabled: Boolean) {
        updateSettings { it.copy(optionalBlurEnabled = enabled) }
    }

    fun setSleepGuardEnabled(enabled: Boolean) {
        updateSettings { it.copy(sleepGuardEnabled = enabled) }
    }

    fun setSleepTimeoutMs(ms: Long) {
        updateSettings { it.copy(sleepEyesClosedTimeoutMs = ms.coerceIn(4000L, 15000L)) }
    }

    fun setAwayTimeoutMs(ms: Long) {
        updateSettings { it.copy(awayTimeoutMs = ms.coerceIn(2000L, 30000L)) }
    }

    fun setAutoHideCursorEnabled(enabled: Boolean) {
        updateSettings { it.copy(autoHideCursorEnabled = enabled) }
    }

    fun setMediaSeekStepSeconds(seconds: Int) {
        updateSettings { it.copy(mediaSeekStepSeconds = seconds.coerceIn(5, 30)) }
    }

    fun setCursorTrailEnabled(enabled: Boolean) {
        updateSettings { it.copy(cursorTrailEnabled = enabled) }
    }

    fun setCursorTrailHighDetail(enabled: Boolean) {
        updateSettings { it.copy(cursorTrailHighDetail = enabled) }
    }

    fun showBanner(message: String) {
        _uiState.update { it.copy(statusBannerMessage = message) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    private fun resolveActiveProfile(
        settings: AppSettings,
        profiles: List<AppProfile>,
        foregroundPackage: String?
    ): AppProfile? = ActionMappingResolver.selectActiveProfile(
        foregroundPackage = foregroundPackage,
        profiles = profiles,
        autoSwitchEnabled = settings.autoSwitchProfiles,
        manualActiveProfileId = settings.activeProfileId
    )

    class Factory(private val container: AeroFlowContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
