package de.vikueb.dlrglernen.ui.decks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.session.StudyCounts
import de.vikueb.dlrglernen.domain.session.StudyOptions
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.generate.SourceProblem
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.setThemed
import de.vikueb.dlrglernen.ui.theme.DlrgTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class DecksScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val sanA =
        DeckItem(
            DeckId("san-a"),
            "San A",
            "Sanitätslehrgang A",
            3,
            20,
            10,
            120,
            NextDue.InMinutes(45),
            DeckCategory.SANITAETSWESEN,
            Deck.Origin.BUNDLED,
        )
    private val started = mutableListOf<Pair<DeckId, DeckStart>>()
    private val browsed = mutableListOf<DeckId>()
    private var acknowledged = 0
    private var retried = 0
    private var openedKeySettings = 0
    private var importedFiles = 0
    private var generatedFiles = 0
    private val exported = mutableListOf<DeckId>()
    private val shownMessages = mutableListOf<DeckMessage>()

    private var options by mutableStateOf<DeckOptionsState?>(null)
    private val optionsActions =
        object : DeckOptionsActions {
            override fun openOptions(deck: DeckItem) {
                options = DeckOptionsState.Loaded(deck, StudyOptions(StudyCounts(3, 20, null), StudyCounts(0, 0, null), 5, 120))
            }

            override fun closeOptions() {
                options = null
            }
        }

    private var documents by mutableStateOf<DeckDocumentsState?>(null)
    private val addedDocuments = mutableListOf<DeckId>()
    private val removedDocuments = mutableListOf<Long>()
    private val documentActions =
        object : DeckDocumentActions {
            override fun addDocument(
                id: DeckId,
                uri: String,
            ) = error("the screen adds through the document picker")

            override fun openDocuments(deck: DeckItem) {
                documents =
                    DeckDocumentsState(
                        deck,
                        listOf(SourceDocumentInfo(4, "Teilnehmerunterlage", SourceKind.PDF, 82, 169_000, Instant.EPOCH)),
                    )
            }

            override fun removeDocument(documentId: Long) {
                removedDocuments += documentId
            }

            override fun closeDocuments() {
                documents = null
            }
        }

    private var addingDocument = false
    private var discovered = 0

    private fun show(
        state: DecksUiState,
        fontScale: Float = 1f,
        message: DeckMessage? = null,
    ) = compose.setThemed(fontScale) { Screen(state, message) }

    @Composable
    private fun Screen(
        state: DecksUiState,
        message: DeckMessage? = null,
    ) {
        DecksScreen(
            state,
            onStart = { deck, start -> started += deck to start },
            onBrowse = { browsed += it },
            onAcknowledgeKeyLoss = { acknowledged++ },
            onRetry = { retried++ },
            onOpenApiKey = { openedKeySettings++ },
            onImportFile = { importedFiles++ },
            onGenerateFile = { generatedFiles++ },
            onExport = { exported += it },
            message = message,
            onMessageShown = { shownMessages += it },
            management = management,
            options = options,
            optionsActions = optionsActions,
            documents = documents,
            documentActions = documentActions,
            onAddDocument = { addedDocuments += it },
            addingDocument = addingDocument,
            job = job,
            onResumeJob = { jobCalls += "resume" },
            onDiscardJob = { jobCalls += "discard" },
            onDiscover = { discovered++ },
        )
    }

    private var job: JobSummary? = null
    private val jobCalls = mutableListOf<String>()

    @Test
    fun anInterruptedGenerationIsOfferedToResumeOrDiscardAfterAsking() {
        job = JobSummary("San A Skript", nextChunk = 2, chunks = 5, cards = 12)
        show(DecksUiState.Empty)
        compose.onNodeWithText("Erstellung unterbrochen").assertIsDisplayed()
        compose.onNodeWithText("„San A Skript“: 2 von 5 Abschnitten fertig, 12 Karten bisher.").assertIsDisplayed()
        compose.onNodeWithText("Fortsetzen").performClick()

        compose.onNodeWithText("Verwerfen").performClick()
        compose.onNodeWithText("Erstellung verwerfen?").assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithText("Verwerfen").performClick()
        compose.onAllNodesWithText("Verwerfen").onLast().performClick()

        assertThat(jobCalls).containsExactly("resume", "discard").inOrder()
    }

    private val management = RecordingManagement()

    private class RecordingManagement : DeckManagement {
        val renamed = mutableListOf<Pair<DeckId, String>>()
        val categories = mutableListOf<Pair<DeckId, DeckCategory>>()
        val deleted = mutableListOf<DeckId>()

        override fun rename(
            deck: DeckItem,
            title: String,
        ) {
            renamed += deck.id to title
        }

        override fun changeCategory(
            deck: DeckItem,
            category: DeckCategory,
        ) {
            categories += deck.id to category
        }

        override fun delete(deck: DeckItem) {
            deleted += deck.id
        }

        override fun export(
            id: DeckId,
            uri: String,
        ) = error("the screen exports through the document picker")
    }

    private val own = sanA.copy(id = DeckId("eigen"), title = "Eigenes", origin = Deck.Origin.USER)

    @Test
    fun ownDecksAreMarkedAndReadWithTheirTitle() {
        show(DecksUiState.Content(listOf(own, sanA)))
        compose.onNode(hasText("Eigenes Deck") and hasText("Eigenes") and isHeading()).assertIsDisplayed()
        compose.onAllNodesWithText("Eigenes Deck").assertCountEquals(1)
    }

    @Test
    fun bundledDecksCanBeExportedAndRemovedButNotRenamed() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithContentDescription("Weitere Optionen für San A").performClick()
        compose.onNodeWithText("Umbenennen").assertDoesNotExist()
        compose.onNodeWithText("Bereich ändern").assertDoesNotExist()
        compose.onNodeWithText("Löschen").assertIsDisplayed()
        compose.onNodeWithText("Exportieren").performClick()
        assertThat(exported).containsExactly(sanA.id)
    }

    @Test
    fun removingABundledDeckSaysItCanBeAddedAgain() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithContentDescription("Weitere Optionen für San A").performClick()
        compose.onNodeWithText("Löschen").performClick()
        compose.onNodeWithText("unter „Decks entdecken“ jederzeit neu hinzufügen", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Löschen").performClick()
        assertThat(management.deleted).containsExactly(sanA.id)
    }

    @Test
    fun ownDecksOfferRenamingCategoryAndDeletion() {
        show(DecksUiState.Content(listOf(own)))
        compose.onNodeWithContentDescription("Weitere Optionen für Eigenes").performClick()
        compose.onNodeWithText("Exportieren").assertIsDisplayed()
        compose.onNodeWithText("Umbenennen").assertIsDisplayed()
        compose.onNodeWithText("Bereich ändern").assertIsDisplayed()
        compose.onNodeWithText("Löschen").assertIsDisplayed()
    }

    @Test
    fun renamingRejectsABlankTitle() {
        val saved = mutableListOf<String>()
        var dismissed = 0
        compose.setThemed { RenameForm("Eigenes", onSave = { saved += it }, onDismiss = { dismissed++ }) }
        compose.onNodeWithText("Beim Updaten aus einer Datei wird der Titel aus der Datei übernommen.").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextReplacement("   ")
        compose.onNodeWithText("Der Titel darf nicht leer sein und höchstens 200 Zeichen haben.").assertIsDisplayed()
        compose.onNodeWithText("Speichern").assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextReplacement("Neu")
        compose.onNodeWithText("Speichern").performClick()
        assertThat(saved).containsExactly("Neu")
        assertThat(dismissed).isEqualTo(1)
    }

    @Test
    fun ownDecksCanBeFiledUnderAnotherCategory() {
        show(DecksUiState.Content(listOf(own)))
        compose.onNodeWithContentDescription("Weitere Optionen für Eigenes").performClick()
        compose.onNodeWithText("Bereich ändern").performClick()
        compose.onNodeWithText("Verwaltung").performClick()
        compose.onNodeWithText("Speichern").performClick()
        assertThat(management.categories).containsExactly(own.id to DeckCategory.VERWALTUNG)
    }

    @Test
    fun deletingAsksFirstAndCancelDeletesNothing() {
        show(DecksUiState.Content(listOf(own)))
        compose.onNodeWithContentDescription("Weitere Optionen für Eigenes").performClick()
        compose.onNodeWithText("Löschen").performClick()
        compose.onNodeWithText("Deck löschen?").assertIsDisplayed()
        compose.onNodeWithText("„Eigenes“ wird mit allen Karten", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        assertThat(management.deleted).isEmpty()

        compose.onNodeWithContentDescription("Weitere Optionen für Eigenes").performClick()
        compose.onNodeWithText("Löschen").performClick()
        compose.onNodeWithText("Löschen").performClick()
        assertThat(management.deleted).containsExactly(own.id)
    }

    @Test
    fun settingUpShowsProgressAndNoDecks() {
        show(DecksUiState.SettingUp)
        compose.onNodeWithText("Decks werden eingerichtet …").assertIsDisplayed()
        compose.onNodeWithText("Lernen").assertDoesNotExist()
    }

    @Test
    fun failedSyncWithoutDecksShowsTheError() {
        show(DecksUiState.Failed)
        compose.onNodeWithText("Decks konnten nicht geladen werden").assertIsDisplayed()
    }

    @Test
    fun unreadableDeckListOffersARetry() {
        show(DecksUiState.LoadFailed)
        compose.onNodeWithText("Decks konnten nicht angezeigt werden").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(retried).isEqualTo(1)
    }

    @Test
    fun noDecksExplainsTheCatalogAndLinksThere() {
        show(DecksUiState.Empty)
        compose.onNodeWithText("Noch keine Decks").assertIsDisplayed()
        compose.onNodeWithText("„Decks entdecken“", substring = true).assertIsDisplayed()
        // A visible, labelled button in the empty list besides the "+" above, so new users find it.
        compose.onNodeWithText("Decks entdecken").assertIsDisplayed().performClick()
        assertThat(discovered).isEqualTo(1)
    }

    @Test
    fun theAddSheetOffersTheCatalogFirst() {
        show(DecksUiState.Content(listOf(own)))
        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        compose.onNodeWithText("Decks entdecken").performClick()
        assertThat(discovered).isEqualTo(1)
    }

    // Compose UI's German "close_sheet" is "Tabelle schließen" ("sheet" as in spreadsheet); TalkBack read it for the
    // scrim of every bottom sheet. Both sheets of the deck list now say "Menü schließen".
    @Test
    @Config(qualifiers = "de")
    fun theSheetsCloseWithAGermanLabelThatMakesSense() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        compose.onNodeWithContentDescription("Menü schließen").assertExists()
        compose.onNodeWithContentDescription("Tabelle schließen").assertDoesNotExist()
        // The label belongs to the scrim: its action closes the sheet.
        compose.onNodeWithContentDescription("Menü schließen").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil { compose.onAllNodesWithText("Deck-Datei importieren").fetchSemanticsNodes().isEmpty() }

        compose.onNodeWithText("Lernoptionen").performClick()
        compose.onNodeWithContentDescription("Menü schließen").assertExists()
    }

    @Test
    fun addingADeckOffersTheFileImport() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        compose.onNodeWithText("JSON-Datei, z. B. ein Export von dir oder einer anderen Person").assertIsDisplayed()

        compose.onNodeWithText("Deck-Datei importieren").performClick()

        assertThat(importedFiles).isEqualTo(1)
        compose.onNodeWithText("Deck-Datei importieren").assertDoesNotExist()
    }

    @Test
    fun addingADeckOffersTheGenerationFromADocument() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        compose.onNodeWithText("PDF, Text oder Markdown · nutzt deinen API-Schlüssel").assertIsDisplayed()

        compose.onNodeWithText("Aus Dokument erstellen").performClick()

        assertThat(generatedFiles).isEqualTo(1)
        compose.onNodeWithText("Aus Dokument erstellen").assertDoesNotExist()
    }

    @Test
    fun everyDeckCanGetAndLoseDocumentsFromItsMenu() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithContentDescription("Weitere Optionen für San A").performClick()
        compose.onNodeWithText("Unterlage hinzufügen").performClick()
        assertThat(addedDocuments).containsExactly(sanA.id)

        compose.onNodeWithContentDescription("Weitere Optionen für San A").performClick()
        compose.onNodeWithText("Unterlage entfernen").performClick()
        compose.onNodeWithText("Teilnehmerunterlage").assertIsDisplayed()
        compose.onNodeWithText("82 Seiten").assertIsDisplayed()
        compose.onNodeWithContentDescription("„Teilnehmerunterlage“ entfernen").performClick()
        assertThat(removedDocuments).isEmpty()
        compose.onNodeWithText("„Teilnehmerunterlage“ entfernen?").assertIsDisplayed()
        compose.onNodeWithText("Auszüge, die schon in Chats stehen, bleiben dort", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("Entfernen").onLast().performClick()
        assertThat(removedDocuments).containsExactly(4L)
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithText("Teilnehmerunterlage").assertDoesNotExist()
    }

    @Test
    fun cancellingTheRemovalKeepsTheDocument() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithContentDescription("Weitere Optionen für San A").performClick()
        compose.onNodeWithText("Unterlage entfernen").performClick()
        compose.onNodeWithContentDescription("„Teilnehmerunterlage“ entfernen").performClick()

        compose.onNodeWithText("Abbrechen").performClick()

        assertThat(removedDocuments).isEmpty()
        compose.onNodeWithText("Teilnehmerunterlage").assertIsDisplayed()
    }

    @Test
    fun whileADocumentIsAddedItShowsAndNoSecondOneStarts() {
        addingDocument = true
        show(DecksUiState.Content(listOf(sanA)))

        compose.onNodeWithText("Unterlage wird hinzugefügt …").assertIsDisplayed()
        compose.onNodeWithContentDescription("Weitere Optionen für San A").performClick()
        compose.onNodeWithText("Unterlage hinzufügen").assertIsNotEnabled()
        assertThat(addedDocuments).isEmpty()
    }

    @Test
    fun aDeckWithoutDocumentsSaysHowToAddOne() {
        documents = DeckDocumentsState(sanA, emptyList())
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithText("Dieser Stapel hat keine Unterlage", substring = true).assertIsDisplayed()
    }

    @Test
    fun savedGeneratedCardsSayWhetherTheDocumentWasKept() {
        show(DecksUiState.Content(listOf(sanA)), message = DeckMessage.Generated(12, AttachResult.NEEDS_ANDROID_15))
        compose.onNodeWithText("12 Karten gespeichert. Unterlagen-Suche für PDFs braucht Android 15").assertIsDisplayed()
    }

    @Test
    fun addingADocumentIsConfirmed() {
        show(DecksUiState.Content(listOf(sanA)), message = DeckMessage.DocumentAdded(AttachResult.ATTACHED))
        compose.onNodeWithText("Unterlage hinzugefügt", substring = true).assertIsDisplayed()
    }

    @Test
    fun anUnusableDocumentIsExplained() {
        show(DecksUiState.Content(listOf(sanA)), message = DeckMessage.DocumentUnusable(SourceProblem.ENCRYPTED))
        compose.onNodeWithText("Die PDF ist passwortgeschützt.").assertIsDisplayed()
    }

    @Test
    fun savedGeneratedCardsAreCounted() {
        show(DecksUiState.Content(listOf(sanA)), message = DeckMessage.Generated(12))
        compose.onNodeWithText("12 Karten gespeichert").assertIsDisplayed()
    }

    @Test
    fun aMessageIsShownOnceAsASnackbar() {
        val message = DeckMessage.Imported("Eigenes Deck")
        show(DecksUiState.Content(listOf(sanA)), message = message)
        compose.onNodeWithText("„Eigenes Deck“ importiert").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(10_000)
        compose.waitForIdle()
        assertThat(shownMessages).containsExactly(message)
    }

    @Test
    fun aFailedChangeIsShownAsASnackbar() {
        show(DecksUiState.Content(listOf(sanA)), message = DeckMessage.ChangeFailed())
        compose.onNodeWithText("Änderung fehlgeschlagen").assertIsDisplayed()
    }

    @Test
    fun exportOutcomesAreShownAsSnackbars() {
        show(DecksUiState.Content(listOf(sanA)), message = DeckMessage.ExportTooLarge())
        compose.onNodeWithText("Das Deck ist zu groß für eine Datei (höchstens 5 000 Karten und 4 MB).").assertIsDisplayed()
    }

    @Test
    fun aFailedDeletionIsShownAsASnackbar() {
        show(DecksUiState.Content(listOf(sanA)), message = DeckMessage.DeleteFailed())
        compose.onNodeWithText("Löschen fehlgeschlagen").assertIsDisplayed()
    }

    @Test
    fun deckShowsCountsProgressAndActions() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithText("San A").assertIsDisplayed()
        compose.onNodeWithText("3 fällig · 20 neu").assertIsDisplayed()
        compose.onNodeWithText("10 von 120 Karten gelernt").assertIsDisplayed()

        compose.onNodeWithText("Lernen").assertIsEnabled().performClick()
        compose.onNodeWithText("Karten").performClick()
        assertThat(started).containsExactly(sanA.id to DeckStart.Study())
        assertThat(browsed).containsExactly(sanA.id)
    }

    // Several decks each have "Karten", "Lernoptionen" and "Lernen": TalkBack reads the deck with the button, the
    // visible label first (ATF DuplicateSpeakableTextCheck; Voice Access still matches the visible label).
    @Test
    fun deckButtonsAreReadWithTheirDeck() {
        show(DecksUiState.Content(listOf(sanA, swim.copy(due = 0, new = 0))))
        listOf("Karten: San A", "Lernoptionen: San A", "Lernen: San A", "Karten: Schwimmabzeichen", "Trotzdem üben: Schwimmabzeichen")
            .forEach { compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(it)) }
        compose.onNodeWithContentDescription("Lernen: San A").performClick()
        assertThat(started).containsExactly(sanA.id to DeckStart.Study())
    }

    @Test
    fun theStudyOptionsStartTheChosenWayAndClose() {
        show(DecksUiState.Content(listOf(sanA)))
        compose.onNodeWithText("Lernoptionen").performClick()
        compose.onNodeWithText("Nur Multiple Choice (5)").performClick()
        compose.onNodeWithText("Für heute erledigt").assertIsDisplayed()
        compose.onNodeWithText("Trotzdem üben").performClick()

        assertThat(started).containsExactly(sanA.id to DeckStart.Practice(multipleChoiceOnly = true))
        assertThat(options).isNull()
        compose.onNodeWithText("Nur Multiple Choice (5)").assertDoesNotExist()
    }

    @Test
    fun deckWithNothingToStudyShowsWhenTheNextCardIsDue() {
        show(DecksUiState.Content(listOf(sanA.copy(due = 0, new = 0))))
        compose.onNodeWithText("Für heute erledigt\nNächste Karte in 45 min").assertIsDisplayed()
        compose.onNodeWithText("Lernen").assertDoesNotExist()
        compose.onNodeWithText("Trotzdem üben").performClick()
        assertThat(started).containsExactly(sanA.id to DeckStart.Practice())
    }

    @Test
    fun deckWithoutCardsHasNoProgressAndDisabledActions() {
        show(DecksUiState.Content(listOf(sanA.copy(due = 0, new = 0, seen = 0, cardCount = 0))))
        compose.onNodeWithText("Keine Karten").assertIsDisplayed()
        compose.onNodeWithText("Lernen").assertIsNotEnabled()
        compose.onNodeWithText("Trotzdem üben").assertDoesNotExist()
        compose.onNodeWithText("Lernoptionen").assertDoesNotExist()
        compose.onNodeWithText("Karten").assertIsNotEnabled()
    }

    @Test
    fun databaseKeyLossIsExplainedUntilAcknowledged() {
        show(DecksUiState.Content(listOf(sanA), keyLosses = setOf(KeyLoss.DATABASE)))
        compose.onNodeWithText("Daten wurden zurückgesetzt").assertIsDisplayed()
        compose.onNodeWithText("Der Schlüssel deiner verschlüsselten Daten", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Dein gespeicherter API-Schlüssel", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Zu den Einstellungen").assertDoesNotExist()

        compose.onNodeWithText("Verstanden").performClick()
        assertThat(acknowledged).isEqualTo(1)
    }

    @Test
    fun apiKeyLossLeadsToTheKeySettings() {
        show(DecksUiState.Content(listOf(sanA), keyLosses = setOf(KeyLoss.KEYSET)))
        compose.onNodeWithText("Dein gespeicherter API-Schlüssel", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Zu den Einstellungen").performClick()
        assertThat(openedKeySettings).isEqualTo(1)
    }

    @Test
    fun syncProblemsAreShownBesideTheDecks() {
        show(DecksUiState.Content(listOf(sanA), syncing = true, syncPartiallyFailed = true))
        compose.onNodeWithContentDescription("Decks werden aktualisiert").assertExists()
        compose.onNodeWithText("Einige mitgelieferte Decks konnten nicht aktualisiert werden.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("San A").assertIsDisplayed()
    }

    @Test
    fun disclaimerIsTheLastItem() {
        show(DecksUiState.Content(listOf(sanA, sanA.copy(id = DeckId("b")), sanA.copy(id = DeckId("c")))))
        val disclaimer = "Ersetzt keine Ausbildung. Im Notfall 112."
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(disclaimer))
        compose.onNodeWithText(disclaimer).assertIsDisplayed()
    }

    // Reachability (F.15): the lazy list offers scrolling by index (TalkBack scrolls it while swiping) and its end, the
    // last deck's buttons and the note below it, can be scrolled on screen with many decks at 200 % font.
    @Test
    fun theEndOfALongListIsReachableWithDoubleFontSize() {
        val decks = (1..12).map { sanA.copy(id = DeckId("deck-$it"), title = "Deck $it") }
        show(DecksUiState.Content(decks), fontScale = 2f)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasContentDescription("Lernen: Deck 12"))
        compose.onNodeWithContentDescription("Lernen: Deck 12").assertIsDisplayed()
        list.performScrollToNode(hasText("Ersetzt keine Ausbildung. Im Notfall 112."))
        compose.onNodeWithText("Ersetzt keine Ausbildung. Im Notfall 112.").assertIsDisplayed()
    }

    @Test
    fun studyIsReachableWithDoubleFontSize() {
        show(DecksUiState.Content(listOf(sanA)), fontScale = 2f)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Lernen"))
        compose.onNodeWithText("Lernen").assertIsDisplayed()
    }

    @Test
    fun allDeckButtonsFitWithDoubleFontSize() {
        show(DecksUiState.Content(listOf(sanA.copy(due = 0, new = 0))), fontScale = 2f)
        listOf("Karten", "Lernoptionen", "Trotzdem üben").forEach {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(it))
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        val card = compose.onNodeWithText("San A").fetchSemanticsNode().boundsInRoot
        val practice = compose.onNodeWithText("Trotzdem üben").fetchSemanticsNode().boundsInRoot
        assertThat(practice.right).isAtMost(
            card.left +
                compose
                    .onRoot()
                    .fetchSemanticsNode()
                    .boundsInRoot.width,
        )
    }

    // F.14: a "+" at the top right instead of the floating button at the end of the list; the top bar is pinned, so it
    // stays while the list scrolls.
    @Test
    fun theAddButtonIsAPlusInTheTopBarThatStaysWhileScrolling() {
        val decks = (1..8).map { sanA.copy(id = DeckId("deck-$it"), title = "Deck $it") }
        show(DecksUiState.Content(decks))
        val add = compose.onNodeWithContentDescription("Deck hinzufügen")
        add.assertIsDisplayed().assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        compose.onNodeWithText("Deck hinzufügen").assertDoesNotExist()
        val top = add.fetchSemanticsNode().boundsInRoot

        repeat(SWIPES_TO_END) { compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() } }

        add.assertIsDisplayed()
        assertThat(add.fetchSemanticsNode().boundsInRoot).isEqualTo(top)
        add.performClick()
        compose.onNodeWithText("Deck-Datei importieren").assertIsDisplayed()
    }

    // Nothing floats over the list any more: the last deck's buttons are not covered at the end.
    @Test
    fun theLastDeckEndsAboveTheBottomWithoutExtraClearance() {
        val decks = (1..4).map { sanA.copy(id = DeckId("deck-$it"), title = "Deck $it") }
        show(DecksUiState.Content(decks))
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Ersetzt keine Ausbildung. Im Notfall 112."))
        val list = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode().boundsInRoot
        val note = compose.onNodeWithText("Ersetzt keine Ausbildung. Im Notfall 112.").fetchSemanticsNode().boundsInRoot
        assertThat(list.bottom - note.bottom).isLessThan(with(compose.density) { 40.dp.toPx() })
    }

    private val swim = sanA.copy(id = DeckId("swim"), title = "Schwimmabzeichen", category = DeckCategory.SCHWIMMEN)

    private fun header(category: String) = compose.onNode(hasText(category) and isHeading())

    private fun chip(label: String) = compose.onNode(hasText(label) and isSelectable())

    @Test
    fun decksAreListedUnderCategoryHeadingsInTheFixedOrder() {
        show(DecksUiState.Content(listOf(sanA, swim)))
        header("Schwimmen").assertIsDisplayed()
        header("Sanitätswesen").assertIsDisplayed()
        header("Einsatz").assertDoesNotExist()
        val headings = compose.onAllNodes(isHeading()).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString() }
        assertThat(headings).containsExactly("Schwimmen", "Schwimmabzeichen", "Sanitätswesen", "San A").inOrder()
    }

    @Test
    fun aSingleCategoryHasAHeadingButNoFilter() {
        show(DecksUiState.Content(listOf(sanA)))
        header("Sanitätswesen").assertIsDisplayed()
        chip("Alle").assertDoesNotExist()
        compose.onAllNodes(isSelectable()).assertCountEquals(0)
    }

    @Test
    fun aChipShowsOnlyItsCategoryAndAllShowsEverythingAgain() {
        show(DecksUiState.Content(listOf(sanA, swim)))
        chip("Alle").assertIsSelected()
        chip("Sanitätswesen").assertIsNotSelected()
        chip("Einsatz").assertDoesNotExist()

        chip("Schwimmen").performClick()
        chip("Schwimmen").assertIsSelected()
        chip("Alle").assertIsNotSelected()
        compose.onNodeWithText("Schwimmabzeichen").assertIsDisplayed()
        compose.onNodeWithText("San A").assertDoesNotExist()

        chip("Alle").performClick()
        compose.onNodeWithText("San A").assertIsDisplayed()
        compose.onNodeWithText("Schwimmabzeichen").assertIsDisplayed()
    }

    @Test
    fun theChosenCategorySurvivesRecreation() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { DlrgTheme { Screen(DecksUiState.Content(listOf(sanA, swim))) } }
        chip("Schwimmen").performClick()

        restoration.emulateSavedInstanceStateRestore()

        chip("Schwimmen").assertIsSelected()
        compose.onNodeWithText("San A").assertDoesNotExist()
    }

    @Test
    fun whenTheChosenCategoryEmptiesAllDecksAreShown() {
        var state by mutableStateOf<DecksUiState>(DecksUiState.Content(listOf(sanA, swim, own)))
        compose.setThemed { Screen(state) }
        chip("Schwimmen").performClick()

        state = DecksUiState.Content(listOf(sanA, own.copy(category = DeckCategory.VERWALTUNG)))

        chip("Alle").assertIsSelected()
        compose.onNodeWithText("San A").assertIsDisplayed()
    }

    @Test
    fun aDeckAddedAboveTheFirstCategoryIsShownAtTheTop() {
        var state by mutableStateOf<DecksUiState>(DecksUiState.Content(listOf(sanA)))
        compose.setThemed { Screen(state) }

        state = DecksUiState.Content(listOf(sanA, swim))

        header("Schwimmen").assertIsDisplayed()
    }

    private companion object {
        /** More than enough to reach the end of four decks, even with double font size. */
        const val SWIPES_TO_END = 10
    }
}
