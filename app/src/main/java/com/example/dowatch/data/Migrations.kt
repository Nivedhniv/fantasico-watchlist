package com.example.dowatch.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `released` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `tmdbId` INTEGER NOT NULL,
                `title` TEXT NOT NULL,
                `releaseDate` TEXT
            )
            """.trimIndent()
        )
    }
}