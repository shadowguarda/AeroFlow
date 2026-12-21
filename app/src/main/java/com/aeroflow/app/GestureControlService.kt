package com.aeroflow.app

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.aeroflow.accessibility.ActionMappingResolver
import com.aeroflow.accessibility.ServiceBridge
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.DiagnosticMetrics
import com.aeroflow.overlay.GestureServiceNotification
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground camera service (`foregroundServiceType="camera"`) that drives the live
 * offline pipeline:
 *
 * `CameraXHandTracker.handFrames` → `AeroFlowGestureEngine.processHandFrames`
 * → `ActionMappingResolver` (using active foreground `AppProfile`)
 * → `AeroFlowActionDispatcher.dispatch` + `GestureHistoryRepository.record`.
 *
 * Immediately releases CameraX and closes MediaPipe when stopped or destroyed.
 */
class GestureControlService : LifecycleService() {

    private lateinit var container: AeroFlowContainer
    private var pipelineJobs: MutableList<Job> = mutableListOf()

    @Volatile
    private var currentSettings: AppSettings = AppSettings()

    @Volatile
    private var currentProfiles: List<AppProfile> = emptyList()

    @Volatile
    private var isPaused: Boolean = false

    private val lastTriggeredMsByKey = mutableMapOf<String, Long>()

