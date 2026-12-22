package com.aeroflow.overlay

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared state bridge between AeroFlow's service runtime and the Android Quick Settings Tile.
 */
object AeroFlowTileBridge {

    const val ACTION_TOGGLE_FROM_TILE = "com.aeroflow.overlay.action.TOGGLE_FROM_TILE"

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _activeModeLabel = MutableStateFlow("Hand")
    val activeModeLabel: StateFlow<String> = _activeModeLabel.asStateFlow()

    @Volatile
    var toggleCallback: (() -> Unit)? = null

    fun updateState(
        running: Boolean,
        paused: Boolean,
        modeLabel: String = _activeModeLabel.value
    ) {
        _isRunning.value = running
        _isPaused.value = paused
        if (modeLabel.isNotBlank()) {
            _activeModeLabel.value = modeLabel
        }
    }
}

/**
 * Quick Settings Tile allowing one-tap toggle of AeroFlow hands-free tracking from the shade.
 */
class AeroFlowTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val callback = AeroFlowTileBridge.toggleCallback
        if (callback != null) {
            callback.invoke()
        } else {
            val intent = Intent(AeroFlowTileBridge.ACTION_TOGGLE_FROM_TILE)
                .setPackage(packageName)
            sendBroadcast(intent)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val running = AeroFlowTileBridge.isRunning.value
        val paused = AeroFlowTileBridge.isPaused.value
        val modeLabel = AeroFlowTileBridge.activeModeLabel.value

        tile.state = if (running && !paused) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "AeroFlow"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !running -> "Off"
                paused -> "Paused • $modeLabel"
                else -> "Active • $modeLabel"
            }
        }
        tile.updateTile()
    }
}
