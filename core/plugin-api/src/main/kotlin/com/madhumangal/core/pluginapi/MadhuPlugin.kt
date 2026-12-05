package com.madhumangal.core.pluginapi

/** Runtime readiness status reported by every plugin before scheduling or UI display. */
sealed interface PluginHealth {
    data object Healthy : PluginHealth
    data class Degraded(val reason: String) : PluginHealth
    data class Unavailable(val reason: String, val actionRequired: String? = null) : PluginHealth
}

/** High-level architectural category for Madhumangal plugins. */
enum class PluginCategory {
    STT,
    DIARIZATION,
    LLM,
    ACTION,
    TRIGGER,
    MODE_POLICY,
    PERSONALIZER,
    VOICE_INTERRUPTER,
    TELEMETRY
}

/** Base contract implemented by every swappable Madhumangal v2.0 capability plugin. */
interface MadhuPlugin {
    val pluginId: String
    val displayName: String
    val category: PluginCategory
    suspend fun healthCheck(): PluginHealth
}
