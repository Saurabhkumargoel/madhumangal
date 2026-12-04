package com.madhumangal.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "adaptation_logs",
    indices = [Index(value = ["parameterKey"])]
)
data class AdaptationLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val parameterKey: String,
    val oldValue: String,
    val newValue: String,
    val rationale: String,
    val reverted: Boolean = false,
    val appliedAtMs: Long
)
