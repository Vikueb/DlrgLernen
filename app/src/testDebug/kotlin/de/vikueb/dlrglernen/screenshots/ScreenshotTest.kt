package de.vikueb.dlrglernen.screenshots

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.checkRoboAccessibility
import de.vikueb.dlrglernen.ai.EuroRange
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.browse.CardFilter
import de.vikueb.dlrglernen.domain.bundled.CatalogDeck
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.domain.exam.ExamAnswer
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.exam.scoreExam
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.importing.ImportTarget
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.MergeSummary
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.ContentFlag.Severity
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.SourceLink
import de.vikueb.dlrglernen.domain.session.StudyCounts
import de.vikueb.dlrglernen.domain.session.StudyOptions
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.domain.stats.summarizeStats
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.ui.ai.AiReadiness
import de.vikueb.dlrglernen.ui.ai.GenerationAccess
import de.vikueb.dlrglernen.ui.browser.CardBrowserScreen
import de.vikueb.dlrglernen.ui.browser.CardBrowserUiState
import de.vikueb.dlrglernen.ui.browser.CardRow
import de.vikueb.dlrglernen.ui.browser.CardStatus
import de.vikueb.dlrglernen.ui.catalog.CatalogItem
import de.vikueb.dlrglernen.ui.catalog.CatalogScreen
import de.vikueb.dlrglernen.ui.catalog.CatalogUiState
import de.vikueb.dlrglernen.ui.chat.CardChatScreen
import de.vikueb.dlrglernen.ui.chat.CardChatUiState
import de.vikueb.dlrglernen.ui.chat.DocumentScope
import de.vikueb.dlrglernen.ui.decks.DeckItem
import de.vikueb.dlrglernen.ui.decks.DeckOptionsContent
import de.vikueb.dlrglernen.ui.decks.DeckOptionsState
import de.vikueb.dlrglernen.ui.decks.DecksScreen
import de.vikueb.dlrglernen.ui.decks.DecksUiState
import de.vikueb.dlrglernen.ui.documents.DeckDocumentsActions
import de.vikueb.dlrglernen.ui.documents.DeckDocumentsScreen
import de.vikueb.dlrglernen.ui.documents.DeckDocumentsUiState
import de.vikueb.dlrglernen.ui.documents.RemoveDocumentDialog
import de.vikueb.dlrglernen.ui.exam.ExamScreen
import de.vikueb.dlrglernen.ui.exam.ExamUiState
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.NextDue
import de.vikueb.dlrglernen.ui.generate.DeckChoice
import de.vikueb.dlrglernen.ui.generate.DocumentInfo
import de.vikueb.dlrglernen.ui.generate.GenerateNavigation
import de.vikueb.dlrglernen.ui.generate.GenerateScreen
import de.vikueb.dlrglernen.ui.generate.GenerateTarget
import de.vikueb.dlrglernen.ui.generate.GenerateUiState
import de.vikueb.dlrglernen.ui.importing.ImportScreen
import de.vikueb.dlrglernen.ui.importing.ImportUiState
import de.vikueb.dlrglernen.ui.importing.MergeOption
import de.vikueb.dlrglernen.ui.importing.StoredDeckInfo
import de.vikueb.dlrglernen.ui.incoming.IncomingFileActions
import de.vikueb.dlrglernen.ui.incoming.IncomingFileDialogs
import de.vikueb.dlrglernen.ui.incoming.IncomingUiState
import de.vikueb.dlrglernen.ui.incoming.PendingJob
import de.vikueb.dlrglernen.ui.navigation.AppNavigationScaffold
import de.vikueb.dlrglernen.ui.navigation.TopLevelDestination
import de.vikueb.dlrglernen.ui.practice.PracticeScreen
import de.vikueb.dlrglernen.ui.practice.PracticeUiState
import de.vikueb.dlrglernen.ui.privacy.PrivacyScreen
import de.vikueb.dlrglernen.ui.privacy.readPrivacyNotice
import de.vikueb.dlrglernen.ui.settings.ApiKeyScreen
import de.vikueb.dlrglernen.ui.settings.ApiKeyUiState
import de.vikueb.dlrglernen.ui.settings.OnDeviceModelScreen
import de.vikueb.dlrglernen.ui.settings.OnDeviceModelUiState
import de.vikueb.dlrglernen.ui.settings.SettingsScreen
import de.vikueb.dlrglernen.ui.settings.SettingsUiState
import de.vikueb.dlrglernen.ui.stats.StatsScreen
import de.vikueb.dlrglernen.ui.stats.StatsUiState
import de.vikueb.dlrglernen.ui.study.AnswerInputState
import de.vikueb.dlrglernen.ui.study.AnswerIntervals
import de.vikueb.dlrglernen.ui.study.StudyPhase
import de.vikueb.dlrglernen.ui.study.StudyScreen
import de.vikueb.dlrglernen.ui.study.StudyUiState
import de.vikueb.dlrglernen.ui.theme.DlrgTheme
import de.vikueb.dlrglernen.ui.theme.Spacing
import de.vikueb.dlrglernen.ui.tutorial.LocalTutorialGuide
import de.vikueb.dlrglernen.ui.tutorial.Spotlight
import de.vikueb.dlrglernen.ui.tutorial.TrialCardScreen
import de.vikueb.dlrglernen.ui.tutorial.TutorialBar
import de.vikueb.dlrglernen.ui.tutorial.TutorialGuide
import de.vikueb.dlrglernen.ui.tutorial.TutorialHost
import de.vikueb.dlrglernen.ui.tutorial.TutorialPlace
import de.vikueb.dlrglernen.ui.tutorial.TutorialScreen
import de.vikueb.dlrglernen.ui.tutorial.TutorialState
import de.vikueb.dlrglernen.ui.tutorial.TutorialStop
import de.vikueb.dlrglernen.ui.update.UpdateDialogs
import de.vikueb.dlrglernen.ui.update.UpdateGuideScreen
import de.vikueb.dlrglernen.ui.update.UpdatePrompt
import io.mockk.mockk
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Reference screenshots of the key screens in light and dark, from fixed data (no clock, no database). They are
 * the README images in `docs/screenshots/`: record with `./gradlew recordRoborazziDebug`, CI verifies them. Every
 * state is also checked with Google's Accessibility Test Framework (F.15, [AccessibilityChecks]).
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun decks() =
        capture("decks") {
            DecksWithContent()
        }

    // The content of the bottom sheet (a sheet is a window of its own, which the capture would miss); taller, so the
    // exam section fits.
    @Test
    @Config(qualifiers = "w360dp-h1300dp-xhdpi")
    fun deckOptions() =
        capture("deck_options") {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                DeckOptionsContent(
                    DeckOptionsState.Loaded(
                        sanA,
                        StudyOptions(StudyCounts(12, 20, null), StudyCounts(4, 6, null), 125, 434),
                        ExamSettings(20, 90),
                    ),
                    onStart = {},
                    modifier = Modifier.padding(top = Spacing.xl),
                )
            }
        }

    // Taller, so the warning's source links fit below the answer.
    @Test
    @Config(qualifiers = "w360dp-h1100dp-xhdpi")
    fun studyWithWarning() =
        capture("study") {
            StudyScreen(
                revealedStroke,
                mockk(relaxed = true),
                onBack = {},
                onOpenChat = {},
            )
        }

    @Test
    fun studySwipedRight() = captureSwiped("study_swipe_known", direction = 1)

    @Test
    fun studySwipedLeft() = captureSwiped("study_swipe_not_known", direction = -1)

    /** The finger is still down, past the point where lifting it counts. */
    private fun captureSwiped(
        name: String,
        direction: Int,
    ) = capture(
        name,
        prepare = {
            compose.onNode(hasScrollAction()).performTouchInput {
                down(center)
                repeat(10) { moveBy(Offset(direction * width * 0.045f, 0f)) }
            }
        },
    ) {
        StudyScreen(revealedStroke, mockk(relaxed = true), onBack = {}, onOpenChat = {})
    }

    @Test
    fun studySwipeOnly() =
        capture("study_swipe_only") {
            StudyScreen(revealedStroke, mockk(relaxed = true), {}, {}, AnswerInputState(AnswerInput.SWIPE))
        }

    /** The finger is still down, far enough to show the answer. */
    @Test
    fun studySwipedUp() =
        capture(
            "study_swipe_up",
            prepare = {
                compose.onNode(hasScrollAction()).performTouchInput {
                    down(center)
                    repeat(10) { moveBy(Offset(0f, -height * 0.025f)) }
                }
            },
        ) {
            val question = revealedStroke.copy(phase = StudyPhase.Question)
            StudyScreen(question, mockk(relaxed = true), {}, {}, AnswerInputState(AnswerInput.SWIPE))
        }

    @Test
    fun studySwipedDown() =
        capture(
            "study_swipe_down",
            prepare = {
                compose.onNode(hasScrollAction()).performTouchInput {
                    down(Offset(centerX, top + 20f))
                    repeat(10) { moveBy(Offset(0f, height * 0.025f)) }
                }
            },
        ) { StudyScreen(revealedStroke, mockk(relaxed = true), {}, {}, AnswerInputState(AnswerInput.SWIPE)) }

    @Test
    fun answerInputLight() = answerInput(dark = false)

    @Test
    fun answerInputDark() = answerInput(dark = true)

    private fun answerInput(dark: Boolean) =
        captureDialog("answer_input", dark) {
            StudyScreen(revealedStroke, mockk(relaxed = true), {}, {}, AnswerInputState(ask = true))
        }

    // Scrolled to how cards are answered.
    @Test
    fun settingsLearning() =
        capture("settings_learning", prepare = { compose.onNodeWithText("Nur Knöpfe").performScrollTo() }) {
            SettingsScreen("0.1.0", SettingsUiState(), mockk(relaxed = true), {}, {}, {}, {}, {})
        }

    @Test
    fun practice() =
        capture("practice") {
            PracticeScreen(
                PracticeUiState.Practicing("Sanitätsausbildung A", recovery, StudyPhase.Checked(setOf(0, 2)), position = 4, roundSize = 20),
                mockk(relaxed = true),
                onBack = {},
                onOpenChat = {},
            )
        }

    @Test
    fun examQuestion() =
        capture("exam") {
            ExamScreen(
                ExamUiState.Answering("Sanitätsausbildung A", ExamAnswer(recovery, setOf(0)), index = 6, total = 30, unanswered = 24),
                mockk(relaxed = true),
                onBack = {},
                onPracticeWrong = {},
            )
        }

    // Taller, so the first wrong answer with its explanation fits.
    @Test
    @Config(qualifiers = "w360dp-h1100dp-xhdpi")
    fun examResult() =
        capture("exam_result") {
            val right = List(23) { ExamAnswer(recovery.copy(id = CardId("ok$it")), setOf(0, 2)) }
            ExamScreen(
                ExamUiState.Result(
                    "Sanitätsausbildung A",
                    scoreExam(
                        listOf(ExamAnswer(recovery, setOf(0, 1))) + right + ExamAnswer(recovery.copy(id = CardId("open")), emptySet()),
                    ),
                    passPercent = 90,
                ),
                mockk(relaxed = true),
                onBack = {},
                onPracticeWrong = {},
            )
        }

    @Test
    fun examResultPassed() =
        capture("exam_result_passed") {
            ExamScreen(examResult(right = 17, of = 20, passPercent = 70), mockk(relaxed = true), onBack = {}, onPracticeWrong = {})
        }

    @Test
    fun examResultFailed() =
        capture("exam_result_failed") {
            ExamScreen(examResult(right = 12, of = 20, passPercent = 70), mockk(relaxed = true), onBack = {}, onPracticeWrong = {})
        }

    private fun examResult(
        right: Int,
        of: Int,
        passPercent: Int,
    ): ExamUiState.Result {
        val answers = List(of) { ExamAnswer(recovery.copy(id = CardId("q$it")), if (it < right) setOf(0, 2) else setOf(0, 1)) }
        return ExamUiState.Result("Sanitätsausbildung A", scoreExam(answers), passPercent)
    }

    @Test
    fun browserWithFilter() =
        capture("browser") {
            CardBrowserScreen(
                CardBrowserUiState.Content(
                    "Sanitätsausbildung A",
                    listOf("Kapitel 8", "Schlaganfall", "Herzinfarkt"),
                    CardFilter(flaggedOnly = true, tags = setOf("Kapitel 8")),
                    listOf(
                        CardRow(stroke.id, stroke.question(), multipleChoice = false, CardStatus.Due, Severity.WARNING, hasChat = true),
                        CardRow(CardId("k08.002"), "Woran erkennt man einen Herzinfarkt?", false, CardStatus.New, Severity.WARNING),
                        CardRow(
                            CardId("k08.010"),
                            "Welche Lagerung bei Atemnot?",
                            true,
                            CardStatus.Scheduled(Interval.Days(3)),
                            Severity.INFO,
                        ),
                    ),
                    totalCards = 434,
                ),
                query = "",
                actions = mockk(relaxed = true),
                onOpen = {},
                onBack = {},
            )
        }

    @Test
    fun stats() =
        capture("stats") {
            StatsScreen(StatsUiState.Content(stats), onGoToDecks = {}, onRetry = {})
        }

    @Test
    fun settings() =
        capture("settings") {
            SettingsScreen("0.1.0", SettingsUiState(chatCount = 3), mockk(relaxed = true), onOpenApiKey = {
            }, onOpenPrivacy = {}, onOpenOnDeviceModel = {}, onOpenUpdateGuide = {}, onStartTutorial = {})
        }

    @Test
    fun settingsWithGemini() =
        capture("settings_gemini") {
            SettingsScreen(
                "0.1.0",
                SettingsUiState(
                    provider = AiProvider.GEMINI,
                    keySuffixes = mapOf(AiProvider.ANTHROPIC to "AB12", AiProvider.GEMINI to "GE34"),
                    chatCount = 3,
                ),
                mockk(relaxed = true),
                onOpenApiKey = {},
                onOpenPrivacy = {},
                onOpenOnDeviceModel = {},
                onOpenUpdateGuide = {},
                onStartTutorial = {},
            )
        }

    @Test
    fun settingsWithOpenAi() =
        capture("settings_openai") {
            SettingsScreen(
                "0.1.0",
                SettingsUiState(
                    provider = AiProvider.OPENAI,
                    keySuffixes = mapOf(AiProvider.OPENAI to "OA56"),
                    chatCount = 3,
                ),
                mockk(relaxed = true),
                onOpenApiKey = {},
                onOpenPrivacy = {},
                onOpenOnDeviceModel = {},
                onOpenUpdateGuide = {},
                onStartTutorial = {},
            )
        }

    @Test
    fun settingsOnDevice() =
        capture("settings_on_device") {
            SettingsScreen(
                "0.1.0",
                SettingsUiState(
                    provider = AiProvider.ON_DEVICE,
                    keySuffixes = mapOf(AiProvider.ANTHROPIC to "AB12"),
                    chatCount = 3,
                    onDevice = OnDeviceModelState.Installed(OnDeviceModel.E4B),
                ),
                mockk(relaxed = true),
                onOpenApiKey = {},
                onOpenPrivacy = {},
                onOpenOnDeviceModel = {},
                onOpenUpdateGuide = {},
                onStartTutorial = {},
            )
        }

    @Test
    fun onDeviceModelOffer() =
        capture("on_device_model") {
            OnDeviceModelScreen(
                OnDeviceModelUiState(OnDeviceModelState.Absent(OnDeviceModel.E4B), listOf(OnDeviceModel.E4B, OnDeviceModel.E2B)),
                mockk(relaxed = true),
                onBack = {},
            )
        }

    @Test
    fun onDeviceModelDownloading() =
        capture("on_device_model_downloading") {
            OnDeviceModelScreen(
                OnDeviceModelUiState(
                    OnDeviceModelState.Downloading(OnDeviceModel.E4B, 1_200_000_000),
                    listOf(OnDeviceModel.E4B, OnDeviceModel.E2B),
                ),
                mockk(relaxed = true),
                onBack = {},
            )
        }

    @Test
    fun chatOnDevice() =
        capture("chat_on_device") {
            CardChatScreen(
                CardChatUiState.Content(
                    stroke,
                    emptyList(),
                    readiness = AiReadiness.READY,
                    provider = AiProvider.ON_DEVICE,
                    hasDocument = true,
                    scope = DocumentScope.PASSAGES,
                ),
                input = "",
                actions = mockk(relaxed = true),
                onBack = {},
                onOpenSettings = {},
            )
        }

    @Test
    fun chatWithoutKey() =
        capture("chat") {
            CardChatScreen(
                CardChatUiState.Content(stroke, emptyList(), readiness = AiReadiness.NEEDS_KEY),
                input = "",
                actions = mockk(relaxed = true),
                onBack = {},
                onOpenSettings = {},
            )
        }

    // Taller, so the whole card with its button fits the 60 % it may take.
    @Test
    @Config(qualifiers = "w360dp-h1100dp-xhdpi")
    fun chatAskingForGeminiTerms() =
        capture("chat_gemini_terms") {
            CardChatScreen(
                CardChatUiState.Content(
                    stroke,
                    emptyList(),
                    readiness = AiReadiness.READY,
                    provider = AiProvider.GEMINI,
                    termsRequired = true,
                ),
                input = "",
                actions = mockk(relaxed = true),
                onBack = {},
                onOpenSettings = {},
            )
        }

    // Gemini's key screen before the terms are confirmed: the box is unticked, saving is disabled.
    @Test
    fun apiKeyGeminiTerms() =
        capture("api_key_gemini_terms") {
            ApiKeyScreen(
                ApiKeyUiState(provider = AiProvider.GEMINI, loading = false, termsRequired = true),
                mockk(relaxed = true),
                onBack = {},
            )
        }

    // The bundled privacy notice (generated from docs/datenschutz.md), from the top.
    @Test
    fun privacy() =
        capture("privacy") {
            PrivacyScreen(readPrivacyNotice(LocalContext.current), onBack = {})
        }

    @Test
    fun chatEditingTheLastQuestion() =
        capture("chat_edit") {
            CardChatScreen(
                CardChatUiState.Content(
                    stroke,
                    listOf(
                        ChatMessage(ChatMessage.Role.USER, "Wie lange dauert das?", Instant.EPOCH),
                        ChatMessage(ChatMessage.Role.ASSISTANT, "Das kommt darauf an, was du meinst.", Instant.EPOCH),
                    ),
                    readiness = AiReadiness.READY,
                    editing = true,
                ),
                input = "Wie lange dauert das?",
                actions = mockk(relaxed = true),
                onBack = {},
                onOpenSettings = {},
            )
        }

    @Test
    fun chatWithoutDocument() =
        capture("chat_no_document") {
            CardChatScreen(
                CardChatUiState.Content(
                    stroke,
                    listOf(
                        ChatMessage(ChatMessage.Role.USER, "Wie lange dauert das?", Instant.EPOCH),
                        ChatMessage(ChatMessage.Role.ASSISTANT, "Bis der Notarzt übernimmt.", Instant.EPOCH),
                    ),
                    readiness = AiReadiness.READY,
                ),
                input = "Und bei Kindern?",
                actions = mockk(relaxed = true),
                onBack = {},
                onOpenSettings = {},
            )
        }

    @Test
    fun chatDocumentNeededLight() = chatDocumentNeeded(dark = false)

    @Test
    fun chatDocumentNeededDark() = chatDocumentNeeded(dark = true)

    private fun chatDocumentNeeded(dark: Boolean) =
        captureDialog("chat_document_needed", dark) {
            CardChatScreen(
                CardChatUiState.Content(stroke, emptyList(), readiness = AiReadiness.READY, documentNeeded = true),
                input = "",
                actions = mockk(relaxed = true),
                onBack = {},
                onOpenSettings = {},
            )
        }

    @Test
    fun chatWithDocument() =
        capture("chat_document") {
            val passages =
                listOf(
                    PassageRef(1, "S. 22", "Teilnehmerunterlage San A", "Größen der Guedeltuben …"),
                    PassageRef(2, "S. 23", "Teilnehmerunterlage San A", "Einführen des Guedeltubus …"),
                )
            CardChatScreen(
                CardChatUiState.Content(
                    stroke,
                    listOf(
                        ChatMessage(ChatMessage.Role.USER, "Wie finde ich die richtige Größe des Guedeltubus?", Instant.EPOCH),
                        ChatMessage(
                            ChatMessage.Role.ASSISTANT,
                            "Miss vom Mundwinkel bis zum Ohrläppchen; der Tubus sollte genau so lang sein (S. 22).",
                            Instant.EPOCH,
                            passages = passages,
                        ),
                    ),
                    readiness = AiReadiness.READY,
                    hasDocument = true,
                    scope = DocumentScope.PASSAGES,
                ),
                input = "",
                actions = mockk(relaxed = true),
                onBack = {},
                onOpenSettings = {},
            )
        }

    @Test
    fun chatWithWholeDocument() =
        capture("chat_whole_document") {
            CardChatScreen(
                CardChatUiState.Content(
                    stroke,
                    emptyList(),
                    readiness = AiReadiness.READY,
                    hasDocument = true,
                    scope = DocumentScope.WHOLE,
                    wholeDocumentTokens = 66_412,
                ),
                input = "",
                actions = mockk(relaxed = true),
                onBack = {},
                onOpenSettings = {},
            )
        }

    @Test
    fun importMergeChoice() =
        capture("import") {
            ImportScreen(merging, mockk(relaxed = true), onChooseOther = {}, onBack = {}, onDone = {})
        }

    @Test
    fun generationSetup() =
        capture("generate") {
            GenerateScreen(
                GenerateUiState.Setup(
                    DocumentInfo("Skript Rettungsschwimmen.pdf", pages = 48),
                    "Skript Rettungsschwimmen",
                    DeckCategory.RETTUNGSSCHWIMMEN,
                    GenerateTarget.NewDeck,
                    AiModelChoice.BALANCED,
                    EuroRange(60, 180),
                    3,
                    true,
                    listOf(DeckChoice(sanA.id, sanA.title, Deck.Origin.BUNDLED)),
                ),
                mockk(relaxed = true),
                GenerateNavigation(onBack = {}, onDone = {}, onOpenApiKey = {}, onOpenModelChoice = {}, onChooseOther = {}),
            )
        }

    /** The whole setup with Gemini: Google's models, prices and privacy terms. */
    @Test
    @Config(qualifiers = "w360dp-h1450dp-xhdpi")
    fun generationSetupWithGemini() =
        capture("generate_gemini") {
            GenerateScreen(
                GenerateUiState.Setup(
                    DocumentInfo("Skript Rettungsschwimmen.pdf", pages = 48),
                    "Skript Rettungsschwimmen",
                    DeckCategory.RETTUNGSSCHWIMMEN,
                    GenerateTarget.Existing(DeckChoice(sanA.id, sanA.title, Deck.Origin.BUNDLED)),
                    AiModelChoice.BALANCED,
                    EuroRange(30, 80),
                    3,
                    true,
                    listOf(DeckChoice(sanA.id, sanA.title, Deck.Origin.BUNDLED)),
                    provider = AiProvider.GEMINI,
                ),
                mockk(relaxed = true),
                GenerateNavigation(onBack = {}, onDone = {}, onOpenApiKey = {}, onOpenModelChoice = {}, onChooseOther = {}),
            )
        }

    /** A stored, interrupted generation (F.13): fixed settings, the cost of the remaining chunks. */
    @Test
    @Config(qualifiers = "w360dp-h1000dp-xhdpi")
    fun generationResume() =
        capture("generate_resume") {
            GenerateScreen(
                GenerateUiState.Resume(
                    DocumentInfo("Skript Rettungsschwimmen.pdf", pages = 48),
                    deckTitle = "Skript Rettungsschwimmen",
                    existingDeck = false,
                    nextChunk = 1,
                    chunks = 3,
                    cards = 14,
                    model = AiModelChoice.BALANCED,
                    provider = AiProvider.GEMINI,
                    cardMix = CardMix.MIXED,
                    cost = EuroRange(20, 60),
                    hasKey = true,
                ),
                mockk(relaxed = true),
                GenerateNavigation(onBack = {}, onDone = {}, onOpenApiKey = {}, onOpenModelChoice = {}, onChooseOther = {}),
            )
        }

    /** The deck list offering an interrupted generation. */
    @Test
    fun decksWithInterruptedGeneration() =
        capture("decks_job") {
            DecksScreen(
                DecksUiState.Content(listOf(sanA, rsSilber, ownDeck)),
                onStart = { _, _ -> },
                onBrowse = {},
                onAcknowledgeKeyLoss = {},
                onRetry = {},
                onOpenApiKey = {},
                onImportFile = {},
                onGenerateFile = {},
                onExport = {},
                message = null,
                onMessageShown = {},
                management = mockk(relaxed = true),
                options = null,
                optionsActions = mockk(relaxed = true),
                job = JobSummary("Skript Rettungsschwimmen", nextChunk = 1, chunks = 3, cards = 14),
            )
        }

    @Test
    fun decksEmpty() =
        capture("decks_empty") {
            EmptyDecks()
        }

    @Test
    fun catalog() =
        capture("catalog") {
            CatalogScreen(
                CatalogUiState.Content(
                    listOf(
                        CatalogItem(
                            CatalogDeck(
                                DeckId("rs-silber"),
                                "Rettungsschwimmen Silber",
                                "Lernkarten zum Deutschen Rettungsschwimmabzeichen Silber.",
                                DeckCategory.RETTUNGSSCHWIMMEN,
                                96,
                                0,
                            ),
                            added = false,
                        ),
                        CatalogItem(
                            CatalogDeck(
                                sanA.id,
                                sanA.title,
                                "Lernkarten zur DLRG-Sanitätsausbildung A (Sanitätshelfer) auf Grundlage der Teilnehmerunterlage " +
                                    "„Sanitätsausbildung A“, 3. Auflage (aktualisiert) Oktober 2021.",
                                DeckCategory.SANITAETSWESEN,
                                434,
                                125,
                            ),
                            added = true,
                        ),
                    ),
                ),
                actions = mockk(relaxed = true),
                onBack = {},
            )
        }

    /** Captures [content] as `<name>_light.png` and `<name>_dark.png`. */
    @Test
    fun chatDocumentScopeAtLargeFont() =
        capture("chat_document_scope_large_font") {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                CardChatScreen(
                    CardChatUiState.Content(
                        stroke,
                        emptyList(),
                        readiness = AiReadiness.READY,
                        hasDocument = true,
                        scope = DocumentScope.PASSAGES,
                    ),
                    input = "",
                    actions = mockk(relaxed = true),
                    onBack = {},
                    onOpenSettings = {},
                )
            }
        }

    @Test
    fun deckDocuments() =
        capture("deck_documents") {
            DeckDocumentsScreen(
                DeckDocumentsUiState.Content(
                    sanA.title,
                    listOf(
                        SourceDocumentInfo(4, "Teilnehmerunterlage San A.pdf", SourceKind.PDF, 82, 169_000, now),
                        SourceDocumentInfo(5, "Notizen Lehrgang.md", SourceKind.TEXT, null, 3_456, now),
                    ),
                    full = false,
                    adding = false,
                ),
                NoDocumentActions,
                onAdd = {},
                onBack = {},
            )
        }

    @Test
    fun deckDocumentsEmpty() =
        capture("deck_documents_empty") {
            DeckDocumentsScreen(
                DeckDocumentsUiState.Content(sanA.title, emptyList(), full = false, adding = false),
                NoDocumentActions,
                onAdd = {},
                onBack = {},
            )
        }

    @Test
    fun deckDocumentRemoveLight() = deckDocumentRemove(dark = false)

    @Test
    fun deckDocumentRemoveDark() = deckDocumentRemove(dark = true)

    private fun deckDocumentRemove(dark: Boolean) =
        captureDialog("deck_document_remove", dark) {
            RemoveDocumentDialog("Teilnehmerunterlage San A.pdf", onConfirm = {}, onDismiss = {})
        }

    private object NoDocumentActions : DeckDocumentsActions {
        override fun add(uri: String) = Unit

        override fun remove(documentId: Long) = Unit

        override fun messageShown() = Unit

        override fun retry() = Unit
    }

    @Test
    fun receivedDocumentWithInterruptedJobLight() = receivedDocumentWithInterruptedJob(dark = false)

    @Test
    fun receivedDocumentWithInterruptedJobDark() = receivedDocumentWithInterruptedJob(dark = true)

    private fun receivedDocumentWithInterruptedJob(dark: Boolean) =
        captureDialog("incoming_document_interrupted_job", dark) {
            IncomingFileDialogs(
                IncomingUiState.ChooseAction(
                    "content://files.example/1",
                    PendingJob.Interrupted(JobSummary("Skript Rettungsschwimmen", nextChunk = 2, chunks = 5, cards = 14)),
                ),
                generationOpen = false,
                generation = GenerationAccess.AVAILABLE,
                actions = NoActions,
                onCreate = {},
            )
        }

    @Test
    fun receivedDocumentChoiceLight() = receivedDocumentChoice(dark = false)

    @Test
    fun receivedDocumentChoiceDark() = receivedDocumentChoice(dark = true)

    private fun receivedDocumentChoice(dark: Boolean) =
        captureDialog("incoming_document_choice", dark) {
            IncomingFileDialogs(
                IncomingUiState.ChooseAction("content://files.example/1", PendingJob.None),
                generationOpen = false,
                generation = GenerationAccess.AVAILABLE,
                actions = NoActions,
                onCreate = {},
            )
        }

    @Test
    fun updateQuestionLight() = updateDialog(UpdatePrompt.AskToCheck, "update_question", dark = false)

    @Test
    fun updateQuestionDark() = updateDialog(UpdatePrompt.AskToCheck, "update_question", dark = true)

    @Test
    fun updateOfferLight() = updateDialog(UpdatePrompt.Offer(ReleaseVersion(0, 4, 0)), "update_offer", dark = false)

    @Test
    fun updateOfferDark() = updateDialog(UpdatePrompt.Offer(ReleaseVersion(0, 4, 0)), "update_offer", dark = true)

    private fun updateDialog(
        prompt: UpdatePrompt,
        name: String,
        dark: Boolean,
    ) = captureDialog(name, dark) { UpdateDialogs(prompt, ReleaseVersion(0, 3, 0), mockk(relaxed = true), {}) }

    @Test
    fun tutorialWelcome() = tutorial("tutorial_welcome", TutorialStop.WELCOME)

    @Test
    fun tutorialAddDeck() = tutorial("tutorial_add_deck", TutorialStop.ADD_DECK)

    @Test
    fun tutorialLearn() = tutorial("tutorial_learn", TutorialStop.LEARN) { DecksWithContent() }

    @Test
    fun tutorialStudy() = tutorial("tutorial_study", TutorialStop.STUDY) { TrialCardScreen(AnswerInputState(), {}, {}) }

    @Test
    fun tutorialAi() = tutorial("tutorial_ai", TutorialStop.AI)

    @Test
    fun tutorialUpdates() = tutorial("tutorial_updates", TutorialStop.UPDATES)

    @Test
    fun tutorialLargeFont() = tutorial("tutorial_large_font", TutorialStop.UPDATES, fontScale = 2f)

    /** The stop over the real app: the empty deck list or the settings unless given. */
    private fun tutorial(
        name: String,
        stop: TutorialStop,
        fontScale: Float = 1f,
        content: @Composable () -> Unit = { if (stop.tab == TopLevelDestination.SETTINGS) DefaultSettings() else EmptyDecks() },
    ) = capture(name) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            val studying = stop == TutorialStop.STUDY
            TutorialHost(
                TutorialState.Showing(stop),
                mockk(relaxed = true),
                TutorialScreen(stop.tab.takeUnless { studying }, studying),
                mockk(relaxed = true),
            ) { banner ->
                AppNavigationScaffold(stop.tab.takeUnless { studying }, onSelect = {}, banner, content)
            }
        }
    }

    @Test
    fun tutorialSheetLight() = tutorialSheet(dark = false)

    @Test
    fun tutorialSheetDark() = tutorialSheet(dark = true)

    private fun tutorialSheet(dark: Boolean) =
        captureDialog("tutorial_sheet", dark, prepare = { compose.onNodeWithContentDescription("Deck hinzufügen").performClick() }) {
            CompositionLocalProvider(LocalTutorialGuide provides TutorialGuide(TutorialStop.ADD_DECK, {}, {}, {})) { EmptyDecks() }
        }

    @Composable
    private fun DefaultSettings() = SettingsScreen("0.1.0", SettingsUiState(), mockk(relaxed = true), {}, {}, {}, {}, {})

    @Composable
    private fun DecksWithContent() =
        DecksScreen(
            DecksUiState.Content(listOf(sanA, rsSilber, ownDeck)),
            onStart = { _, _ -> },
            onBrowse = {},
            onAcknowledgeKeyLoss = {},
            onRetry = {},
            onOpenApiKey = {},
            onImportFile = {},
            onGenerateFile = {},
            onExport = {},
            message = null,
            onMessageShown = {},
            management = mockk(relaxed = true),
            options = null,
            optionsActions = mockk(relaxed = true),
        )

    @Composable
    private fun EmptyDecks() =
        DecksScreen(
            DecksUiState.Empty,
            onStart = { _, _ -> },
            onBrowse = {},
            onAcknowledgeKeyLoss = {},
            onRetry = {},
            onOpenApiKey = {},
            onImportFile = {},
            onGenerateFile = {},
            onExport = {},
            message = null,
            onMessageShown = {},
            management = mockk(relaxed = true),
            options = null,
            optionsActions = mockk(relaxed = true),
        )

    @Test
    fun tutorialSkipLight() = tutorialSkip(dark = false)

    @Test
    fun tutorialSkipDark() = tutorialSkip(dark = true)

    private fun tutorialSkip(dark: Boolean) =
        captureDialog("tutorial_skip", dark, prepare = { compose.onNodeWithText("Tutorial überspringen").performClick() }) {
            TutorialBar(TutorialState.Showing(TutorialStop.WELCOME), TutorialPlace(), Spotlight(), mockk(relaxed = true), {}, {}, {})
        }

    // The whole guide in one picture.
    @Test
    @Config(qualifiers = "w360dp-h2700dp-xhdpi")
    fun updateGuide() = capture("update_guide") { UpdateGuideScreen("https://github.com", onBack = {}) }

    private object NoActions : IncomingFileActions {
        override fun chooseDeck() = Unit

        override fun attach(deck: DeckId) = Unit

        override fun dismiss() = Unit

        override fun resumeJob() = Unit

        override fun askDiscard() = Unit

        override fun discardAndCreate() = Unit

        override fun cancelDiscard() = Unit
    }

    private fun capture(
        name: String,
        prepare: () -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        var dark by mutableStateOf(false)
        compose.setContent { DlrgTheme(darkTheme = dark, content = content) }
        prepare()
        listOf(false, true).forEach {
            dark = it
            compose.onRoot().captureRoboImage("${name}_${if (it) "dark" else "light"}.png", OPTIONS)
            compose.onRoot().checkRoboAccessibility(AccessibilityChecks)
        }
    }

    /**
     * Like [capture] for a dialog, which lives in its own window and semantics root; that window does not follow a
     * theme switch in place, so each theme is its own test.
     */
    private fun captureDialog(
        name: String,
        dark: Boolean,
        prepare: () -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        compose.setContent { DlrgTheme(darkTheme = dark, content = content) }
        prepare()
        val dialog = compose.onAllNodes(isRoot()).onLast()
        dialog.captureRoboImage("${name}_${if (dark) "dark" else "light"}.png", OPTIONS)
        dialog.checkRoboAccessibility(AccessibilityChecks)
    }

    private companion object {
        // Font rendering may differ in single pixels between machines; real changes move far more.
        val OPTIONS = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f))

        val berlin: ZoneId = ZoneId.of("Europe/Berlin")
        val now = LocalDateTime.parse("2026-12-20T15:00").atZone(berlin).toInstant()

        val sanA =
            DeckItem(
                DeckId("san-a"),
                "Sanitätsausbildung A",
                "Lernkarten zur DLRG-Sanitätsausbildung A (Sanitätshelfer)",
                12,
                20,
                138,
                434,
                NextDue.InMinutes(45),
                DeckCategory.SANITAETSWESEN,
                Deck.Origin.BUNDLED,
            )
        val rsSilber =
            sanA.copy(
                id = DeckId("rs-silber"),
                title = "Rettungsschwimmen Silber",
                description = "Theorie zum Deutschen Rettungsschwimmabzeichen Silber",
                due = 0,
                new = 0,
                seen = 85,
                cardCount = 85,
                nextDue = NextDue.Tomorrow,
                category = DeckCategory.RETTUNGSSCHWIMMEN,
            )
        val ownDeck =
            sanA.copy(
                id = DeckId("eigen"),
                title = "Funkverkehr",
                description = "",
                due = 3,
                new = 5,
                seen = 10,
                cardCount = 24,
                category = DeckCategory.EINSATZ,
                origin = Deck.Origin.USER,
            )

        // A real card of the bundled deck with its guideline warning.
        val stroke =
            Card(
                CardId("san-a.k08.006"),
                QuestionAnswer(
                    "Welche Maßnahmen gelten beim Schlaganfall?",
                    "• Ansprechen, beruhigen\n• Oberkörper erhöht lagern; bei Bewusstlosigkeit Seitenlage\n" +
                        "• Ständige Kontrolle der Lebensfunktionen\n• Sauerstoffgabe\n• Notruf (veranlassen)\n• Ständige Betreuung",
                ),
                Provenance.AUTHOR,
                sourceReference = "Kapitel 8 – Schlaganfall, S. 50",
                contentFlags =
                    listOf(
                        ContentFlag(
                            Severity.WARNING,
                            "ERC 2025: Sauerstoff nur geben, wenn man darin ausgebildet ist und Atemnot bzw. Zeichen von " +
                                "Sauerstoffmangel bestehen; mit Pulsoxymeter auf SpO2 94–98 % titrieren (bekannte COPD: 88–92 %). " +
                                "Unkontrollierte, routinemäßige Sauerstoffgabe (z. B. bei Brustschmerz oder Schlaganfall ohne " +
                                "Hypoxie) wird nicht mehr empfohlen.",
                            Provenance.AI,
                            reference = "ERC-Leitlinien 2025, Erste Hilfe (Resuscitation 2025;215:110752)",
                            links =
                                listOf(
                                    SourceLink("https://doi.org/10.1016/j.resuscitation.2025.110752"),
                                    SourceLink("https://www.erc.edu/science-research/guidelines/guidelines-2025/guidelines-2025-english"),
                                ),
                        ),
                    ),
            )

        val recovery =
            Card(
                CardId("san-a.k03.014"),
                MultipleChoice(
                    "Woran erkennst du, dass eine Person bewusstlos ist?",
                    listOf("Sie reagiert nicht auf Ansprechen", "Sie atmet schnell", "Sie reagiert nicht auf Anfassen", "Sie ist blass"),
                    setOf(0, 2),
                    explanation = "Bewusstlos ist, wer weder auf lautes Ansprechen noch auf Anfassen reagiert.",
                ),
                Provenance.AUTHOR,
                sourceReference = "Kapitel 3 – Bewusstlosigkeit, S. 21",
            )

        fun Card.question() = (content as QuestionAnswer).question

        val revealedStroke =
            StudyUiState.Studying(
                "Sanitätsausbildung A",
                stroke,
                StudyPhase.Answer,
                reviewed = 4,
                remaining = 16,
                intervals = AnswerIntervals(notKnown = Interval.Minutes(10), known = Interval.Days(3)),
            )

        val stats =
            run {
                fun at(local: String) = LocalDateTime.parse(local).atZone(berlin).toInstant()

                val days = listOf(14, 15, 16, 18, 19, 20)
                val logs =
                    days.flatMap { day ->
                        List(day % 7 + 4) { i ->
                            val rating = if (i % 5 == 0) Rating.AGAIN else Rating.GOOD
                            ReviewLog(
                                rating,
                                at("2026-12-%02dT%02d:00".format(day, 8 + i)),
                                if (i <
                                    2
                                ) {
                                    null
                                } else {
                                    ReviewState.Phase.REVIEW
                                },
                                null,
                                null,
                            )
                        }
                    }
                val schedules =
                    listOf(21, 21, 22, 23, 23, 23, 25, 26).map { day ->
                        ReviewState(ReviewState.Phase.REVIEW, 3.0, 5.0, at("2026-12-${day}T09:00"), now, 1, 0, 0)
                    }
                summarizeStats(logs, schedules, logs.map { it.reviewedAt.atZone(berlin).toLocalDate() }.toSet(), now, berlin)
            }

        val merging =
            ImportUiState.Merging(
                preview =
                    ImportUiState.Preview(
                        ImportedDeck(
                            DeckId("eigen"),
                            "Funkverkehr",
                            "",
                            3,
                            List(26) { i -> Card(CardId("f$i"), QuestionAnswer("Frage $i?", "Antwort $i"), Provenance.USER) },
                        ),
                        ImportTarget.New,
                        DeckCategory.EINSATZ,
                    ),
                stored = StoredDeckInfo("Funkverkehr", activeCards = 24, version = 2),
                options =
                    listOf(
                        MergeOption(
                            ImportStrategy.EXTEND,
                            MergeSummary(added = 2, updated = 0, unchanged = 24, archived = 0, removed = 0),
                            true,
                        ),
                        MergeOption(
                            ImportStrategy.UPDATE,
                            MergeSummary(added = 2, updated = 3, unchanged = 20, archived = 1, removed = 0),
                            true,
                        ),
                        MergeOption(
                            ImportStrategy.REPLACE,
                            MergeSummary(added = 26, updated = 0, unchanged = 0, archived = 0, removed = 24),
                            true,
                        ),
                    ),
                selected = ImportStrategy.UPDATE,
            )
    }
}
