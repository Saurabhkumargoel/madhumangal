package com.madhumangal.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object Migration7To8 {
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ask_cache` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `canonicalQuery` TEXT NOT NULL,
                    `querySha256` TEXT NOT NULL,
                    `embeddingBlob` BLOB NOT NULL,
                    `embeddingDim` INTEGER NOT NULL,
                    `embeddingModelId` TEXT NOT NULL,
                    `sanitizedResponse` TEXT NOT NULL,
                    `trustLevel` TEXT NOT NULL,
                    `approvalState` TEXT NOT NULL,
                    `contextScope` TEXT NOT NULL,
                    `hitCount` INTEGER NOT NULL,
                    `helpfulUpCount` INTEGER NOT NULL,
                    `helpfulDownCount` INTEGER NOT NULL,
                    `rowHmacSha256` TEXT NOT NULL,
                    `createdAtMs` INTEGER NOT NULL,
                    `lastUsedAtMs` INTEGER NOT NULL,
                    `ttlExpiresAtMs` INTEGER
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ask_cache_querySha256` ON `ask_cache` (`querySha256`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ask_cache_approvalState_lastUsedAtMs` ON `ask_cache` (`approvalState`, `lastUsedAtMs`)"
            )
        }
    }
}