    private val notificationActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                GestureServiceNotification.ACTION_STOP -> {
                    lifecycleScope.launch {
                        container.settingsRepository.updateSettings { it.copy(masterEnabled = false) }
                    }
                    stopSelf()
                }
                GestureServiceNotification.ACTION_PAUSE_RESUME -> {
                    togglePauseInternal()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = (application as AeroFlowApplication).container
        container.setActiveLifecycleOwner(this)

        val filter = IntentFilter().apply {
            addAction(GestureServiceNotification.ACTION_STOP)
            addAction(GestureServiceNotification.ACTION_PAUSE_RESUME)
        }
        ContextCompat.registerReceiver(
            this,
            notificationActionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        startForegroundWithNotification()
        startPipeline()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                togglePauseInternal()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder? {
        return super.onBind(intent)
    }

    override fun onDestroy() {
        pipelineJobs.forEach { it.cancel() }
        pipelineJobs.clear()

        try {
            unregisterReceiver(notificationActionReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered
        }

        container.actionDispatcher.stopContinuousScroll()
        container.overlayManager.hide()
        container.setServicePaused(false)
        container.setActiveLifecycleOwner(null)

        container.appScope.launch {
            container.cameraTracker.stop()
            container.gestureEngine.reset()
        }

        super.onDestroy()
    }

    private fun startForegroundWithNotification() {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = GestureServiceNotification.build(
            context = this,
            isPaused = isPaused,
            activeProfileName = resolveActiveProfileName(),
            contentIntent = contentIntent
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                GestureServiceNotification.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            )
        } else {
            startForeground(GestureServiceNotification.NOTIFICATION_ID, notification)
        }
    }

    private fun refreshNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = GestureServiceNotification.build(
            context = this,
            isPaused = isPaused,
            activeProfileName = resolveActiveProfileName(),
            contentIntent = contentIntent
        )
        manager.notify(GestureServiceNotification.NOTIFICATION_ID, notification)
    }

    private fun togglePauseInternal() {
        isPaused = !isPaused
        container.setServicePaused(isPaused)
        container.cameraTracker.setPaused(isPaused)
        if (isPaused) {
            container.actionDispatcher.onHandLost()
        }
        refreshNotification()
        updateOverlayState()
    }

    private fun startPipeline() {
        // 1. Observe settings & profiles
        pipelineJobs += lifecycleScope.launch {
            currentSettings = container.settingsRepository.getSettings()
            currentProfiles = container.profileRepository.getAllProfiles()

            val startResult = container.cameraTracker.start(
                preset = currentSettings.performancePreset,
                useFrontCamera = currentSettings.useFrontCamera,
                mirrorCamera = currentSettings.mirrorCamera
            )
            startResult.onError { msg, _ ->
                container.emitStatusMessage("Camera start failed: $msg")
                stopSelf()
            }

            if (currentSettings.overlayConfig.enabled && container.overlayManager.canDrawOverlays()) {
                container.overlayManager.show(currentSettings.overlayConfig)
                updateOverlayState()
            }

            launch {
                container.settingsRepository.observeSettings().collect { updated ->
                    val presetChanged = updated.performancePreset != currentSettings.performancePreset
                    val cameraChanged = updated.useFrontCamera != currentSettings.useFrontCamera ||
                        updated.mirrorCamera != currentSettings.mirrorCamera
                    currentSettings = updated

                    if (updated.overlayConfig.enabled && container.overlayManager.canDrawOverlays()) {
                        container.overlayManager.show(updated.overlayConfig)
                        container.overlayManager.updateConfig(updated.overlayConfig)
                    } else {
                        container.overlayManager.hide()
                    }
                    updateOverlayState()

                    if (presetChanged) {
                        container.cameraTracker.updatePreset(updated.performancePreset)
                    } else if (cameraChanged) {
                        container.cameraTracker.switchCamera(
                            useFrontCamera = updated.useFrontCamera,
                            mirrorCamera = updated.mirrorCamera
                        )
                    }
                }
            }

            launch {
                container.profileRepository.observeProfiles().collect { profiles ->
                    currentProfiles = profiles
                    refreshNotification()
                }
            }
        }

        // 2. Feed camera frames into gesture engine
        pipelineJobs += lifecycleScope.launch {
            container.cameraTracker.handFrames.collect { frames ->
                if (isPaused) return@collect
                if (frames.isEmpty()) {
                    container.actionDispatcher.onHandLost()
                }
                container.gestureEngine.processHandFrames(frames)
                if (currentSettings.overlayConfig.showSkeleton) {
                    container.overlayManager.updateHandSkeleton(frames)
                }
            }
        }

        // 3. Dispatch recognized gestures via active profile + record history
        pipelineJobs += lifecycleScope.launch {
            container.gestureEngine.gestureEvents.collect { event ->
                if (isPaused) return@collect

                val pkg = ServiceBridge.foregroundPackage.value
                val action = ActionMappingResolver.resolveAction(
                    event = event,
                    foregroundPackage = pkg,
                    profiles = currentProfiles,
                    settings = currentSettings,
                    lastTriggeredMsByKey = lastTriggeredMsByKey
                ) ?: return@collect

                lastTriggeredMsByKey[event.identifier.storageKey] = event.timestampMs

                container.overlayManager.showGestureFeedback(
                    label = "${event.identifier.displayName} → ${action.actionType.displayName}",
                    confidence = event.confidence
                )

                if (action.actionType != ActionType.NONE) {
                    val dispatchResult = container.actionDispatcher.dispatch(action)
                    dispatchResult.onSuccess {
                        if (currentSettings.hapticsEnabled) {
                            if (action.actionType == ActionType.PINCH_CLICK) {
                                container.overlayManager.hapticFeedbackHelper.tickPinchClick()
                            } else {
                                container.overlayManager.hapticFeedbackHelper.tickGestureTrigger()
                            }
                        }
                    }.onError { msg, _ ->
                        container.emitStatusMessage(msg)
                    }
                }

                container.historyRepository.record(
                    gestureName = event.identifier.displayName,
                    gestureKey = event.identifier.storageKey,
                    confidence = event.confidence,
                    actionName = action.actionType.displayName,
                    appPackage = pkg.orEmpty(),
                    timestampMs = System.currentTimeMillis()
                )
            }
        }

        // 4. Mirror Air Mouse state to overlay cursor
        pipelineJobs += lifecycleScope.launch {
            container.gestureEngine.airMouseState.collect { airMouse ->
                if (!currentSettings.airMouseEnabled) return@collect
                container.overlayManager.updateCursor(airMouse)
            }
        }

        // 5. Mirror metrics to overlay
        pipelineJobs += lifecycleScope.launch {
            combine(
                container.cameraTracker.metrics,
                ServiceBridge.foregroundPackage
            ) { metrics, pkg ->
                metrics.copy(
                    activeProfileName = resolveActiveProfileName(pkg),
                    activePackage = pkg.orEmpty()
                )
            }.collect { enriched: DiagnosticMetrics ->
                container.overlayManager.updateMetrics(enriched)
            }
        }
    }

    private fun updateOverlayState() {
        container.overlayManager.updateServiceState(
            running = true,
            paused = isPaused,
            cameraActive = !isPaused && container.cameraTracker.isRunning.value,
            smartScrollEnabled = currentSettings.smartScrollConfig.enabled,
            airMouseEnabled = currentSettings.airMouseEnabled
        )
    }

    private fun resolveActiveProfileName(pkg: String? = ServiceBridge.foregroundPackage.value): String {
        val active = ActionMappingResolver.selectActiveProfile(
            foregroundPackage = pkg,
            profiles = currentProfiles,
            autoSwitchEnabled = currentSettings.autoSwitchProfiles,
            manualActiveProfileId = currentSettings.activeProfileId
        )
        return active?.name ?: "Default"
    }

    companion object {
        const val ACTION_STOP_SERVICE = "com.aeroflow.app.action.STOP_SERVICE"
        const val ACTION_TOGGLE_PAUSE = "com.aeroflow.app.action.TOGGLE_PAUSE"

        fun start(context: Context) {
            val intent = Intent(context, GestureControlService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, GestureControlService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.stopService(intent)
        }

        fun togglePause(context: Context) {
            val intent = Intent(context, GestureControlService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            context.startService(intent)
        }
    }
}
