package com.madhumangal.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "memory_facts",
    foreignKeys = [
        ForeignKey(
            entity = TranscriptUtterance::class,
            parentColumns = ["id"],
            childColumns = ["utteranceId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["utteranceId"]),
        Index(value = ["factKey"])
    ]
)
data class MemoryFact(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val utteranceId: Long? = null,
    val factKey: String,
    val factValue: String,
    val category: String = "general",
    val confidence: Float = 1.0f,
    val sourceSummary: String = "",
    val createdAtMs: Long,
    val updatedAtMs: Long
)
