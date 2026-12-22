package com.aeroflow.data

import com.aeroflow.core.model.AccentColor
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.GestureSample
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.model.Point3D
import com.aeroflow.core.model.ThemeMode
import com.aeroflow.core.util.AeroFlowConstants
import com.aeroflow.data.backup.AeroFlowBackupManager
import com.aeroflow.data.db.StarterProfiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AeroFlowDataTest {

    @Test
    fun `backup export and import round-trip preserves settings, gestures, and profiles`() {
        val settings = AppSettings(
            masterEnabled = true,
            performancePreset = PerformancePreset.PERFORMANCE,
            useFrontCamera = false,
            minConfidenceThreshold = 0.8f,
            globalCooldownMs = 300L,
            themeMode = ThemeMode.DARK,
            accentColor = AccentColor.EMERALD,
            onboardingCompleted = true
        )
        val gesture = CustomGestureDefinition(
            id = "custom_wave_1",
            name = "Quick Wave",
            mode = GestureMode.STATIC_POSE,
            description = "Wave hello",
            samples = listOf(
                GestureSample(
                    id = "s1",
                    mode = GestureMode.STATIC_POSE,
                    normalizedFeatures = listOf(Point3D(0.1f, 0.2f, 0f), Point3D(0.3f, 0.4f, -0.1f)),
                    durationMs = 250L,
                    recordedAtMs = 1_700_000_000_000L
                )
            ),
            threshold = 0.82f,
            enabled = true,
            createdAtMs = 1_700_000_000_000L,
            updatedAtMs = 1_700_000_000_100L
        )
        val profiles = StarterProfiles.createAll(nowMs = 1_700_000_000_000L)

        val json = AeroFlowBackupManager.exportToJson(
            settings = settings,
            customGestures = listOf(gesture),
            profiles = profiles,
            exportedAtMs = 1_700_000_000_500L
        )

        val parsed = AeroFlowBackupManager.parseAndValidate(json)
        assertTrue("Expected Success, got $parsed", parsed.isSuccess)
        val backup = parsed.getOrNull()!!
        assertEquals(AeroFlowBackupManager.CURRENT_SCHEMA_VERSION, backup.schemaVersion)
        assertEquals(settings, backup.appSettings)
        assertEquals(1, backup.customGestures.size)
        assertEquals("Quick Wave", backup.customGestures.first().name)
        assertEquals(5, backup.profiles.size)
    }

    @Test
    fun `malformed JSON is rejected`() {
        val result = AeroFlowBackupManager.parseAndValidate("{not valid json")
        assertTrue(result.isError)
    }

    @Test
    fun `blank JSON is rejected`() {
        val result = AeroFlowBackupManager.parseAndValidate("   ")
        assertTrue(result.isError)
    }

    @Test
    fun `unsupported schema version is rejected`() {
        val badJson = """{"schemaVersion": 99, "exportedAtMs": 123}"""
        val result = AeroFlowBackupManager.parseAndValidate(badJson)
        assertTrue(result.isError)
    }

    @Test
    fun `negative threshold and out of range settings are rejected`() {
        val badSettings = AppSettings(minConfidenceThreshold = 1.5f)
        val badJson = AeroFlowBackupManager.exportToJson(settings = badSettings)
        assertTrue(AeroFlowBackupManager.parseAndValidate(badJson).isError)

        val negativeCooldown = AppSettings(globalCooldownMs = -10L)
        val badJson2 = AeroFlowBackupManager.exportToJson(settings = negativeCooldown)
        assertTrue(AeroFlowBackupManager.parseAndValidate(badJson2).isError)

        val badGesture = CustomGestureDefinition(
            id = "g1",
            name = "Bad",
            mode = GestureMode.STATIC_POSE,
            threshold = -0.2f,
            createdAtMs = 1L,
            updatedAtMs = 1L
        )
        val badJson3 = AeroFlowBackupManager.exportToJson(customGestures = listOf(badGesture))
        assertTrue(AeroFlowBackupManager.parseAndValidate(badJson3).isError)

        val blankNameGesture = CustomGestureDefinition(
            id = "g2",
            name = "   ",
            mode = GestureMode.STATIC_POSE,
            threshold = 0.75f,
            createdAtMs = 1L,
            updatedAtMs = 1L
        )
        val badJson4 = AeroFlowBackupManager.exportToJson(customGestures = listOf(blankNameGesture))
        assertTrue(AeroFlowBackupManager.parseAndValidate(badJson4).isError)
    }

    @Test
    fun `invalid mapping action duration or confidence is rejected`() {
        val base = StarterProfiles.globalDefault(1L)
        val invalid = base.copy(
            mappings = listOf(
                GestureMapping(
                    id = "m_bad",
                    gesture = GestureIdentifier.BuiltIn(BuiltInGesture.OPEN_PALM),
                    action = ActionConfig(actionType = ActionType.BACK, durationMs = -50L),
                    minConfidence = 0.75f,
                    cooldownMs = 400L
                )
            )
        )
        val json = AeroFlowBackupManager.exportToJson(profiles = listOf(invalid))
        assertTrue(AeroFlowBackupManager.parseAndValidate(json).isError)
    }

    @Test
    fun `starter profiles integrity check passes`() {
        val profiles = StarterProfiles.createAll(nowMs = 1000L)
        assertEquals(5, profiles.size)
        assertEquals(5, profiles.map { it.id }.toSet().size)

        val defaultProfile = profiles.firstOrNull { it.isDefault }
        assertNotNull(defaultProfile)
        assertEquals(AeroFlowConstants.DEFAULT_PROFILE_ID, defaultProfile?.id)

        val ig = profiles.first { it.id == AeroFlowConstants.INSTAGRAM_PROFILE_ID }
        assertTrue(AeroFlowConstants.PKG_INSTAGRAM in ig.targetPackages)
        assertTrue(ig.mappings.any { it.action.actionType == ActionType.REELS_SHORTS_SWIPE_NEXT })

        val yt = profiles.first { it.id == AeroFlowConstants.YOUTUBE_PROFILE_ID }
        assertTrue(AeroFlowConstants.PKG_YOUTUBE in yt.targetPackages)
        assertTrue(yt.mappings.any { it.action.actionType == ActionType.MEDIA_PLAY_PAUSE })

        val browser = profiles.first { it.id == AeroFlowConstants.BROWSER_PROFILE_ID }
        assertFalse(browser.targetPackages.isEmpty())
        assertTrue(browser.mappings.any { it.action.actionType == ActionType.BACK })

        val gallery = profiles.first { it.id == AeroFlowConstants.GALLERY_PROFILE_ID }
        assertFalse(gallery.targetPackages.isEmpty())
        assertTrue(gallery.mappings.any { it.action.actionType == ActionType.DOUBLE_TAP })

        val exported = AeroFlowBackupManager.exportToJson(profiles = profiles)
        assertTrue(AeroFlowBackupManager.parseAndValidate(exported).isSuccess)
    }

    @Test
    fun `backup round-trip preserves appIconVariant and hapticsEnabled`() {
        val settings = AppSettings(
            appIconVariant = com.aeroflow.core.model.AppIconVariant.NEON_GLASS,
            hapticsEnabled = false,
            hapticFeedbackEnabled = false
        )
        val json = AeroFlowBackupManager.exportToJson(settings = settings)
        val parsed = AeroFlowBackupManager.parseAndValidate(json)
        assertTrue("Expected Success, got $parsed", parsed.isSuccess)
        val restored = parsed.getOrNull()!!.appSettings!!
        assertEquals(com.aeroflow.core.model.AppIconVariant.NEON_GLASS, restored.appIconVariant)
        assertFalse(restored.hapticsEnabled)

        // All 4 icon variants should round-trip cleanly
        com.aeroflow.core.model.AppIconVariant.entries.forEach { variant ->
            val vJson = AeroFlowBackupManager.exportToJson(
                settings = AppSettings(appIconVariant = variant, hapticsEnabled = true)
            )
            val vParsed = AeroFlowBackupManager.parseAndValidate(vJson)
            assertTrue(vParsed.isSuccess)
            assertEquals(variant, vParsed.getOrNull()!!.appSettings!!.appIconVariant)
            assertTrue(vParsed.getOrNull()!!.appSettings!!.hapticsEnabled)
        }
    }

    @Test
    fun `legacy backup JSON without Phase 2 fields defaults cleanly`() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAtMs": 1700000000000,
              "appSettings": {
                "masterEnabled": true,
                "performancePreset": "BALANCED",
                "themeMode": "DARK",
                "accentColor": "CYAN"
              },
              "customGestures": [],
              "profiles": []
            }
        """.trimIndent()
        val parsed = AeroFlowBackupManager.parseAndValidate(legacyJson)
        assertTrue("Expected Success for legacy JSON, got $parsed", parsed.isSuccess)
        val restored = parsed.getOrNull()!!.appSettings!!
        assertEquals(com.aeroflow.core.model.AppIconVariant.DEFAULT, restored.appIconVariant)
        assertTrue(restored.hapticsEnabled)
    }

    @Test
    fun `phase 3 multi-modal settings and preferredTrackingMode round-trip cleanly`() {
        val settings = AppSettings(
            trackingMode = com.aeroflow.core.model.TrackingMode.FUSION,
            faceBlendshapesEnabled = true,
            intentClutchMode = com.aeroflow.core.model.IntentClutchMode.PALM_FACING,
            thermalGuardEnabled = true,
            lowBatteryThresholdPct = 20,
            floatingMonitorEnabled = true,
            floatingMonitorOpacity = 0.78f,
            floatingMonitorSizeIndex = 2,
            pipAutoEnterEnabled = false,
            blinkMinRefractoryMs = 280L,
            liveMonitorOverlayConfig = com.aeroflow.core.model.OverlayLayerConfig(
                showSkeletonOrMesh = true,
                showHeadGizmo = true,
                showPinchAndTrails = false,
                showFpsHud = true,
                mirrorPreview = false,
                scaleMode = com.aeroflow.core.model.LiveMonitorScaleMode.FILL
            )
        )
        val profile = StarterProfiles.youtube(nowMs = 1000L).copy(
            preferredTrackingMode = com.aeroflow.core.model.TrackingMode.HEAD
        )
        val json = AeroFlowBackupManager.exportToJson(
            settings = settings,
            profiles = listOf(profile)
        )
        val parsed = AeroFlowBackupManager.parseAndValidate(json)
        assertTrue("Expected Success, got $parsed", parsed.isSuccess)
        val backup = parsed.getOrNull()!!
        assertEquals(settings, backup.appSettings)
        assertEquals(com.aeroflow.core.model.TrackingMode.HEAD, backup.profiles.first().preferredTrackingMode)
    }

    @Test
    fun `phase 4 settings round-trip cleanly`() {
        val customSlices = com.aeroflow.core.model.defaultRingSlices().take(6)
        val settings = AppSettings(
            cursorSkin = com.aeroflow.core.model.CursorSkin.GLASS_POINTER,
            optionalBlurEnabled = true,
            sleepGuardEnabled = true,
            sleepEyesClosedTimeoutMs = 9000L,
            awayTimeoutMs = 12000L,
            autoHideCursorEnabled = true,
            autoHideCursorTimeoutMs = 6000L,
            excludedPackages = listOf("com.example.bank", "com.example.camera"),
            mediaSeekStepSeconds = 15,
            ringLauncherSlices = customSlices,
            cursorTrailEnabled = true,
            cursorTrailHighDetail = true
        )
        val json = AeroFlowBackupManager.exportToJson(settings = settings)
        val parsed = AeroFlowBackupManager.parseAndValidate(json)
        assertTrue("Expected Success, got $parsed", parsed.isSuccess)
        val restored = parsed.getOrNull()!!.appSettings!!
        assertEquals(settings, restored)
    }

    @Test
    fun `phase 4 out of range settings are rejected`() {
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(sleepEyesClosedTimeoutMs = 3999L))
            ).isError
        )
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(sleepEyesClosedTimeoutMs = 15001L))
            ).isError
        )
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(awayTimeoutMs = 1999L))
            ).isError
        )
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(awayTimeoutMs = 30001L))
            ).isError
        )
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(autoHideCursorTimeoutMs = 499L))
            ).isError
        )
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(autoHideCursorTimeoutMs = 60001L))
            ).isError
        )
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(mediaSeekStepSeconds = 4))
            ).isError
        )
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(mediaSeekStepSeconds = 31))
            ).isError
        )
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(ringLauncherSlices = emptyList()))
            ).isError
        )
        val thirteenSlices = (0 until 13).map { idx ->
            com.aeroflow.core.model.RingSliceAction(
                index = idx,
                label = "S$idx",
                actionType = ActionType.HOME,
                iconKey = "home"
            )
        }
        assertTrue(
            AeroFlowBackupManager.parseAndValidate(
                AeroFlowBackupManager.exportToJson(settings = AppSettings(ringLauncherSlices = thirteenSlices))
            ).isError
        )
    }

    @Test
    fun `legacy backup JSON without Phase 4 fields defaults cleanly`() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAtMs": 1700000000000,
              "appSettings": {
                "masterEnabled": true,
                "performancePreset": "BALANCED",
                "themeMode": "DARK",
                "accentColor": "CYAN",
                "trackingMode": "HAND"
              },
              "customGestures": [],
              "profiles": []
            }
        """.trimIndent()
        val parsed = AeroFlowBackupManager.parseAndValidate(legacyJson)
        assertTrue("Expected Success for legacy JSON, got $parsed", parsed.isSuccess)
        val restored = parsed.getOrNull()!!.appSettings!!
        assertEquals(com.aeroflow.core.model.CursorSkin.NEON_RING, restored.cursorSkin)
        assertFalse(restored.optionalBlurEnabled)
        assertFalse(restored.sleepGuardEnabled)
        assertEquals(6000L, restored.sleepEyesClosedTimeoutMs)
        assertEquals(5000L, restored.awayTimeoutMs)
        assertTrue(restored.autoHideCursorEnabled)
        assertEquals(4000L, restored.autoHideCursorTimeoutMs)
        assertTrue(restored.excludedPackages.isEmpty())
        assertEquals(10, restored.mediaSeekStepSeconds)
        assertEquals(8, restored.ringLauncherSlices.size)
        assertTrue(restored.cursorTrailEnabled)
        assertFalse(restored.cursorTrailHighDetail)
    }
}
