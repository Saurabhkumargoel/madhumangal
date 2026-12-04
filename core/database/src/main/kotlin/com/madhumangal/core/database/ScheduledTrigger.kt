package com.madhumangal.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "scheduled_triggers",
    indices = [Index(value = ["nextFireAtMs"])]
)
data class ScheduledTrigger(
    @PrimaryKey
    val id: String,
    val triggerType: String,
    val title: String,
    val conditionJson: String,
    val actionPayloadJson: String,
    val nextFireAtMs: Long? = null,
    val enabled: Boolean = true,
    val createdAtMs: Long,
    val lastFiredAtMs: Long? = null
)
