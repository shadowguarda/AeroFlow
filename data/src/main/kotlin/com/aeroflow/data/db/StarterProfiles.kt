package com.aeroflow.data.db

import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.util.AeroFlowConstants

/**
 * Editable starter templates seeded into Room on first launch.
 */
object StarterProfiles {

    fun createAll(nowMs: Long = System.currentTimeMillis()): List<AppProfile> = listOf(
        globalDefault(nowMs),
        instagram(nowMs),
        youtube(nowMs),
        browser(nowMs),
        gallery(nowMs)
    )

    fun globalDefault(nowMs: Long = System.currentTimeMillis()): AppProfile = AppProfile(
        id = AeroFlowConstants.DEFAULT_PROFILE_ID,
        name = "Global Default",
        targetPackages = emptyList(),
        isDefault = true,
        enabled = true,
        smartScrollEnabled = true,
        airMouseEnabled = false,
        mappings = listOf(
            mapping(
                id = "def_open_palm",
                gesture = BuiltInGesture.OPEN_PALM,
                action = ActionType.MEDIA_PLAY_PAUSE,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            ),
            mapping(
                id = "def_fist",
                gesture = BuiltInGesture.CLOSED_FIST,
                action = ActionType.BACK,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            ),
            mapping(
                id = "def_swipe_up",
                gesture = BuiltInGesture.SWIPE_UP,
                action = ActionType.SCROLL_DOWN,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            ),
            mapping(
                id = "def_swipe_down",
                gesture = BuiltInGesture.SWIPE_DOWN,
                action = ActionType.SCROLL_UP,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            ),
            mapping(
                id = "def_swipe_left",
                gesture = BuiltInGesture.SWIPE_LEFT,
                action = ActionType.SCROLL_RIGHT,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            ),
            mapping(
                id = "def_swipe_right",
                gesture = BuiltInGesture.SWIPE_RIGHT,
                action = ActionType.SCROLL_LEFT,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            ),
            mapping(
                id = "def_pinch",
                gesture = BuiltInGesture.PINCH,
                action = ActionType.SINGLE_TAP,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            ),
            mapping(
                id = "def_peace",
                gesture = BuiltInGesture.TWO_FINGERS_UP,
                action = ActionType.HOME,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            ),
            mapping(
                id = "def_thumb_up",
                gesture = BuiltInGesture.THUMB_UP,
                action = ActionType.VOLUME_UP,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            ),
            mapping(
                id = "def_thumb_down",
                gesture = BuiltInGesture.THUMB_DOWN,
                action = ActionType.VOLUME_DOWN,
                profileId = AeroFlowConstants.DEFAULT_PROFILE_ID
            )
        ),
        updatedAtMs = nowMs
    )

    fun instagram(nowMs: Long = System.currentTimeMillis()): AppProfile = AppProfile(
        id = AeroFlowConstants.INSTAGRAM_PROFILE_ID,
        name = "Instagram",
        targetPackages = listOf(AeroFlowConstants.PKG_INSTAGRAM),
        isDefault = false,
        enabled = true,
        smartScrollEnabled = true,
        airMouseEnabled = false,
        mappings = listOf(
            mapping(
                id = "ig_palm_pause",
                gesture = BuiltInGesture.OPEN_PALM,
                action = ActionType.MEDIA_PLAY_PAUSE,
                profileId = AeroFlowConstants.INSTAGRAM_PROFILE_ID
            ),
            mapping(
                id = "ig_swipe_up_next",
                gesture = BuiltInGesture.SWIPE_UP,
                action = ActionType.REELS_SHORTS_SWIPE_NEXT,
                profileId = AeroFlowConstants.INSTAGRAM_PROFILE_ID
            ),
            mapping(
                id = "ig_flick_up_next",
                gesture = BuiltInGesture.AIR_FLICK_UP,
                action = ActionType.REELS_SHORTS_SWIPE_NEXT,
                profileId = AeroFlowConstants.INSTAGRAM_PROFILE_ID
            ),
            mapping(
                id = "ig_swipe_down_prev",
                gesture = BuiltInGesture.SWIPE_DOWN,
                action = ActionType.REELS_SHORTS_SWIPE_PREV,
                profileId = AeroFlowConstants.INSTAGRAM_PROFILE_ID
            ),
            mapping(
                id = "ig_flick_down_prev",
                gesture = BuiltInGesture.AIR_FLICK_DOWN,
                action = ActionType.REELS_SHORTS_SWIPE_PREV,
                profileId = AeroFlowConstants.INSTAGRAM_PROFILE_ID
            ),
            mapping(
                id = "ig_fist_back",
                gesture = BuiltInGesture.CLOSED_FIST,
                action = ActionType.BACK,
                profileId = AeroFlowConstants.INSTAGRAM_PROFILE_ID
            )
        ),
        updatedAtMs = nowMs
    )

