package com.aeroflow.core.util

/**
 * Shared constants, well-known package names, asset filenames, and default tuning thresholds.
 */
object AeroFlowConstants {
    // Asset filenames
    const val HAND_LANDMARKER_MODEL_ASSET = "hand_landmarker.task"
    const val FACE_LANDMARKER_MODEL_ASSET = "face_landmarker.task"
    const val POSE_LANDMARKER_MODEL_ASSET = "pose_landmarker_lite.task"

    // Default recognition thresholds
    const val DEFAULT_MIN_CONFIDENCE = 0.72f
    const val DEFAULT_COOLDOWN_MS = 450L
    const val DEFAULT_STABILITY_FRAMES = 3
    const val DEFAULT_PINCH_THRESHOLD = 0.055f
    const val DEFAULT_SWIPE_VELOCITY_THRESHOLD = 0.35f
    const val DEFAULT_HOLD_STILL_MS = 650L
    const val DEFAULT_AIR_MOUSE_DWELL_MS = 900L
    const val DEFAULT_CUSTOM_GESTURE_THRESHOLD = 0.78f

    // Default profile IDs
    const val DEFAULT_PROFILE_ID = "default"
    const val INSTAGRAM_PROFILE_ID = "profile_instagram"
    const val YOUTUBE_PROFILE_ID = "profile_youtube"
    const val BROWSER_PROFILE_ID = "profile_browser"
    const val GALLERY_PROFILE_ID = "profile_gallery"

    // Well-known Android package names for auto-profile switching
    const val PKG_INSTAGRAM = "com.instagram.android"
    const val PKG_YOUTUBE = "com.google.android.youtube"
    const val PKG_TIKTOK = "com.zhiliaoapp.musically"

    // Common browsers
    val BROWSER_PACKAGES: List<String> = listOf(
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.brave.browser",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.sec.android.app.sbrowser",
        "com.kiwibrowser.browser"
    )

    // Common gallery & photo viewer apps
    val GALLERY_PACKAGES: List<String> = listOf(
        "com.google.android.apps.photos",
        "com.sec.android.gallery3d",
        "com.miui.gallery",
        "com.oneplus.gallery",
        "com.simplemobiletools.gallery.pro",
        "org.fossify.gallery"
    )

    // Notification channels & foreground service IDs
    const val SERVICE_NOTIFICATION_CHANNEL_ID = "aeroflow_gesture_service"
    const val SERVICE_NOTIFICATION_ID = 1001
}
