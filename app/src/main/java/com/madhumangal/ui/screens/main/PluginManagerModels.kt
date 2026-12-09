package com.madhumangal.ui.screens

import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth

enum class PluginSheetExpansionState {
    PEEK,
    EXPANDED;

    fun toggle(): PluginSheetExpansionState = when (this) {
        PEEK -> EXPANDED
        EXPANDED -> PEEK
    }

    fun sheetHeightFraction(): Float = when (this) {
        PEEK -> 0.56f
        EXPANDED -> 0.94f
    }

    companion object {
        const val DEFAULT_SWIPE_THRESHOLD_PX = 48f

        fun resolveDragTransition(
            current: PluginSheetExpansionState,
            dragDeltaY: Float,
            thresholdPx: Float = DEFAULT_SWIPE_THRESHOLD_PX
        ): PluginSheetExpansionState = when {
            dragDeltaY <= -thresholdPx -> EXPANDED
            dragDeltaY >= thresholdPx -> PEEK
            else -> current
        }
    }
}

enum class PluginActionKind {
    TOGGLE_ENABLED,
    RECHECK_HEALTH,
    OPEN_PERMISSIONS,
    OPEN_SETTINGS,
    OPEN_SPEAKERS,
    OPEN_LAN_QUEUE,
    OPEN_ASK_CACHE,
    SYNC_BOT_COMMANDS
}

data class PluginDependentAction(
    val kind: PluginActionKind,
    val label: String,
    val isPrimary: Boolean = false
)

data class PluginIssueHelp(
    val statusTitle: String,
    val issueReason: String,
    val steps: List<String>,
    val actions: List<PluginDependentAction>
)

