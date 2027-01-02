package de.vikueb.dlrglernen.ui.tutorial

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.vikueb.dlrglernen.ui.navigation.TopLevelDestination
import kotlinx.coroutines.delay

/** The stop and the screen change one after the other; only what stays apart this long needs correcting. */
private const val SETTLE_MILLIS = 300L

/** What the app shows, as far as the tutorial cares. */
data class TutorialScreen(
    /** Null on a screen of its own. */
    val tab: TopLevelDestination?,
    /** The study screen or the trial card. */
    val studying: Boolean = false,
)

/** How the tutorial moves the app. */
interface TutorialNavigator {
    fun openTab(tab: TopLevelDestination)

    fun openTrialCard()

    fun leaveStudy()
}

/**
 * Runs the tutorial over the app: darkens and locks everything but the current stop's part, gives [content] the bar to
 * place below it, and goes on when the learner did what the stop is about. [screen] is null until the app shows one.
 */
@Composable
fun TutorialHost(
    state: TutorialState,
    actions: TutorialActions,
    screen: TutorialScreen?,
    navigator: TutorialNavigator,
    content: @Composable (banner: (@Composable (Modifier) -> Unit)?) -> Unit,
) {
    val spotlight = remember { Spotlight() }
    // Not saved: after a restart the card starts with its question again.
    var revealed by remember { mutableStateOf(false) }

    // Stays when the card is turned back: only a question after that is the next card.
    var answerSeen by remember { mutableStateOf(false) }
    val showing = (state as? TutorialState.Showing)?.takeIf { screen != null }
    val stop = showing?.stop
    val studying = stop == TutorialStop.STUDY && screen?.studying == true
    val place = TutorialPlace(screen?.tab == stop?.tab, free = screen?.tab == null && !studying, revealed)
    val goOn = { stop?.next?.let(actions::show) ?: finish(actions, navigator) }
    val onNext = {
        // Shows the tab first instead of passing it by.
        if (stop?.opensTab == true && !place.arrived) {
            navigator.openTab(stop.tab)
        } else {
            goOn()
            if (studying) navigator.leaveStudy()
        }
    }
    val onBack: () -> Unit = {
        // Off the card, [FollowScreen] returns to the way there.
        if (studying) {
            navigator.leaveStudy()
        } else {
            stop?.previous?.let {
                actions.show(it)
                if (screen?.tab != it.tab) navigator.openTab(it.tab)
            }
        }
    }
    LaunchedEffect(studying) {
        if (!studying) {
            revealed = false
            answerSeen = false
        }
    }
    if (stop != null && screen != null) FollowScreen(stop, screen, actions, navigator)
    val guide =
        stop?.let {
            TutorialGuide(
                it,
                onStudyMoment = { moment ->
                    if (it == TutorialStop.STUDY) {
                        revealed = moment == StudyMoment.REVEALED
                        if (moment == StudyMoment.ANSWERED || (moment == StudyMoment.QUESTION && answerSeen)) {
                            answerSeen = false
                            onNext()
                        } else if (moment != StudyMoment.QUESTION) {
                            answerSeen = true
                        }
                    }
                },
                onNext = goOn,
                onSkip = actions::finish,
            )
        }
    val banner: (@Composable (Modifier) -> Unit)? =
        showing?.let {
            { modifier ->
                TutorialBar(it, place, spotlight, actions, onBack, onNext, onTrialCard = navigator::openTrialCard, modifier)
            }
        }
    // One place for the app with and without the tutorial, so it is not rebuilt when the tutorial ends.
    CompositionLocalProvider(LocalTutorialGuide provides guide) {
        SpotlightBox(stop?.focus(place.arrived)?.takeUnless { place.free }, spotlight) { content(banner) }
    }
}

private fun finish(
    actions: TutorialActions,
    navigator: TutorialNavigator,
) {
    actions.finish()
    navigator.openTab(TopLevelDestination.DECKS)
}

/** Keeps the stop and the screen together: goes on when the learner opened the stop's screen, or opens the stop's tab. */
@Composable
private fun FollowScreen(
    stop: TutorialStop,
    screen: TutorialScreen,
    actions: TutorialActions,
    navigator: TutorialNavigator,
) {
    var visited by rememberSaveable { mutableStateOf<TutorialStop?>(null) }
    LaunchedEffect(stop, screen) {
        val tab = screen.tab
        when {
            stop == TutorialStop.LEARN && screen.studying -> {
                actions.show(TutorialStop.STUDY)
            }

            tab == null && stop.leadsOnAfterVisit -> {
                visited = stop
            }

            tab == null -> {}

            visited == stop -> {
                stop.next?.let(actions::show)
            }

            stop == TutorialStop.STUDY -> {
                delay(SETTLE_MILLIS)
                actions.show(TutorialStop.LEARN)
            }

            tab != stop.tab && !stop.opensTab -> {
                delay(SETTLE_MILLIS)
                navigator.openTab(stop.tab)
            }
        }
        if (tab != null) visited = null
    }
}
