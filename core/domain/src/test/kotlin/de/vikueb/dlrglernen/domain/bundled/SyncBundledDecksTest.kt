package de.vikueb.dlrglernen.domain.bundled

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SyncBundledDecksTest {
    private val sanA = DeckId("san-a")

    @Test
    fun neverInstallsABundledDeckThatIsNotStored() =
        runTest {
            // New installs start empty, and a deck the user removed must not come back: decks are added from the catalog.
            val decks = FakeDeckRepository()

            val report = sync(decks, file("san-a.json", version = 2, "1" to "a", "2" to "b"))

            assertThat(decks.deck(sanA)).isNull()
            assertThat(decks.writes).isEqualTo(0)
            assertThat(report).isEqualTo(BundledDeckSyncReport(assetIds = listOf(sanA)))
        }

    @Test
    fun updatesTheCategoryFromTheAsset() =
        runTest {
            val decks = FakeDeckRepository(bundled(version = 1, card("1", "a")).copy(category = DeckCategory.EINSATZ))

            sync(decks, file("san-a.json", version = 2, "1" to "a", category = "sanitaetswesen"))
            assertThat(decks.deck(sanA)?.category).isEqualTo(DeckCategory.SANITAETSWESEN)
        }

    @Test
    fun updatesThePassPercentFromTheAsset() =
        runTest {
            val decks = FakeDeckRepository(bundled(version = 1, card("1", "a")).copy(passPercent = 70))

            sync(decks, file("san-a.json", version = 2, "1" to "a", passPercent = 75))
            assertThat(decks.deck(sanA)?.passPercent).isEqualTo(75)

            sync(decks, file("san-a.json", version = 3, "1" to "a"))
            assertThat(decks.deck(sanA)?.passPercent).isNull()
        }

    @Test
    fun aDeckNoLongerShippedBecomesTheUsersOwnWithAllItsCards() =
        runTest {
            // Only the user's own decks take an update from a file (importTarget); progress hangs on the cards.
            val stored = bundled(version = 2, card("1", "a"), card("2", "b").copy(archived = true))
            val decks = FakeDeckRepository(stored)

            sync(decks)

            assertThat(decks.deck(sanA)).isEqualTo(stored.copy(origin = Deck.Origin.USER))
        }

    @Test
    fun withAnUnreadableFileNoDeckCountsAsNoLongerShipped() =
        runTest {
            val stored = bundled(version = 2, card("1", "a"))
            val decks = FakeDeckRepository(stored)

            sync(decks, BundledDeckFile("san-a.json", "not json"), strict = false)

            assertThat(decks.deck(sanA)).isEqualTo(stored)
        }

    @Test
    fun leavesAnUpToDateDeckUntouched() =
        runTest {
            val decks = FakeDeckRepository(bundled(version = 2, card("1", "a")))

            val report = sync(decks, file("san-a.json", version = 2, "1" to "changed"))

            assertThat(decks.writes).isEqualTo(0)
            assertThat(report).isEqualTo(BundledDeckSyncReport(assetIds = listOf(sanA)))
        }

    @Test
    fun updatesAnOutdatedDeckArchivingCardsMissingFromTheAsset() =
        runTest {
            val decks = FakeDeckRepository(bundled(version = 1, card("1", "a"), card("2", "b")).copy(title = "Alt"))

            val report = sync(decks, file("san-a.json", version = 3, "1" to "neu", "3" to "c"))

            assertThat(decks.deck(sanA)).isEqualTo(
                Deck(
                    sanA,
                    "San A",
                    "Beschreibung",
                    3,
                    Deck.Origin.BUNDLED,
                    listOf(card("1", "neu"), card("3", "c"), card("2", "b").copy(archived = true)),
                ),
            )
            assertThat(report).isEqualTo(BundledDeckSyncReport(updated = listOf(sanA), assetIds = listOf(sanA)))
        }

    @Test
    fun anUpdateKeepsCardsTheUserAddedToABundledDeck() =
        runTest {
            val userCard = card("mine", "eigene").copy(provenance = Provenance.USER)
            val decks = FakeDeckRepository(bundled(version = 1, card("1", "a"), userCard))

            sync(decks, file("san-a.json", version = 2, "1" to "a"))

            assertThat(decks.deck(sanA)?.activeCards).containsExactly(card("1", "a"), userCard).inOrder()
        }

    @Test
    fun neverTouchesAUserDeckWithTheSameId() =
        runTest {
            val userDeck = bundled(version = 1, card("1", "mine")).copy(origin = Deck.Origin.USER)
            val decks = FakeDeckRepository(userDeck)

            val report = sync(decks, file("san-a.json", version = 5, "1" to "a"))

            assertThat(decks.deck(sanA)).isEqualTo(userDeck)
            assertThat(report).isEqualTo(BundledDeckSyncReport(blockedByUserDeck = listOf(sanA), assetIds = listOf(sanA)))
        }

    @Test
    fun failsLoudlyOnAnInvalidFileInStrictModeBeforeWritingAnything() =
        runTest {
            val decks = FakeDeckRepository()

            val error =
                runCatching {
                    sync(
                        decks,
                        file("san-a.json", version = 1, "1" to "a"),
                        BundledDeckFile("broken.json", "{}"),
                    )
                }.exceptionOrNull()

            assertThat(decks.writes).isEqualTo(0)
            assertThat(error).isInstanceOf(IllegalStateException::class.java)
            assertThat(error).hasMessageThat().contains("broken.json")
            assertThat(error).hasMessageThat().contains("$.formatVersion")
        }

    @Test
    fun skipsAndReportsAnInvalidFileOtherwise() =
        runTest {
            val decks = FakeDeckRepository(bundled(version = 1, card("1", "a")))

            val report =
                sync(decks, BundledDeckFile("broken.json", "not json"), file("san-a.json", version = 1, "1" to "a"), strict = false)

            assertThat(
                report,
            ).isEqualTo(BundledDeckSyncReport(invalidFiles = listOf("broken.json"), assetIds = listOf(sanA)))
        }

    @Test
    fun reportsADeckThatFailsToSyncAndContinuesWithTheOthers() =
        runTest {
            val decks = FakeDeckRepository().apply { failingDeck = DeckId("broken") }
            val broken =
                file("san-a.json", version = 1, "1" to "a").let {
                    it.copy(name = "broken.json", json = it.json.replace("\"san-a\"", "\"broken\""))
                }

            val report = sync(decks, broken, file("san-a.json", version = 1, "1" to "a"), strict = false)

            assertThat(report).isEqualTo(
                BundledDeckSyncReport(
                    failed = listOf(DeckId("broken")),
                    assetIds = listOf(DeckId("broken"), sanA),
                ),
            )
        }

    @Test
    fun rethrowsADeckFailureInStrictMode() =
        runTest {
            val decks = FakeDeckRepository().apply { failingDeck = sanA }

            assertThat(runCatching { sync(decks, file("san-a.json", version = 1, "1" to "a")) }.exceptionOrNull())
                .hasMessageThat()
                .isEqualTo("storage failure")
        }

    private suspend fun sync(
        decks: FakeDeckRepository,
        vararg files: BundledDeckFile,
        strict: Boolean = true,
    ) = SyncBundledDecks({ files.toList() }, decks, failOnInvalidFile = strict)()

    private fun card(
        id: String,
        answer: String,
    ) = Card(CardId(id), QuestionAnswer("Frage $id?", answer), Provenance.AUTHOR)

    private fun bundled(
        version: Int,
        vararg cards: Card,
    ) = Deck(sanA, "San A", "Beschreibung", version, Deck.Origin.BUNDLED, cards.toList())

    private fun file(
        name: String,
        version: Int,
        vararg cards: Pair<String, String>,
        category: String = "sonstiges",
        passPercent: Int? = null,
    ) = BundledDeckFile(
        name,
        """
        {"formatVersion": 1,
         "deck": {"id": "san-a", "title": "San A", "description": "Beschreibung", "version": $version, "category": "$category"${passPercent?.let {
            ", \"passPercent\": $it"
        }.orEmpty()}},
         "cards": [${cards.joinToString { (id, answer) ->
            """{"id": "$id", "type": "qa", "question": "Frage $id?", "answer": "$answer", "provenance": "author"}"""
        }}]}
        """.trimIndent(),
    )
}
