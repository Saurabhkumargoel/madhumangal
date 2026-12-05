package com.madhumangal.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.madhumangal.data.AudioSegment

@Entity(
    tableName = "transcript_utterances",
    foreignKeys = [
        ForeignKey(
            entity = AudioSegment::class,
            parentColumns = ["id"],
            childColumns = ["segmentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["segmentId"]),
        Index(value = ["speakerId"]),
        Index(value = ["absoluteTimestampMs"])
    ]
)
data class TranscriptUtterance(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val segmentId: Long,
    val speakerId: Long? = null,
    val speakerLabel: String = "Unknown",
    val text: String,
    val languageTag: String = "hi-IN",
    val startOffsetMs: Long,
    val endOffsetMs: Long,
    val absoluteTimestampMs: Long,
    val confidence: Float = 1.0f
)
