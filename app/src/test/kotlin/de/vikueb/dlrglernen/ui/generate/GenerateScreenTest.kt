package de.vikueb.dlrglernen.ui.generate

import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotSelected
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.ai.EuroRange
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.ui.importing.SaveState
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class GenerateScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val actions = RecordingActions()
    private val navigated = mutableListOf<String>()

    private fun show(
        state: GenerateUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) {
        GenerateScreen(
            state,
            actions,
            GenerateNavigation(
                onBack = { navigated += "back" },
                onDone = { navigated += "done" },
                onOpenApiKey = { navigated += "key" },
                onOpenModelChoice = { navigated += "models" },
                onChooseOther = { navigated += "other" },
            ),
        )
    }

    private val sanA = DeckChoice(DeckId("san-a"), "San A", Deck.Origin.BUNDLED)

    private fun setup(
        hasKey: Boolean = true,
        title: String = "San A Skript",
        target: GenerateTarget = GenerateTarget.NewDeck,
        provider: AiProvider = AiProvider.ANTHROPIC,
        model: AiModelChoice = AiModelChoice.BALANCED,
    ) = GenerateUiState.Setup(
        DocumentInfo("San A Skript.pdf", pages = 82),
        title,
        DeckCategory.SANITAETSWESEN,
        target,
        model,
        EuroRange(120, 350),
        5,
        hasKey,
        listOf(sanA),
        provider,
    )

    private val qa = Card(CardId("x.a"), QuestionAnswer("Wann ist der Notruf zu wählen?", "Sofort"), Provenance.AI)
    private val mc = Card(CardId("x.m"), MultipleChoice("Was gehört dazu?", listOf("Decke", "Hammer"), setOf(0), "weil"), Provenance.AI)

    private fun review(
        selected: Set<CardId> = setOf(qa.id, mc.id),
        confirmation: AddConfirmation? = null,
    ) = GenerateUiState.Review(listOf(qa, mc), selected, 1, 2, listOf(21..40), false, confirmation)

    @Test
    fun theSetupShowsTheDocumentTheEuroRangeAndThePrivacyNote() {
        show(setup())
        compose.onNodeWithText("San A Skript.pdf").assertIsDisplayed()
        compose.onNodeWithText("PDF · 82 Seiten").assertIsDisplayed()
        scrollTo("Geschätzt ca. 1,20–3,50 € über dein Anthropic-Konto · ca. 5 Abschnitte, einige Minuten")
        scrollTo("Anthropic rechnet in US-Dollar ab", substring = true)
        scrollTo("Das Dokument wird zur Erstellung an Anthropic gesendet", substring = true)
        scrollTo("Karten erstellen").performClick()
        assertThat(actions.calls).containsExactly("start")
    }

    @Test
    fun aTinyCostIsShownAsBelowTenCents() {
        show(setup().copy(cost = EuroRange(10, 10), chunks = 1))
        scrollTo("Geschätzt unter 0,10 € über dein Anthropic-Konto · 1 Abschnitt, einige Minuten")
    }

    @Test
    fun theSetupChangesTitleTargetAndModel() {
        show(setup())
        compose.onNodeWithText("San A Skript").performTextReplacement("Neu")
        scrollTo("Gründlich (Opus)").performClick()
        scrollTo("Zu einem vorhandenen Deck hinzufügen").performClick()
        assertThat(actions.calls).containsExactly("title Neu", "model THOROUGH", "target san-a").inOrder()
    }

    @Test
    fun theCardMixIsASingleChoiceOfFourRowsWithMixedPreselected() {
        show(setup())
        scrollTo("Kartenart")
        val rows =
            listOf(
                "Gemischt (etwa ⅓ Multiple Choice)",
                "Überwiegend Multiple Choice (wie in der Prüfung)",
                "Nur Multiple Choice",
                "Nur Frage/Antwort",
            )
        rows.forEachIndexed { index, label ->
            scrollTo(label)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assert(if (index == 0) isSelected() else isNotSelected())
        }
        scrollTo("Nur Multiple Choice").performClick()
        scrollTo("Nur Frage/Antwort").performClick()
        assertThat(actions.calls).containsExactly("mix ONLY_MC", "mix ONLY_QA").inOrder()
    }

    @Test
    fun theChosenCardMixIsShownSelected() {
        show(setup().copy(cardMix = CardMix.MOSTLY_MC))
        scrollTo("Überwiegend Multiple Choice (wie in der Prüfung)").assert(isSelected())
        scrollTo("Gemischt (etwa ⅓ Multiple Choice)").assert(isNotSelected())
    }

    @Test
    fun anExistingTargetShowsTheDeckInsteadOfTheTitle() {
        show(setup(target = GenerateTarget.Existing(sanA)))
        compose.onNodeWithText("San A (mitgeliefert)").assertIsDisplayed()
        compose.onNodeWithText("Titel").assertDoesNotExist()
    }

    @Test
    fun aBlankTitleDisablesTheStart() {
        show(setup(title = " "))
        compose.onNodeWithText("Der Titel darf nicht leer sein", substring = true).assertIsDisplayed()
        scrollTo("Karten erstellen").assertIsNotEnabled()
    }

    @Test
    fun withoutAKeyItLeadsToTheSettingsInsteadOfTheCost() {
        show(setup(hasKey = false))
        scrollTo("API-Schlüssel fehlt")
        compose.onNodeWithText("Karten erstellen").assertDoesNotExist()
        compose.onNodeWithText("Geschätzt", substring = true).assertDoesNotExist()
        scrollTo("Zu den Einstellungen").performClick()
        assertThat(navigated).containsExactly("key")
    }

    @Test
    fun withGeminiTheSetupShowsGooglesModelsPricesAndPrivacyTerms() {
        show(setup(provider = AiProvider.GEMINI))
        scrollTo("Ausgewogen (Gemini Helium)").assert(isSelected())
        scrollTo("Gründlich (Gemini 4 Neon)").performClick()
        scrollTo("Geschätzt ca. 1,20–3,50 € über dein Google-Konto · ca. 5 Abschnitte, einige Minuten")
        scrollTo("In der kostenlosen Stufe kostet es nichts", substring = true)
        scrollTo("Das Dokument wird zur Erstellung an Google gesendet", substring = true)
        scrollTo("spätestens nach 48 Stunden automatisch", substring = true)
        scrollTo("außer im EWR, in der Schweiz und im Vereinigten Königreich", substring = true)
        scrollTo("Nur für Volljährige mit eigenem Google-Konto", substring = true)
        compose.onNodeWithText("Anthropic", substring = true).assertDoesNotExist()
        scrollTo("Karten erstellen").performClick()
        assertThat(actions.calls).containsExactly("model THOROUGH", "start").inOrder()
    }

    @Test
    fun withOpenAiTheSetupShowsOpenAisModelsPricesAndPrivacyTerms() {
        show(setup(provider = AiProvider.OPENAI))
        scrollTo("Ausgewogen (GPT-6.2 Sol)").assert(isSelected())
        scrollTo("über dein OpenAI-Konto", substring = true)
        scrollTo("OpenAIs Cache greift nicht immer", substring = true)
        scrollTo("Große PDFs kosten überproportional mehr", substring = true)
        scrollTo("Das Dokument wird zur Erstellung an OpenAI gesendet", substring = true)
        scrollTo("spätestens nach 2 Stunden automatisch", substring = true)
        scrollTo("ab 13 Jahren (oder dem Mindestalter deines Landes); unter 18 nur mit Zustimmung der Eltern", substring = true)
        compose.onNodeWithText("Anthropic", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Google", substring = true).assertDoesNotExist()
    }

    @Test
    fun withGeminiButNoGeminiKeyItAsksForThatKey() {
        show(setup(provider = AiProvider.GEMINI, hasKey = false))
        scrollTo("Hinterlege deinen API-Schlüssel für Google Gemini, um Karten zu erstellen.")
        compose.onNodeWithText("Karten erstellen").assertDoesNotExist()
        scrollTo("Zu den Einstellungen").performClick()
        assertThat(navigated).containsExactly("key")
    }

    @Test
    fun errorsOfAGeminiRunNameGoogle() {
        show(GenerateUiState.Paused(AiError.DocumentUnavailable, 1, 3, reupload = true, provider = AiProvider.GEMINI))
        compose.onNodeWithText("Das hochgeladene Dokument ist bei Google nicht mehr vorhanden.", substring = true).assertIsDisplayed()
    }

    @Test
    fun unusableDocumentsOfferAnotherFile() {
        show(GenerateUiState.Unusable(SourceProblem.TOO_MANY_PAGES))
        compose.onNodeWithText("Die PDF hat mehr als 150 Seiten. Teile sie bitte auf.").assertIsDisplayed()
        compose.onNodeWithText("Andere Datei wählen").performClick()
        assertThat(navigated).containsExactly("other")
    }

    @Test
    fun aLegacyEncodingAsksToSaveAsUtf8() {
        show(GenerateUiState.Unusable(SourceProblem.NOT_UTF8))
        compose.onNodeWithText("Bitte als UTF-8 speichern", substring = true).assertIsDisplayed()
    }

    @Test
    fun theProgressCanBeCancelledToReviewTheCardsSoFar() {
        show(GenerateUiState.Running(2, 5, 31, 21..40))
        compose.onNodeWithText("Abschnitt 2 von 5 · 31 Karten bisher").assertIsDisplayed()
        compose.onNodeWithText("Seiten 21–40").assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithText("Erstellung abbrechen?").assertIsDisplayed()
        compose.onNodeWithText("Bisherige Karten prüfen").performClick()
        assertThat(actions.calls).containsExactly("reviewSoFar")
    }

    @Test
    fun anAutomaticRetryCountsDownInTheProgress() {
        compose.mainClock.autoAdvance = false
        show(GenerateUiState.Running(2, 5, 31, 21..40, AutoRetry(AiError.RateLimited(null), seconds = 3)))
        compose.onNodeWithText("Neuer Versuch in 3 s").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Neuer Versuch in 2 s").assertIsDisplayed()
    }

    @Test
    fun theReasonOfAnAutomaticRetryIsAnnouncedOnceWithoutTheTickingSeconds() {
        show(GenerateUiState.Running(2, 5, 31, 21..40, AutoRetry(AiError.RateLimited(null), seconds = 3)))
        compose.onNodeWithText("Zu viele Anfragen – es geht gleich weiter").assert(isPoliteLiveRegion)
        compose.onNodeWithText("Neuer Versuch in 3 s").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
    }

    @Test
    fun anAutomaticRetryAfterAnOverloadSaysSo() {
        show(GenerateUiState.Running(2, 5, 31, 21..40, AutoRetry(AiError.Overloaded, seconds = 10)))
        compose.onNodeWithText("Dienst ausgelastet – es geht gleich weiter").assertIsDisplayed()
    }

    @Test
    fun anAutomaticRetryWithoutAConnectionSaysSo() {
        show(GenerateUiState.Running(2, 5, 31, 21..40, AutoRetry(AiError.Offline, seconds = 20)))
        compose.onNodeWithText("Keine Verbindung – es geht gleich weiter").assertIsDisplayed()
    }

    private val isPoliteLiveRegion = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    private fun resume(
        hasKey: Boolean = true,
        cards: Int = 12,
    ) = GenerateUiState.Resume(
        DocumentInfo("San A Skript.pdf", pages = 82),
        deckTitle = "San A Skript",
        existingDeck = false,
        nextChunk = 2,
        chunks = 5,
        cards = cards,
        model = AiModelChoice.BALANCED,
        provider = AiProvider.GEMINI,
        cardMix = CardMix.MIXED,
        cost = EuroRange(30, 90),
        hasKey = hasKey,
    )

    @Test
    fun aStoredJobShowsWhatIsLeftAndCanBeResumedReviewedOrDiscarded() {
        show(resume())
        compose.onNodeWithText("Erstellung fortsetzen").assertIsDisplayed()
        compose.onNodeWithText("Neues Deck „San A Skript“").assertIsDisplayed()
        compose.onNodeWithText("2 von 5 Abschnitten fertig · 12 Karten bisher").assertIsDisplayed()
        compose.onNodeWithText("Ausgewogen (Gemini Helium) · Gemischt (etwa ⅓ Multiple Choice)").assertIsDisplayed()
        compose.onNodeWithText("ca. 3 Abschnitte", substring = true).assertExists()
        compose.onNodeWithText("erneut hochgeladen", substring = true).assertExists()
        compose.onNodeWithText("Andere Datei wählen").assertDoesNotExist()

        compose.onNodeWithText("Fortsetzen").performScrollTo().performClick()
        compose.onNodeWithText("Mit bisherigen Karten weiter").performScrollTo().performClick()
        compose.onNodeWithText("Verwerfen").performScrollTo().performClick()
        assertThat(actions.calls).containsExactly("resume", "reviewSoFar").inOrder()
    }

    @Test
    fun unconfirmedGeminiTermsAreAskedBeforeStarting() {
        show(setup(provider = AiProvider.GEMINI).copy(termsRequired = true), fontScale = 2f)
        compose.onNodeWithText("Karten erstellen").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Bedingungen von Google einmal bestätigen").performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Ich bin mindestens 18 Jahre alt", substring = true) and isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("Bestätigen").performScrollTo().performClick()
        assertThat(actions.calls).containsExactly("confirm terms")
    }

    @Test
    fun aStoredGeminiJobWithUnconfirmedTermsCannotResumeYet() {
        show(resume().copy(termsRequired = true))
        compose.onNodeWithText("Fortsetzen").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Bedingungen von Google einmal bestätigen").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun discardingAStoredJobAsksFirst() {
        show(resume())
        compose.onNodeWithText("Verwerfen").performScrollTo().performClick()
        compose.onNodeWithText("Erstellung verwerfen?").assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        assertThat(actions.calls).isEmpty()

        compose.onNodeWithText("Verwerfen").performScrollTo().performClick()
        compose.onAllNodesWithText("Verwerfen")[1].performClick()
        assertThat(actions.calls).containsExactly("discard")
    }

    @Test
    fun withoutTheKeyAStoredJobCanOnlyBeDiscarded() {
        show(resume(hasKey = false, cards = 0))
        compose.onNodeWithText("Fortsetzen").assertDoesNotExist()
        compose.onNodeWithText("Mit bisherigen Karten weiter").assertDoesNotExist()
        compose.onNodeWithText("Zu den Einstellungen").performScrollTo().performClick()
        assertThat(navigated).containsExactly("key")
    }

    @Test
    fun backDuringTheUploadAsksBeforeLeaving() {
        show(GenerateUiState.Uploading)
        compose.onNodeWithText("Dokument wird hochgeladen …").assertIsDisplayed()
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Weiter erstellen").performClick()
        compose.onNodeWithText("Erstellung abbrechen?").assertDoesNotExist()
        assertThat(navigated).isEmpty()
    }

    @Test
    fun aRateLimitPauseWaitsBeforeTheRetry() {
        compose.mainClock.autoAdvance = false
        show(GenerateUiState.Paused(AiError.RateLimited(Duration.ofSeconds(2)), 1, 3))
        compose.onNodeWithText("Erneut versuchen (2 s)").assertIsNotEnabled()
        compose.mainClock.advanceTimeBy(2_500)
        compose.onNodeWithText("Erneut versuchen").assertIsEnabled().performClick()
        compose.onNodeWithText("Mit bisherigen Karten weiter").performClick()
        compose.onNodeWithText("Verwerfen").performClick()
        assertThat(actions.calls).containsExactly("retry", "reviewSoFar", "discard").inOrder()
    }

    @Test
    fun aLongRateLimitPauseCountsDownAMinuteAtMost() {
        compose.mainClock.autoAdvance = false
        show(GenerateUiState.Paused(AiError.RateLimited(Duration.ofHours(1)), 1, 3))
        compose.onNodeWithText("Erneut versuchen (60 s)").assertIsNotEnabled()
        compose.onNodeWithText("Bitte warte 60 Sekunden", substring = true).assertExists()
        compose.mainClock.advanceTimeBy(30_500)
        compose.onNodeWithText("Erneut versuchen (30 s)").assertIsNotEnabled()
        compose.mainClock.advanceTimeBy(30_000)
        compose.onNodeWithText("Erneut versuchen").assertIsEnabled()
    }

    @Test
    fun aPausedPdfRunWarnsThatRetryingCostsAgain() {
        show(GenerateUiState.Paused(AiError.Overloaded, 1, 3, reupload = true))
        compose.onNodeWithText("Ein neuer Versuch lädt das Dokument erneut hoch", substring = true).assertIsDisplayed()
    }

    @Test
    fun backWhilePausedWithCardsAsksBeforeDiscarding() {
        show(GenerateUiState.Paused(AiError.Overloaded, 1, 3))
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Karten verwerfen?").assertIsDisplayed()
        assertThat(navigated).isEmpty()
    }

    @Test
    fun backAfterAFailureWithoutCardsLeavesDirectly() {
        show(GenerateUiState.Failed(AiError.Unauthorized, 0))
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertThat(navigated).containsExactly("back")
    }

    @Test
    fun aKeyFailureLeadsToTheSettings() {
        show(GenerateUiState.Failed(AiError.Unauthorized, 0))
        compose.onNodeWithText("Zu den Einstellungen").performClick()
        compose.onNodeWithText("Mit bisherigen Karten weiter").assertDoesNotExist()
        assertThat(navigated).containsExactly("key")
    }

    @Test
    fun anUnavailableModelLeadsToTheModelChoiceAndKeepsTheCards() {
        show(GenerateUiState.Failed(AiError.ModelUnavailable, 4))
        compose.onNodeWithText("Mit bisherigen Karten weiter").performClick()
        compose.onNodeWithText("Zu den Einstellungen").performClick()
        assertThat(actions.calls).containsExactly("reviewSoFar")
        assertThat(navigated).containsExactly("models")
    }

    @Test
    fun theReviewSummarisesAndSelectsCards() {
        show(review(selected = setOf(qa.id)))
        compose.onNodeWithText("2 Karten erstellt · 1 Multiple Choice").assertIsDisplayed()
        compose.onNodeWithText("1 ungültige verworfen · 2 doppelte entfernt · Seiten 21–40 übersprungen").assertIsDisplayed()
        compose.onNodeWithText("Automatisch erstellt. Prüfe", substring = true).assertIsDisplayed()
        compose.onNodeWithText("1 Karte speichern").performClick()
        compose.onNodeWithText("Was gehört dazu?").performClick()
        compose.onNodeWithText("Alle auswählen").performClick()
        assertThat(actions.calls).containsExactly("save", "toggle x.m", "selectAll true").inOrder()
    }

    @Test
    fun partlySkippedSectionsAreListed() {
        show(review().copy(skipped = emptyList(), rejected = 0, duplicates = 0, skippedSections = 2, incomplete = listOf(1, 3)))
        compose.onNodeWithText("2 Abschnitte übersprungen · Abschnitte 1, 3 teilweise übersprungen").assertIsDisplayed()
    }

    @Test
    fun nothingSelectedCannotBeSaved() {
        show(review(selected = emptySet()))
        compose.onNodeWithText("0 Karten speichern").assertIsNotEnabled()
    }

    @Test
    fun aCardExpandsToShowItsAnswerAndTheEditButton() {
        show(review())
        compose.onNodeWithText("Sofort").assertDoesNotExist()
        firstShowButton().performClick()
        compose.onNodeWithText("Sofort").assertIsDisplayed()
        // The editor itself is tested as EditCardForm: a text field in a dialog window never idles in Robolectric.
        compose.onNodeWithText("Bearbeiten").assertIsDisplayed()
    }

    @Test
    fun theEditorAppliesValidTexts() {
        val applied = mutableListOf<String>()
        compose.setThemed { EditCardForm(qa, { question, answer -> applied += "$question|$answer" }, onDismiss = {}) }
        compose.onNodeWithText("Sofort").performTextReplacement("Bei Bewusstlosigkeit")
        compose.onNodeWithText("Übernehmen").performClick()
        assertThat(applied).containsExactly("Wann ist der Notruf zu wählen?|Bei Bewusstlosigkeit")
    }

    @Test
    fun theEditorRejectsABlankAnswerButAllowsABlankExplanation() {
        compose.setThemed {
            Column {
                EditCardForm(qa, { _, _ -> }, onDismiss = {})
                EditCardForm(mc, { _, _ -> }, onDismiss = {})
            }
        }
        compose.onNodeWithText("Sofort").performTextReplacement("")
        compose.onNodeWithText("weil").performTextReplacement("")
        compose.onAllNodesWithText("Übernehmen")[0].assertIsNotEnabled()
        compose.onAllNodesWithText("Übernehmen")[1].assertIsEnabled()
    }

    @Test
    fun addingToAnExistingDeckIsConfirmed() {
        show(review(confirmation = AddConfirmation("San A", added = 2, existing = 1)))
        compose.onNodeWithText("2 Karten werden zu „San A“ hinzugefügt, 1 gibt es dort schon.").assertIsDisplayed()
        compose.onNodeWithText("Hinzufügen").performClick()
        assertThat(actions.calls).containsExactly("confirmAdd")
    }

    @Test
    fun backInTheReviewAsksBeforeDiscarding() {
        show(review())
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Karten verwerfen?").assertIsDisplayed()
        compose.onNodeWithText("Verwerfen").performClick()
        assertThat(actions.calls).containsExactly("discard")
        assertThat(navigated).isEmpty()
    }

    @Test
    fun aFailedSaveIsShown() {
        show(review().copy(save = SaveState.FAILED))
        compose.onNodeWithText("Speichern fehlgeschlagen", substring = true).assertIsDisplayed()
    }

    @Test
    fun doneNavigatesOnce() {
        show(GenerateUiState.Done)
        compose.waitForIdle()
        assertThat(navigated).containsExactly("done")
    }

    @Test
    fun theSetupWorksAtDoubleFontSize() {
        show(setup(), fontScale = 2f)
        scrollTo("Karten erstellen").assertIsDisplayed()
    }

    private fun firstShowButton() = compose.onAllNodesWithContentDescription("Karte anzeigen")[0]

    // Reachability (F.15): the last control of the long setup is in the semantics tree while off screen (TalkBack
    // reaches it by swiping), inside the scrolling column, and scrolling brings it on screen.
    @Test
    fun theStartButtonIsReachableInTheScrollingSetupWithDoubleFontSize() {
        show(setup(), fontScale = 2f)
        val start = compose.onNode(hasText("Karten erstellen") and hasAnyAncestor(hasScrollAction()))
        start.assertExists().assertIsNotDisplayed()
        start.performScrollTo().assertIsDisplayed()
    }

    // Edge-to-edge: adjustResize no longer shrinks the window, so the content must make room for the keyboard itself.
    @Test
    fun theStartButtonCanBeScrolledAboveTheKeyboard() {
        lateinit var view: View
        compose.setThemed {
            view = LocalView.current
            GenerateScreen(setup(), actions, GenerateNavigation({}, {}, {}, {}, {}))
        }
        val keyboard = 300
        compose.runOnIdle {
            val ime = WindowInsetsCompat.Type.ime()
            ViewCompat.dispatchApplyWindowInsets(
                view,
                WindowInsetsCompat
                    .Builder()
                    .setInsets(ime, Insets.of(0, 0, 0, keyboard))
                    .setVisible(ime, true)
                    .build(),
            )
        }
        val start = compose.onNodeWithText("Karten erstellen").performScrollTo()
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertThat(start.fetchSemanticsNode().boundsInRoot.bottom).isAtMost(screen.bottom - keyboard)
    }

    private fun scrollTo(
        text: String,
        substring: Boolean = false,
    ) = compose
        .onNode(hasScrollAction())
        .performScrollToNode(hasText(text, substring = substring))
        .let { compose.onNodeWithText(text, substring = substring) }

    private class RecordingActions : GenerateActions {
        val calls = mutableListOf<String>()

        override fun load(uri: String) {
            calls += "load $uri"
        }

        override fun setTitle(title: String) {
            calls += "title $title"
        }

        override fun setCategory(category: DeckCategory) {
            calls += "category $category"
        }

        override fun setTarget(target: GenerateTarget) {
            calls += "target " + ((target as? GenerateTarget.Existing)?.deck?.id?.value ?: "new")
        }

        override fun setModel(model: AiModelChoice) {
            calls += "model $model"
        }

        override fun setCardMix(mix: CardMix) {
            calls += "mix $mix"
        }

        override fun start() {
            calls += "start"
        }

        override fun retry() {
            calls += "retry"
        }

        override fun resume() {
            calls += "resume"
        }

        override fun confirmTerms() {
            calls += "confirm terms"
        }

        override fun reviewSoFar() {
            calls += "reviewSoFar"
        }

        override fun discard() {
            calls += "discard"
        }

        override fun toggle(id: CardId) {
            calls += "toggle ${id.value}"
        }

        override fun selectAll(selected: Boolean) {
            calls += "selectAll $selected"
        }

        override fun edit(
            id: CardId,
            question: String,
            answer: String,
        ) {
            calls += "edit ${id.value} $question|$answer"
        }

        override fun save() {
            calls += "save"
        }

        override fun confirmAdd() {
            calls += "confirmAdd"
        }

        override fun cancelAdd() {
            calls += "cancelAdd"
        }
    }
}
