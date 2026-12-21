package de.vikueb.dlrglernen.ui.importing

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.printToString
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.format.DeckParseResult
import de.vikueb.dlrglernen.domain.format.ValidationError
import de.vikueb.dlrglernen.domain.importing.ImportTarget
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.MergeSummary
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.ValidationCode
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImportScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val actions = RecordingActions()
    private var choseOther = 0
    private var done = 0

    private fun show(
        state: ImportUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) {
        ImportScreen(state, actions, onChooseOther = { choseOther++ }, onBack = {}, onDone = { done++ })
    }

    @Test
    fun readingProblemsOfferAnotherFile() {
        show(ImportUiState.TooLarge)
        compose.onNodeWithText("Datei zu groß").assertIsDisplayed()
        compose.onNodeWithText("Deck-Dateien dürfen höchstens 4 MB groß sein.").assertIsDisplayed()
        compose.onNodeWithText("Andere Datei wählen").performClick()
        assertThat(choseOther).isEqualTo(1)
    }

    @Test
    fun anUnavailableBundledCheckAsksToTryLater() {
        show(ImportUiState.BundledUnavailable)
        compose.onNodeWithText("Import gerade nicht möglich").assertIsDisplayed()
        compose
            .onNodeWithText(
                "Die mitgelieferten Decks konnten nicht geprüft werden. Bitte versuche es später erneut.",
            ).assertIsDisplayed()
        compose.onNodeWithText("Andere Datei wählen").assertDoesNotExist()
    }

    @Test
    fun showsTwentyErrorsThenACountAndTechnicalDetails() {
        val errors = List(30) { ValidationError("$.cards[$it].question", ValidationCode.BLANK, "must not be blank") }
        show(ImportUiState.Invalid(errors))
        compose.onNodeWithText("Datei enthält Fehler").assertIsDisplayed()
        compose.onNodeWithText("30 Probleme gefunden. Die Datei wurde nicht importiert.").assertIsDisplayed()
        compose.onNodeWithText("Karte 1 · Frage").assertIsDisplayed()
        val list = compose.onNode(hasScrollAction())
        list.performScrollToNode(hasText("Karte 20 · Frage"))
        compose.onNodeWithText("Karte 21 · Frage").assertDoesNotExist()
        list.performScrollToNode(hasText("… und 10 weitere"))

        list.performScrollToNode(hasText("Technische Details"))
        compose.onNodeWithText("Technische Details").performClick()
        list.performScrollToNode(hasText("$.cards[0].question must not be blank", substring = true))
    }

    @Test
    fun errorsNeverShowFileContent() {
        val json =
            """
            { "formatVersion": 1, "deck": { "id": "x", "title": "t", "version": 1 },
              "cards": [{ "type": "qa", "question": "${"GEHEIM ".repeat(200)}", "answer": "a", "provenance": "user" }] }
            """.trimIndent()
        val errors = (DeckFormat().decode(json) as DeckParseResult.Failure).errors
        show(ImportUiState.Invalid(errors))
        compose.onNodeWithText("Karte 1 · Frage").assertIsDisplayed()
        compose.onNodeWithText("ist zu lang").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Technische Details"))
        compose.onNodeWithText("Technische Details").performClick()

        val tree = compose.onRoot(useUnmergedTree = true).printToString(maxDepth = Int.MAX_VALUE)
        assertThat(tree).doesNotContain("GEHEIM")
    }

    @Test
    fun previewShowsCountsAndOnlyNonZeroNotes() {
        show(ImportUiState.Preview(deck(cards = 120, mc = 30), ImportTarget.New, DeckCategory.SONSTIGES))
        compose.onNodeWithText("Eigenes Deck").assertIsDisplayed()
        compose.onNodeWithText("120 Karten (davon 30 Multiple Choice)").assertIsDisplayed()
        compose.onNodeWithText("Version 2").assertIsDisplayed()
        compose.onNodeWithText("mit Hinweis", substring = true).assertDoesNotExist()
        compose.onNodeWithText("von einer AI erstellt", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Sonstiges").assertIsDisplayed()

        compose.onNodeWithText("Importieren").performClick()
        assertThat(actions.confirms).isEqualTo(1)
    }

    @Test
    fun previewNotesFlaggedAndAiCards() {
        show(ImportUiState.Preview(deck(cards = 3, flagged = 2, ai = 1), ImportTarget.New, DeckCategory.SONSTIGES))
        compose.onNodeWithText("2 Karten mit Hinweis").assertIsDisplayed()
        compose.onNodeWithText("1 Karte von einer AI erstellt").assertIsDisplayed()
    }

    @Test
    fun aBundledIdIsExplainedAndImportedAsACopy() {
        show(ImportUiState.Preview(deck(), ImportTarget.Copy(DeckId("san-a-kopie"), "San A (Kopie)"), DeckCategory.SONSTIGES))
        compose.onNodeWithText("Mitgeliefertes Deck").assertIsDisplayed()
        compose.onNodeWithText("Als eigenes Deck importieren").assertIsDisplayed()
    }

    @Test
    fun aFailedSaveIsExplainedAndRetried() {
        show(ImportUiState.Preview(deck(), ImportTarget.New, DeckCategory.SONSTIGES, SaveState.FAILED))
        compose.onNodeWithText("Import fehlgeschlagen").assertIsDisplayed()
        compose.onNodeWithText("Deine Daten sind unverändert.").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(actions.confirms).isEqualTo(1)
    }

    @Test
    fun savingDisablesTheButton() {
        show(ImportUiState.Preview(deck(), ImportTarget.New, DeckCategory.SONSTIGES, SaveState.SAVING))
        compose.onNodeWithText("Deck wird gespeichert …").assertIsDisplayed()
        compose.onNodeWithText("Importieren").assertIsNotEnabled()
    }

    @Test
    fun theMergeChoiceHasNoPreselectionAndShowsEachSummary() {
        show(merging())
        compose.onNodeWithText("„Mein Deck“ ist schon vorhanden").assertIsDisplayed()
        compose.onNodeWithText("Dein Deck: 3 Karten, Version 3 · Datei: 1 Karten, Version 2").assertIsDisplayed()
        compose.onNodeWithText("Die Datei ist älter als dein Deck.").assertIsDisplayed()
        listOf("Erweitern", "Updaten", "Ersetzen").forEach { compose.onNodeWithText(it).assertIsNotSelected() }
        compose.onNodeWithText("1 neu · 1 wiederhergestellt · 1 unverändert").assertExists()
        compose.onNodeWithText("1 neu · 1 aktualisiert · 1 archiviert · 0 unverändert").assertExists()
        compose.onNodeWithText("3 Karten samt Lernstand und Chats werden gelöscht, 1 neu angelegt").assertExists()
        val list = compose.onNode(hasScrollAction())
        list.performScrollToNode(hasText("Zusammenführen"))
        compose.onNodeWithText("Zusammenführen").assertIsNotEnabled()

        compose.onNodeWithText("Updaten").performClick()
        assertThat(actions.strategies).containsExactly(ImportStrategy.UPDATE)
    }

    @Test
    fun theButtonNamesWhatTheSelectedOptionDoes() {
        show(merging(selected = ImportStrategy.REPLACE))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Ersetzen"))
        compose.onAllNodesWithText("Ersetzen")[1].assertIsEnabled().performClick()
        assertThat(actions.merges).isEqualTo(1)
    }

    @Test
    fun anOptionWithoutChangesFinishes() {
        val noChange = MergeOption(ImportStrategy.EXTEND, MergeSummary(0, 0, 2, 0, 0), changes = false)
        show(merging(selected = ImportStrategy.EXTEND).copy(options = listOf(noChange)))
        compose.onNodeWithText("Keine Änderungen").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Fertig"))
        compose.onNodeWithText("Fertig").assertIsEnabled()
    }

    @Test
    fun allOptionsAndTheButtonAreReachableWithDoubleFontSize() {
        show(merging(), fontScale = 2f)
        val list = compose.onNode(hasScrollAction())
        listOf("Erweitern", "Updaten", "Ersetzen", "Zusammenführen").forEach {
            list.performScrollToNode(hasText(it))
            compose.onAllNodesWithText(it)[0].assertIsDisplayed()
        }
    }

    @Test
    fun doneClosesTheScreen() {
        show(ImportUiState.Done)
        compose.waitForIdle()
        assertThat(done).isEqualTo(1)
    }

    private fun merging(selected: ImportStrategy? = null) =
        ImportUiState.Merging(
            preview = ImportUiState.Preview(deck(), ImportTarget.New, DeckCategory.SONSTIGES),
            stored = StoredDeckInfo("Mein Deck", activeCards = 3, version = 3),
            options =
                listOf(
                    MergeOption(
                        ImportStrategy.EXTEND,
                        MergeSummary(added = 1, updated = 1, unchanged = 1, archived = 0, removed = 0),
                        true,
                    ),
                    MergeOption(
                        ImportStrategy.UPDATE,
                        MergeSummary(added = 1, updated = 1, unchanged = 0, archived = 1, removed = 0),
                        true,
                    ),
                    MergeOption(
                        ImportStrategy.REPLACE,
                        MergeSummary(added = 1, updated = 0, unchanged = 0, archived = 0, removed = 3),
                        true,
                    ),
                ),
            selected = selected,
        )

    private fun deck(
        cards: Int = 1,
        mc: Int = 0,
        flagged: Int = 0,
        ai: Int = 0,
    ) = ImportedDeck(
        DeckId("eigen"),
        "Eigenes Deck",
        "",
        2,
        List(cards) { i ->
            Card(
                CardId("c$i"),
                if (i < mc) MultipleChoice("Frage $i?", listOf("a", "b"), setOf(0)) else QuestionAnswer("Frage $i?", "a"),
                if (i < ai) Provenance.AI else Provenance.AUTHOR,
                contentFlags = if (i < flagged) listOf(ContentFlag(ContentFlag.Severity.INFO, "n", Provenance.AI)) else emptyList(),
            )
        },
    )

    private class RecordingActions : ImportActions {
        var confirms = 0
        var merges = 0
        val strategies = mutableListOf<ImportStrategy>()

        override fun load(uri: String) = Unit

        override fun selectCategory(category: DeckCategory) = Unit

        override fun confirm() {
            confirms++
        }

        override fun selectStrategy(strategy: ImportStrategy) {
            strategies += strategy
        }

        override fun merge() {
            merges++
        }

        override fun backToPreview() = Unit
    }
}
