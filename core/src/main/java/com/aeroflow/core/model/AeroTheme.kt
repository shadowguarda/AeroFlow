package com.aeroflow.core.model

import kotlinx.serialization.Serializable

/**
 * Live-switchable flagship UI theme identifiers matching the 7 uploaded design systems
 * plus the existing AMOLED Liquid Glass default fallback.
 */
@Serializable
enum class AeroThemeId(
    val displayName: String,
    val tagline: String,
    val isDarkDefault: Boolean
) {
    AMOLED_GLASS("AMOLED Glass", "Pure black neon liquid glass", true),
    BOTANICAL_GLASS("Botanical Glass", "Sage mist & forest frosted panels", false),
    CYBER_TELEMETRY("Cyber Telemetry", "Wireframe HUD & corner reticles", true),
    OBSIDIAN_RAIL("Obsidian Rail", "Pure black left rail & slate mist", true),
    TACTILE_CLAY("Tactile Clay", "Matte sage & warm terracotta clay", false),
    SOLAR_MINIMAL("Solar Minimal", "Sand-cream, charcoal & sunset orb", false),
    FROSTED_BENTO("Frosted Bento", "Sunlit ivory bento & center pill", false),
    BAUHAUS_PAPER("Bauhaus Paper", "Off-white paper & ink hairlines", false)
}

/**
 * Sub-mode palette variants for [AeroThemeId.CYBER_TELEMETRY].
 */
@Serializable
enum class CyberTelemetryVariant(val displayName: String) {
    DARK_HOLO("Dark Holo"),
    WHITE_BLUEPRINT("White Blueprint"),
    COBALT_GRID("Cobalt Grid")
}

/**
 * Controls motion richness across transitions, springs, and pulsing indicators.
 */
@Serializable
enum class AnimationIntensity(val displayName: String, val scaleFactor: Float) {
    FULL("Full", 1.0f),
    BALANCED("Balanced", 0.65f),
    REDUCED("Reduced", 0.0f)
}

/**
 * Controls surface translucency / highlight richness vs budget-GPU performance.
 */
@Serializable
enum class GlassQuality(val displayName: String) {
    RICH("Rich"),
    PERFORMANCE("Performance")
}
