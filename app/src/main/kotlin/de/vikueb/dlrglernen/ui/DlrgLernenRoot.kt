package de.vikueb.dlrglernen.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.ai.GenerationAccess
import de.vikueb.dlrglernen.ui.decks.DeckStart
import de.vikueb.dlrglernen.ui.generate.RESUME_JOB_URI
import de.vikueb.dlrglernen.ui.incoming.IncomingFileActions
import de.vikueb.dlrglernen.ui.incoming.IncomingFileDialogs
import de.vikueb.dlrglernen.ui.incoming.IncomingUiState
import de.vikueb.dlrglernen.ui.navigation.ApiKeyRoute
import de.vikueb.dlrglernen.ui.navigation.AppNavigationScaffold
import de.vikueb.dlrglernen.ui.navigation.AppScreens
import de.vikueb.dlrglernen.ui.navigation.CardBrowserRoute
import de.vikueb.dlrglernen.ui.navigation.CardChatRoute
import de.vikueb.dlrglernen.ui.navigation.CardDetailRoute
import de.vikueb.dlrglernen.ui.navigation.CatalogRoute
import de.vikueb.dlrglernen.ui.navigation.DeckDocumentsRoute
import de.vikueb.dlrglernen.ui.navigation.DecksRoute
import de.vikueb.dlrglernen.ui.navigation.ExamRoute
import de.vikueb.dlrglernen.ui.navigation.GenerateRoute
import de.vikueb.dlrglernen.ui.navigation.HiltAppScreens
import de.vikueb.dlrglernen.ui.navigation.ImportRoute
import de.vikueb.dlrglernen.ui.navigation.OnDeviceModelRoute
import de.vikueb.dlrglernen.ui.navigation.PracticeCardsRoute
import de.vikueb.dlrglernen.ui.navigation.PracticeRoute
import de.vikueb.dlrglernen.ui.navigation.PrivacyRoute
import de.vikueb.dlrglernen.ui.navigation.SettingsRoute
import de.vikueb.dlrglernen.ui.navigation.StatsRoute
import de.vikueb.dlrglernen.ui.navigation.StudyRoute
import de.vikueb.dlrglernen.ui.navigation.TopLevelDestination
import de.vikueb.dlrglernen.ui.navigation.TrialCardRoute
import de.vikueb.dlrglernen.ui.navigation.UpdateGuideRoute
import de.vikueb.dlrglernen.ui.tutorial.TutorialActions
import de.vikueb.dlrglernen.ui.tutorial.TutorialHost
import de.vikueb.dlrglernen.ui.tutorial.TutorialNavigator
import de.vikueb.dlrglernen.ui.tutorial.TutorialScreen
import de.vikueb.dlrglernen.ui.tutorial.TutorialState
import de.vikueb.dlrglernen.ui.tutorial.TutorialStop

/**
 * Single-activity navigation: decks, statistics and settings as tabs; studying and browsing full screen above them.
 * A file opened or shared with the app ([incoming]) opens the import or the generation above the current screen,
 * through the same routes as the pickers; nothing else is reachable from outside. The [tutorial] stays below all screens.
 */
@Composable
fun DlrgLernenRoot(
    screens: AppScreens = HiltAppScreens,
    navController: NavHostController = rememberNavController(),
    incoming: IncomingUiState? = null,
    incomingActions: IncomingFileActions = NoIncomingFile,
    generation: GenerationAccess = GenerationAccess.AVAILABLE,
    tutorial: TutorialState = TutorialState.Hidden,
    tutorialActions: TutorialActions = NoTutorial,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current =
        TopLevelDestination.entries.find { destination ->
            backStackEntry?.destination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
        }
    val navigator =
        object : TutorialNavigator {
            override fun openTab(tab: TopLevelDestination) = navController.navigateToTopLevel(tab)

            override fun openTrialCard() = navController.navigate(TrialCardRoute) { launchSingleTop = true }

            override fun leaveStudy() {
                navController.popBackStack()
            }
        }
    val screen =
        backStackEntry?.destination?.let { TutorialScreen(current, studying = it.hasRoute<StudyRoute>() || it.hasRoute<TrialCardRoute>()) }
    TutorialHost(tutorial, tutorialActions, screen, navigator) { banner ->
        AppNavigationScaffold(current, onSelect = navController::navigateToTopLevel, banner) {
            AppNavHost(
                navController,
                screens,
                onStartTutorial = {
                    tutorialActions.show(TutorialStop.WELCOME)
                    navController.navigateToTopLevel(TopLevelDestination.DECKS)
                },
            )
        }
    }
    incoming?.let { state ->
        val target =
            when (state) {
                is IncomingUiState.OpenDeckFile -> ImportRoute(state.uri)
                is IncomingUiState.OpenGenerate -> GenerateRoute(state.uri)
                IncomingUiState.OpenResume -> GenerateRoute(RESUME_JOB_URI)
                else -> null
            }
        if (target != null) {
            LaunchedEffect(state) {
                navController.navigate(target)
                incomingActions.dismiss()
            }
        }
        // Recomputed whenever the back stack changes (backStackEntry is observed above).
        val generationOpen = remember(backStackEntry) { runCatching { navController.getBackStackEntry<GenerateRoute>() }.isSuccess }
        IncomingFileDialogs(state, generationOpen, generation, incomingActions) { uri ->
            navController.navigate(GenerateRoute(uri))
            incomingActions.dismiss()
        }
    }
}

