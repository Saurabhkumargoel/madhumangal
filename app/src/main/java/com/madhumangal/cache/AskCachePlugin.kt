package com.madhumangal.cache

import com.madhumangal.core.database.askcache.AskCacheRepository
import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Registers the Semantic Ask Cache & Embeddings engine in the Madhumangal plugin registry.
 */
@Singleton
class AskCachePlugin @Inject constructor(
    private val repository: AskCacheRepository
) : MadhuPlugin {

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Ask Cache & Embeddings"
    override val category: PluginCategory = PluginCategory.PERSONALIZER

    override suspend fun healthCheck(): PluginHealth {
        return runCatching {
            repository.searchEntries(rawQuery = "", approvalStateFilter = null)
            PluginHealth.Healthy
        }.getOrElse { err ->
            PluginHealth.Degraded("Ask cache database check failed: ${err.message ?: "unknown"}")
        }
    }

    companion object {
        const val PLUGIN_ID = "ask_semantic_cache"
    }
}
