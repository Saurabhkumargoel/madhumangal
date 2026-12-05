package com.madhumangal.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object Migration6To7 {
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `speaker_profiles` ADD COLUMN `displayName` TEXT")
            db.execSQL("ALTER TABLE `speaker_profiles` ADD COLUMN `mergedIntoId` INTEGER")
        }
    }
}
