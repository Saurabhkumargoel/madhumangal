package com.madhumangal.plugins.mode

import com.madhumangal.core.pluginapi.mode.OperatingMode

/**
 * Decoupled background processing contract invoked by [ModeEngine] for fact/commitment/idea
 * extraction, silent calendar/alarm/geofence scheduling, and RECORD batch deferral.
 */
interface ModeBackgroundDispatcher {
    suspend fun dispatchBackgroundWork(
        mode: OperatingMode,
        utteranceText: String,
        segmentId: Long,
        speakerLabel: String,
        timestampMs: Long
    )

    /** Forces immediate processing of any queued RECORD-mode deferred segments/jobs. */
    suspend fun processRecordBatchNow(): Int
}
