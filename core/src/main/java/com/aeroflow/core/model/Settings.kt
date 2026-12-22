package com.aeroflow.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    MIDNIGHT_OCEAN,
    CYBERPUNK_NEON,
    OBSIDIAN_ROSE,
    EMERALD_FOREST,
    SOLAR_DUSK
}

@Serializable
enum class AccentColor(val hex: Long, val displayName: String) {
    CYAN(0xFF00BCD4, "Aero Cyan"),
    INDIGO(0xFF5C6BC0, "Electric Indigo"),
    EMERALD(0xFF10B981, "Signal Emerald"),
    AMBER(0xFFF59E0B, "Warm Amber"),
    CORAL(0xFFF43F5E, "Coral Pulse")
}

@Serializable
enum class AppIconVariant(
    val displayName: String,
    val description: String,
    val aliasComponentSuffix: String
) {
    DEFAULT(
        displayName = "Cosmic Black Hole",
        description = "Pixel-art eclipse & black hole on pure AMOLED black",
        aliasComponentSuffix = ".IconDefault"
    ),
    AMOLED_DARK(
        displayName = "AMOLED Dark",
        description = "Minimal glowing white orbital ring & hand spark on #000000",
        aliasComponentSuffix = ".IconAmoledDark"
    ),
    NEON_GLASS(
        displayName = "Neon Glass",
        description = "Layered purple-to-cyan glassmorphic ring on deep obsidian",
        aliasComponentSuffix = ".IconNeonGlass"
    ),
    MINIMAL_MONO(
        displayName = "Minimal Mono",
        description = "High-contrast monochrome geometric glyph on slate charcoal",
        aliasComponentSuffix = ".IconMinimalMono"
    )
}

@Serializable
data class OverlayConfig(
    val enabled: Boolean = true,
    val showSkeleton: Boolean = false,
    val showCursor: Boolean = true,
    val showGestureLabel: Boolean = true,
    val showFpsBadge: Boolean = false,
    val opacity: Float = 0.85f,
    val cursorSizeDp: Float = 22f,
    val bubbleSizeDp: Float = 48f
)

@Serializable
data class SmartScrollConfig(
    val enabled: Boolean = true,
    val speedMultiplier: Float = 1.0f,
    val smoothingAlpha: Float = 0.25f,
    val deadZone: Float = 0.04f,
    val invertDirection: Boolean = false,
    val autoReelsSwipeMode: Boolean = true
)

@Serializable
data class AirMouseState(
    val active: Boolean = false,
    val cursorX: Float = 0.5f,
    val cursorY: Float = 0.5f,
    val isPinching: Boolean = false,
    val isDragging: Boolean = false,
    val dwellProgress: Float = 0f,
    val lastUpdatedMs: Long = 0L
)

/**
 * Per-app gesture profile allowing tailored mappings (e.g., Instagram Reels, YouTube Shorts, browser).
 */
@Serializable
data class AppProfile(
    val id: String,
    val name: String,
    val targetPackages: List<String> = emptyList(),
    val isDefault: Boolean = false,
    val enabled: Boolean = true,
    val smartScrollEnabled: Boolean = true,
    val airMouseEnabled: Boolean = false,
    val mappings: List<GestureMapping> = emptyList(),
    val updatedAtMs: Long = 0L,
    val preferredTrackingMode: TrackingMode? = null
)

/**
 * Global user settings persisted locally via DataStore.
 */
