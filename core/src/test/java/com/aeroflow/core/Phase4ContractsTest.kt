package com.aeroflow.core

import com.aeroflow.core.model.ActionCategory
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.CursorSkin
import com.aeroflow.core.model.LandmarkReplayFrame
import com.aeroflow.core.model.MediaNowPlaying
import com.aeroflow.core.model.NormalizedLandmark3D
import com.aeroflow.core.model.RingLauncherState
import com.aeroflow.core.model.RingSliceAction
import com.aeroflow.core.model.SleepGuardState
import com.aeroflow.core.model.VendorBatteryInfo
import com.aeroflow.core.model.defaultRingSlices
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4ContractsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun defaultRingSlicesReturnsEightDistinctSlicesIndexedZeroToSeven() {
        val slices = defaultRingSlices()
        assertEquals(8, slices.size)
        assertEquals((0..7).toList(), slices.map { it.index })
        assertEquals(8, slices.map { it.actionType }.toSet().size)
        assertEquals(8, slices.map { it.iconKey }.toSet().size)
        slices.forEach { slice ->
            assertTrue(slice.label.isNotBlank())
            assertTrue(slice.iconKey.isNotBlank())
        }
    }

    @Test
    fun allCursorSkinsSleepGuardStatesAndActionTypesRoundTripJson() {
        CursorSkin.entries.forEach { skin ->
            assertTrue(skin.displayName.isNotBlank())
            val encoded = json.encodeToString(skin)
            val decoded = json.decodeFromString<CursorSkin>(encoded)
            assertEquals(skin, decoded)
        }

        SleepGuardState.entries.forEach { state ->
            val encoded = json.encodeToString(state)
            val decoded = json.decodeFromString<SleepGuardState>(encoded)
            assertEquals(state, decoded)
        }

        ActionType.entries.forEach { action ->
            val encoded = json.encodeToString(action)
            val decoded = json.decodeFromString<ActionType>(encoded)
            assertEquals(action, decoded)
        }
    }

    @Test
    fun phase4ActionTypesUseExpectedCategories() {
        assertEquals(ActionCategory.MEDIA_SYSTEM, ActionType.MEDIA_SEEK_FORWARD.category)
        assertEquals(ActionCategory.MEDIA_SYSTEM, ActionType.MEDIA_SEEK_BACKWARD.category)
        assertEquals(ActionCategory.INTERACTION, ActionType.OPEN_RING_LAUNCHER.category)
        assertEquals(ActionCategory.INTERACTION, ActionType.OPEN_QUICK_TOOLS.category)
        assertEquals(ActionCategory.INTERACTION, ActionType.TOGGLE_AIR_MOUSE.category)
        assertEquals(ActionCategory.INTERACTION, ActionType.SLEEP_GUARD_RESUME.category)
    }

    @Test
    fun appSettingsDefaultsMatchPhase4Spec() {
        val defaults = AppSettings()
        assertEquals(CursorSkin.NEON_RING, defaults.cursorSkin)
        assertFalse(defaults.optionalBlurEnabled)
        assertFalse(defaults.sleepGuardEnabled)
        assertEquals(6000L, defaults.sleepEyesClosedTimeoutMs)
        assertEquals(5000L, defaults.awayTimeoutMs)
        assertTrue(defaults.autoHideCursorEnabled)
        assertEquals(4000L, defaults.autoHideCursorTimeoutMs)
        assertTrue(defaults.excludedPackages.isEmpty())
        assertEquals(10, defaults.mediaSeekStepSeconds)
        assertEquals(defaultRingSlices(), defaults.ringLauncherSlices)
        assertTrue(defaults.cursorTrailEnabled)
        assertFalse(defaults.cursorTrailHighDetail)
    }

    @Test
    fun legacyAppSettingsJsonDecodesWithPhase4Defaults() {
        val legacyJson = """{"masterEnabled":true,"globalSensitivity":1.25}"""
        val decoded = json.decodeFromString<AppSettings>(legacyJson)
        assertTrue(decoded.masterEnabled)
        assertEquals(1.25f, decoded.globalSensitivity, 0.0001f)
        assertEquals(CursorSkin.NEON_RING, decoded.cursorSkin)
        assertFalse(decoded.optionalBlurEnabled)
        assertEquals(6000L, decoded.sleepEyesClosedTimeoutMs)
        assertEquals(5000L, decoded.awayTimeoutMs)
        assertEquals(defaultRingSlices(), decoded.ringLauncherSlices)
    }

    @Test
    fun phase4ModelsSerializeRoundTrip() {
        val ringState = RingLauncherState(
            visible = true,
            anchorX = 0.25f,
            anchorY = 0.75f,
            highlightedSliceIndex = 3,
            dwellProgress = 0.65f,
            slices = defaultRingSlices()
        )
        assertEquals(
            ringState,
            json.decodeFromString<RingLauncherState>(json.encodeToString(ringState))
        )

        val nowPlaying = MediaNowPlaying(
            hasSession = true,
            isPlaying = true,
            title = "Midnight Drift",
            artist = "AeroSynth",
            packageName = "com.example.music",
            positionMs = 42_000L,
            durationMs = 180_000L,
            canSeek = true,
            listenerGranted = true
        )
        assertEquals(
            nowPlaying,
            json.decodeFromString<MediaNowPlaying>(json.encodeToString(nowPlaying))
        )

        val replayFrame = LandmarkReplayFrame(
            timestampMs = 1_700_000_000_123L,
            landmarks = listOf(
                NormalizedLandmark3D(x = 0.1f, y = 0.2f, z = -0.05f),
                NormalizedLandmark3D(x = 0.4f, y = 0.5f, z = 0.01f)
            ),
            confidence = 0.87f,
            stateLabel = "PINCH_CANDIDATE",
            misfireReason = "LOW_CONFIDENCE"
        )
        assertEquals(
            replayFrame,
            json.decodeFromString<LandmarkReplayFrame>(json.encodeToString(replayFrame))
        )

        val batteryInfo = VendorBatteryInfo(
            manufacturer = "realme",
            oemFamily = "ColorOS",
            guidance = "Enable Unrestricted battery and Allow background activity.",
            supportsAutostart = true,
            supportsUnrestrictedBattery = true
        )
        assertEquals(
            batteryInfo,
            json.decodeFromString<VendorBatteryInfo>(json.encodeToString(batteryInfo))
        )

        val customSlices = defaultRingSlices().toMutableList().apply {
            this[0] = RingSliceAction(
                index = 0,
                label = "Resume",
                actionType = ActionType.SLEEP_GUARD_RESUME,
                iconKey = "resume"
            )
        }
        val settings = AppSettings(
            cursorSkin = CursorSkin.GLASS_POINTER,
            optionalBlurEnabled = true,
            sleepGuardEnabled = false,
            sleepEyesClosedTimeoutMs = 9000L,
            awayTimeoutMs = 7500L,
            autoHideCursorEnabled = false,
            autoHideCursorTimeoutMs = 2500L,
            excludedPackages = listOf("com.bank.app", "com.camera.app"),
            mediaSeekStepSeconds = 15,
            ringLauncherSlices = customSlices,
            cursorTrailEnabled = false,
            cursorTrailHighDetail = true
        )
        assertEquals(
            settings,
            json.decodeFromString<AppSettings>(json.encodeToString(settings))
        )
    }

    @Test
    fun cursorCustomizationFieldsRoundTripJson() {
        val custom = AppSettings(
            cursorSkin = CursorSkin.CLASSIC_ARROW,
            customCursorShape = com.aeroflow.core.model.CustomCursorShape.DIAMOND,
            cursorSizeDp = 32f,
            cursorColorHex = 0xFF8B5CF6L,
            cursorOpacity = 0.85f,
            cursorSpeed = 1.6f,
            cursorSensitivity = 1.25f,
            cursorGlowEnabled = false,
            cursorClickAnimationEnabled = true,
            cursorTrailEnabled = true,
            autoHideCursorTimeoutMs = 7000L
        )
        val encoded = json.encodeToString(custom)
        val decoded = json.decodeFromString<AppSettings>(encoded)
        assertEquals(CursorSkin.CLASSIC_ARROW, decoded.cursorSkin)
        assertEquals(com.aeroflow.core.model.CustomCursorShape.DIAMOND, decoded.customCursorShape)
        assertEquals(32f, decoded.cursorSizeDp, 0.001f)
        assertEquals(0xFF8B5CF6L, decoded.cursorColorHex)
        assertEquals(0.85f, decoded.cursorOpacity, 0.001f)
        assertEquals(1.6f, decoded.cursorSpeed, 0.001f)
        assertEquals(1.25f, decoded.cursorSensitivity, 0.001f)
        assertEquals(false, decoded.cursorGlowEnabled)
        assertEquals(true, decoded.cursorClickAnimationEnabled)
        assertEquals(7000L, decoded.autoHideCursorTimeoutMs)

        com.aeroflow.core.model.CustomCursorShape.entries.forEach { shape ->
            val shapeJson = json.encodeToString(shape)
            assertEquals(shape, json.decodeFromString<com.aeroflow.core.model.CustomCursorShape>(shapeJson))
        }
    }

    @Test
    fun sevenThemeSystemRoundTripsJson() {
        com.aeroflow.core.model.AeroThemeId.entries.forEach { themeId ->
            val s = AppSettings(
                uiThemeId = themeId,
                cyberTelemetryVariant = com.aeroflow.core.model.CyberTelemetryVariant.COBALT_GRID,
                animationIntensity = com.aeroflow.core.model.AnimationIntensity.BALANCED,
                glassQuality = com.aeroflow.core.model.GlassQuality.RICH,
                applyThemeToOverlay = true,
                themeAccentOverrideEnabled = true
            )
            val decoded = json.decodeFromString<AppSettings>(json.encodeToString(s))
            assertEquals(themeId, decoded.uiThemeId)
            assertEquals(com.aeroflow.core.model.CyberTelemetryVariant.COBALT_GRID, decoded.cyberTelemetryVariant)
            assertEquals(com.aeroflow.core.model.AnimationIntensity.BALANCED, decoded.animationIntensity)
            assertEquals(com.aeroflow.core.model.GlassQuality.RICH, decoded.glassQuality)
            assertTrue(decoded.applyThemeToOverlay)
            assertTrue(decoded.themeAccentOverrideEnabled)
        }
    }
}
