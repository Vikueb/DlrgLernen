package de.vikueb.dlrglernen.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.decks.DeckStart
import de.vikueb.dlrglernen.ui.incoming.IncomingFileActions
import de.vikueb.dlrglernen.ui.incoming.IncomingUiState
import de.vikueb.dlrglernen.ui.incoming.PendingJob
import de.vikueb.dlrglernen.ui.navigation.AppScreens
import de.vikueb.dlrglernen.ui.navigation.ExamRoute
import de.vikueb.dlrglernen.ui.theme.DlrgTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class DlrgLernenRootTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show() = compose.setContent { DlrgTheme { DlrgLernenRoot(FakeScreens) } }

    private var incoming by mutableStateOf<IncomingUiState?>(null)
    private val incomingCalls = mutableListOf<String>()
    private val incomingActions =
        object : IncomingFileActions {
            override fun chooseDeck() {
                incomingCalls += "choose deck"
            }

            override fun attach(deck: DeckId) {
                incomingCalls += "attach ${deck.value}"
            }

            override fun dismiss() {
                incomingCalls += "dismiss"
                incoming = null
            }

            override fun resumeJob() {
                incomingCalls += "resume"
            }

            override fun askDiscard() {
                incomingCalls += "ask discard"
            }

            override fun discardAndCreate() {
                incomingCalls += "discard"
            }

            override fun cancelDiscard() {
                incomingCalls += "cancel discard"
            }
        }

    private fun showWithIncoming() =
        compose.setContent { DlrgTheme { DlrgLernenRoot(FakeScreens, incoming = incoming, incomingActions = incomingActions) } }

    private val shared = "content://files.example/document/7"

    @Test
    fun aDecksDocumentsOpenFromTheDeckListAndLeadBack() {
        show()
        compose.onNodeWithText("manage documents").performClick()
        compose.onNodeWithText("documents of san-a").assertIsDisplayed()
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun theChatOpensItsDecksDocumentsAndIsThereAgainAfterwards() {
        show()
        compose.onNodeWithText("study san-a").performClick()
        compose.onNodeWithText("chat c1").performClick()
        compose.onNodeWithText("documents from chat").performClick()
        compose.onNodeWithText("documents of san-a").assertIsDisplayed()
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("chat san-a c1").assertIsDisplayed()
    }

    @Test
    fun theCatalogOpensFromTheDeckListAndLeadsBack() {
        show()
        compose.onNodeWithText("discover").performClick()
        compose.onNodeWithText("catalog screen").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun aReceivedDeckFileOpensTheImportOnce() {
        showWithIncoming()
        incoming = IncomingUiState.OpenDeckFile(shared)
        compose.onNodeWithText("importing $shared").assertIsDisplayed()
        assertThat(incomingCalls).containsExactly("dismiss")

        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun aReceivedDocumentOffersToCreateADeckAboveTheCurrentScreen() {
        showWithIncoming()
        compose.onNodeWithText("study san-a").performClick()
        incoming = IncomingUiState.ChooseAction(shared, PendingJob.None)

        compose.onNodeWithText("Datei öffnen").assertIsDisplayed()
        compose.onNodeWithText("Deck aus Dokument erstellen").performClick()

        compose.onNodeWithText("generating $shared").assertIsDisplayed()
        assertThat(incomingCalls).containsExactly("dismiss")
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("studying san-a").assertIsDisplayed()
    }

    @Test
    fun aReceivedDocumentCanJoinADeckInstead() {
        showWithIncoming()
        incoming = IncomingUiState.ChooseAction(shared, PendingJob.None)
        compose.onNodeWithText("Als Unterlage zu einem Deck hinzufügen").performClick()
        assertThat(incomingCalls).containsExactly("choose deck")
    }

    @Test
    fun afterDiscardingTheGenerationOpensWithTheReceivedFile() {
        showWithIncoming()
        incoming = IncomingUiState.OpenGenerate(shared)
        compose.onNodeWithText("generating $shared").assertIsDisplayed()
        assertThat(incomingCalls).containsExactly("dismiss")
    }

    @Test
    fun resumingOpensTheInterruptedGeneration() {
        showWithIncoming()
        incoming = IncomingUiState.OpenResume
        compose.onNodeWithText("generating dlrg-job:resume").assertIsDisplayed()
        assertThat(incomingCalls).containsExactly("dismiss")
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun anOpenGenerationIsNotReplacedByAReceivedDocument() {
        showWithIncoming()
        compose.onNodeWithText("generate file").performClick()
        incoming = IncomingUiState.ChooseAction(shared, PendingJob.None)
        compose.onNodeWithText("Deck aus Dokument erstellen").assertDoesNotExist()
        compose.onNodeWithText("Es läuft schon eine Erstellung", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Abbrechen").performClick()
        assertThat(incomingCalls).containsExactly("dismiss")
        compose.onNodeWithText("generating", substring = true).assertIsDisplayed()
    }

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun startsOnTheDecksWithTheBottomBar() {
        show()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
        compose.onNodeWithText("Decks").assertIsSelected()
        compose.onNodeWithText("Statistik").assertIsDisplayed()
        compose.onNodeWithText("Einstellungen").assertIsDisplayed()
    }

    @Test
    fun backFromATabLeadsToTheDecks() {
        show()
        compose.onNodeWithText("Statistik").performClick()
        compose.onNodeWithText("stats screen").assertIsDisplayed()
        compose.onNodeWithText("Einstellungen").performClick()
        compose.onNodeWithText("settings screen").assertIsDisplayed()

        pressBack()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun studyingIsFullScreenWithoutTheBottomBar() {
        show()
        compose.onNodeWithText("study san-a").performClick()
        compose.onNodeWithText("studying san-a").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()

        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertIsDisplayed()
    }

    @Test
    fun theMultipleChoiceFilterReachesStudyAndPractice() {
        show()
        compose.onNodeWithText("study mc").performClick()
        compose.onNodeWithText("studying san-a mc").assertIsDisplayed()
        compose.onNodeWithText("back").performClick()

        compose.onNodeWithText("practise mc").performClick()
        compose.onNodeWithText("practising san-a true ").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()
        compose.onNodeWithText("chat c1").performClick()
        compose.onNodeWithText("chat san-a c1").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun theWrongAnswersOfAnExamArePractisedAndBackReturnsToTheResult() {
        show()
        compose.onNodeWithText("exam").performClick()
        compose.onNodeWithText("exam san-a 20 75").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()
        compose.onNodeWithText("practise wrong").performClick()
        compose.onNodeWithText("practising san-a false c1, c2").assertIsDisplayed()

        pressBack()
        compose.onNodeWithText("exam san-a 20 75").assertIsDisplayed()
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun aDoubleTapNavigatesOnlyOnce() {
        show()
        compose.onNodeWithText("study san-a twice").performClick()
        compose.onNodeWithText("studying san-a").assertIsDisplayed()

        pressBack()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
        compose.onNodeWithText("browse san-a").performClick()
        compose.onNodeWithText("browsing san-a").assertIsDisplayed()
        compose.onNodeWithText("open c1 twice").performClick()

        pressBack()
        compose.onNodeWithText("browsing san-a").assertIsDisplayed()
    }

    @Test
    fun browsingLeadsToTheDetailAndBackToTheDecks() {
        show()
        compose.onNodeWithText("browse san-a").performClick()
        compose.onNodeWithText("browsing san-a").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()
        compose.onNodeWithText("open c1").performClick()
        compose.onNodeWithText("detail san-a c1").assertIsDisplayed()

        pressBack()
        compose.onNodeWithText("browsing san-a").assertIsDisplayed()
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun theApiKeyIsFullScreenAboveTheSettings() {
        show()
        compose.onNodeWithText("Einstellungen").performClick()
        compose.onNodeWithText("open key").performClick()
        compose.onNodeWithText("api key screen").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()

        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("settings screen").assertIsDisplayed()
    }

    @Test
    fun theOnDeviceModelIsFullScreenAboveTheSettings() {
        show()
        compose.onNodeWithText("Einstellungen").performClick()
        compose.onNodeWithText("open model").performClick()
        compose.onNodeWithText("model screen").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()

        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("settings screen").assertIsDisplayed()
    }

    @Test
    fun thePrivacyNoticeIsFullScreenAboveTheSettings() {
        show()
        compose.onNodeWithText("Einstellungen").performClick()
        compose.onNodeWithText("open privacy").performClick()
        compose.onNodeWithText("privacy screen").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()

        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("settings screen").assertIsDisplayed()
    }

    @Test
    fun aLostApiKeyLeadsFromTheDecksToTheKeyScreen() {
        show()
        compose.onNodeWithText("key from decks").performClick()
        compose.onNodeWithText("api key screen").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun theChatOpensFullScreenFromStudyAndBackKeepsTheStudy() {
        show()
        compose.onNodeWithText("study san-a").performClick()
        compose.onNodeWithText("chat c1").performClick()
        compose.onNodeWithText("chat san-a c1").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()

        compose.onNodeWithText("key from chat").performClick()
        compose.onNodeWithText("api key screen").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("studying san-a").assertIsDisplayed()
    }

    @Test
    fun theChatOpensFromTheCardDetail() {
        show()
        compose.onNodeWithText("browse san-a").performClick()
        compose.onNodeWithText("open c1").performClick()
        compose.onNodeWithText("chat from detail").performClick()
        compose.onNodeWithText("chat san-a c1").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("detail san-a c1").assertIsDisplayed()
    }

    @Test
    fun aPickedFileOpensTheImportFullScreenAndDoneReturnsToTheDecks() {
        show()
        compose.onNodeWithText("import file").performClick()
        compose.onNodeWithText("importing content://docs/1").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()

        compose.onNodeWithText("import done").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
        compose.onNodeWithText("import file").performClick()
        compose.onNodeWithText("back").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun aPickedDocumentOpensTheGenerationAndDoneReturnsToTheDecks() {
        show()
        compose.onNodeWithText("generate file").performClick()
        compose.onNodeWithText("generating content://docs/9").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertDoesNotExist()
        compose.onNodeWithText("key from generate").performClick()
        compose.onNodeWithText("api key screen").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("generate done").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()

        compose.onNodeWithText("generate file").performClick()
        compose.onNodeWithText("models from generate").performClick()
        compose.onNodeWithText("settings screen").assertIsDisplayed()
    }

    @Test
    fun aFilePickedWhileTheDecksAreOnlyStartedOpensTheImportOnce() {
        show()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
        // The picker's result arrives before the activity is resumed again.
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.runOnUiThread { repeat(2) { FakeScreens.importFile?.invoke("content://docs/2") } }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.onNodeWithText("importing content://docs/2").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
    }

    @Test
    fun anUnavailableModelLeadsToTheSettingsTab() {
        show()
        compose.onNodeWithText("study san-a").performClick()
        compose.onNodeWithText("chat c1").performClick()
        compose.onNodeWithText("models from chat").performClick()
        compose.onNodeWithText("settings screen").assertIsDisplayed()
        compose.onNodeWithText("Einstellungen").assertIsSelected()
    }

    @Test
    fun emptyStatisticsLeadToTheDecksTab() {
        show()
        compose.onNodeWithText("Statistik").performClick()
        compose.onNodeWithText("to decks").performClick()
        compose.onNodeWithText("decks screen").assertIsDisplayed()
        compose.onNodeWithText("Decks").assertIsSelected()
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp")
    fun wideScreensUseANavigationRail() {
        show()
        compose.onNodeWithText("Statistik").performClick()
        compose.onNodeWithText("stats screen").assertIsDisplayed()
        compose.onNodeWithText("Statistik").assertIsSelected()
        // Rail items are stacked vertically; bottom bar items sit side by side.
        assertThat(top("Statistik")).isGreaterThan(top("Decks"))
    }

    @Test
    fun narrowScreensUseABottomBar() {
        show()
        assertThat(top("Statistik")).isEqualTo(top("Decks"))
    }

    private fun top(text: String) =
        compose
            .onNodeWithText(text)
            .fetchSemanticsNode()
            .boundsInRoot.top

    private object FakeScreens : AppScreens {
        /** The deck list's import callback, as a file picker would call it. */
        var importFile: ((String) -> Unit)? = null

        @Composable
        override fun Decks(
            onStart: (DeckId, DeckStart) -> Unit,
            onBrowse: (DeckId) -> Unit,
            onOpenApiKey: () -> Unit,
            onImport: (String) -> Unit,
            onGenerate: (String) -> Unit,
            onDiscover: () -> Unit,
            onManageDocuments: (DeckId) -> Unit,
        ) = Column {
            importFile = onImport
            Button(onClick = onDiscover) { Text("discover") }
            Button(onClick = { onManageDocuments(DeckId("san-a")) }) { Text("manage documents") }
            Text("decks screen")
            Button(onClick = { onImport("content://docs/1") }) { Text("import file") }
            Button(onClick = { onGenerate("content://docs/9") }) { Text("generate file") }
            Button(onClick = { onStart(DeckId("san-a"), DeckStart.Study()) }) { Text("study san-a") }
            Button(onClick = { repeat(2) { onStart(DeckId("san-a"), DeckStart.Study()) } }) { Text("study san-a twice") }
            Button(onClick = { onStart(DeckId("san-a"), DeckStart.Study(multipleChoiceOnly = true)) }) { Text("study mc") }
            Button(onClick = { onStart(DeckId("san-a"), DeckStart.Practice(multipleChoiceOnly = true)) }) { Text("practise mc") }
            Button(onClick = { onStart(DeckId("san-a"), DeckStart.Exam(questions = 20, passPercent = 75)) }) { Text("exam") }
            Button(onClick = { onBrowse(DeckId("san-a")) }) { Text("browse san-a") }
            Button(onClick = onOpenApiKey) { Text("key from decks") }
        }

        @Composable
        override fun Study(
            deckId: String,
            multipleChoiceOnly: Boolean,
            onBack: () -> Unit,
            onOpenChat: (CardId) -> Unit,
        ) = Column {
            Text("studying $deckId" + if (multipleChoiceOnly) " mc" else "")
            Button(onClick = onBack) { Text("back") }
            Button(onClick = { onOpenChat(CardId("c1")) }) { Text("chat c1") }
        }

        @Composable
        override fun Practice(
            deckId: String,
            multipleChoiceOnly: Boolean,
            cardIds: List<CardId>,
            onBack: () -> Unit,
            onOpenChat: (CardId) -> Unit,
        ) = Column {
            Text("practising $deckId $multipleChoiceOnly ${cardIds.joinToString { it.value }}")
            Button(onClick = onBack) { Text("back") }
            Button(onClick = { onOpenChat(CardId("c1")) }) { Text("chat c1") }
        }

        @Composable
        override fun Exam(
            route: ExamRoute,
            onBack: () -> Unit,
            onPracticeWrong: (List<CardId>) -> Unit,
        ) = Column {
            Text("exam ${route.deckId} ${route.questions} ${route.passPercent}")
            Button(onClick = onBack) { Text("back") }
            Button(onClick = { onPracticeWrong(listOf(CardId("c1"), CardId("c2"))) }) { Text("practise wrong") }
        }

        @Composable
        override fun CardBrowser(
            deckId: String,
            onOpen: (CardId) -> Unit,
            onBack: () -> Unit,
        ) = Column {
            Text("browsing $deckId")
            Button(onClick = { onOpen(CardId("c1")) }) { Text("open c1") }
            Button(onClick = { repeat(2) { onOpen(CardId("c1")) } }) { Text("open c1 twice") }
            Button(onClick = onBack) { Text("back") }
        }

        @Composable
        override fun CardDetail(
            deckId: String,
            cardId: String,
            onBack: () -> Unit,
            onOpenChat: () -> Unit,
        ) = Column {
            Text("detail $deckId $cardId")
            Button(onClick = onOpenChat) { Text("chat from detail") }
        }

        @Composable
        override fun CardChat(
            deckId: String,
            cardId: String,
            onBack: () -> Unit,
            onOpenApiKey: () -> Unit,
            onOpenModelChoice: () -> Unit,
            onManageDocuments: () -> Unit,
        ) = Column {
            Text("chat $deckId $cardId")
            Button(onClick = onManageDocuments) { Text("documents from chat") }
            Button(onClick = onBack) { Text("back") }
            Button(onClick = onOpenApiKey) { Text("key from chat") }
            Button(onClick = onOpenModelChoice) { Text("models from chat") }
        }

        @Composable
        override fun Stats(onGoToDecks: () -> Unit) =
            Column {
                Text("stats screen")
                Button(onClick = onGoToDecks) { Text("to decks") }
            }

        @Composable
        override fun Settings(
            onOpenApiKey: () -> Unit,
            onOpenPrivacy: () -> Unit,
            onOpenOnDeviceModel: () -> Unit,
        ) = Column {
            Text("settings screen")
            Button(onClick = onOpenApiKey) { Text("open key") }
            Button(onClick = onOpenPrivacy) { Text("open privacy") }
            Button(onClick = onOpenOnDeviceModel) { Text("open model") }
        }

        @Composable
        override fun OnDeviceModel(onBack: () -> Unit) =
            Column {
                Text("model screen")
                Button(onClick = onBack) { Text("back") }
            }

        @Composable
        override fun Privacy(onBack: () -> Unit) =
            Column {
                Text("privacy screen")
                Button(onClick = onBack) { Text("back") }
            }

        @Composable
        override fun Catalog(onBack: () -> Unit) =
            Column {
                Text("catalog screen")
                Button(onClick = onBack) { Text("back") }
            }

        @Composable
        override fun DeckDocuments(
            deckId: String,
            onBack: () -> Unit,
        ) = Column {
            Text("documents of $deckId")
            Button(onClick = onBack) { Text("back") }
        }

        @Composable
        override fun Import(
            uri: String,
            onBack: () -> Unit,
            onDone: () -> Unit,
        ) = Column {
            Text("importing $uri")
            Button(onClick = onBack) { Text("back") }
            Button(onClick = { repeat(2) { onDone() } }) { Text("import done") }
        }

        @Composable
        override fun Generate(
            uri: String,
            onBack: () -> Unit,
            onDone: () -> Unit,
            onOpenApiKey: () -> Unit,
            onOpenModelChoice: () -> Unit,
        ) = Column {
            Text("generating $uri")
            Button(onClick = onBack) { Text("back") }
            Button(onClick = { repeat(2) { onDone() } }) { Text("generate done") }
            Button(onClick = onOpenApiKey) { Text("key from generate") }
            Button(onClick = onOpenModelChoice) { Text("models from generate") }
        }

        @Composable
        override fun ApiKey(onBack: () -> Unit) =
            Column {
                Text("api key screen")
                Button(onClick = onBack) { Text("back") }
            }
    }
}
