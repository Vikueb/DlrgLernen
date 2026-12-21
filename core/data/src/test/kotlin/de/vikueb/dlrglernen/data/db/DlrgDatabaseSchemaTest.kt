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

    private companion object {
        const val NAME = "schema-test.db"
    }
}
