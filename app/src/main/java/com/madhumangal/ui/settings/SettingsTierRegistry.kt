package com.madhumangal.ui.settings

import com.madhumangal.data.SettingsMode

enum class SettingTier(val rank: Int) {
    SMART(0),
    ADVANCED(1),
    DEVELOPER(2)
}

enum class SettingsSectionKey {
    // Smart (Essential daily toggles)
    APP_AND_BOT_LANGUAGE,
    AUTO_SPEAK_AND_TTS,
    BACKGROUND_BOT_LISTENING,
    THEME_AND_HOME_ESSENTIALS,
    ASSISTANT_AND_BUBBLE_TOGGLES,
    BASIC_PERMISSIONS,
    AUTO_DELETE_AUDIO,

    // Advanced (Power-user controls)
    TTS_VOICE_AND_PLAYBACK_ADVANCED,
    THEME_AND_ORB_CUSTOMIZATION,
    SCREEN_CAPTURE_DEFAULTS,
    PC_PAIRING_AND_QR,
    WAKE_NAME_AND_ALIASES,
    LLM_ROUTING_AND_ENDPOINTS,
    STT_AND_VOICE_MODELS,
    PLUGINS_AND_LAN_OUTBOX,
    IDEAS_AUTOMATION,
    PRIVACY_TELEMETRY_AND_DATASET,
    AUDIO_VAD_AND_STORAGE,
    TABS_AND_CALENDAR,
    BACKUP_EXPORT_IMPORT,
    SUPPORT_LINKS,

    // Developer (Experimental & diagnostic controls)
    CAPTURE_OVERLAY_TUNER,
    LIVE_DEBUG_INFO,
    BUILD_METADATA_DIAGNOSTICS,
    EXPERIMENTAL_STT_BEEP_MUTE,
    TIER_VISIBILITY_CONTROLS
}

data class SettingsSectionDescriptor(
    val key: SettingsSectionKey,
    val hubId: SettingsHubId,
    val minTier: SettingTier,
    val title: String
)

/**
 * Pure Kotlin registry mapping every settings section to a single canonical hub and minimum tier.
 * Guarantees strict progressive disclosure across SMART, ADVANCED, and DEVELOPER modes
 * with zero duplicate section keys in any tier view.
 */
object SettingsTierRegistry {

