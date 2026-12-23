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

/** Decks get source documents for the chat's document search; answers remember the passages they used. */
internal val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `source_documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`deckId` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, `pageCount` INTEGER, " +
                    "`charCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`deckId`) REFERENCES `decks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_documents_deckId` ON `source_documents` (`deckId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `source_passages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`documentId` INTEGER NOT NULL, `ordinal` INTEGER NOT NULL, `pageIndex` INTEGER, `pageLabel` TEXT, " +
                    "`text` TEXT NOT NULL, " +
                    "FOREIGN KEY(`documentId`) REFERENCES `source_documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_source_passages_documentId` ON `source_passages` (`documentId`)")
            db.execSQL("ALTER TABLE chat_messages ADD COLUMN passageRefs TEXT")
        }
    }

/** A card generation can be continued later (F.13): the job and the cards it made so far. */
internal val MIGRATION_4_5 =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `generation_jobs` (`id` INTEGER NOT NULL, `deckId` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, `category` TEXT NOT NULL, `existingDeckId` TEXT, `existingTitle` TEXT, " +
                    "`provider` TEXT NOT NULL, `model` TEXT NOT NULL, `cardMix` TEXT NOT NULL, `documentName` TEXT NOT NULL, " +
                    "`pageCount` INTEGER, `charCount` INTEGER, `chunkCount` INTEGER NOT NULL, `nextChunk` INTEGER NOT NULL, " +
                    "`rejected` INTEGER NOT NULL, `duplicates` INTEGER NOT NULL, `skippedPages` TEXT NOT NULL, " +
                    "`skippedSections` INTEGER NOT NULL, `incomplete` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `generation_job_cards` (`rowId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`jobId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `cardId` TEXT NOT NULL, `content` TEXT NOT NULL, " +
                    "`provenance` TEXT NOT NULL, `sourceReference` TEXT, `tags` TEXT NOT NULL, `contentFlags` TEXT NOT NULL, " +
                    "FOREIGN KEY(`jobId`) REFERENCES `generation_jobs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_generation_job_cards_jobId` ON `generation_job_cards` (`jobId`)")
        }
    }

/** Decks get an optional exam pass mark; existing decks have none (bundled ones get theirs with their update). */
internal val MIGRATION_5_6 =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE decks ADD COLUMN passPercent INTEGER")
        }
    }

/** The exam settings last used per deck (question count, pass mark), deleted with the deck. */
internal val MIGRATION_6_7 =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `exam_settings` (`deckId` TEXT NOT NULL, `questions` INTEGER NOT NULL, " +
                    "`passPercent` INTEGER NOT NULL, PRIMARY KEY(`deckId`), " +
                    "FOREIGN KEY(`deckId`) REFERENCES `decks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
        }
    }
