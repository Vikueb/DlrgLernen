package de.vikueb.dlrglernen.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.ai.EuroRange
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.ChatLimits
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ChatMessage.Role
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.testing.card
import de.vikueb.dlrglernen.ui.ai.AiReadiness
import de.vikueb.dlrglernen.ui.chat.CardChatUiState.Content
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import androidx.compose.ui.semantics.Role as SemanticsRole

@RunWith(RobolectricTestRunner::class)
class CardChatScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val qa = card("a").copy(sourceReference = "Teilnehmerunterlage S. 12")
    private val empty = Content(qa, emptyList(), readiness = AiReadiness.READY)
    private val history =
        listOf(
            ChatMessage(Role.USER, "Warum 30:2?", Instant.EPOCH),
            ChatMessage(Role.ASSISTANT, "Weil **so** gelehrt.", Instant.EPOCH),
            ChatMessage(Role.USER, "Und dann?", Instant.EPOCH),
            ChatMessage(Role.ASSISTANT, "Abgebrochen hier", Instant.EPOCH, ChatMessage.Status.STOPPED),
        )
    private val actions = RecordingChatActions()
    private var backs = 0
    private var settings = 0
    private var addDocument = 0
    private var manageDocuments = 0

    private fun show(
        state: CardChatUiState,
        fontScale: Float = 1f,
        reducedMotion: Boolean = false,
    ) = compose.setThemed(fontScale, reducedMotion) {
        CardChatScreen(
            state,
            actions.input,
            actions,
            onBack = { backs++ },
            onOpenSettings = { settings++ },
            onAddDocument = { addDocument++ },
            onManageDocuments = { manageDocuments++ },
        )
    }

    private fun scrollTo(text: String) = compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text, substring = true))

    @Test
    fun disclaimerAndCollapsibleCardContext() {
        show(empty)
        compose.onNodeWithText("AI kann sich irren. Ersetzt keine Ausbildung. Im Notfall 112.").assertIsDisplayed()
        compose.onNodeWithText("Frage a").assertIsDisplayed()
        compose.onNodeWithText("Antwort a").assertDoesNotExist()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Eingeklappt")).assertExists()

        compose.onNodeWithText("Frage a").performClick()
        compose.onNodeWithText("Antwort a").assertIsDisplayed()
        compose.onNodeWithText("Quelle: Teilnehmerunterlage S. 12").assertIsDisplayed()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ausgeklappt")).assertExists()
    }

    @Test
    fun expandedMultipleChoiceShowsTheCorrectOptions() {
        show(empty.copy(card = card("mc", MultipleChoice("Welche?", listOf("A1", "B1", "C1"), setOf(0, 2)))))
        compose.onNodeWithText("Welche?").performClick()
        compose.onNodeWithText("A1").assertIsDisplayed()
        compose.onNodeWithText("B1").assertDoesNotExist()
        compose.onNodeWithText("C1").assertIsDisplayed()
    }

    @Test
    fun anEmptyChatSuggestsQuestionsThatAreSentAtOnce() {
        show(empty)
        compose.onNodeWithText("Du kannst zum Beispiel fragen:").assertIsDisplayed()
        compose.onNodeWithText("Erklär mir das genauer").assertIsDisplayed()
        compose.onNodeWithText("Ist das noch aktuell?").assertIsDisplayed()
        compose.onNodeWithText("Karte und Frage werden an Anthropic gesendet.").assertIsDisplayed()

        compose.onNodeWithText("Warum ist das so?").performClick()
        assertThat(actions.calls).containsExactly("send Warum ist das so?")
    }

    @Test
    fun withHistoryThereAreNoSuggestionsAndMessagesAreShownInOrder() {
        show(empty.copy(messages = history))
        compose.onNodeWithText("Du kannst zum Beispiel fragen:").assertDoesNotExist()
        compose.onNodeWithContentDescription("Du: Warum 30:2?").assertExists()
        scrollTo("Abgebrochen hier")
        compose.onNodeWithText("Antwort abgebrochen").assertIsDisplayed()
        val first =
            compose
                .onNodeWithContentDescription("Du: Warum 30:2?")
                .fetchSemanticsNode()
                .boundsInRoot.top
        val second =
            compose
                .onNodeWithContentDescription("Du: Und dann?")
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertThat(second).isGreaterThan(first)
    }

    @Test
    fun sendingNeedsTextAndClearsTheField() {
        var input by mutableStateOf("")
        val stateful =
            object : CardChatActions by actions {
                override fun editInput(text: String) {
                    input = text.take(ChatLimits.MAX_QUESTION_CHARS)
                }

                override fun sendInput() {
                    actions.calls += "send input $input"
                    input = ""
                }
            }
        compose.setThemed { CardChatScreen(empty, input, stateful, onBack = {}, onOpenSettings = {}) }
        val send = compose.onNodeWithContentDescription("Senden")
        send.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("   ")
        send.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("Warum?")
        send.assertIsEnabled().performClick()

        assertThat(actions.calls).containsExactly("send input    Warum?")
        compose.onNode(hasSetTextAction()).assert(hasText("Deine Frage zur Karte …"))
    }

    @Test
    fun longInputShowsTheCounter() {
        actions.input = "x".repeat(ChatLimits.MAX_QUESTION_CHARS)
        show(empty)
        compose.onNodeWithText("1000/1000").assertIsDisplayed()
    }

    @Test
    fun shortInputHasNoCounter() {
        actions.input = "x".repeat(799)
        show(empty)
        compose.onNodeWithText("799/1000").assertDoesNotExist()
    }

    @Test
    fun whileWaitingForTheFirstTokenTheStopButtonReplacesSend() {
        show(empty.copy(pending = PendingExchange("Warum?"), status = ChatStatus.TYPING))
        compose.onNodeWithText("AI schreibt …", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Senden").assertDoesNotExist()
        compose.onNodeWithContentDescription("Antwort stoppen").performClick()
        assertThat(actions.calls).containsExactly("stop")
    }

    @Test
    fun theStreamingAnswerIsReadOnlyAsTypingAndTheStatusIsAnnounced() {
        var state by mutableStateOf<CardChatUiState>(
            empty.copy(pending = PendingExchange("Warum?", "Weil es so"), status = ChatStatus.TYPING),
        )
        compose.setThemed { CardChatScreen(state, "", actions, onBack = {}, onOpenSettings = {}) }
        val status = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        // The streaming element itself is no live region: only the hidden status node announces.
        compose
            .onNode(
                hasContentDescription("AI schreibt …") and SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion),
            ).assertExists()
        compose.onNodeWithText("Weil es so").assertDoesNotExist()
        compose.onNode(status and hasContentDescription("AI schreibt …")).assertExists()

        compose.runOnIdle { state = empty.copy(messages = history.take(2), status = ChatStatus.DONE) }
        compose.onNode(status and hasContentDescription("Antwort fertig")).assertExists()
    }

    // Reachability (F.15): with a long history at 200 % font the input and "Senden" stay on screen below the list
    // (not inside it), the list scrolls, and its first message can be scrolled back into view.
    @Test
    fun theInputStaysReachableBelowALongHistoryWithDoubleFontSize() {
        val long = List(10) { history }.flatten()
        show(empty.copy(messages = long), fontScale = 2f)
        compose.onNode(hasSetTextAction()).assertIsDisplayed().assert(!hasAnyAncestor(hasScrollToIndexAction()))
        compose.onNodeWithContentDescription("Senden").assertIsDisplayed()
        val first = hasContentDescription("Warum 30:2?", substring = true)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(first)
        compose.onAllNodes(first)[0].assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    // An empty label made the idle status node a nameless focus stop (ATF SpeakableTextPresentCheck).
    @Test
    fun anIdleChatHasNoEmptyStatusNode() {
        var state by mutableStateOf<CardChatUiState>(empty)
        compose.setThemed { CardChatScreen(state, "", actions, onBack = {}, onOpenSettings = {}) }
        val status = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        compose.onNode(status and SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).assertDoesNotExist()

        compose.runOnIdle { state = empty.copy(pending = PendingExchange("Warum?"), status = ChatStatus.TYPING) }
        compose.onNode(status and hasContentDescription("AI schreibt …")).assertExists()
    }

    @Test
    fun aStoppedAnswerIsConfirmedAtTheInputAsALiveRegion() {
        show(empty.copy(status = ChatStatus.STOPPED, stopNote = StopNote.QUESTION_RETURNED))
        val live = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        compose.onNodeWithText("Antwort abgebrochen", substring = true).assertIsDisplayed()
        compose.onNode(live and hasText("Deine Frage steht wieder im Eingabefeld.", substring = true)).assertExists()
        // Announced once: the hidden status line stays quiet.
        compose.onNode(live and hasContentDescription("Antwort abgebrochen")).assertDoesNotExist()
    }

    @Test
    fun aStoppedAnswerWithTextSaysItWasKept() {
        show(empty.copy(status = ChatStatus.STOPPED, stopNote = StopNote.ANSWER_KEPT))
        compose.onNodeWithText("Der Text bis hierhin bleibt erhalten.", substring = true).assertIsDisplayed()
    }

    @Test
    fun aiAnswersRenderMarkdownWithLinksOnlyAsSourceButtons() {
        val answer = "Das ist **wichtig**. Siehe [x](https://dlrg.de/p), [y](http://a.de) und [z](javascript:alert(1)). <b>a</b>"
        show(empty.copy(messages = listOf(ChatMessage(Role.USER, "Q", Instant.EPOCH), ChatMessage(Role.ASSISTANT, answer, Instant.EPOCH))))
        scrollTo("Das ist wichtig")
        val text = compose.onNodeWithText("Das ist wichtig", substring = true, useUnmergedTree = true).fetchSemanticsNode()
        val annotated = text.config[SemanticsProperties.Text].first()
        assertThat(annotated.text).isEqualTo("Das ist wichtig. Siehe x, y und z. <b>a</b>")
        val bold = annotated.spanStyles.single { it.item.fontWeight == FontWeight.Bold }
        assertThat(annotated.text.substring(bold.start, bold.end)).isEqualTo("wichtig")
        assertThat(annotated.getLinkAnnotations(0, annotated.length)).isEmpty()
        compose.onNodeWithText("Von der KI vorgeschlagen – ungeprüft · dlrg.de", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Ungeprüfter Link der KI: dlrg.de im Browser öffnen", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("a.de", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Quelle öffnen", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun deviationBlocksAreWarningBanners() {
        val answer = "Im Material steht 15:2.\n:::abweichung\nNach ERC gilt 30:2.\n:::"
        show(empty.copy(messages = listOf(ChatMessage(Role.USER, "Q", Instant.EPOCH), ChatMessage(Role.ASSISTANT, answer, Instant.EPOCH))))
        scrollTo("Nach ERC gilt 30:2.")
        compose.onNodeWithText("Mögliche Abweichung von aktuellen Leitlinien", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Automatisch erstellt – bitte mit aktuellen Leitlinien prüfen.", useUnmergedTree = true).assertExists()
    }

    @Test
    fun deviationMarkersInQuestionsStayPlainText() {
        show(empty.copy(messages = listOf(ChatMessage(Role.USER, ":::abweichung\nx\n:::", Instant.EPOCH))))
        compose.onNodeWithText("Mögliche Abweichung", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun aModelOutsideTheFreeTierExplainsWhatHelps() {
        show(
            empty.copy(
                provider = AiProvider.GEMINI,
                pending = PendingExchange("Q", "", AnswerState.FAILED),
                error = ChatError(AiError.PaidTierRequired),
            ),
        )
        scrollTo("Nicht im kostenlosen Zugang")
        compose
            .onNodeWithText(
                "Dieses Modell ist im kostenlosen Zugang bei Google nicht verfügbar. Wähle ein anderes Modell oder " +
                    "aktiviere die Abrechnung bei Google.",
                useUnmergedTree = true,
            ).assertExists()
    }

    @Test
    fun eachErrorShowsItsTitleAndAction() {
        val cases =
            listOf(
                Triple(AiError.Unauthorized, "Schlüssel abgelehnt", "Zu den Einstellungen"),
                Triple(AiError.Forbidden, "Zugriff verweigert", "Zu den Einstellungen"),
                Triple(AiError.CheckNotAllowed, "Zugriff verweigert", "Zu den Einstellungen"),
                Triple(AiError.ModelUnavailable, "Modell nicht verfügbar", "Zu den Einstellungen"),
                Triple(AiError.MissingKey, "API-Schlüssel fehlt", "Zu den Einstellungen"),
                Triple(AiError.RateLimited(null), "Zu viele Anfragen", "Erneut versuchen"),
                Triple(AiError.Overloaded, "AI gerade nicht erreichbar", "Erneut versuchen"),
                Triple(AiError.Offline, "Keine Verbindung", "Erneut versuchen"),
                Triple(AiError.EmptyAnswer, "Leere Antwort", "Erneut versuchen"),
                Triple(AiError.Unknown, "Etwas ist schiefgelaufen", "Erneut versuchen"),
                Triple(AiError.Billing, "Kein Guthaben", null),
                Triple(AiError.PaidTierRequired, "Nicht im kostenlosen Zugang", "Zu den Einstellungen"),
                Triple(AiError.Refused, "Keine Antwort", null),
                Triple(AiError.InvalidRequest, "Anfrage abgelehnt", null),
                Triple(AiError.RequestTooLarge, "Anfrage zu groß", null),
            )
        var state by mutableStateOf<CardChatUiState>(empty)
        compose.setThemed { CardChatScreen(state, "", actions, onBack = {}, onOpenSettings = { settings++ }) }
        cases.forEach { (error, title, action) ->
            compose.runOnIdle { state = empty.copy(pending = PendingExchange("Q", "", AnswerState.FAILED), error = ChatError(error)) }
            scrollTo(title)
            compose.onNodeWithText(title, useUnmergedTree = true).assertExists()
            val buttons = listOf("Zu den Einstellungen", "Erneut versuchen")
            buttons.forEach {
                val node = compose.onNode(hasText(it) and hasAnyAncestor(hasText(title, substring = true)))
                if (it == action) node.assertExists() else node.assertDoesNotExist()
            }
        }
    }

    private fun SemanticsNodeInteraction.assertTouchHeightIsAtLeast(min: androidx.compose.ui.unit.Dp) =
        apply {
            val height = with(compose.density) { fetchSemanticsNode().touchBoundsInRoot.height.toDp() }
            assertThat(height.value).isAtLeast(min.value - 0.5f)
        }

    private fun segment(label: String) = compose.onNode(hasContentDescription(label) and hasClickAction())

    @Test
    fun withoutADocumentTheSelectorStaysWithAHintToAddOneRightHere() {
        show(empty.copy(messages = history))

        segment("Nur Karte").assertIsSelected()
        compose.onNodeWithText("Keine Unterlage hinterlegt").assertIsDisplayed()
        compose.onNodeWithText("Unterlage hinzufügen").assertTouchHeightIsAtLeast(48.dp).performClick()
        assertThat(addDocument).isEqualTo(1)
    }

    @Test
    fun aDocumentScopeWithoutADocumentAsksToAddOne() {
        show(empty.copy(documentNeeded = true))
        compose.onNode(isDialog()).assertExists()
        compose.onNodeWithText("Für „Passende Stellen“ und „Ganze Unterlage“", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("Unterlage hinzufügen").filterToOne(hasAnyAncestor(isDialog())).performClick()
        assertThat(addDocument).isEqualTo(1)
        assertThat(actions.calls).containsExactly("dismiss document needed")
    }

    @Test
    fun aDocumentScopeWithoutADocumentCanBeLeft() {
        show(empty.copy(documentNeeded = true))
        compose.onNodeWithText("Abbrechen").performClick()
        assertThat(addDocument).isEqualTo(0)
        assertThat(actions.calls).containsExactly("dismiss document needed")
    }

    @Test
    fun withADocumentTheMenuManagesTheDecksDocuments() {
        show(empty.copy(hasDocument = true))
        compose.onNodeWithContentDescription("Weitere Optionen").performClick()
        compose.onNodeWithText("Unterlagen verwalten").performClick()
        assertThat(manageDocuments).isEqualTo(1)
        assertThat(addDocument).isEqualTo(0)
    }

    @Test
    fun whileADocumentIsAddedTheBarSaysSoAndTheResultIsShown() {
        var state by mutableStateOf<CardChatUiState>(empty.copy(addingDocument = true))
        compose.setThemed {
            CardChatScreen(
                state,
                actions.input,
                actions,
                onBack = {},
                onOpenSettings = {},
                onAddDocument = { addDocument++ },
            )
        }
        compose.onNodeWithText("Unterlage wird hinzugefügt …").assertIsDisplayed()
        compose.onNodeWithText("Unterlage hinzufügen").assertDoesNotExist()

        state = empty.copy(hasDocument = true, documentResult = DeckMessage.DocumentAdded(AttachResult.ATTACHED))
        compose.onNodeWithText("Unterlage hinzugefügt", substring = true).assertIsDisplayed()
        assertThat(actions.calls).contains("document result shown")
    }

    @Test
    fun withADocumentThreeSegmentsFormARadioGroupWithNurKarteFirst() {
        show(empty.copy(hasDocument = true))

        listOf("Nur Karte", "Passende Stellen", "Ganze Unterlage").forEachIndexed { index, label ->
            segment(label)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, SemanticsRole.RadioButton))
                .assert(
                    SemanticsMatcher("column $index of 3") {
                        val info = it.config.getOrNull(SemanticsProperties.CollectionItemInfo)
                        info != null && info.columnIndex == index && info.columnSpan == 1 && info.rowIndex == 0
                    },
                ).assertTouchHeightIsAtLeast(48.dp)
        }
        segment("Nur Karte").assertIsSelected()
        segment("Passende Stellen").assertIsNotSelected()
        compose
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
            .assert(
                SemanticsMatcher("one row of 3") {
                    it.config.getOrNull(SemanticsProperties.CollectionInfo).let { info -> info?.rowCount == 1 && info.columnCount == 3 }
                },
            )
        compose.onNodeWithText("Die AI antwortet aus ihrem eigenen Wissen, ohne deine Unterlage.").assertIsDisplayed()
        compose.onNodeWithText("An Anthropic gesendet: Karte und Frage.").assertIsDisplayed()
        compose.onNodeWithText("Keine Unterlage", substring = true).assertDoesNotExist()
    }

    @Test
    fun eachSegmentSelectsItsScope() {
        show(empty.copy(hasDocument = true))

        segment("Passende Stellen").performClick()
        segment("Ganze Unterlage").performClick()
        segment("Nur Karte").performClick()

        assertThat(actions.calls).containsExactly("scope PASSAGES", "scope WHOLE", "scope CARD").inOrder()
    }

    @Test
    fun withPassagesTheLineSaysTheAnswerRestsOnTheDocumentWithPages() {
        show(empty.copy(hasDocument = true, scope = DocumentScope.PASSAGES))
        segment("Passende Stellen").assertIsSelected()
        compose
            .onNodeWithText("Die AI stützt sich auf passende Abschnitte deiner Unterlage und nennt die Seiten.")
            .assertIsDisplayed()
    }

    @Test
    fun theWholeScopeSaysItIsThoroughButCostlierWithTheDocumentsSize() {
        show(empty.copy(hasDocument = true, scope = DocumentScope.WHOLE, wholeDocumentTokens = 66_412))
        segment("Ganze Unterlage").assertIsSelected()
        compose
            .onNodeWithText("Die AI liest die ganze Unterlage: gründlicher, aber teurer (≈ 66.412 Tokens je Frage).")
            .assertIsDisplayed()
    }

    @Test
    fun whatGoesToWhichProviderIsAlwaysShownAfterTheEffect() {
        show(empty.copy(hasDocument = true, scope = DocumentScope.PASSAGES, provider = AiProvider.GEMINI))

        compose.onNodeWithContentDescription("Was an Google gesendet wird").assertDoesNotExist()
        val effect = compose.onNodeWithText("Die AI stützt sich auf passende Abschnitte deiner Unterlage und nennt die Seiten.")
        val sent = compose.onNodeWithText("An Google gesendet: Karte, Frage und bis zu 5 passende Stellen. Gesucht wird auf dem Gerät.")
        sent.assertIsDisplayed()
        assertThat(sent.fetchSemanticsNode().boundsInRoot.top).isAtLeast(effect.fetchSemanticsNode().boundsInRoot.bottom)
    }

    @Test
    fun theWholeScopeNamesWhatIsSentWithEveryQuestion() {
        show(empty.copy(hasDocument = true, scope = DocumentScope.WHOLE, wholeDocumentTokens = 10))
        compose.onNodeWithText("An Anthropic gesendet: Karte, Frage und die ganze Unterlage, mit jeder Frage.").assertIsDisplayed()
    }

    @Test
    fun atLargeFontBothLinesAndTheInputStayOnScreen() {
        show(empty.copy(hasDocument = true, scope = DocumentScope.PASSAGES), fontScale = 2f)
        compose.onNodeWithText("Die AI stützt sich", substring = true).assertIsDisplayed()
        compose.onNodeWithText("An Anthropic gesendet", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Deine Frage zur Karte …").assertIsDisplayed()
    }

    @Test
    fun atLargeFontTheSegmentsShowIconsAndKeepTheirNames() {
        show(empty.copy(hasDocument = true), fontScale = 2f)

        listOf(
            "Nur Karte",
            "Passende Stellen",
            "Ganze Unterlage",
        ).forEach { segment(it).assertIsDisplayed().assertTouchHeightIsAtLeast(48.dp) }
        compose.onNodeWithText("Passende Stellen").assertDoesNotExist()
    }

    @Test
    fun usedPassagesAreListedUnderTheAnswerAndExpandToTheirExcerpts() {
        val refs =
            listOf(
                PassageRef(1, "S. 32", "Teilnehmerunterlage San A", "Die stabile Seitenlage …"),
                PassageRef(2, "S. 33", "Teilnehmerunterlage San A", "Der Guedeltubus …"),
            )
        show(
            empty.copy(
                messages =
                    listOf(
                        ChatMessage(Role.USER, "Seitenlage?", Instant.EPOCH),
                        ChatMessage(Role.ASSISTANT, "So (S. 32).", Instant.EPOCH, passages = refs),
                    ),
            ),
        )

        val toggle = compose.onNode(hasText("Verwendete Stellen: S. 32, S. 33") and hasClickAction())
        toggle.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Eingeklappt"))
        compose.onNodeWithText("Die stabile Seitenlage …", substring = true).assertDoesNotExist()

        toggle.performClick()
        toggle.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ausgeklappt"))
        compose.onNodeWithText("Die stabile Seitenlage …", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("Teilnehmerunterlage San A", substring = true).assertCountEquals(2)
    }

    @Test
    fun aSearchWithoutMatchSaysSoAndAnswersWithoutPassagesShowNothing() {
        show(
            empty.copy(
                messages =
                    listOf(
                        ChatMessage(Role.USER, "Vergaser?", Instant.EPOCH),
                        ChatMessage(Role.ASSISTANT, "Weiß nicht.", Instant.EPOCH, passages = emptyList()),
                        ChatMessage(Role.USER, "Und sonst?", Instant.EPOCH),
                        ChatMessage(Role.ASSISTANT, "Nichts.", Instant.EPOCH),
                    ),
            ),
        )

        compose.onAllNodesWithText("Keine passende Stelle in der Unterlage gefunden.").assertCountEquals(1)
        compose.onNodeWithText("Verwendete Stellen", substring = true).assertDoesNotExist()
    }

    @Test
    fun aPendingAnswerShowsItsPassagesToo() {
        show(empty.copy(pending = PendingExchange("Seitenlage?", "So.", AnswerState.DONE, listOf(PassageRef(1, "PDF-S. 4")))))

        compose.onNodeWithText("Verwendete Stellen: PDF-S. 4").assertIsDisplayed()
    }

    @Test
    fun textsNameTheActiveProvider() {
        show(empty.copy(provider = AiProvider.GEMINI))
        compose.onNodeWithText("Karte und Frage werden an Google gesendet.").assertIsDisplayed()
    }

    @Test
    fun withoutAKeyItAsksForTheActiveProvidersKey() {
        show(empty.copy(provider = AiProvider.GEMINI, readiness = AiReadiness.NEEDS_KEY))
        compose.onNodeWithText("Hinterlege deinen API-Schlüssel für Google, um Fragen zu stellen.").assertIsDisplayed()
    }

    @Test
    fun withoutTheModelItPointsToItsDownload() {
        show(empty.copy(provider = AiProvider.ON_DEVICE, readiness = AiReadiness.NEEDS_MODEL))
        compose.onNodeWithText("Modell nicht geladen").assertIsDisplayed()
        compose.onNodeWithText("Zu den Einstellungen").assertIsDisplayed()
    }

    @Test
    fun anUnsuitedDeviceSaysSo() {
        show(empty.copy(provider = AiProvider.ON_DEVICE, readiness = AiReadiness.UNSUPPORTED))
        compose.onNodeWithText("Auf diesem Gerät nicht verfügbar").assertIsDisplayed()
    }

    @Test
    fun theOnDeviceModelSendsNothingAndCannotReadTheWholeDocument() {
        show(empty.copy(provider = AiProvider.ON_DEVICE))
        compose.onNodeWithText("Karte und Frage bleiben auf deinem Gerät.").assertIsDisplayed()
        compose.onNodeWithText("Es irrt sich öfter", substring = true).assertIsDisplayed()
        segment("Ganze Unterlage").assertIsNotEnabled()
        segment("Passende Stellen").assertIsEnabled()
        compose.onNodeWithText("Warum ist das so?").assertExists()
        compose.onNodeWithText("Ist das noch aktuell?").assertDoesNotExist()
    }

    @Test
    fun errorsNameTheActiveProvider() {
        show(
            empty.copy(
                provider = AiProvider.GEMINI,
                pending = PendingExchange("Q", "", AnswerState.FAILED),
                error = ChatError(AiError.Unauthorized),
            ),
        )
        scrollTo("Schlüssel abgelehnt")
        compose.onNodeWithText("Google hat deinen API-Schlüssel abgelehnt.", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun anOnDeviceModelThatDoesNotLoadSaysSoWithoutAnAccount() {
        show(
            empty.copy(
                provider = AiProvider.ON_DEVICE,
                readiness = AiReadiness.READY,
                pending = PendingExchange("Q", "", AnswerState.FAILED),
                error = ChatError(AiError.ModelUnavailable),
            ),
        )
        scrollTo("Modell nicht verfügbar")
        compose
            .onNodeWithText("Das Modell auf dem Gerät ließ sich nicht laden.", substring = true, useUnmergedTree = true)
            .assertExists()
        compose.onNodeWithText("Konto", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun anUnavailableModelLeadsToTheModelChoice() {
        var models = 0
        compose.setThemed {
            CardChatScreen(
                empty.copy(pending = PendingExchange("Q", "", AnswerState.FAILED), error = ChatError(AiError.ModelUnavailable)),
                "",
                actions,
                onBack = {},
                onOpenSettings = { settings++ },
                onOpenModelChoice = { models++ },
            )
        }
        scrollTo("Modell nicht verfügbar")
        compose.onNodeWithText("Zu den Einstellungen").performClick()
        assertThat(models to settings).isEqualTo(1 to 0)
    }

    @Test
    fun retryAndSettingsActionsWork() {
        show(empty.copy(pending = PendingExchange("Q", "Teil", AnswerState.INCOMPLETE), error = ChatError(AiError.Offline)))
        scrollTo("Antwort unvollständig")
        compose.onNodeWithText("Antwort unvollständig", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(actions.calls).containsExactly("retry")
    }

    @Test
    fun aRateLimitWithAWaitDisablesRetryAndSaysHowLong() {
        show(
            empty.copy(
                pending = PendingExchange("Q", "", AnswerState.FAILED),
                error = ChatError(AiError.RateLimited(Duration.ofSeconds(30)), retryInSeconds = 12),
            ),
        )
        scrollTo("Bitte warte 30 Sekunden")
        compose.onNodeWithText("Erneut versuchen (12 s)").assertIsNotEnabled()
    }

    @Test
    fun withoutAKeyThereIsNoInputButTheHistoryStays() {
        show(empty.copy(messages = history, readiness = AiReadiness.NEEDS_KEY))
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("API-Schlüssel fehlt").assertIsDisplayed()
        compose.onNodeWithContentDescription("Du: Warum 30:2?").assertExists()
        compose.onNodeWithText("Zu den Einstellungen").performClick()
        assertThat(settings).isEqualTo(1)
    }

    @Test
    fun unconfirmedGeminiTermsAreAskedOnceInsteadOfTheInput() {
        show(empty.copy(provider = AiProvider.GEMINI, messages = history, termsRequired = true), fontScale = 2f)
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("Bedingungen von Google einmal bestätigen").assertIsDisplayed()
        compose.onNodeWithText("Bestätigen").performScrollTo().performClick()
        compose.onNodeWithText("Bitte zuerst das Kästchen ankreuzen.").assertIsDisplayed()
        assertThat(actions.calls).isEmpty()

        compose.onNode(hasText("Ich bin mindestens 18 Jahre alt", substring = true) and isToggleable()).performScrollTo().performClick()
        compose
            .onNodeWithText("Bestätigen")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertThat(actions.calls).containsExactly("confirm terms")
    }

    @Test
    fun unconfirmedTermsOfferNoSuggestions() {
        show(empty.copy(provider = AiProvider.GEMINI, termsRequired = true))
        compose.onNodeWithText("Du kannst zum Beispiel fragen:").assertDoesNotExist()
    }

    @Test
    fun withoutAKeyThereAreNoSuggestions() {
        show(empty.copy(readiness = AiReadiness.NEEDS_KEY))
        compose.onNodeWithText("Du kannst zum Beispiel fragen:").assertDoesNotExist()
    }

    @Test
    fun clearingTheHistoryAsksFirstAndReportsWhenDone() {
        var state by mutableStateOf(empty.copy(messages = history))
        val clearing =
            object : CardChatActions by actions {
                override fun clearHistory() {
                    actions.calls += "clear"
                    state = empty.copy(notice = ChatNotice.HISTORY_CLEARED)
                }

                override fun noticeShown() {
                    actions.calls += "notice shown"
                    state = state.copy(notice = null)
                }
            }
        compose.setThemed { CardChatScreen(state, "", clearing, onBack = {}, onOpenSettings = {}) }
        compose.onNodeWithContentDescription("Weitere Optionen").performClick()
        compose.onNodeWithText("Verlauf löschen").performClick()
        compose.onNodeWithText("Verlauf löschen?").assertIsDisplayed()
        compose.onNode(hasText("Löschen") and hasAnyAncestor(isDialog())).performClick()

        // The menu is gone with the history; the snackbar must stay anyway.
        compose.onNodeWithContentDescription("Weitere Optionen").assertDoesNotExist()
        compose.onNodeWithText("Verlauf gelöscht").assertIsDisplayed()
        assertThat(actions.calls).containsExactly("clear", "notice shown").inOrder()
    }

    @Test
    fun onlyTheLastQuestionHasAnEditButton() {
        show(empty.copy(messages = history))

        compose
            .onAllNodes(hasContentDescription("Letzte Frage bearbeiten") and hasClickAction())
            .assertCountEquals(1)
        compose
            .onNode(hasContentDescription("Letzte Frage bearbeiten"))
            .assertTouchHeightIsAtLeast(48.dp)
            .performClick()
        assertThat(actions.calls).containsExactly("edit last")
    }

    @Test
    fun whileAnAnswerIsPendingNothingCanBeEdited() {
        show(empty.copy(messages = history, pending = PendingExchange("Neu?")))
        compose.onNodeWithContentDescription("Letzte Frage bearbeiten").assertDoesNotExist()
    }

    @Test
    fun theEditIsShownAtTheInputAndCanBeCancelled() {
        show(empty.copy(messages = history, editing = true))

        compose.onNodeWithText("Frage bearbeiten").assertIsDisplayed()
        compose.onNodeWithText("Die alte Antwort wird beim Senden ersetzt.", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Letzte Frage bearbeiten").assertDoesNotExist()
        compose.onNode(hasText("Abbrechen") and hasClickAction()).assertTouchHeightIsAtLeast(48.dp).performClick()
        assertThat(actions.calls).containsExactly("cancel edit")
    }

    @Test
    fun withoutDocumentAndHistoryThereIsNoMenu() {
        show(empty)
        compose.onNodeWithContentDescription("Weitere Optionen").assertDoesNotExist()
    }

    @Test
    fun theMenuNoLongerOffersTheWholeDocument() {
        show(empty.copy(hasDocument = true, messages = history))
        compose.onNodeWithContentDescription("Weitere Optionen").performClick()
        compose.onNodeWithText("Verlauf löschen").assertIsDisplayed()
        compose.onNodeWithText("Ganze Unterlage fragen …").assertDoesNotExist()
    }

    @Test
    fun theOfferNamesProviderSizeAndCostBeforeAnythingIsSent() {
        show(
            empty.copy(
                hasDocument = true,
                wholeDocumentOffer =
                    WholeDocumentOffer.Ready(
                        166_030,
                        1,
                        AiSelection(AiProvider.ANTHROPIC, AiModelChoice.BALANCED),
                        EuroRange(20, 40),
                        EuroRange(10, 10),
                    ),
            ),
        )

        compose.onNodeWithText("Ganze Unterlage fragen?").assertIsDisplayed()
        compose
            .onNodeWithText(
                "Mit jeder Frage geht die ganze Unterlage (1 Dokument, 166.030 Zeichen) an Anthropic, nicht nur passende Stellen.",
                substring = true,
            ).assertIsDisplayed()
        compose.onNodeWithText("Erste Frage ca. 0,20–0,40 €, jede weitere ca. 0,10 € oder weniger", substring = true).assertIsDisplayed()
        compose.onNode(hasText("Ganze Unterlage senden") and hasAnyAncestor(isDialog())).performClick()
        assertThat(actions.calls).containsExactly("accept whole")
    }

    @Test
    fun withGeminiEveryQuestionCostsTheSameAndCancellingSendsNothing() {
        show(
            empty.copy(
                hasDocument = true,
                wholeDocumentOffer =
                    WholeDocumentOffer.Ready(
                        500_000,
                        2,
                        AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED),
                        EuroRange(30, 90),
                        EuroRange(30, 90),
                    ),
            ),
        )

        compose.onNodeWithText("(2 Dokumente, 500.000 Zeichen) an Google", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Jede Frage ca. 0,30–0,90 €", substring = true).assertIsDisplayed()
        compose.onNodeWithText("kostenlosen Stufe", substring = true).assertIsDisplayed()
        compose.onNode(hasText("Abbrechen") and hasAnyAncestor(isDialog())).performClick()
        assertThat(actions.calls).containsExactly("dismiss whole")
    }

    @Test
    fun withOpenAiFollowUpsAreCheaperWithinHalfAnHour() {
        show(
            empty.copy(
                hasDocument = true,
                wholeDocumentOffer =
                    WholeDocumentOffer.Ready(
                        166_030,
                        1,
                        AiSelection(AiProvider.OPENAI, AiModelChoice.BALANCED),
                        EuroRange(20, 40),
                        EuroRange(10, 20),
                    ),
            ),
        )

        compose.onNodeWithText("(1 Dokument, 166.030 Zeichen) an OpenAI", substring = true).assertIsDisplayed()
        compose
            .onNodeWithText(
                "Erste Frage ca. 0,20–0,40 €, jede weitere ca. 0,10–0,20 € (solange du innerhalb von 30 Minuten weiterfragst).",
            ).assertIsDisplayed()
        compose.onNodeWithText("innerhalb einer Stunde", substring = true).assertDoesNotExist()
        compose.onNodeWithText("kostenlosen Stufe", substring = true).assertDoesNotExist()
    }

    @Test
    fun aDocumentTooLargeIsRefusedWithTheWayOut() {
        show(empty.copy(hasDocument = true, wholeDocumentOffer = WholeDocumentOffer.TooLarge(1_048_576, 978_808)))

        compose.onNodeWithText("Unterlage zu groß").assertIsDisplayed()
        compose.onNodeWithText("„Passende Stellen“", substring = true).assertIsDisplayed()
        compose.onNode(hasText("Ganze Unterlage senden")).assertDoesNotExist()
        compose.onNode(hasText("OK") and hasAnyAncestor(isDialog())).performClick()
        assertThat(actions.calls).containsExactly("dismiss whole")
    }

    @Test
    fun anAnswerWithTheWholeDocumentSaysSo() {
        val refs = listOf(PassageRef(1, "ganze Unterlage", "San A"), PassageRef(9, "ganze Unterlage", "Notizen"))
        show(empty.copy(pending = PendingExchange("Zusammenfassung?", "So.", AnswerState.DONE, refs)))

        compose.onNodeWithText("Verwendete Stellen: ganze Unterlage").assertIsDisplayed()
    }

    @Test
    fun aDocumentThatCannotBeLoadedIsReported() {
        show(empty.copy(hasDocument = true, notice = ChatNotice.DOCUMENT_FAILED))
        compose.onNodeWithText("Unterlage konnte nicht geladen werden.").assertIsDisplayed()
    }

    @Test
    fun aFailedClearIsReported() {
        show(empty.copy(messages = history, notice = ChatNotice.CLEAR_FAILED))
        compose.onNodeWithText("Verlauf konnte nicht gelöscht werden.").assertIsDisplayed()
    }

    @Test
    fun anAbsurdRateLimitWaitIsCappedAtAMinute() {
        show(
            empty.copy(
                pending = PendingExchange("Q", "", AnswerState.FAILED),
                error = ChatError(AiError.RateLimited(Duration.ofHours(5)), retryInSeconds = 60),
            ),
        )
        scrollTo("Bitte warte 60 Sekunden")
        compose.onNodeWithText("18000", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Erneut versuchen (60 s)").assertIsNotEnabled()
    }

    @Test
    fun aStreamingAnswerCanBeStoppedEvenWhenTheKeyIsGone() {
        show(empty.copy(readiness = AiReadiness.NEEDS_KEY, pending = PendingExchange("Warum?"), status = ChatStatus.TYPING))
        compose.onNodeWithContentDescription("Antwort stoppen").performClick()
        assertThat(actions.calls).containsExactly("stop")
    }

    @Test
    fun invisibleTextCannotBeSent() {
        actions.input = "\u200B\u200B"
        show(empty)
        compose.onNodeWithContentDescription("Senden").assertIsNotEnabled()
    }

    @Test
    fun draggingStopsFollowingTheAnswer() {
        val long = (1..40).joinToString("\n\n") { "Absatz $it" }
        var state by mutableStateOf(empty.copy(pending = PendingExchange("Warum?", long), status = ChatStatus.TYPING))
        compose.setThemed { CardChatScreen(state, "", actions, onBack = {}, onOpenSettings = {}) }
        // Opens at the end.
        compose.onNodeWithText("Absatz 40", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Zum Ende").assertDoesNotExist()

        // New text arrives while the finger is still down: it must not yank the list back to the end.
        val list = compose.onNode(hasScrollToIndexAction())
        list.performTouchInput {
            down(center)
            moveBy(Offset(0f, viewConfiguration.touchSlop + 200f))
        }
        compose.runOnIdle { state = state.copy(pending = PendingExchange("Warum?", "$long\n\nmehr")) }
        list.performTouchInput {
            moveBy(Offset(0f, 200f))
            up()
        }
        compose.onNodeWithContentDescription("Zum Ende").assertIsDisplayed()
    }

    @Test
    fun withoutHistoryThereIsNoMenu() {
        show(empty)
        compose.onNodeWithContentDescription("Weitere Optionen").assertDoesNotExist()
    }

    @Test
    fun loadingNotFoundAndFailure() {
        var state by mutableStateOf<CardChatUiState>(CardChatUiState.Loading)
        compose.setThemed { CardChatScreen(state, "", actions, onBack = { backs++ }, onOpenSettings = {}) }
        compose.onNodeWithText("Chat wird geladen …").assertIsDisplayed()

        compose.runOnIdle { state = CardChatUiState.NotFound }
        compose.onNodeWithText("Karte nicht gefunden").assertIsDisplayed()
        compose.onNodeWithText("Zurück").performClick()
        assertThat(backs).isEqualTo(1)

        compose.runOnIdle { state = CardChatUiState.LoadFailed }
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(actions.calls).containsExactly("retry loading")
    }

    @Test
    fun doubleFontSizeKeepsInputAndSendReachable() {
        show(empty.copy(messages = history), fontScale = 2f)
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNodeWithContentDescription("Senden").assertIsDisplayed()
    }

    @Test
    fun reducedMotionShowsStaticDots() {
        show(empty.copy(pending = PendingExchange("Q"), status = ChatStatus.TYPING), reducedMotion = true)
        compose.onNodeWithText("…", useUnmergedTree = true).assertExists()
    }

    private class RecordingChatActions : CardChatActions {
        val calls = mutableListOf<String>()
        var input = ""

        override fun editInput(text: String) {
            input = text
        }

        override fun sendInput() {
            calls += "send input $input"
        }

        override fun send(question: String) {
            calls += "send $question"
        }

        override fun stop() {
            calls += "stop"
        }

        override fun retry() {
            calls += "retry"
        }

        override fun clearHistory() {
            calls += "clear"
        }

        override fun retryLoading() {
            calls += "retry loading"
        }

        override fun selectDocumentScope(scope: DocumentScope) {
            calls += "scope $scope"
        }

        override fun dismissDocumentNeeded() {
            calls += "dismiss document needed"
        }

        override fun addDocument(uri: String) {
            calls += "add document $uri"
        }

        override fun documentResultShown() {
            calls += "document result shown"
        }

        override fun acceptWholeDocument() {
            calls += "accept whole"
        }

        override fun dismissWholeDocumentOffer() {
            calls += "dismiss whole"
        }

        override fun editLastQuestion() {
            calls += "edit last"
        }

        override fun cancelEdit() {
            calls += "cancel edit"
        }

        override fun noticeShown() {
            calls += "notice shown"
        }

        override fun confirmTerms() {
            calls += "confirm terms"
        }
    }
}
