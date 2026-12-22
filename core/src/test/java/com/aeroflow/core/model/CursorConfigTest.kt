package com.aeroflow.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class CursorConfigTest {

    @Test
    fun sanitized_clampsOutOfRangeValues() {
        val c = CursorConfig(
            opacity = 9f,
            movementSpeed = -1f,
            sensitivity = Float.NaN,
            autoHideMs = -5L
        ).sanitized()
        assertEquals(1f, c.opacity, 0f)
        assertEquals(CursorConfig.MIN_SPEED, c.movementSpeed, 0f)
        assertEquals(1f, c.sensitivity, 0f)
        assertEquals(0L, c.autoHideMs)
    }

    @Test
    fun settingsSavedBeforeCursorUpgrade_decodeWithDefaults() {
        val decoded = Json.decodeFromString<AppSettings>("{}")
        assertEquals(CursorConfig(), decoded.cursorConfig)
    }

    @Test
    fun cursorSettings_surviveRoundTrip() {
        val settings = AppSettings(
            cursorConfig = CursorConfig(style = CursorStyle.GLASS, colorArgb = 0xFF00FF00L, trailEnabled = true)
        )
        val decoded = Json.decodeFromString<AppSettings>(Json.encodeToString(settings))
        assertEquals(settings.cursorConfig, decoded.cursorConfig)
    }

    @Test
    fun hsvToArgb_convertsPrimaries() {
        assertEquals(0xFFFF0000L, hsvToArgb(0f, 1f, 1f))
        assertEquals(0xFF00FF00L, hsvToArgb(120f, 1f, 1f))
        assertEquals(0xFF0000FFL, hsvToArgb(240f, 1f, 1f))
        assertEquals(0xFFFFFFFFL, hsvToArgb(77f, 0f, 1f))
    }
}
