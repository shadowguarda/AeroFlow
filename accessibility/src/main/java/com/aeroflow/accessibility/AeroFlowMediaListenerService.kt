package com.aeroflow.accessibility

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/**
 * Thread-safe bridge tracking whether [AeroFlowMediaListenerService] is currently bound.
 * Used solely so [MediaSessionController] can refresh active media sessions on connect/disconnect.
 */
object MediaListenerBridge {

    @Volatile
    private var serviceRef: WeakReference<AeroFlowMediaListenerService>? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile
    var onConnectionChanged: ((Boolean) -> Unit)? = null

    fun attach(service: AeroFlowMediaListenerService) {
        serviceRef = WeakReference(service)
        _isConnected.value = true
        onConnectionChanged?.invoke(true)
    }

    fun detach(service: AeroFlowMediaListenerService) {
        val current = serviceRef?.get()
        if (current == null || current === service) {
            serviceRef = null
            _isConnected.value = false
            onConnectionChanged?.invoke(false)
        }
    }

    fun getService(): AeroFlowMediaListenerService? {
        val service = serviceRef?.get()
        if (service == null && _isConnected.value) {
            _isConnected.value = false
            onConnectionChanged?.invoke(false)
        }
        return service
    }

    internal fun resetForTest() {
        serviceRef = null
        _isConnected.value = false
        onConnectionChanged = null
    }
}

/**
 * Minimal [NotificationListenerService] used **exclusively** to allow
 * [android.media.session.MediaSessionManager.getActiveSessions] to bind active media players
 * for accurate play/pause, track skip, and seek gestures.
 *
 * Privacy guarantee: This service deliberately does **not** override or read
 * `onNotificationPosted` or `onNotificationRemoved`, and never inspects, stores,
 * or transmits notification text, titles, or messages from any app.
 */
class AeroFlowMediaListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        MediaListenerBridge.attach(this)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        MediaListenerBridge.detach(this)
    }

    override fun onDestroy() {
        MediaListenerBridge.detach(this)
        super.onDestroy()
    }

    companion object {
        val isConnected: StateFlow<Boolean>
            get() = MediaListenerBridge.isConnected

        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, AeroFlowMediaListenerService::class.java)
    }
}
