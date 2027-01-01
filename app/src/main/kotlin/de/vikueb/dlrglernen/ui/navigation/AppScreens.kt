package de.vikueb.dlrglernen.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.vikueb.dlrglernen.BuildConfig
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.ai.GenerationAccessViewModel
import de.vikueb.dlrglernen.ui.browser.CardBrowserScreen
import de.vikueb.dlrglernen.ui.browser.CardBrowserViewModel
import de.vikueb.dlrglernen.ui.browser.CardDetailScreen
import de.vikueb.dlrglernen.ui.browser.CardDetailViewModel
import de.vikueb.dlrglernen.ui.catalog.CatalogScreen
import de.vikueb.dlrglernen.ui.catalog.CatalogViewModel
import de.vikueb.dlrglernen.ui.chat.CardChatScreen
import de.vikueb.dlrglernen.ui.chat.CardChatViewModel
import de.vikueb.dlrglernen.ui.decks.DeckStart
import de.vikueb.dlrglernen.ui.decks.DecksScreen
import de.vikueb.dlrglernen.ui.decks.DecksViewModel
import de.vikueb.dlrglernen.ui.decks.JobOfferViewModel
import de.vikueb.dlrglernen.ui.decks.rememberDeckExportPicker
import de.vikueb.dlrglernen.ui.decks.rememberDocumentAttachPicker
import de.vikueb.dlrglernen.ui.documents.DeckDocumentsScreen
import de.vikueb.dlrglernen.ui.documents.DeckDocumentsViewModel
import de.vikueb.dlrglernen.ui.exam.ExamScreen
import de.vikueb.dlrglernen.ui.exam.ExamViewModel
import de.vikueb.dlrglernen.ui.generate.GenerateNavigation
import de.vikueb.dlrglernen.ui.generate.GenerateScreen
import de.vikueb.dlrglernen.ui.generate.GenerateViewModel
import de.vikueb.dlrglernen.ui.generate.RESUME_JOB_URI
import de.vikueb.dlrglernen.ui.importing.ImportScreen
import de.vikueb.dlrglernen.ui.importing.ImportViewModel
import de.vikueb.dlrglernen.ui.importing.rememberDeckFilePicker
import de.vikueb.dlrglernen.ui.importing.rememberSourcePicker
import de.vikueb.dlrglernen.ui.practice.PracticeScreen
import de.vikueb.dlrglernen.ui.practice.PracticeViewModel
import de.vikueb.dlrglernen.ui.privacy.PrivacyScreen
import de.vikueb.dlrglernen.ui.privacy.readPrivacyNotice
import de.vikueb.dlrglernen.ui.settings.ApiKeyScreen
import de.vikueb.dlrglernen.ui.settings.ApiKeyViewModel
import de.vikueb.dlrglernen.ui.settings.OnDeviceModelScreen
import de.vikueb.dlrglernen.ui.settings.OnDeviceModelViewModel
import de.vikueb.dlrglernen.ui.settings.SettingsScreen
import de.vikueb.dlrglernen.ui.settings.SettingsViewModel
import de.vikueb.dlrglernen.ui.stats.StatsScreen
import de.vikueb.dlrglernen.ui.stats.StatsViewModel
import de.vikueb.dlrglernen.ui.study.AnswerInputViewModel
import de.vikueb.dlrglernen.ui.study.StudyScreen
import de.vikueb.dlrglernen.ui.study.StudyViewModel
import de.vikueb.dlrglernen.ui.tutorial.TrialCardScreen
import de.vikueb.dlrglernen.ui.update.UpdateGuideScreen
import de.vikueb.dlrglernen.ui.update.UpdateGuideViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The content of each destination; replaced in navigation tests so they run without Hilt. */
interface AppScreens {
    @Composable
    fun Decks(
        onStart: (DeckId, DeckStart) -> Unit,
        onBrowse: (DeckId) -> Unit,
        onOpenApiKey: () -> Unit,
        onImport: (String) -> Unit,
        onGenerate: (String) -> Unit,
        onDiscover: () -> Unit,
        onManageDocuments: (DeckId) -> Unit,
    )

