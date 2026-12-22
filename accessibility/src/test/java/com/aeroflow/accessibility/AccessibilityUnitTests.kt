package com.aeroflow.accessibility

import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.model.Handedness
import com.aeroflow.core.model.SmartScrollConfig
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityUnitTests {

    private fun builtInEvent(
        gesture: BuiltInGesture,
        confidence: Float = 0.90f,
        timestampMs: Long = 1000L
    ): GestureEvent = GestureEvent(
        identifier = GestureIdentifier.BuiltIn(gesture),
        confidence = confidence,
        stability = 1.0f,
        handedness = Handedness.RIGHT,
        timestampMs = timestampMs
    )

    private fun mapping(
        id: String,
        gesture: GestureIdentifier,
        actionType: ActionType,
        enabled: Boolean = true,
        minConfidence: Float = 0.72f,
        cooldownMs: Long = 450L
    ): GestureMapping = GestureMapping(
        id = id,
        gesture = gesture,
        action = ActionConfig(actionType = actionType),
        enabled = enabled,
        minConfidence = minConfidence,
        cooldownMs = cooldownMs
    )

    @Test
    fun selectActiveProfile_matchesForegroundAppOverride() {
        val defaultProfile = AppProfile(
            id = "default",
            name = "Default",
            isDefault = true,
            enabled = true
        )
        val reelsProfile = AppProfile(
            id = "reels",
            name = "Instagram Reels",
            targetPackages = listOf("com.instagram.android"),
            isDefault = false,
            enabled = true
        )

        val selected = ActionMappingResolver.selectActiveProfile(
            foregroundPackage = "com.instagram.android",
            profiles = listOf(defaultProfile, reelsProfile),
            autoSwitchEnabled = true,
            manualActiveProfileId = "default"
        )

        assertEquals("reels", selected?.id)
    }

    @Test
    fun selectActiveProfile_respectsAutoSwitchDisabled() {
        val defaultProfile = AppProfile(id = "default", name = "Default", isDefault = true, enabled = true)
        val reelsProfile = AppProfile(
            id = "reels",
            name = "Instagram Reels",
            targetPackages = listOf("com.instagram.android"),
            isDefault = false,
            enabled = true
        )

        val selected = ActionMappingResolver.selectActiveProfile(
            foregroundPackage = "com.instagram.android",
            profiles = listOf(defaultProfile, reelsProfile),
            autoSwitchEnabled = false,
            manualActiveProfileId = "default"
        )

        assertEquals("default", selected?.id)
    }

    @Test
    fun selectActiveProfile_fallsBackWhenOverrideDisabled() {
        val defaultProfile = AppProfile(id = "default", name = "Default", isDefault = true, enabled = true)
        val youtubeProfile = AppProfile(
            id = "youtube",
            name = "YouTube",
            targetPackages = listOf("com.google.android.youtube"),
            isDefault = false,
            enabled = false
        )

        val selected = ActionMappingResolver.selectActiveProfile(
            foregroundPackage = "com.google.android.youtube",
            profiles = listOf(defaultProfile, youtubeProfile),
            autoSwitchEnabled = true,
            manualActiveProfileId = "default"
        )

        assertEquals("default", selected?.id)
    }

    @Test
    fun resolveMapping_enforcesConfidenceAndCooldownGates() {
        val profile = AppProfile(
            id = "default",
            name = "Default",
            isDefault = true,
            enabled = true,
            mappings = listOf(
                mapping("m1", GestureIdentifier.BuiltIn(BuiltInGesture.SWIPE_UP), ActionType.SCROLL_DOWN, minConfidence = 0.75f, cooldownMs = 500L)
            )
        )

        // Low confidence blocked
        val lowConf = builtInEvent(BuiltInGesture.SWIPE_UP, confidence = 0.68f, timestampMs = 2000L)
        assertNull(ActionMappingResolver.resolveMapping(lowConf, profile, 0.70f, 400L, emptyMap()))

        // Within cooldown blocked
        val withinCooldown = builtInEvent(BuiltInGesture.SWIPE_UP, confidence = 0.90f, timestampMs = 1300L)
        assertNull(ActionMappingResolver.resolveMapping(withinCooldown, profile, 0.70f, 400L, mapOf("m1" to 1000L)))

        // Passes both gates
        val valid = builtInEvent(BuiltInGesture.SWIPE_UP, confidence = 0.90f, timestampMs = 1600L)
        val result = ActionMappingResolver.resolveMapping(valid, profile, 0.70f, 400L, mapOf("m1" to 1000L))
        assertNotNull(result)
        assertEquals(ActionType.SCROLL_DOWN, result?.action?.actionType)
    }

    @Test
    fun resolveAction_overrideProfileFallsBackToDefaultAndAppliesInvert() {
        val defaultProfile = AppProfile(
            id = "default",
            name = "Default",
            isDefault = true,
            enabled = true,
            mappings = listOf(
                mapping("m_home", GestureIdentifier.BuiltIn(BuiltInGesture.OPEN_PALM), ActionType.HOME)
            )
        )
        val browserProfile = AppProfile(
            id = "browser",
            name = "Browser",
            targetPackages = listOf("com.android.chrome"),
            isDefault = false,
            enabled = true,
            smartScrollEnabled = true,
            mappings = listOf(
                mapping("m_scroll", GestureIdentifier.BuiltIn(BuiltInGesture.SWIPE_UP), ActionType.SCROLL_DOWN)
            )
        )
        val settings = AppSettings(
            autoSwitchProfiles = true,
            smartScrollConfig = SmartScrollConfig(enabled = true, invertDirection = true)
        )

        val inverted = ActionMappingResolver.resolveAction(
            event = builtInEvent(BuiltInGesture.SWIPE_UP),
            foregroundPackage = "com.android.chrome",
            profiles = listOf(defaultProfile, browserProfile),
            settings = settings
        )
        assertEquals(ActionType.SCROLL_UP, inverted?.actionType)

        val fallbackHome = ActionMappingResolver.resolveAction(
            event = builtInEvent(BuiltInGesture.OPEN_PALM),
            foregroundPackage = "com.android.chrome",
            profiles = listOf(defaultProfile, browserProfile),
            settings = settings
        )
        assertEquals(ActionType.HOME, fallbackHome?.actionType)
    }

    @Test
    fun resolveMapping_supportsCustomGestureIdentifiers() {
        val customId = GestureIdentifier.Custom(id = "wave_custom", name = "My Wave")
        val profile = AppProfile(
            id = "default",
            name = "Default",
            isDefault = true,
            enabled = true,
            mappings = listOf(mapping("m_custom", customId, ActionType.MEDIA_PLAY_PAUSE))
        )
        val event = GestureEvent(
            identifier = customId,
            confidence = 0.88f,
            stability = 0.95f,
            handedness = Handedness.LEFT,
            timestampMs = 5000L
        )
        val resolved = ActionMappingResolver.resolveMapping(event, profile, 0.72f, 450L, emptyMap())
        assertEquals(ActionType.MEDIA_PLAY_PAUSE, resolved?.action?.actionType)
    }

    @Test
    fun smartScrollMath_invertsDirectionsProperly() {
        assertEquals(ScrollDirection.UP, SmartScrollController.resolveDirection(ScrollDirection.DOWN, true))
        assertEquals(ScrollDirection.DOWN, SmartScrollController.resolveDirection(ScrollDirection.UP, true))
        assertEquals(ScrollDirection.LEFT, SmartScrollController.resolveDirection(ScrollDirection.RIGHT, true))
        assertEquals(ScrollDirection.RIGHT, SmartScrollController.resolveDirection(ScrollDirection.LEFT, true))
        assertEquals(ScrollDirection.DOWN, SmartScrollController.resolveDirection(ScrollDirection.DOWN, false))
    }

    @Test
    fun smartScrollMath_scalesAndClampsIntervalDistanceDuration() {
        val normalInterval = SmartScrollController.computeIntervalMs(650L, 1.0f)
        val fastInterval = SmartScrollController.computeIntervalMs(650L, 2.0f)
        val clampedFastInterval = SmartScrollController.computeIntervalMs(650L, 10.0f)
        val clampedSlowInterval = SmartScrollController.computeIntervalMs(650L, 0.1f)

        assertEquals(650L, normalInterval)
        assertEquals(325L, fastInterval)
        assertEquals(SmartScrollController.MIN_INTERVAL_MS, clampedFastInterval)
        assertEquals(SmartScrollController.MAX_INTERVAL_MS, clampedSlowInterval)

        val normalDist = SmartScrollController.computeDistanceFraction(0.36f, 1.0f)
        val fastDist = SmartScrollController.computeDistanceFraction(0.36f, 2.0f)
        assertEquals(0.36f, normalDist, 0.001f)
        assertTrue(fastDist > normalDist)

        val normalDur = SmartScrollController.computeDurationMs(280L, 1.0f)
        val fastDur = SmartScrollController.computeDurationMs(280L, 2.0f)
        assertEquals(280L, normalDur)
        assertTrue(fastDur < normalDur)

        assertFalse(SmartScrollController.shouldScrollForDelta(0.02f, 0.04f))
        assertTrue(SmartScrollController.shouldScrollForDelta(-0.05f, 0.04f))
    }

    @Test
    fun smartScrollController_stopsOnHandLost() = runTest {
        val scope = TestScope(testScheduler)
        val controller = SmartScrollController(scope)
        controller.updateConfig(SmartScrollConfig(enabled = true, speedMultiplier = 1.0f))

        controller.start(ScrollDirection.DOWN) { _, _, _ ->
            com.aeroflow.core.util.AeroResult.Success(Unit)
        }
        assertTrue(controller.state.value.active)

        controller.onHandLost()
        assertFalse(controller.state.value.active)
    }

    @Test
    fun handsFreePresets_containExpectedTrackingModesAndMappings() {
        val presets = HandsFreePresets.allPresets(updatedAtMs = 1234L)
        assertEquals(3, presets.size)

        val cooking = HandsFreePresets.findById(HandsFreePresets.PRESET_COOKING_ID)
        assertNotNull(cooking)
        assertEquals(com.aeroflow.core.model.TrackingMode.HEAD, cooking!!.preferredTrackingMode)
        assertTrue(cooking.mappings.any { it.gesture == GestureIdentifier.BuiltIn(BuiltInGesture.HEAD_NOD_DOWN) && it.action.actionType == ActionType.SCROLL_DOWN })
        assertTrue(cooking.mappings.any { it.gesture == GestureIdentifier.BuiltIn(BuiltInGesture.HEAD_SHAKE_LEFT) && it.action.actionType == ActionType.BACK })
        assertTrue(cooking.mappings.any { it.gesture == GestureIdentifier.BuiltIn(BuiltInGesture.WINK_RIGHT) && it.action.actionType == ActionType.MEDIA_PLAY_PAUSE })

        val reading = HandsFreePresets.findById(HandsFreePresets.PRESET_READING_ID)
        assertNotNull(reading)
        assertEquals(com.aeroflow.core.model.TrackingMode.FACE_EXPRESSION, reading!!.preferredTrackingMode)
        assertTrue(reading.mappings.any { it.gesture == GestureIdentifier.BuiltIn(BuiltInGesture.WINK_RIGHT) && it.action.actionType == ActionType.PAGE_SCROLL })
        assertTrue(reading.mappings.any { it.gesture == GestureIdentifier.BuiltIn(BuiltInGesture.LONG_BLINK) && it.action.actionType == ActionType.MEDIA_PLAY_PAUSE })
        assertTrue(reading.mappings.any { it.gesture == GestureIdentifier.BuiltIn(BuiltInGesture.EYEBROW_RAISE) && it.action.actionType == ActionType.QUICK_SETTINGS })

        val workout = HandsFreePresets.findById(HandsFreePresets.PRESET_WORKOUT_ID)
        assertNotNull(workout)
        assertEquals(com.aeroflow.core.model.TrackingMode.POSE, workout!!.preferredTrackingMode)
        assertTrue(workout.mappings.any { it.gesture == GestureIdentifier.BuiltIn(BuiltInGesture.ARM_RAISE_RIGHT) && it.action.actionType == ActionType.MEDIA_NEXT })
        assertTrue(workout.mappings.any { it.gesture == GestureIdentifier.BuiltIn(BuiltInGesture.POSTURE_ABSENT) && it.action.actionType == ActionType.MEDIA_PLAY_PAUSE })

        // Verify unique IDs across all preset mappings
        val allMappingIds = presets.flatMap { it.mappings }.map { it.id }
        assertEquals(allMappingIds.size, allMappingIds.toSet().size)
    }

    @Test
    fun handsFreePresets_contextAwareSmartScrollTuning() {
        val cookingCfg = HandsFreePresets.smartScrollConfigForProfile(HandsFreePresets.cookingEatingProfile())
        val readingCfg = HandsFreePresets.smartScrollConfigForProfile(HandsFreePresets.readingProfile())
        val workoutCfg = HandsFreePresets.smartScrollConfigForProfile(HandsFreePresets.workoutProfile())
        val defaultCfg = HandsFreePresets.smartScrollConfigForProfile(null)

        assertTrue(cookingCfg.enabled)
        assertFalse(cookingCfg.autoReelsSwipeMode)
        assertTrue(readingCfg.enabled)
        assertTrue(readingCfg.speedMultiplier < cookingCfg.speedMultiplier)
        assertFalse(workoutCfg.enabled)
        assertTrue(defaultCfg.enabled)
    }
}
