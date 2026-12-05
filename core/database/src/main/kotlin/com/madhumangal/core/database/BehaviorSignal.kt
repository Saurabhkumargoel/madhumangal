package com.madhumangal.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "behavior_signals",
    indices = [
        Index(value = ["signalType"]),
        Index(value = ["timestampMs"])
    ]
)
data class BehaviorSignal(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val signalType: String,
    val value: Double,
    val metadataJson: String = "{}",
    val timestampMs: Long
)
