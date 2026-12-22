package com.aeroflow.core

import com.aeroflow.core.model.ActionCategory
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.GestureCategory
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.core.model.NormalizedLandmark3D
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.util.AeroEvent
import com.aeroflow.core.util.AeroFlowConstants
import com.aeroflow.core.util.AeroResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreContractsTest {

    @Test
    fun performancePresetsMatchSpec() {
        assertEquals(320, PerformancePreset.BATTERY_SAVER.targetWidth)
        assertEquals(240, PerformancePreset.BATTERY_SAVER.targetHeight)
        assertEquals(1, PerformancePreset.BATTERY_SAVER.maxHands)

        assertEquals(480, PerformancePreset.BALANCED.targetWidth)
        assertEquals(360, PerformancePreset.BALANCED.targetHeight)
        assertEquals(1, PerformancePreset.BALANCED.maxHands)

        assertEquals(640, PerformancePreset.PERFORMANCE.targetWidth)
        assertEquals(480, PerformancePreset.PERFORMANCE.targetHeight)
        assertEquals(2, PerformancePreset.PERFORMANCE.maxHands)
    }

    @Test
    fun handFrameValidationChecksLandmarkCount() {
        val validLandmarks = List(HandLandmarkIndex.LANDMARK_COUNT) {
            NormalizedLandmark3D(x = it * 0.01f, y = it * 0.02f)
        }
        assertTrue(HandFrame(landmarks = validLandmarks, timestampMs = 1L).isValid)
        assertFalse(HandFrame(landmarks = validLandmarks.drop(1), timestampMs = 1L).isValid)
    }

    @Test
    fun builtInGesturesContainAllCategoriesAndExperimentalFlags() {
        val categories = BuiltInGesture.entries.map { it.category }.toSet()
        assertTrue(GestureCategory.STATIC_POSE in categories)
        assertTrue(GestureCategory.DYNAMIC_MOTION in categories)
        assertTrue(GestureCategory.ADVANCED in categories)
        assertTrue(BuiltInGesture.AIR_SNAP.experimental)
        assertTrue(BuiltInGesture.TWO_HAND_ZOOM_IN.experimental)
        assertFalse(BuiltInGesture.OPEN_PALM.experimental)
    }

    @Test
    fun gestureIdentifierSerializesRoundTrip() {
        val json = Json { ignoreUnknownKeys = true }
        val builtIn: GestureIdentifier = GestureIdentifier.BuiltIn(BuiltInGesture.PINCH)
        val custom: GestureIdentifier = GestureIdentifier.Custom("g1", "WaveHello")

        val decodedBuiltIn = json.decodeFromString<GestureIdentifier>(json.encodeToString(builtIn))
        val decodedCustom = json.decodeFromString<GestureIdentifier>(json.encodeToString(custom))

        assertEquals(builtIn, decodedBuiltIn)
        assertEquals(custom, decodedCustom)
        assertEquals("builtin:PINCH", builtIn.storageKey)
        assertEquals("custom:g1", custom.storageKey)
    }

    @Test
    fun actionTypesCoverRequiredCategories() {
        val categories = ActionType.entries.map { it.category }.toSet()
        assertTrue(ActionCategory.NAVIGATION in categories)
        assertTrue(ActionCategory.SCROLLING in categories)
        assertTrue(ActionCategory.INTERACTION in categories)
        assertTrue(ActionCategory.MEDIA_SYSTEM in categories)
        assertTrue(ActionCategory.NONE in categories)
    }

    @Test
    fun resultAndEventHelpersBehaveCorrectly() {
        val ok: AeroResult<Int> = AeroResult.Success(42)
        val err: AeroResult<Int> = AeroResult.Error("boom")
        assertTrue(ok.isSuccess)
        assertEquals(42, ok.getOrNull())
        assertTrue(err.isError)
        assertNull(err.getOrNull())

        val event = AeroEvent("hello")
        assertEquals("hello", event.getContentIfNotHandled())
        assertNull(event.getContentIfNotHandled())
        assertNotNull(event.peekContent())
        assertEquals("hand_landmarker.task", AeroFlowConstants.HAND_LANDMARKER_MODEL_ASSET)
        assertEquals("face_landmarker.task", AeroFlowConstants.FACE_LANDMARKER_MODEL_ASSET)
        assertEquals("pose_landmarker_lite.task", AeroFlowConstants.POSE_LANDMARKER_MODEL_ASSET)
    }

    @Test
    fun phase3MultiModalContractsBehaveCorrectly() {
        val categories = BuiltInGesture.entries.map { it.category }.toSet()
        assertTrue(GestureCategory.HEAD in categories)
        assertTrue(GestureCategory.FACE in categories)
        assertTrue(GestureCategory.POSE in categories)

        val headPose = com.aeroflow.core.model.HeadPoseState(
            yawDeg = 18f,
            pitchDeg = -5f,
            rollDeg = 4f,
            neutralYawDeg = 3f,
            neutralPitchDeg = 2f,
            neutralRollDeg = -1f,
            confidence = 0.9f
        )
        assertEquals(15f, headPose.relativeYawDeg, 0.001f)
        assertEquals(-7f, headPose.relativePitchDeg, 0.001f)
        assertEquals(5f, headPose.relativeRollDeg, 0.001f)

        assertEquals(5, com.aeroflow.core.model.TrackingMode.entries.size)
        assertTrue(BuiltInGesture.JAW_OPEN_HOLD.experimental)
        assertTrue(BuiltInGesture.SMILE_HOLD.experimental)
    }
}