    val allSections: List<SettingsSectionDescriptor> = listOf(
        // SMART
        SettingsSectionDescriptor(
            key = SettingsSectionKey.APP_AND_BOT_LANGUAGE,
            hubId = SettingsHubId.LANGUAGE_VOICE,
            minTier = SettingTier.SMART,
            title = "App & Bot Language"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.AUTO_SPEAK_AND_TTS,
            hubId = SettingsHubId.LANGUAGE_VOICE,
            minTier = SettingTier.SMART,
            title = "Auto-Speak & Voice Speed"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.BACKGROUND_BOT_LISTENING,
            hubId = SettingsHubId.LANGUAGE_VOICE,
            minTier = SettingTier.SMART,
            title = "Background Bot Listening"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.THEME_AND_HOME_ESSENTIALS,
            hubId = SettingsHubId.LANGUAGE_VOICE,
            minTier = SettingTier.SMART,
            title = "Theme & Home Screen"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.ASSISTANT_AND_BUBBLE_TOGGLES,
            hubId = SettingsHubId.ASSISTANT_SCAN,
            minTier = SettingTier.SMART,
            title = "Assistant & Floating Bubble"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.BASIC_PERMISSIONS,
            hubId = SettingsHubId.PRIVACY_PERMISSIONS,
            minTier = SettingTier.SMART,
            title = "Basic Permissions"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.AUTO_DELETE_AUDIO,
            hubId = SettingsHubId.PRIVACY_PERMISSIONS,
            minTier = SettingTier.SMART,
            title = "Auto-Delete Audio"
        ),

        // ADVANCED
        SettingsSectionDescriptor(
            key = SettingsSectionKey.TTS_VOICE_AND_PLAYBACK_ADVANCED,
            hubId = SettingsHubId.LANGUAGE_VOICE,
            minTier = SettingTier.ADVANCED,
            title = "TTS Voice Picker & Web Search"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.THEME_AND_ORB_CUSTOMIZATION,
            hubId = SettingsHubId.LANGUAGE_VOICE,
            minTier = SettingTier.ADVANCED,
            title = "Theme, Typography & Orb Layout"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.SCREEN_CAPTURE_DEFAULTS,
            hubId = SettingsHubId.ASSISTANT_SCAN,
            minTier = SettingTier.ADVANCED,
            title = "Screen Capture Mode Defaults"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.PC_PAIRING_AND_QR,
            hubId = SettingsHubId.ASSISTANT_SCAN,
            minTier = SettingTier.ADVANCED,
            title = "Zero-Firewall PC Pairing"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.WAKE_NAME_AND_ALIASES,
            hubId = SettingsHubId.ASSISTANT_SCAN,
            minTier = SettingTier.ADVANCED,
            title = "Wake Name & Aliases"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.LLM_ROUTING_AND_ENDPOINTS,
            hubId = SettingsHubId.AI_SPEECH,
            minTier = SettingTier.ADVANCED,
            title = "STT/LLM Routing & Endpoints"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.STT_AND_VOICE_MODELS,
            hubId = SettingsHubId.AI_SPEECH,
            minTier = SettingTier.ADVANCED,
            title = "Offline STT & Voice Studio"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.PLUGINS_AND_LAN_OUTBOX,
            hubId = SettingsHubId.PLUGINS_AUTOMATION,
            minTier = SettingTier.ADVANCED,
            title = "Plugins & LAN Outbox"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.IDEAS_AUTOMATION,
            hubId = SettingsHubId.PLUGINS_AUTOMATION,
            minTier = SettingTier.ADVANCED,
            title = "Ideas & Autopilot"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.PRIVACY_TELEMETRY_AND_DATASET,
            hubId = SettingsHubId.PRIVACY_PERMISSIONS,
            minTier = SettingTier.ADVANCED,
            title = "Telemetry & Correction Dataset"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.AUDIO_VAD_AND_STORAGE,
            hubId = SettingsHubId.ADVANCED_ABOUT,
            minTier = SettingTier.ADVANCED,
            title = "Audio, VAD & Storage"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.TABS_AND_CALENDAR,
            hubId = SettingsHubId.ADVANCED_ABOUT,
            minTier = SettingTier.ADVANCED,
            title = "Tabs, Logs & Calendar Target"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.BACKUP_EXPORT_IMPORT,
            hubId = SettingsHubId.ADVANCED_ABOUT,
            minTier = SettingTier.ADVANCED,
            title = "Backup, Export & Import"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.SUPPORT_LINKS,
            hubId = SettingsHubId.ADVANCED_ABOUT,
            minTier = SettingTier.ADVANCED,
            title = "Support & Community"
        ),

        // DEVELOPER
        SettingsSectionDescriptor(
            key = SettingsSectionKey.CAPTURE_OVERLAY_TUNER,
            hubId = SettingsHubId.ASSISTANT_SCAN,
            minTier = SettingTier.DEVELOPER,
            title = "Capture Overlay Color & Opacity Tuner"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.BUILD_METADATA_DIAGNOSTICS,
            hubId = SettingsHubId.ADVANCED_ABOUT,
            minTier = SettingTier.DEVELOPER,
            title = "Build Metadata & Diagnostics"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.LIVE_DEBUG_INFO,
            hubId = SettingsHubId.ADVANCED_ABOUT,
            minTier = SettingTier.DEVELOPER,
            title = "Live Debug Info & Probes"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.EXPERIMENTAL_STT_BEEP_MUTE,
            hubId = SettingsHubId.ADVANCED_ABOUT,
            minTier = SettingTier.DEVELOPER,
            title = "Experimental STT Beep Mute"
        ),
        SettingsSectionDescriptor(
            key = SettingsSectionKey.TIER_VISIBILITY_CONTROLS,
            hubId = SettingsHubId.ADVANCED_ABOUT,
            minTier = SettingTier.DEVELOPER,
            title = "Tier Visibility & Onboarding Reset"
        )
    )

    fun tierForMode(mode: SettingsMode): SettingTier = when (mode) {
        SettingsMode.SMART -> SettingTier.SMART
        SettingsMode.ADVANCED -> SettingTier.ADVANCED
        SettingsMode.DEVELOPER -> SettingTier.DEVELOPER
    }

    fun isSectionVisible(key: SettingsSectionKey, mode: SettingsMode): Boolean {
        val descriptor = allSections.firstOrNull { it.key == key } ?: return false
        return tierForMode(mode).rank >= descriptor.minTier.rank
    }

    fun sectionsForMode(mode: SettingsMode): List<SettingsSectionDescriptor> {
        val maxRank = tierForMode(mode).rank
        return allSections.filter { it.minTier.rank <= maxRank }
    }

    fun sectionsForHub(hubId: SettingsHubId, mode: SettingsMode): List<SettingsSectionDescriptor> =
        sectionsForMode(mode).filter { it.hubId == hubId }

    fun hubsForMode(mode: SettingsMode): List<SettingsHubId> {
        val visibleHubs = sectionsForMode(mode).map { it.hubId }.toSet()
        return SettingsHubId.entries.filter { it in visibleHubs }
    }

    fun duplicateKeysForMode(mode: SettingsMode): List<SettingsSectionKey> =
        sectionsForMode(mode)
            .groupingBy { it.key }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .toList()
}