    @Composable
    fun Generate(
        uri: String,
        onBack: () -> Unit,
        onDone: () -> Unit,
        onOpenApiKey: () -> Unit,
        onOpenModelChoice: () -> Unit,
    )

    @Composable
    fun Import(
        uri: String,
        onBack: () -> Unit,
        onDone: () -> Unit,
    )

    @Composable
    fun Study(
        deckId: String,
        multipleChoiceOnly: Boolean,
        onBack: () -> Unit,
        onOpenChat: (CardId) -> Unit,
    )

    /** Practises the deck, or exactly [cardIds] if not empty. */
    @Composable
    fun Practice(
        deckId: String,
        multipleChoiceOnly: Boolean,
        cardIds: List<CardId>,
        onBack: () -> Unit,
        onOpenChat: (CardId) -> Unit,
    )

    @Composable
    fun Exam(
        route: ExamRoute,
        onBack: () -> Unit,
        onPracticeWrong: (List<CardId>) -> Unit,
    )

    @Composable
    fun CardBrowser(
        deckId: String,
        onOpen: (CardId) -> Unit,
        onBack: () -> Unit,
    )

    @Composable
    fun CardDetail(
        deckId: String,
        cardId: String,
        onBack: () -> Unit,
        onOpenChat: () -> Unit,
    )

    @Composable
    fun CardChat(
        deckId: String,
        cardId: String,
        onBack: () -> Unit,
        onOpenApiKey: () -> Unit,
        onOpenModelChoice: () -> Unit,
        onManageDocuments: () -> Unit,
    )

    @Composable
    fun Stats(onGoToDecks: () -> Unit)

    @Composable
    fun Settings(
        onOpenApiKey: () -> Unit,
        onOpenPrivacy: () -> Unit,
        onOpenOnDeviceModel: () -> Unit,
        onOpenUpdateGuide: () -> Unit,
        onStartTutorial: () -> Unit,
    )

    @Composable
    fun ApiKey(onBack: () -> Unit)

    @Composable
    fun OnDeviceModel(onBack: () -> Unit)

    @Composable
    fun Privacy(onBack: () -> Unit)

    /** „So installierst du ein Update“ (F.31). */
    @Composable
    fun UpdateGuide(onBack: () -> Unit)

    /** The tutorial's trial card (F.31). */
    @Composable
    fun TrialCard(onBack: () -> Unit)

    /** „Decks entdecken“ (F.20). */
    @Composable
    fun Catalog(onBack: () -> Unit)

    /** „Unterlagen verwalten“ (F.21). */
    @Composable
    fun DeckDocuments(
        deckId: String,
        onBack: () -> Unit,
    )
}

/** The real screens with their Hilt view models. */
object HiltAppScreens : AppScreens {
    @Composable
    override fun Decks(
        onStart: (DeckId, DeckStart) -> Unit,
        onBrowse: (DeckId) -> Unit,
        onOpenApiKey: () -> Unit,
        onImport: (String) -> Unit,
        onGenerate: (String) -> Unit,
        onDiscover: () -> Unit,
        onManageDocuments: (DeckId) -> Unit,
    ) {
        val viewModel: DecksViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val message by viewModel.message.collectAsStateWithLifecycle()
        val options by viewModel.options.collectAsStateWithLifecycle()
        val offersCatalog by viewModel.offersCatalog.collectAsStateWithLifecycle()
        val offer: JobOfferViewModel = hiltViewModel()
        val job by offer.job.collectAsStateWithLifecycle()
        val generation by hiltViewModel<GenerationAccessViewModel>().state.collectAsStateWithLifecycle()
        LifecycleResumeEffect(viewModel) {
            viewModel.refresh()
            onPauseOrDispose {}
        }
        DecksScreen(
            state,
            onStart,
            onBrowse,
            onAcknowledgeKeyLoss = viewModel::acknowledgeKeyLoss,
            onRetry = viewModel::refresh,
            onOpenApiKey,
            onImportFile = rememberDeckFilePicker(onImport),
            onGenerateFile = rememberSourcePicker(onGenerate),
            onExport = rememberDeckExportPicker(viewModel::export),
            message = message,
            onMessageShown = viewModel::messageShown,
            management = viewModel,
            options = options,
            optionsActions = viewModel,
            onManageDocuments = onManageDocuments,
            job = job,
            onResumeJob = { onGenerate(RESUME_JOB_URI) },
            onDiscardJob = offer::discard,
            onDiscover = onDiscover.takeIf { offersCatalog },
            generation = generation,
        )
    }

