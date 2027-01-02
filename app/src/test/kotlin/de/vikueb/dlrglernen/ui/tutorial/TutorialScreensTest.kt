package de.vikueb.dlrglernen.ui.tutorial

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.session.StudyCounts
import de.vikueb.dlrglernen.domain.session.StudyOptions
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.ui.ai.GenerationAccess
import de.vikueb.dlrglernen.ui.decks.DeckItem
import de.vikueb.dlrglernen.ui.decks.DeckOptionsActions
import de.vikueb.dlrglernen.ui.decks.DeckOptionsState
import de.vikueb.dlrglernen.ui.decks.DecksScreen
import de.vikueb.dlrglernen.ui.decks.DecksUiState
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.setThemed
import de.vikueb.dlrglernen.ui.settings.SettingsScreen
import de.vikueb.dlrglernen.ui.settings.SettingsUiState
import de.vikueb.dlrglernen.ui.study.AnswerInputState
import io.mockk.every
import io.mockk.mockk
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real screens under the tutorial's spotlight, with their sheets and dialogs. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class TutorialScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val moments = mutableListOf<StudyMoment>()
    private var stop by mutableStateOf(TutorialStop.ADD_DECK)

    private fun show(content: @Composable () -> Unit) =
        compose.setThemed {
            val guide = TutorialGuide(stop, moments::add, onNext = { calls += "next" }, onSkip = { calls += "skip" })
            CompositionLocalProvider(LocalTutorialGuide provides guide) {
                SpotlightBox(stop.focus(arrived = true), remember { Spotlight() }) { Column { content() } }
            }
        }

    private fun click(text: String) = compose.onNodeWithText(text).performClick()

    private fun deck(
        id: String,
        due: Int,
    ) = DeckItem(DeckId(id), id, "", due, 0, 5, 10, NextDue.Tomorrow, DeckCategory.EINSATZ, Deck.Origin.USER)

    private fun showDecks(
        vararg decks: DeckItem,
        generation: GenerationAccess = GenerationAccess.NEEDS_KEY,
    ) {
        var options by mutableStateOf<DeckOptionsState?>(null)
        show {
            DecksScreen(
                if (decks.isEmpty()) DecksUiState.Empty else DecksUiState.Content(decks.toList()),
                onStart = { deck, _ -> calls += "start ${deck.value}" },
                onBrowse = { calls += "browse" },
                onAcknowledgeKeyLoss = {},
                onRetry = {},
                onOpenApiKey = {},
                onImportFile = { calls += "import" },
                onGenerateFile = { calls += "generate" },
                generation = generation,
                onExport = {},
                message = null,
                onMessageShown = {},
                management = mockk(relaxed = true),
                options = options,
                optionsActions =
                    object : DeckOptionsActions {
                        override fun openOptions(deck: DeckItem) {
                            options =
                                DeckOptionsState.Loaded(deck, StudyOptions(StudyCounts(3, 0, null), StudyCounts(0, 0, null), 0, 10), null)
                        }

                        override fun closeOptions() {
                            options = null
                        }
                    },
            )
        }
    }

    @Test
    fun onlyThePlusReactsAndInItsSheetOnlyTheImport() {
        showDecks()
        click("Deck-Datei importieren")
        assertThat(calls).isEmpty()

        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        compose.onNodeWithText("Tippe auf den umrandeten Eintrag", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Mit einem API-Schlüssel", substring = true).assertExists()
        compose.onNodeWithText("Aus Dokument erstellen").performClick()
        assertThat(calls).isEmpty()
        compose.onNodeWithText("JSON-Datei", substring = true).performClick()

        assertThat(calls).containsExactly("import")
        compose.onNodeWithText("JSON-Datei", substring = true).assertDoesNotExist()
    }

    @Test
    fun withAKeyTheAiMayCreateTheCardsToo() {
        showDecks(generation = GenerationAccess.AVAILABLE)
        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        compose.onNodeWithText("lass die AI Karten", substring = true).assertExists()
        click("Aus Dokument erstellen")
        assertThat(calls).containsExactly("generate")
    }

    @Test
    fun theModelOnTheDeviceCreatesNoCardsAndTheTutorialSaysSo() {
        showDecks(generation = GenerationAccess.NOT_WITH_PROVIDER)
        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        compose.onNodeWithText("Das Modell auf dem Gerät kann das nicht.", substring = true).assertExists()
        click("Aus Dokument erstellen")
        assertThat(calls).isEmpty()
    }

    @Test
    fun backClosesTheSheetAndStaysAtTheStop() {
        showDecks()
        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        click("Zurück")
        assertThat(calls).isEmpty()
        compose.onNodeWithText("JSON-Datei", substring = true).assertDoesNotExist()
    }

    @Test
    fun withoutAFileTheSheetClosesAndTheTutorialGoesOn() {
        showDecks()
        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        click("Weiter")
        assertThat(calls).containsExactly("next")
        compose.onNodeWithText("JSON-Datei", substring = true).assertDoesNotExist()
    }

    @Test
    fun theSheetOffersToSkipToo() {
        showDecks()
        compose.onNodeWithContentDescription("Deck hinzufügen").performClick()
        click("Tutorial überspringen")
        click("Überspringen")
        assertThat(calls).containsExactly("skip")
    }

    @Test
    fun learningStartsWithTheFirstDeckThatHasSomethingToLearn() {
        stop = TutorialStop.LEARN
        showDecks(deck("Erledigt", due = 0), deck("Offen", due = 3))
        compose.onNodeWithContentDescription("Karten: Offen").performClick()
        assertThat(calls).isEmpty()
        compose.onNodeWithContentDescription("Lernen: Offen").performClick()
        assertThat(calls).containsExactly("start Offen")
    }

    @Test
    fun theOptionsCanBeLookedAtButNotStarted() {
        stop = TutorialStop.OPTIONS
        showDecks(deck("Offen", due = 3))
        compose.onNodeWithContentDescription("Lernoptionen: Offen").performClick()
        click("Trotzdem üben")
        assertThat(calls).isEmpty()
        click("Weiter")
        assertThat(calls).containsExactly("next")
        compose.onNodeWithText("Trotzdem üben").assertDoesNotExist()
    }

    @Test
    fun theUpdateSwitchScrollsIntoViewAndIsTheRealOne() {
        stop = TutorialStop.UPDATES
        show {
            SettingsScreen(
                "1.2.3",
                SettingsUiState(),
                mockk(relaxed = true) {
                    every { setUpdateCheck(any()) } answers { calls += "check ${firstArg<Boolean>()}" }
                },
                {},
                { calls += "privacy" },
                {},
                {},
                {},
            )
        }
        compose.onNodeWithText("Nach Updates suchen").assertIsDisplayed()
        click("Datenschutz")
        assertThat(calls).isEmpty()
        click("Nach Updates suchen")
        assertThat(calls).containsExactly("check true")
    }

    @Test
    fun withoutADeckTheBarOffersACardToTry() {
        compose.setThemed {
            TutorialBar(
                TutorialState.Showing(TutorialStop.LEARN),
                TutorialPlace(),
                remember { Spotlight() },
                mockk(relaxed = true),
                onBack = { calls += "back" },
                onNext = { calls += "next" },
                onTrialCard = { calls += "trial" },
            )
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        listOf("Übungskarte ausprobieren", "Weiter", "Zurück").forEach { click(it) }
        assertThat(calls).containsExactly("trial", "next", "back").inOrder()
    }

    private fun showTrialCard(input: AnswerInputState) {
        stop = TutorialStop.STUDY
        var current by mutableStateOf(input)
        show { TrialCardScreen(current, { current = AnswerInputState(it) }, onBack = { calls += "back" }) }
    }

    @Test
    fun theTrialCardReportsWhatHappensAndCanBeSwiped() {
        showTrialCard(AnswerInputState(AnswerInput.SWIPE))
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertThat(calls).isEmpty()
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithText("112").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertThat(moments).containsExactly(StudyMoment.QUESTION, StudyMoment.REVEALED, StudyMoment.ANSWERED).inOrder()
    }

    @Test
    fun theTrialCardTurnsBackWithoutTheTutorialGoingOn() {
        showTrialCard(AnswerInputState(AnswerInput.SWIPE))
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNode(hasScrollAction()).performTouchInput { swipeDown() }
        compose.waitForIdle()
        compose.onNodeWithText("112").assertDoesNotExist()
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithText("112").assertIsDisplayed()
        assertThat(moments)
            .containsExactly(StudyMoment.QUESTION, StudyMoment.REVEALED, StudyMoment.TURNED_BACK, StudyMoment.REVEALED)
            .inOrder()
    }

    @Test
    fun theTrialCardAsksHowToAnswerLikeStudying() {
        showTrialCard(AnswerInputState(ask = true))
        compose.onNodeWithText("Wie möchtest du antworten?").assertDoesNotExist()
        click("Antwort zeigen")
        click("Nur Knöpfe")
        click("Übernehmen")
        click("Gewusst")
        compose.waitForIdle()
        assertThat(moments.last()).isEqualTo(StudyMoment.ANSWERED)
    }
}
