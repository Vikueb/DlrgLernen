package de.vikueb.dlrglernen.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DlrgDatabaseSchemaTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), DlrgDatabase::class.java)

    @Test
    fun migration1To2KeepsChatsAsCompleteMessages() {
        helper.createDatabase(NAME, 1).use {
            it.execSQL("INSERT INTO decks (id, origin, version, title, description) VALUES ('d', 'BUNDLED', 1, 'D', '')")
            it.execSQL(
                """
                INSERT INTO cards (rowId, deckId, cardId, position, content, provenance, sourceReference, tags, contentFlags, archived)
                VALUES (1, 'd', 'c', 0, '{}', 'AUTHOR', NULL, '[]', '[]', 0)
                """,
            )
            it.execSQL("INSERT INTO chat_messages (cardRowId, role, text, createdAt) VALUES (1, 'USER', 'Frage', 0)")
        }

        helper.runMigrationsAndValidate(NAME, 2, true, MIGRATION_1_2).use {
            it.query("SELECT text, status FROM chat_messages").use { row ->
                assertThat(row.moveToFirst()).isTrue()
                assertThat(row.getString(0)).isEqualTo("Frage")
                assertThat(row.getString(1)).isEqualTo("COMPLETE")
            }
        }
    }

    @Test
    fun migration2To3FilesExistingDecksUnderOther() {
        helper.createDatabase(NAME, 2).use {
            it.execSQL("INSERT INTO decks (id, origin, version, title, description) VALUES ('d', 'USER', 1, 'D', '')")
        }

        helper.runMigrationsAndValidate(NAME, 3, true, *DlrgDatabase.MIGRATIONS).use {
            it.query("SELECT category FROM decks").use { row ->
                assertThat(row.moveToFirst()).isTrue()
                assertThat(row.getString(0)).isEqualTo("SONSTIGES")
            }
        }
    }

    @Test
    fun migration3To4AddsDocumentsAndKeepsChats() {
        helper.createDatabase(NAME, 3).use {
            it.execSQL("INSERT INTO decks (id, origin, version, title, description, category) VALUES ('d', 'USER', 1, 'D', '', 'SAN')")
            it.execSQL(
                """
                INSERT INTO cards (rowId, deckId, cardId, position, content, provenance, sourceReference, tags, contentFlags, archived)
                VALUES (1, 'd', 'c', 0, '{}', 'AUTHOR', NULL, '[]', '[]', 0)
                """,
            )
            it.execSQL(
                "INSERT INTO chat_messages (cardRowId, role, text, createdAt, status) VALUES (1, 'ASSISTANT', 'Antwort', 0, 'STOPPED')",
            )
        }

        helper.runMigrationsAndValidate(NAME, 4, true, *DlrgDatabase.MIGRATIONS).use {
            it.query("SELECT text, status, passageRefs FROM chat_messages").use { row ->
                assertThat(row.moveToFirst()).isTrue()
                assertThat(row.getString(0)).isEqualTo("Antwort")
                assertThat(row.getString(1)).isEqualTo("STOPPED")
                assertThat(row.isNull(2)).isTrue()
            }
            it.execSQL(
                "INSERT INTO source_documents (deckId, name, kind, pageCount, charCount, createdAt) VALUES ('d', 'U', 'PDF', 1, 4, 0)",
            )
            it.execSQL("INSERT INTO source_passages (documentId, ordinal, pageIndex, pageLabel, text) VALUES (1, 0, 0, '1', 'Text')")
            it.execSQL("PRAGMA foreign_keys = ON")
            it.execSQL("DELETE FROM decks")
            it.query("SELECT COUNT(*) FROM source_passages").use { row ->
                row.moveToFirst()
                assertThat(row.getInt(0)).isEqualTo(0)
            }
        }
    }

    @Test
    fun migration4To5AddsAResumableGenerationJobAndKeepsDecks() {
        helper.createDatabase(NAME, 4).use {
            it.execSQL("INSERT INTO decks (id, origin, version, title, description, category) VALUES ('d', 'USER', 1, 'D', '', 'SAN')")
        }

        helper.runMigrationsAndValidate(NAME, 5, true, *DlrgDatabase.MIGRATIONS).use {
            it.query("SELECT title FROM decks").use { row ->
                assertThat(row.moveToFirst()).isTrue()
                assertThat(row.getString(0)).isEqualTo("D")
            }
            it.execSQL(
                "INSERT INTO generation_jobs (id, deckId, title, category, existingDeckId, existingTitle, provider, model, " +
                    "cardMix, documentName, pageCount, charCount, chunkCount, nextChunk, rejected, duplicates, skippedPages, " +
                    "skippedSections, incomplete, createdAt) VALUES (1, 'd', 'D', 'SONSTIGES', NULL, NULL, 'GEMINI', 'BALANCED', " +
                    "'MIXED', 'D.pdf', 8, NULL, 1, 0, 0, 0, '', 0, '', 0)",
            )
            it.execSQL(
                "INSERT INTO generation_job_cards (jobId, position, cardId, content, provenance, sourceReference, tags, contentFlags) " +
                    "VALUES (1, 0, 'd.a', '{}', 'AI', NULL, '[]', '[]')",
            )
            it.execSQL("PRAGMA foreign_keys = ON")
            it.execSQL("DELETE FROM generation_jobs")
            it.query("SELECT COUNT(*) FROM generation_job_cards").use { row ->
                row.moveToFirst()
                assertThat(row.getInt(0)).isEqualTo(0)
            }
        }
    }

    @Test
    fun migration5To6GivesExistingDecksNoPassPercent() {
        helper.createDatabase(NAME, 5).use {
            it.execSQL("INSERT INTO decks (id, origin, version, title, description, category) VALUES ('d', 'USER', 1, 'D', '', 'SAN')")
        }

        helper.runMigrationsAndValidate(NAME, 6, true, *DlrgDatabase.MIGRATIONS).use {
            it.query("SELECT title, passPercent FROM decks").use { row ->
                assertThat(row.moveToFirst()).isTrue()
                assertThat(row.getString(0)).isEqualTo("D")
                assertThat(row.isNull(1)).isTrue()
            }
        }
    }

    @Test
    fun migration6To7AddsExamSettingsThatGoWithTheirDeck() {
        helper.createDatabase(NAME, 6).use {
            it.execSQL("INSERT INTO decks (id, origin, version, title, description, category) VALUES ('d', 'USER', 1, 'D', '', 'SAN')")
        }

        helper.runMigrationsAndValidate(NAME, 7, true, *DlrgDatabase.MIGRATIONS).use {
            it.execSQL("PRAGMA foreign_keys = ON")
            it.execSQL("INSERT INTO exam_settings (deckId, questions, passPercent) VALUES ('d', 45, 80)")
            it.query("SELECT questions, passPercent FROM exam_settings").use { row ->
                assertThat(row.moveToFirst()).isTrue()
                assertThat(row.getInt(0)).isEqualTo(45)
                assertThat(row.getInt(1)).isEqualTo(80)
            }
            it.execSQL("DELETE FROM decks")
            it.query("SELECT COUNT(*) FROM exam_settings").use { row ->
                row.moveToFirst()
                assertThat(row.getInt(0)).isEqualTo(0)
            }
        }
    }

    private companion object {
        const val NAME = "schema-test.db"
    }
}
