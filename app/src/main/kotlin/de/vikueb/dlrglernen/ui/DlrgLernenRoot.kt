package de.vikueb.dlrglernen.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import de.vikueb.dlrglernen.ui.navigation.AppNavigationScaffold
import de.vikueb.dlrglernen.ui.navigation.AppScreens
import de.vikueb.dlrglernen.ui.navigation.CardBrowserRoute
import de.vikueb.dlrglernen.ui.navigation.CardDetailRoute
import de.vikueb.dlrglernen.ui.navigation.DecksRoute
import de.vikueb.dlrglernen.ui.navigation.HiltAppScreens
import de.vikueb.dlrglernen.ui.navigation.SettingsRoute
import de.vikueb.dlrglernen.ui.navigation.StatsRoute
import de.vikueb.dlrglernen.ui.navigation.StudyRoute
import de.vikueb.dlrglernen.ui.navigation.TopLevelDestination

/** Single-activity navigation: decks, statistics and settings as tabs; studying and browsing full screen above them. */
@Composable
fun DlrgLernenRoot(
    screens: AppScreens = HiltAppScreens,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current =
        TopLevelDestination.entries.find { destination ->
            backStackEntry?.destination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
        }
    AppNavigationScaffold(current, onSelect = navController::navigateToTopLevel) {
        NavHost(navController, startDestination = DecksRoute) {
            composable<DecksRoute> {
                screens.Decks(
                    onStudy = { navController.navigate(StudyRoute(it.value)) },
                    onBrowse = { navController.navigate(CardBrowserRoute(it.value)) },
                )
            }
            composable<StatsRoute> { screens.Stats(onGoToDecks = { navController.navigateToTopLevel(TopLevelDestination.DECKS) }) }
            composable<SettingsRoute> { screens.Settings() }
            composable<StudyRoute> { screens.Study(it.toRoute<StudyRoute>().deckId, onBack = { navController.navigateUp() }) }
            composable<CardBrowserRoute> { entry ->
                val deckId = entry.toRoute<CardBrowserRoute>().deckId
                screens.CardBrowser(
                    deckId,
                    onOpen = { navController.navigate(CardDetailRoute(deckId, it.value)) },
                    onBack = { navController.navigateUp() },
                )
            }
            composable<CardDetailRoute> {
                val route = it.toRoute<CardDetailRoute>()
                screens.CardDetail(route.deckId, route.cardId, onBack = { navController.navigateUp() })
            }
        }
    }
}

/** Switches tabs keeping each tab's state; back from any tab leads to the decks. */
private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) =
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
