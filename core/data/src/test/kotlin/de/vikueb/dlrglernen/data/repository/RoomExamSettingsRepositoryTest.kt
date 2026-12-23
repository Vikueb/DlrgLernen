package de.vikueb.dlrglernen.data.repository

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.access
import de.vikueb.dlrglernen.data.deck
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.qa
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomExamSettingsRepositoryTest {
    private val db = inMemoryDatabase()
    private val decks = RoomDeckRepository(db.access())
    private val settings = RoomExamSettingsRepository(db.access())
    private val own = DeckId("eigenes")

    @After
    fun closeDb() = db.close()

    @Test
    fun nothingIsStoredForANewDeck() =
        runTest {
            decks.create(deck(qa("1"), id = own.value, origin = Deck.Origin.USER))
            assertThat(settings.get(own)).isNull()
        }

    @Test
    fun theLastSavedSettingsArePerDeck() =
        runTest {
            decks.create(deck(qa("1"), id = own.value, origin = Deck.Origin.USER))
            decks.create(deck(qa("1"), id = "san-a"))

            settings.save(own, ExamSettings(45, 80))
            settings.save(own, ExamSettings(25, 75))

            assertThat(settings.get(own)).isEqualTo(ExamSettings(25, 75))
            assertThat(settings.get(DeckId("san-a"))).isNull()
        }

    @Test
    fun deletingTheDeckDeletesItsSettings() =
        runTest {
            decks.create(deck(qa("1"), id = own.value, origin = Deck.Origin.USER))
            settings.save(own, ExamSettings(45, 80))

            decks.delete(own)
            decks.create(deck(qa("1"), id = own.value, origin = Deck.Origin.USER))

            assertThat(settings.get(own)).isNull()
        }

    @Test
    fun settingsOfAMissingDeckAreIgnored() =
        runTest {
            settings.save(DeckId("weg"), ExamSettings(20, 90))
            assertThat(settings.get(DeckId("weg"))).isNull()
        }
}
