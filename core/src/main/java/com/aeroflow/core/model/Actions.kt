package com.aeroflow.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ActionCategory {
    NAVIGATION,
    SCROLLING,
    INTERACTION,
    MEDIA_SYSTEM,
    NONE
}

/**
 * All system, scrolling, interaction, and media actions AeroFlow can dispatch.
 */
@Serializable
enum class ActionType(
    val displayName: String,
    val category: ActionCategory
) {
    // Navigation
    BACK("Back", ActionCategory.NAVIGATION),
    HOME("Home", ActionCategory.NAVIGATION),
    RECENTS("Recents", ActionCategory.NAVIGATION),
    NOTIFICATIONS("Notifications", ActionCategory.NAVIGATION),
    QUICK_SETTINGS("Quick Settings", ActionCategory.NAVIGATION),
    SCREENSHOT("Screenshot", ActionCategory.NAVIGATION),

    // Scrolling
    SCROLL_UP("Scroll Up", ActionCategory.SCROLLING),
    SCROLL_DOWN("Scroll Down", ActionCategory.SCROLLING),
    SCROLL_LEFT("Scroll Left", ActionCategory.SCROLLING),
    SCROLL_RIGHT("Scroll Right", ActionCategory.SCROLLING),
    CONTINUOUS_SCROLL("Continuous Scroll", ActionCategory.SCROLLING),
    SMOOTH_SCROLL("Smooth Scroll", ActionCategory.SCROLLING),
    PAGE_SCROLL("Page Scroll", ActionCategory.SCROLLING),
    REELS_SHORTS_SWIPE_NEXT("Next Reel / Short", ActionCategory.SCROLLING),
    REELS_SHORTS_SWIPE_PREV("Previous Reel / Short", ActionCategory.SCROLLING),

    // Interaction
    SINGLE_TAP("Single Tap", ActionCategory.INTERACTION),
    DOUBLE_TAP("Double Tap", ActionCategory.INTERACTION),
    LONG_PRESS("Long Press", ActionCategory.INTERACTION),
    SWIPE("Swipe", ActionCategory.INTERACTION),
    DRAG("Drag", ActionCategory.INTERACTION),
    RELEASE("Release", ActionCategory.INTERACTION),
    AIR_MOUSE_MOVE("Air Mouse Move", ActionCategory.INTERACTION),
    PINCH_CLICK("Pinch Click", ActionCategory.INTERACTION),
    OPEN_RING_LAUNCHER("Open Ring Launcher", ActionCategory.INTERACTION),
    OPEN_QUICK_TOOLS("Open Quick Tools", ActionCategory.INTERACTION),
    TOGGLE_AIR_MOUSE("Toggle Air Mouse", ActionCategory.INTERACTION),
    SLEEP_GUARD_RESUME("Resume from Auto-Pause", ActionCategory.INTERACTION),

    // Media & System
    MEDIA_PLAY_PAUSE("Play / Pause", ActionCategory.MEDIA_SYSTEM),
    MEDIA_NEXT("Next Track", ActionCategory.MEDIA_SYSTEM),
    MEDIA_PREV("Previous Track", ActionCategory.MEDIA_SYSTEM),
    MEDIA_SEEK_FORWARD("Seek Forward", ActionCategory.MEDIA_SYSTEM),
    MEDIA_SEEK_BACKWARD("Seek Backward", ActionCategory.MEDIA_SYSTEM),
    VOLUME_UP("Volume Up", ActionCategory.MEDIA_SYSTEM),
    VOLUME_DOWN("Volume Down", ActionCategory.MEDIA_SYSTEM),
    VOLUME_MUTE("Mute / Unmute", ActionCategory.MEDIA_SYSTEM),
    BRIGHTNESS_UP("Brightness Up", ActionCategory.MEDIA_SYSTEM),
    BRIGHTNESS_DOWN("Brightness Down", ActionCategory.MEDIA_SYSTEM),

    // No-op
    NONE("None", ActionCategory.NONE)
}

/**
 * Tuning parameters attached to an action dispatched by a gesture mapping.
 */
@Serializable
data class ActionConfig(
    val actionType: ActionType,
    val intensity: Float = 1.0f,
    val durationMs: Long = 220L,
    val xNormalized: Float? = null,
    val yNormalized: Float? = null,
    val repeatWhileHeld: Boolean = false,
    val hapticFeedback: Boolean = true,
    val extras: Map<String, String> = emptyMap()
)

/**
 * Binds a recognized gesture to an action with per-mapping sensitivity and cooldown controls.
 */
@Serializable
data class GestureMapping(
    val id: String,
    val gesture: GestureIdentifier,
    val action: ActionConfig,
    val enabled: Boolean = true,
    val sensitivity: Float = 1.0f,
    val minConfidence: Float = 0.72f,
    val cooldownMs: Long = 450L,
    val profileId: String = "default"
)
