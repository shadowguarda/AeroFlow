package com.aeroflow.accessibility

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/**
 * Thread-safe bridge publishing the active [AeroFlowAccessibilityService] instance,
 * its connection state, and the current foreground package name without polling.
 */
object ServiceBridge {

    @Volatile
    private var serviceRef: WeakReference<AeroFlowAccessibilityService>? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _foregroundPackage = MutableStateFlow<String?>(null)
    val foregroundPackage: StateFlow<String?> = _foregroundPackage.asStateFlow()

    private val _activePackageName = MutableStateFlow("")
    val activePackageName: StateFlow<String> = _activePackageName.asStateFlow()

    fun attach(service: AeroFlowAccessibilityService) {
        serviceRef = WeakReference(service)
        _isConnected.value = true
    }

    fun detach(service: AeroFlowAccessibilityService) {
        val current = serviceRef?.get()
        if (current == null || current === service) {
            serviceRef = null
            _isConnected.value = false
        }
    }

    fun updateForegroundPackage(packageName: String?) {
        val sanitized = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return
        _foregroundPackage.value = sanitized
        _activePackageName.value = sanitized
    }

    fun getService(): AeroFlowAccessibilityService? {
        val service = serviceRef?.get()
        if (service == null && _isConnected.value) {
            _isConnected.value = false
        }
        return service
    }

    /**
     * Resets bridge state (useful for unit tests).
     */
    internal fun resetForTest() {
        serviceRef = null
        _isConnected.value = false
        _foregroundPackage.value = null
        _activePackageName.value = ""
    }
}