    fun youtube(nowMs: Long = System.currentTimeMillis()): AppProfile = AppProfile(
        id = AeroFlowConstants.YOUTUBE_PROFILE_ID,
        name = "YouTube",
        targetPackages = listOf(AeroFlowConstants.PKG_YOUTUBE),
        isDefault = false,
        enabled = true,
        smartScrollEnabled = true,
        airMouseEnabled = false,
        mappings = listOf(
            mapping(
                id = "yt_swipe_up_next",
                gesture = BuiltInGesture.SWIPE_UP,
                action = ActionType.REELS_SHORTS_SWIPE_NEXT,
                profileId = AeroFlowConstants.YOUTUBE_PROFILE_ID
            ),
            mapping(
                id = "yt_swipe_down_prev",
                gesture = BuiltInGesture.SWIPE_DOWN,
                action = ActionType.REELS_SHORTS_SWIPE_PREV,
                profileId = AeroFlowConstants.YOUTUBE_PROFILE_ID
            ),
            mapping(
                id = "yt_pinch_play_pause",
                gesture = BuiltInGesture.PINCH,
                action = ActionType.MEDIA_PLAY_PAUSE,
                profileId = AeroFlowConstants.YOUTUBE_PROFILE_ID
            ),
            mapping(
                id = "yt_swipe_left_seek",
                gesture = BuiltInGesture.SWIPE_LEFT,
                action = ActionType.MEDIA_PREV,
                profileId = AeroFlowConstants.YOUTUBE_PROFILE_ID
            ),
            mapping(
                id = "yt_swipe_right_seek",
                gesture = BuiltInGesture.SWIPE_RIGHT,
                action = ActionType.MEDIA_NEXT,
                profileId = AeroFlowConstants.YOUTUBE_PROFILE_ID
            ),
            mapping(
                id = "yt_palm_pause",
                gesture = BuiltInGesture.OPEN_PALM,
                action = ActionType.MEDIA_PLAY_PAUSE,
                profileId = AeroFlowConstants.YOUTUBE_PROFILE_ID
            )
        ),
        updatedAtMs = nowMs
    )

    fun browser(nowMs: Long = System.currentTimeMillis()): AppProfile = AppProfile(
        id = AeroFlowConstants.BROWSER_PROFILE_ID,
        name = "Browser",
        targetPackages = AeroFlowConstants.BROWSER_PACKAGES,
        isDefault = false,
        enabled = true,
        smartScrollEnabled = true,
        airMouseEnabled = true,
        mappings = listOf(
            mapping(
                id = "br_swipe_up_scroll",
                gesture = BuiltInGesture.SWIPE_UP,
                action = ActionType.SCROLL_DOWN,
                profileId = AeroFlowConstants.BROWSER_PROFILE_ID
            ),
            mapping(
                id = "br_swipe_down_scroll",
                gesture = BuiltInGesture.SWIPE_DOWN,
                action = ActionType.SCROLL_UP,
                profileId = AeroFlowConstants.BROWSER_PROFILE_ID
            ),
            mapping(
                id = "br_pinch_click",
                gesture = BuiltInGesture.PINCH,
                action = ActionType.PINCH_CLICK,
                profileId = AeroFlowConstants.BROWSER_PROFILE_ID
            ),
            mapping(
                id = "br_fist_back",
                gesture = BuiltInGesture.CLOSED_FIST,
                action = ActionType.BACK,
                profileId = AeroFlowConstants.BROWSER_PROFILE_ID
            )
        ),
        updatedAtMs = nowMs
    )

    fun gallery(nowMs: Long = System.currentTimeMillis()): AppProfile = AppProfile(
        id = AeroFlowConstants.GALLERY_PROFILE_ID,
        name = "Gallery",
        targetPackages = AeroFlowConstants.GALLERY_PACKAGES,
        isDefault = false,
        enabled = true,
        smartScrollEnabled = false,
        airMouseEnabled = false,
        mappings = listOf(
            mapping(
                id = "gl_swipe_left_next",
                gesture = BuiltInGesture.SWIPE_LEFT,
                action = ActionType.SCROLL_RIGHT,
                profileId = AeroFlowConstants.GALLERY_PROFILE_ID
            ),
            mapping(
                id = "gl_swipe_right_prev",
                gesture = BuiltInGesture.SWIPE_RIGHT,
                action = ActionType.SCROLL_LEFT,
                profileId = AeroFlowConstants.GALLERY_PROFILE_ID
            ),
            mapping(
                id = "gl_pinch_zoom",
                gesture = BuiltInGesture.PINCH,
                action = ActionType.DOUBLE_TAP,
                profileId = AeroFlowConstants.GALLERY_PROFILE_ID
            ),
            mapping(
                id = "gl_fist_back",
                gesture = BuiltInGesture.CLOSED_FIST,
                action = ActionType.BACK,
                profileId = AeroFlowConstants.GALLERY_PROFILE_ID
            )
        ),
        updatedAtMs = nowMs
    )

    private fun mapping(
        id: String,
        gesture: BuiltInGesture,
        action: ActionType,
        profileId: String,
        cooldownMs: Long = AeroFlowConstants.DEFAULT_COOLDOWN_MS
    ): GestureMapping = GestureMapping(
        id = id,
        gesture = GestureIdentifier.BuiltIn(gesture),
        action = ActionConfig(actionType = action),
        enabled = true,
        sensitivity = 1.0f,
        minConfidence = AeroFlowConstants.DEFAULT_MIN_CONFIDENCE,
        cooldownMs = cooldownMs,
        profileId = profileId
    )
}