/** Every destination of the app. */
@Composable
private fun AppNavHost(
    navController: NavHostController,
    screens: AppScreens,
    onStartTutorial: () -> Unit,
) = NavHost(navController, startDestination = DecksRoute) {
    composable<DecksRoute> { entry ->
        screens.Decks(
            onStart = { deck, start -> entry.whenResumed { navController.navigate(start.route(deck)) } },
            onBrowse = { entry.whenResumed { navController.navigate(CardBrowserRoute(it.value)) } },
            onOpenApiKey = { entry.whenResumed { navController.navigate(ApiKeyRoute) } },
            // The picker's result arrives before the list is resumed again.
            onImport = { entry.whenOnTop(navController) { navController.navigate(ImportRoute(it)) } },
            onGenerate = { entry.whenOnTop(navController) { navController.navigate(GenerateRoute(it)) } },
            onDiscover = { entry.whenResumed { navController.navigate(CatalogRoute) } },
            onManageDocuments = { entry.whenResumed { navController.navigate(DeckDocumentsRoute(it.value)) } },
        )
    }
    composable<CatalogRoute> { entry -> screens.Catalog(onBack = { entry.whenResumed { navController.navigateUp() } }) }
    composable<DeckDocumentsRoute> { entry ->
        screens.DeckDocuments(
            entry.toRoute<DeckDocumentsRoute>().deckId,
            onBack = { entry.whenResumed { navController.navigateUp() } },
        )
    }
    composable<GenerateRoute> { entry ->
        screens.Generate(
            entry.toRoute<GenerateRoute>().uri,
            onBack = { entry.whenResumed { navController.navigateUp() } },
            onDone = { entry.whenOnTop(navController) { navController.popBackStack() } },
            onOpenApiKey = { entry.whenResumed { navController.navigate(ApiKeyRoute) } },
            onOpenModelChoice = { entry.whenResumed { navController.navigateToTopLevel(TopLevelDestination.SETTINGS) } },
        )
    }
    composable<ImportRoute> { entry ->
        screens.Import(
            entry.toRoute<ImportRoute>().uri,
            onBack = { entry.whenResumed { navController.navigateUp() } },
            // Called by the screen itself after saving, so not only while resumed; but at most once.
            onDone = { entry.whenOnTop(navController) { navController.popBackStack() } },
        )
    }
    composable<StatsRoute> { entry ->
        screens.Stats(onGoToDecks = { entry.whenResumed { navController.navigateToTopLevel(TopLevelDestination.DECKS) } })
    }
    composable<SettingsRoute> { entry ->
        screens.Settings(
            onOpenApiKey = { entry.whenResumed { navController.navigate(ApiKeyRoute) } },
            onOpenPrivacy = { entry.whenResumed { navController.navigate(PrivacyRoute) } },
            onOpenOnDeviceModel = { entry.whenResumed { navController.navigate(OnDeviceModelRoute) } },
            onOpenUpdateGuide = { entry.whenResumed { navController.openUpdateGuide() } },
            onStartTutorial = { entry.whenResumed(onStartTutorial) },
        )
    }
    composable<OnDeviceModelRoute> { entry -> screens.OnDeviceModel(onBack = { entry.whenResumed { navController.navigateUp() } }) }
    composable<ApiKeyRoute> { entry -> screens.ApiKey(onBack = { entry.whenResumed { navController.navigateUp() } }) }
    composable<PrivacyRoute> { entry -> screens.Privacy(onBack = { entry.whenResumed { navController.navigateUp() } }) }
    composable<UpdateGuideRoute> { entry -> screens.UpdateGuide(onBack = { entry.whenResumed { navController.navigateUp() } }) }
    composable<TrialCardRoute> { entry -> screens.TrialCard(onBack = { entry.whenResumed { navController.navigateUp() } }) }
    composable<StudyRoute> { entry ->
        val route = entry.toRoute<StudyRoute>()
        val deckId = route.deckId
        screens.Study(
            deckId,
            route.multipleChoiceOnly,
            onBack = { entry.whenResumed { navController.navigateUp() } },
            onOpenChat = { entry.whenResumed { navController.navigate(CardChatRoute(deckId, it.value)) } },
        )
    }
    composable<PracticeRoute> { entry ->
        val route = entry.toRoute<PracticeRoute>()
        screens.Practice(
            route.deckId,
            route.multipleChoiceOnly,
            cardIds = emptyList(),
            onBack = { entry.whenResumed { navController.navigateUp() } },
            onOpenChat = { entry.whenResumed { navController.navigate(CardChatRoute(route.deckId, it.value)) } },
        )
    }
    composable<PracticeCardsRoute> { entry ->
        val route = entry.toRoute<PracticeCardsRoute>()
        screens.Practice(
            route.deckId,
            multipleChoiceOnly = false,
            route.cards,
            onBack = { entry.whenResumed { navController.navigateUp() } },
            onOpenChat = { entry.whenResumed { navController.navigate(CardChatRoute(route.deckId, it.value)) } },
        )
    }
    composable<ExamRoute> { entry ->
        val route = entry.toRoute<ExamRoute>()
        screens.Exam(
            route,
            onBack = { entry.whenResumed { navController.navigateUp() } },
            onPracticeWrong = { entry.whenResumed { navController.navigate(PracticeCardsRoute(route.deckId, it)) } },
        )
    }
    composable<CardBrowserRoute> { entry ->
        val deckId = entry.toRoute<CardBrowserRoute>().deckId
        screens.CardBrowser(
            deckId,
            onOpen = { entry.whenResumed { navController.navigate(CardDetailRoute(deckId, it.value)) } },
            onBack = { entry.whenResumed { navController.navigateUp() } },
        )
    }
    composable<CardDetailRoute> { entry ->
        val route = entry.toRoute<CardDetailRoute>()
        screens.CardDetail(
            route.deckId,
            route.cardId,
            onBack = { entry.whenResumed { navController.navigateUp() } },
            onOpenChat = { entry.whenResumed { navController.navigate(CardChatRoute(route.deckId, route.cardId)) } },
        )
    }
    composable<CardChatRoute> { entry ->
        val route = entry.toRoute<CardChatRoute>()
        screens.CardChat(
            route.deckId,
            route.cardId,
            onBack = { entry.whenResumed { navController.navigateUp() } },
            onOpenApiKey = { entry.whenResumed { navController.navigate(ApiKeyRoute) } },
            onOpenModelChoice = { entry.whenResumed { navController.navigateToTopLevel(TopLevelDestination.SETTINGS) } },
            onManageDocuments = { entry.whenResumed { navController.navigate(DeckDocumentsRoute(route.deckId)) } },
        )
    }
}

