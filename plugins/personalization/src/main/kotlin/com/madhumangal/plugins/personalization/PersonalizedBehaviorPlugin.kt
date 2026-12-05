package com.madhumangal.plugins.personalization

import com.madhumangal.core.database.AdaptationLog
import com.madhumangal.core.database.AdaptationLogDao
import com.madhumangal.core.database.BehaviorSignal
import com.madhumangal.core.database.BehaviorSignalDao
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.AdaptationProposal
import com.madhumangal.core.pluginapi.automation.PersonalizationPreferencesStore
import com.madhumangal.core.pluginapi.automation.PersonalizerPlugin
import com.madhumangal.core.pluginapi.automation.SignalSample
import com.madhumangal.core.pluginapi.mode.ModeRuntimeConfigProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single-toggle Personalised Mode plugin observing local [BehaviorSignal] events,
 * applying daily bounded parameter tuning logged to [AdaptationLogDao], and supporting
 * 1-tap complete baseline rollback via [resetLearnedAdaptations].
 */
@Singleton
class PersonalizedBehaviorPlugin @Inject constructor(
    private val behaviorSignalDao: BehaviorSignalDao,
    private val adaptationLogDao: AdaptationLogDao,
    private val preferencesStore: PersonalizationPreferencesStore,
    private val modeConfigProvider: ModeRuntimeConfigProvider
) : PersonalizerPlugin {

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Personalised Mode Adaptive Engine"
    override val category: PluginCategory = PluginCategory.PERSONALIZER

    override suspend fun healthCheck(): PluginHealth {
        val enabled = runCatching { modeConfigProvider.isPersonalizedModeEnabled() }.getOrDefault(false)
        return if (enabled) {
            PluginHealth.Healthy
        } else {
            PluginHealth.Degraded("Personalised Mode toggle is currently disabled")
        }
    }

    override suspend fun recordSignal(signal: SignalSample) {
        if (!modeConfigProvider.isPersonalizedModeEnabled()) return
        behaviorSignalDao.insert(
            BehaviorSignal(
                signalType = signal.signalType,
                value = signal.value,
                metadataJson = signal.metadataJson,
                timestampMs = signal.timestampMs
            )
        )
    }

    override suspend fun runDailyTuning(nowMs: Long): List<AdaptationProposal> {
        if (!modeConfigProvider.isPersonalizedModeEnabled()) return emptyList()

        val lookbackStart = nowMs - DAY_WINDOW_MS
        val signals = behaviorSignalDao.getAllSince(lookbackStart)
        if (signals.isEmpty()) return emptyList()

        val currentSnapshot = preferencesStore.readSnapshot()
        val plan = BehaviorAdapter.computeBoundedAdaptations(currentSnapshot, signals)
        if (plan.proposals.isEmpty()) return emptyList()

        preferencesStore.applyAdaptedSnapshot(plan.nextSnapshot)
        for (proposal in plan.proposals) {
            adaptationLogDao.insert(
                AdaptationLog(
                    parameterKey = proposal.parameterKey,
                    oldValue = proposal.oldValue,
                    newValue = proposal.newValue,
                    rationale = proposal.rationale,
                    reverted = false,
                    appliedAtMs = nowMs
                )
            )
        }
        return plan.proposals
    }

    override suspend fun revertAll(): Result<Unit> = resetLearnedAdaptations()

    /** Reverts all active learned parameter adaptations and restores baseline user values. */
    suspend fun resetLearnedAdaptations(): Result<Unit> = runCatching {
        adaptationLogDao.markAllReverted()
        preferencesStore.resetToBaseline()
        Unit
    }

    companion object {
        const val PLUGIN_ID = "personalization_engine"
        const val DAY_WINDOW_MS = 24 * 60 * 60 * 1000L
    }
}
