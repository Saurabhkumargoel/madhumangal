package com.madhumangal.core.kernel

import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.ActionExecutorPlugin
import com.madhumangal.core.pluginapi.automation.ContextTriggerPlugin
import com.madhumangal.core.pluginapi.automation.PersonalizerPlugin
import com.madhumangal.core.pluginapi.llm.LlmProviderPlugin
import com.madhumangal.core.pluginapi.mode.ModePolicy
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.core.pluginapi.stt.DiarizationPlugin
import com.madhumangal.core.pluginapi.stt.SttPlugin
import javax.inject.Inject
import javax.inject.Singleton

/** Health status snapshot pairing a registered plugin with its runtime check output. */
data class PluginHealthEntry(
    val plugin: MadhuPlugin,
    val health: PluginHealth
)

/**
 * Central plugin registry injected via Hilt @IntoSet multibindings.
 * Swapping or toggling plugins requires zero changes to the kernel.
 */
@Singleton
class PluginRegistry @Inject constructor(
    plugins: Set<@JvmSuppressWildcards MadhuPlugin>
) {
    private val byId: Map<String, MadhuPlugin> = plugins.associateBy { it.pluginId }
    private val ordered: List<MadhuPlugin> = plugins.sortedBy { it.pluginId }

    fun allPlugins(): List<MadhuPlugin> = ordered

    fun findById(pluginId: String): MadhuPlugin? = byId[pluginId]

    fun byCategory(category: PluginCategory): List<MadhuPlugin> =
        ordered.filter { it.category == category }

    fun sttPlugins(): List<SttPlugin> = ordered.filterIsInstance<SttPlugin>()

    fun diarizationPlugins(): List<DiarizationPlugin> = ordered.filterIsInstance<DiarizationPlugin>()

    fun llmProviders(): List<LlmProviderPlugin> =
        ordered.filterIsInstance<LlmProviderPlugin>().sortedBy { it.priorityOrder }

    fun actionExecutors(): List<ActionExecutorPlugin> = ordered.filterIsInstance<ActionExecutorPlugin>()

    fun triggerPlugins(): List<ContextTriggerPlugin> = ordered.filterIsInstance<ContextTriggerPlugin>()

    fun modePolicies(): Map<OperatingMode, ModePolicy> =
        ordered.filterIsInstance<ModePolicy>().associateBy { it.mode }

    fun personalizerPlugins(): List<PersonalizerPlugin> = ordered.filterIsInstance<PersonalizerPlugin>()

    suspend fun healthReport(): List<PluginHealthEntry> =
        ordered.map { plugin ->
            val health = runCatching { plugin.healthCheck() }
                .getOrElse { err -> PluginHealth.Unavailable(err.message ?: "Health check exception") }
            PluginHealthEntry(plugin = plugin, health = health)
        }

    suspend fun healthyPlugins(): List<MadhuPlugin> =
        healthReport()
            .filter { it.health == PluginHealth.Healthy }
            .map { it.plugin }

    suspend fun healthyLlmProviders(): List<LlmProviderPlugin> =
        llmProviders().filter { provider ->
            runCatching { provider.healthCheck() == PluginHealth.Healthy }.getOrDefault(false)
        }
}
