package de.vikueb.dlrglernen.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Chat answers record how they ended; existing messages were complete. */
internal val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE chat_messages ADD COLUMN status TEXT NOT NULL DEFAULT 'COMPLETE'")
        }
    }

/** Decks get a category for grouping; existing decks start under "Sonstiges" (bundled ones are corrected by their update). */
internal val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE decks ADD COLUMN category TEXT NOT NULL DEFAULT 'SONSTIGES'")
        }
    }
