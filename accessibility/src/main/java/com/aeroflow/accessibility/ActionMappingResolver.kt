package com.aeroflow.accessibility

import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.model.SmartScrollConfig

/**
 * Pure Kotlin resolver for selecting the active [AppProfile] based on the foreground app package
 * and resolving a [GestureEvent] into an executable [ActionConfig] after confidence and cooldown checks.
 */
object ActionMappingResolver {

    /**
     * Selects the active profile for [foregroundPackage].
     *
     * Priority:
     * 1. If [autoSwitchEnabled] is true and [foregroundPackage] matches an enabled non-default profile.
     * 2. Enabled profile matching [manualActiveProfileId].
     * 3. Enabled default profile (`isDefault == true`).
     * 4. First enabled profile in [profiles], or null if none are enabled.
     */
    fun selectActiveProfile(
        foregroundPackage: String?,
        profiles: List<AppProfile>,
        autoSwitchEnabled: Boolean,
        manualActiveProfileId: String
    ): AppProfile? {
        if (profiles.isEmpty()) return null

        val normalizedPackage = foregroundPackage?.trim()?.takeIf { it.isNotEmpty() }
        if (autoSwitchEnabled && normalizedPackage != null) {
            val matchedOverride = profiles.firstOrNull { profile ->
                profile.enabled &&
                    !profile.isDefault &&
                    profile.targetPackages.any { it.trim().equals(normalizedPackage, ignoreCase = true) }
            }
            if (matchedOverride != null) return matchedOverride
        }

        val manualProfile = profiles.firstOrNull { it.enabled && it.id == manualActiveProfileId }
        if (manualProfile != null) return manualProfile

        val defaultProfile = profiles.firstOrNull { it.enabled && it.isDefault }
        if (defaultProfile != null) return defaultProfile

        return profiles.firstOrNull { it.enabled }
    }

    /**
     * Resolves a [GestureEvent] against [profile]'s enabled mappings, enforcing both per-mapping
     * and global minimum confidence and cooldown gates.
     */
    fun resolveMapping(
        event: GestureEvent,
        profile: AppProfile?,
        globalMinConfidence: Float,
        globalCooldownMs: Long,
        lastTriggeredMsByKey: Map<String, Long>
    ): GestureMapping? {
        if (profile == null || !profile.enabled) return null

        val mapping = profile.mappings.firstOrNull { candidate ->
            candidate.enabled && candidate.gesture.storageKey == event.identifier.storageKey
        } ?: return null

        val effectiveMinConfidence = maxOf(mapping.minConfidence, globalMinConfidence)
        if (event.confidence < effectiveMinConfidence) return null

        val lastTriggeredMs = lastTriggeredMsByKey[mapping.id] ?: lastTriggeredMsByKey[event.identifier.storageKey]
        val effectiveCooldownMs = maxOf(mapping.cooldownMs, globalCooldownMs)
        if (lastTriggeredMs != null && (event.timestampMs - lastTriggeredMs) < effectiveCooldownMs) {
            return null
        }

        return mapping
    }

    /**
     * Convenience helper that selects the active profile and resolves the final [ActionConfig],
     * falling back to the default profile if the matched override profile does not map the gesture.
     */
    fun resolveAction(
        event: GestureEvent,
        foregroundPackage: String?,
        profiles: List<AppProfile>,
        settings: AppSettings,
        lastTriggeredMsByKey: Map<String, Long> = emptyMap()
    ): ActionConfig? {
        val activeProfile = selectActiveProfile(
            foregroundPackage = foregroundPackage,
            profiles = profiles,
            autoSwitchEnabled = settings.autoSwitchProfiles,
            manualActiveProfileId = settings.activeProfileId
        ) ?: return null

        val matchedMapping = resolveMapping(
            event = event,
            profile = activeProfile,
            globalMinConfidence = settings.minConfidenceThreshold,
            globalCooldownMs = settings.globalCooldownMs,
            lastTriggeredMsByKey = lastTriggeredMsByKey
        )

        val fallbackMapping = if (matchedMapping == null && !activeProfile.isDefault) {
            val defaultProfile = profiles.firstOrNull { it.enabled && it.isDefault }
            resolveMapping(
                event = event,
                profile = defaultProfile,
                globalMinConfidence = settings.minConfidenceThreshold,
                globalCooldownMs = settings.globalCooldownMs,
                lastTriggeredMsByKey = lastTriggeredMsByKey
            )
        } else {
            null
        }

        val finalMapping = matchedMapping ?: fallbackMapping ?: return null
        if (finalMapping.action.actionType == ActionType.NONE) return null

        return applySmartScrollOverrides(finalMapping.action, activeProfile, settings.smartScrollConfig)
    }

    /**
     * Applies [SmartScrollConfig] tweaks such as invert direction when appropriate.
     */
    fun applySmartScrollOverrides(
        action: ActionConfig,
        profile: AppProfile,
        smartScrollConfig: SmartScrollConfig
    ): ActionConfig {
        if (!profile.smartScrollEnabled || !smartScrollConfig.enabled) return action
        if (!smartScrollConfig.invertDirection) return action

        val invertedType = when (action.actionType) {
            ActionType.SCROLL_UP -> ActionType.SCROLL_DOWN
            ActionType.SCROLL_DOWN -> ActionType.SCROLL_UP
            ActionType.SCROLL_LEFT -> ActionType.SCROLL_RIGHT
            ActionType.SCROLL_RIGHT -> ActionType.SCROLL_LEFT
            ActionType.REELS_SHORTS_SWIPE_NEXT -> ActionType.REELS_SHORTS_SWIPE_PREV
            ActionType.REELS_SHORTS_SWIPE_PREV -> ActionType.REELS_SHORTS_SWIPE_NEXT
            else -> action.actionType
        }
        return if (invertedType == action.actionType) action else action.copy(actionType = invertedType)
    }
}