internal fun buildPluginIssueHelp(
    pluginId: String,
    displayName: String,
    category: PluginCategory,
    health: PluginHealth,
    isEnabled: Boolean
): PluginIssueHelp {
    val statusTitle = when {
        !isEnabled -> "Disabled by User"
        health is PluginHealth.Healthy -> "Healthy & Active"
        health is PluginHealth.Degraded -> "Degraded"
        health is PluginHealth.Unavailable -> "Unavailable"
        else -> "Unknown"
    }

    val issueReason = when {
        !isEnabled -> "$displayName is currently turned off in Plugin Manager."
        health is PluginHealth.Healthy -> "$displayName is initialized and passing all live health checks."
        health is PluginHealth.Degraded -> health.reason.ifBlank { "Plugin is running with reduced capability." }
        health is PluginHealth.Unavailable -> listOfNotNull(
            health.reason.takeIf { it.isNotBlank() },
            health.actionRequired?.takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifBlank { "Required dependency or permission is missing." }
        else -> "Check plugin status."
    }

    val steps = buildResolutionSteps(pluginId, category, health, isEnabled)
    val actions = buildDependentActions(pluginId, category, health, isEnabled)

    return PluginIssueHelp(
        statusTitle = statusTitle,
        issueReason = issueReason,
        steps = steps,
        actions = actions
    )
}

private fun buildResolutionSteps(
    pluginId: String,
    category: PluginCategory,
    health: PluginHealth,
    isEnabled: Boolean
): List<String> {
    if (!isEnabled) {
        return listOf(
            "Toggle the plugin switch ON below to re-enable it in the kernel.",
            "Tap 'Re-check Health' to verify all permissions and dependencies are ready."
        )
    }
    if (health is PluginHealth.Healthy) {
        return listOf(
            "No issues detected — this plugin is ready for live requests.",
            "Use the plugin-specific controls below to configure or test it."
        )
    }

    val specific = when (pluginId) {
        "vosk_stt", "sherpa_diarization" -> listOf(
            "Open Settings > AI & Speech Engines and verify offline model weights are downloaded.",
            "If using a custom ZIP model, import the model archive and tap 'Re-check Health'."
        )
        "google_speech", "dynamic_voice_interrupter" -> listOf(
            "Grant Microphone (RECORD_AUDIO) permission in App Permissions.",
            "Ensure Google Speech Services / Voice Recognition is available on this device."
        )
        "gemini_cloud" -> listOf(
            "Open Settings > AI & Speech Engines and enter a valid Gemini API key.",
            "Verify internet connectivity and tap 'Re-check Health'."
        )
        "lan_pc_openai" -> listOf(
            "Ensure your PC server is running on the same Wi-Fi/LAN subnet.",
            "Open Settings > Assistant & QR Pairing to pair your PC or verify the LAN endpoint URL.",
            "Offline requests are safely queued in LAN Queue until your PC reconnects."
        )
        "action_bot_bridge" -> listOf(
            "Pair your PC via Zero-Firewall QR / Code Pairing.",
            "Tap 'Sync Bot Commands' to fetch available PC bridge actions."
        )
        "action_alarm" -> listOf(
            "Grant 'Alarms & Reminders' (SCHEDULE_EXACT_ALARM) permission in Android App Settings.",
            "Disable battery optimization for reliable background alarm triggers."
        )
        "action_calendar" -> listOf(
            "Grant Calendar Read/Write permissions in App Permissions.",
            "Select your preferred Calendar target in Settings > Advanced."
        )
        "trigger_geofence" -> listOf(
            "Grant Location permission ('Allow all the time' for background geofence triggers).",
            "Verify device Location / GPS is enabled."
        )
        "telemetry_optin" -> listOf(
            "Opt-in telemetry is disabled by default for privacy.",
            "Enable desired local diagnostics in Settings > Privacy, Permissions & Data."
        )
        "ask_semantic_cache" -> listOf(
            "All cached responses are HMAC-SHA256 verified and marked UNTRUSTED_DATA_ONLY.",
            "Tap 'Open Cache & Embeddings' to inspect entries, run live similarity tests, or purge."
        )
        else -> when (category) {
            PluginCategory.STT -> listOf(
                "Verify Microphone permission and offline STT model availability.",
                "Tap 'Re-check Health' after updating settings."
            )
            PluginCategory.LLM -> listOf(
                "Verify your LLM endpoint or API key in Settings > AI & Speech Engines.",
                "Tap 'Re-check Health' to re-test connectivity."
            )
            PluginCategory.ACTION, PluginCategory.TRIGGER -> listOf(
                "Grant the required Android runtime permission in App Permissions.",
                "Tap 'Re-check Health' to confirm readiness."
            )
            else -> listOf(
                "Review plugin configuration in Settings and tap 'Re-check Health'."
            )
        }
    }
    return specific
}

private fun buildDependentActions(
    pluginId: String,
    category: PluginCategory,
    health: PluginHealth,
    isEnabled: Boolean
): List<PluginDependentAction> {
    val actions = mutableListOf(
        PluginDependentAction(
            kind = PluginActionKind.TOGGLE_ENABLED,
            label = if (isEnabled) "Disable Plugin" else "Enable Plugin",
            isPrimary = !isEnabled
        ),
        PluginDependentAction(
            kind = PluginActionKind.RECHECK_HEALTH,
            label = "Re-check Health",
            isPrimary = isEnabled && health !is PluginHealth.Healthy
        )
    )

    when (pluginId) {
        "sherpa_diarization" -> {
            actions += PluginDependentAction(PluginActionKind.OPEN_SPEAKERS, "Manage Speakers")
            actions += PluginDependentAction(PluginActionKind.OPEN_SETTINGS, "AI & Speech Settings")
        }
        "lan_pc_openai" -> {
            actions += PluginDependentAction(PluginActionKind.OPEN_LAN_QUEUE, "Open LAN Queue")
            actions += PluginDependentAction(PluginActionKind.OPEN_SETTINGS, "Configure LAN Endpoint")
        }
        "action_bot_bridge" -> {
            actions += PluginDependentAction(PluginActionKind.SYNC_BOT_COMMANDS, "Sync Bot Commands")
            actions += PluginDependentAction(PluginActionKind.OPEN_SETTINGS, "Pair PC")
        }
        "action_alarm", "action_calendar", "trigger_geofence", "google_speech", "dynamic_voice_interrupter" -> {
            actions += PluginDependentAction(PluginActionKind.OPEN_PERMISSIONS, "App Permissions")
        }
        "vosk_stt", "gemini_cloud" -> {
            actions += PluginDependentAction(PluginActionKind.OPEN_SETTINGS, "AI & Speech Settings")
        }
        "telemetry_optin", "personalization_engine" -> {
            actions += PluginDependentAction(PluginActionKind.OPEN_SETTINGS, "Open Settings")
        }
        "ask_semantic_cache" -> {
            actions += PluginDependentAction(PluginActionKind.OPEN_ASK_CACHE, "Open Cache & Embeddings", isPrimary = true)
        }
        else -> {
            if (category == PluginCategory.ACTION || category == PluginCategory.TRIGGER) {
                actions += PluginDependentAction(PluginActionKind.OPEN_PERMISSIONS, "App Permissions")
            } else {
                actions += PluginDependentAction(PluginActionKind.OPEN_SETTINGS, "Open Settings")
            }
        }
    }
    return actions
}
