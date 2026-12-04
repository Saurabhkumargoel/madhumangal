package com.madhumangal.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object Migration5To6 {
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `speaker_profiles` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `label` TEXT NOT NULL,
                    `isSelf` INTEGER NOT NULL,
                    `embeddingBlob` BLOB,
                    `sampleCount` INTEGER NOT NULL,
                    `createdAtMs` INTEGER NOT NULL,
                    `updatedAtMs` INTEGER NOT NULL
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `transcript_utterances` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `segmentId` INTEGER NOT NULL,
                    `speakerId` INTEGER,
                    `speakerLabel` TEXT NOT NULL,
                    `text` TEXT NOT NULL,
                    `languageTag` TEXT NOT NULL,
                    `startOffsetMs` INTEGER NOT NULL,
                    `endOffsetMs` INTEGER NOT NULL,
                    `absoluteTimestampMs` INTEGER NOT NULL,
                    `confidence` REAL NOT NULL,
                    FOREIGN KEY(`segmentId`) REFERENCES `audio_segments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transcript_utterances_segmentId` ON `transcript_utterances` (`segmentId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transcript_utterances_speakerId` ON `transcript_utterances` (`speakerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transcript_utterances_absoluteTimestampMs` ON `transcript_utterances` (`absoluteTimestampMs`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `memory_facts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `utteranceId` INTEGER,
                    `factKey` TEXT NOT NULL,
                    `factValue` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `confidence` REAL NOT NULL,
                    `sourceSummary` TEXT NOT NULL,
                    `createdAtMs` INTEGER NOT NULL,
                    `updatedAtMs` INTEGER NOT NULL,
                    FOREIGN KEY(`utteranceId`) REFERENCES `transcript_utterances`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_facts_utteranceId` ON `memory_facts` (`utteranceId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_facts_factKey` ON `memory_facts` (`factKey`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `scheduled_triggers` (
                    `id` TEXT NOT NULL,
                    `triggerType` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `conditionJson` TEXT NOT NULL,
                    `actionPayloadJson` TEXT NOT NULL,
                    `nextFireAtMs` INTEGER,
                    `enabled` INTEGER NOT NULL,
                    `createdAtMs` INTEGER NOT NULL,
                    `lastFiredAtMs` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_triggers_nextFireAtMs` ON `scheduled_triggers` (`nextFireAtMs`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `pending_llm_jobs` (
                    `id` TEXT NOT NULL,
                    `jobType` TEXT NOT NULL,
                    `payloadJson` TEXT NOT NULL,
                    `preferredRoute` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `retryCount` INTEGER NOT NULL,
                    `lastError` TEXT,
                    `createdAtMs` INTEGER NOT NULL,
                    `updatedAtMs` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_llm_jobs_status` ON `pending_llm_jobs` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_llm_jobs_createdAtMs` ON `pending_llm_jobs` (`createdAtMs`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `behavior_signals` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `signalType` TEXT NOT NULL,
                    `value` REAL NOT NULL,
                    `metadataJson` TEXT NOT NULL,
                    `timestampMs` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_behavior_signals_signalType` ON `behavior_signals` (`signalType`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_behavior_signals_timestampMs` ON `behavior_signals` (`timestampMs`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `adaptation_logs` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `parameterKey` TEXT NOT NULL,
                    `oldValue` TEXT NOT NULL,
                    `newValue` TEXT NOT NULL,
                    `rationale` TEXT NOT NULL,
                    `reverted` INTEGER NOT NULL,
                    `appliedAtMs` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_adaptation_logs_parameterKey` ON `adaptation_logs` (`parameterKey`)")
        }
    }
}