    @Composable
    override fun Catalog(onBack: () -> Unit) {
        val viewModel: CatalogViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        CatalogScreen(state, viewModel, onBack)
    }

    @Composable
    override fun DeckDocuments(
        deckId: String,
        onBack: () -> Unit,
    ) {
        val viewModel = hiltViewModel<DeckDocumentsViewModel, DeckDocumentsViewModel.Factory> { it.create(deckId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        val pickDocument = rememberDocumentAttachPicker { _, uri -> viewModel.add(uri) }
        DeckDocumentsScreen(state, viewModel, onAdd = { DeckId.parseOrNull(deckId)?.let(pickDocument) }, onBack)
    }

    @Composable
    override fun Generate(
        uri: String,
        onBack: () -> Unit,
        onDone: () -> Unit,
        onOpenApiKey: () -> Unit,
        onOpenModelChoice: () -> Unit,
    ) {
        val viewModel = hiltViewModel<GenerateViewModel, GenerateViewModel.Factory> { it.create(uri) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        val chooseOther = rememberSourcePicker(viewModel::load)
        GenerateScreen(
            state,
            viewModel,
            GenerateNavigation(onBack, onDone, onOpenApiKey, onOpenModelChoice, chooseOther),
        )
    }

    @Composable
    override fun Import(
        uri: String,
        onBack: () -> Unit,
        onDone: () -> Unit,
    ) {
        val viewModel = hiltViewModel<ImportViewModel, ImportViewModel.Factory> { it.create(uri) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        ImportScreen(state, viewModel, onChooseOther = rememberDeckFilePicker(viewModel::load), onBack, onDone)
    }

    @Composable
    override fun Study(
        deckId: String,
        multipleChoiceOnly: Boolean,
        onBack: () -> Unit,
        onOpenChat: (CardId) -> Unit,
    ) {
        val viewModel = hiltViewModel<StudyViewModel, StudyViewModel.Factory> { it.create(deckId, multipleChoiceOnly) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        val inputs = hiltViewModel<AnswerInputViewModel>()
        val input by inputs.state.collectAsStateWithLifecycle()
        StudyScreen(state, viewModel, onBack, onOpenChat, input, inputs::choose)
    }

    @Composable
    override fun Practice(
        deckId: String,
        multipleChoiceOnly: Boolean,
        cardIds: List<CardId>,
        onBack: () -> Unit,
        onOpenChat: (CardId) -> Unit,
    ) {
        val viewModel =
            hiltViewModel<PracticeViewModel, PracticeViewModel.Factory> { it.create(deckId, multipleChoiceOnly, cardIds) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        val inputs = hiltViewModel<AnswerInputViewModel>()
        val input by inputs.state.collectAsStateWithLifecycle()
        PracticeScreen(state, viewModel, onBack, onOpenChat, input, inputs::choose)
    }

    @Composable
    override fun Exam(
        route: ExamRoute,
        onBack: () -> Unit,
        onPracticeWrong: (List<CardId>) -> Unit,
    ) {
        val viewModel = hiltViewModel<ExamViewModel, ExamViewModel.Factory> { it.create(route.deckId, route.questions, route.passPercent) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        ExamScreen(state, viewModel, onBack, onPracticeWrong)
    }

    @Composable
    override fun CardBrowser(
        deckId: String,
        onOpen: (CardId) -> Unit,
        onBack: () -> Unit,
    ) {
        val viewModel = hiltViewModel<CardBrowserViewModel, CardBrowserViewModel.Factory> { it.create(deckId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        CardBrowserScreen(state, viewModel.query, viewModel, onOpen, onBack)
    }

    @Composable
    override fun CardDetail(
        deckId: String,
        cardId: String,
        onBack: () -> Unit,
        onOpenChat: () -> Unit,
    ) {
        val viewModel = hiltViewModel<CardDetailViewModel, CardDetailViewModel.Factory> { it.create(deckId, cardId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        CardDetailScreen(state, onBack, onOpenChat)
    }

    @Composable
    override fun CardChat(
        deckId: String,
        cardId: String,
        onBack: () -> Unit,
        onOpenApiKey: () -> Unit,
        onOpenModelChoice: () -> Unit,
        onManageDocuments: () -> Unit,
    ) {
        val viewModel = hiltViewModel<CardChatViewModel, CardChatViewModel.Factory> { it.create(deckId, cardId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        // The same picker as „Unterlagen verwalten“, for the card's deck.
        val pickDocument = rememberDocumentAttachPicker { _, uri -> viewModel.addDocument(uri) }
        CardChatScreen(
            state,
            viewModel.input,
            viewModel,
            onBack,
            onOpenApiKey,
            onOpenModelChoice,
            onAddDocument = { DeckId.parseOrNull(deckId)?.let(pickDocument) },
            onManageDocuments = onManageDocuments,
        )
    }

    @Composable
    override fun Stats(onGoToDecks: () -> Unit) {
        val viewModel: StatsViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        LifecycleResumeEffect(viewModel) {
            viewModel.refresh()
            onPauseOrDispose {}
        }
        StatsScreen(state, onGoToDecks, viewModel::refresh)
    }

    @Composable
    override fun Settings(
        onOpenApiKey: () -> Unit,
        onOpenPrivacy: () -> Unit,
        onOpenOnDeviceModel: () -> Unit,
        onOpenUpdateGuide: () -> Unit,
        onStartTutorial: () -> Unit,
    ) {
        val viewModel: SettingsViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        SettingsScreen(
            BuildConfig.VERSION_NAME,
            state,
            viewModel,
            onOpenApiKey,
            onOpenPrivacy,
            onOpenOnDeviceModel,
            onOpenUpdateGuide,
            onStartTutorial,
        )
    }

    @Composable
    override fun OnDeviceModel(onBack: () -> Unit) {
        val viewModel: OnDeviceModelViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        OnDeviceModelScreen(state, viewModel, onBack)
    }

    @Composable
    override fun ApiKey(onBack: () -> Unit) {
        val viewModel: ApiKeyViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        ApiKeyScreen(state, viewModel, onBack)
    }

    @Composable
    override fun Privacy(onBack: () -> Unit) {
        val context = LocalContext.current
        val text by produceState<String?>(null) { value = withContext(Dispatchers.IO) { readPrivacyNotice(context) } }
        PrivacyScreen(text, onBack)
    }

    @Composable
    override fun UpdateGuide(onBack: () -> Unit) {
        val page by hiltViewModel<UpdateGuideViewModel>().downloadPage.collectAsStateWithLifecycle()
        UpdateGuideScreen(page, onBack)
    }

    @Composable
    override fun TrialCard(onBack: () -> Unit) {
        val inputs = hiltViewModel<AnswerInputViewModel>()
        val input by inputs.state.collectAsStateWithLifecycle()
        TrialCardScreen(input, inputs::choose, onBack)
    }
}