/** Without a received file nothing is asked. */
private object NoIncomingFile : IncomingFileActions {
    override fun chooseDeck() = Unit

    override fun attach(deck: DeckId) = Unit

    override fun dismiss() = Unit

    override fun resumeJob() = Unit

    override fun askDiscard() = Unit

    override fun discardAndCreate() = Unit

    override fun cancelDiscard() = Unit
}

/** Without a tutorial nothing happens. */
private object NoTutorial : TutorialActions {
    override fun show(stop: TutorialStop) = Unit

    override fun finish() = Unit

    override fun answerUpdateCheck(check: Boolean) = Unit
}

/** Shows „So installierst du ein Update“ once above the current screen. */
fun NavController.openUpdateGuide() = navigate(UpdateGuideRoute) { launchSingleTop = true }

/** The destination that starts [deck] this way. */
private fun DeckStart.route(deck: DeckId): Any =
    when (this) {
        is DeckStart.Study -> StudyRoute(deck.value, multipleChoiceOnly)
        is DeckStart.Practice -> PracticeRoute(deck.value, multipleChoiceOnly)
        is DeckStart.Exam -> ExamRoute(deck.value, questions, passPercent)
    }

/** Switches tabs keeping each tab's state; back from any tab leads to the decks. */
private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) =
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

/** Runs [block] only while this destination is resumed: a double tap, or a tap during a transition, navigates once. */
private fun NavBackStackEntry.whenResumed(block: () -> Unit) {
    if (lifecycle.currentState == Lifecycle.State.RESUMED) block()
}

/**
 * Runs [block] only while this entry is on top, so a second call does nothing once it navigated. Unlike [whenResumed]
 * it also runs while the entry is only started, as when an activity result arrives.
 */
private fun NavBackStackEntry.whenOnTop(
    navController: NavController,
    block: () -> Unit,
) {
    if (navController.currentBackStackEntry == this) block()
}