@Serializable
data class AppSettings(
    val masterEnabled: Boolean = false,
    val performancePreset: PerformancePreset = PerformancePreset.BALANCED,
    val useFrontCamera: Boolean = true,
    val mirrorCamera: Boolean = true,
    val globalSensitivity: Float = 1.0f,
    val globalCooldownMs: Long = 450L,
    val minConfidenceThreshold: Float = 0.72f,
    val enableExperimentalGestures: Boolean = false,
    val autoSwitchProfiles: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val airMouseEnabled: Boolean = false,
    val airMouseDwellClickMs: Long = 900L,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentColor: AccentColor = AccentColor.CYAN,
    val overlayConfig: OverlayConfig = OverlayConfig(),
    val smartScrollConfig: SmartScrollConfig = SmartScrollConfig(),
    val onboardingCompleted: Boolean = false,
    val activeProfileId: String = "default",
    val appIconVariant: AppIconVariant = AppIconVariant.DEFAULT,
    val hapticsEnabled: Boolean = true,
    val trackingMode: TrackingMode = TrackingMode.HAND,
    val faceBlendshapesEnabled: Boolean = false,
    val intentClutchMode: IntentClutchMode = IntentClutchMode.OFF,
    val thermalGuardEnabled: Boolean = true,
    val lowBatteryThresholdPct: Int = 15,
    val floatingMonitorEnabled: Boolean = false,
    val floatingMonitorOpacity: Float = 0.9f,
    val floatingMonitorSizeIndex: Int = 1,
    val pipAutoEnterEnabled: Boolean = true,
    val blinkMinRefractoryMs: Long = 220L,
    val liveMonitorOverlayConfig: OverlayLayerConfig = OverlayLayerConfig(),
    val cursorSkin: CursorSkin = CursorSkin.NEON_RING,
    val optionalBlurEnabled: Boolean = false,
    val sleepGuardEnabled: Boolean = false,
    val sleepEyesClosedTimeoutMs: Long = 6000L,
    val awayTimeoutMs: Long = 5000L,
    val autoHideCursorEnabled: Boolean = true,
    val autoHideCursorTimeoutMs: Long = 4000L,
    val excludedPackages: List<String> = emptyList(),
    val mediaSeekStepSeconds: Int = 10,
    val ringLauncherSlices: List<RingSliceAction> = defaultRingSlices(),
    val cursorTrailEnabled: Boolean = true,
    val cursorTrailHighDetail: Boolean = false,
    val cursorSizeDp: Float = 24f,
    val cursorColorHex: Long = 0xFF38BDF8L,
    val cursorOpacity: Float = 0.94f,
    val cursorSpeed: Float = 1.15f,
    val cursorSensitivity: Float = 1.0f,
    val cursorGlowEnabled: Boolean = true,
    val cursorClickAnimationEnabled: Boolean = true,
    val customCursorShape: CustomCursorShape = CustomCursorShape.POINTER,
    val uiThemeId: AeroThemeId = AeroThemeId.AMOLED_GLASS,
    val cyberTelemetryVariant: CyberTelemetryVariant = CyberTelemetryVariant.DARK_HOLO,
    val animationIntensity: AnimationIntensity = AnimationIntensity.FULL,
    val glassQuality: GlassQuality = GlassQuality.PERFORMANCE,
    val applyThemeToOverlay: Boolean = true,
    val themeAccentOverrideEnabled: Boolean = false
)

/**
 * Live runtime diagnostics surfaced in the Diagnostics screen and optional FPS overlay.
 */
@Serializable
data class DiagnosticMetrics(
    val cameraFps: Float = 0f,
    val inferenceTimeMs: Long = 0L,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val handsDetected: Int = 0,
    val lastGesture: String = "None",
    val lastGestureConfidence: Float = 0f,
    val lastAction: String = "None",
    val droppedFrames: Long = 0L,
    val activeProfileName: String = "Default",
    val activePackage: String = "",
    val thermalStatus: String = "NORMAL",
    val timestampMs: Long = 0L,
    val latencyP50Ms: Float = 0f,
    val latencyP95Ms: Float = 0f,
    val gpuDelegateActive: Boolean = false,
    val lowLightDetected: Boolean = false,
    val exposureCompensationActive: Boolean = false,
    val activeTrackingMode: TrackingMode = TrackingMode.HAND,
    val secondaryCadenceDivisor: Int = 1,
    val thermalState: ThermalGuardState = ThermalGuardState.NORMAL,
    val batteryPercent: Int = 100,
    val sessionUptimeMs: Long = 0L,
    val signalQualityScore: Float = 1f,
    val headCalibrated: Boolean = false
)
