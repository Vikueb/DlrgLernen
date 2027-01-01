package de.vikueb.dlrglernen.ui.tutorial

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.ui.components.ButtonPair
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing
import kotlinx.coroutines.delay

/** How long a target may take to appear (loading decks, a new screen) before the bar offers another way on. */
private const val MISSING_AFTER_MILLIS = 700L

/** What the tutorial says at a stop. */
data class TutorialText(
    val title: String,
    val body: String,
)

/** „Zurück“ and „Weiter“ of the tutorial itself. */
class TutorialSteps(
    /** Null at the first stop. */
    val onBack: (() -> Unit)?,
    val onNext: () -> Unit,
    /** False where the highlighted part is the main way on. */
    val nextIsMain: Boolean = true,
    val last: Boolean = false,
)

/** What the bar needs to know about the app above it. */
data class TutorialPlace(
    /** The stop's tab is open. */
    val arrived: Boolean = true,
    /** A screen of its own, freely usable (import, API key, …): only the step and the way out remain. */
    val free: Boolean = false,
    /** The answer of the card being studied shows. */
    val revealed: Boolean = false,
)

/**
 * The tutorial's bar below the app: what the highlighted part is for. „Weiter“ stands back where tapping that part leads
 * on, unless the part is not there (no deck, nothing to study). [onTrialCard] opens a card to try without a deck.
 */
@Composable
fun TutorialBar(
    state: TutorialState.Showing,
    place: TutorialPlace,
    spotlight: Spotlight,
    actions: TutorialActions,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onTrialCard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stop = state.stop
    val shown = stop.focus(place.arrived).targets.any(spotlight::shows)
    val missing by produceState(false, stop, shown, place) {
        value = false
        if (!shown) {
            delay(MISSING_AFTER_MILLIS)
            value = true
        }
    }
    val area = Modifier.tutorialBarArea(spotlight)
    if (place.free) {
        return TutorialPanel(stop.step, TutorialText("", stringResource(R.string.tutorial_go_back)), actions::finish, modifier, area)
    }
    val offersTrial = stop == TutorialStop.LEARN && missing
    TutorialPanel(
        stop.step,
        tutorialText(state, place, missing, onDevice = spotlight.shows(TutorialTarget.ON_DEVICE_MODEL)),
        actions::finish,
        modifier,
        area,
        TutorialSteps(
            onBack.takeIf { stop.previous != null },
            onNext,
            nextIsMain = if (missing) !offersTrial else stop.nextIsMain(state, place),
            last = stop.next == null,
        ),
        catchBack = true,
    ) {
        if (stop == TutorialStop.UPDATES && state.updateCheck == UpdateCheck.UNDECIDED) UpdateQuestion(actions)
        if (offersTrial) Button(onTrialCard, Modifier.fillMaxWidth()) { Text(stringResource(R.string.tutorial_trial_open)) }
    }
}

/** Whether „Weiter“ is the main way on here; elsewhere the highlighted part itself is. */
private fun TutorialStop.nextIsMain(
    state: TutorialState.Showing,
    place: TutorialPlace,
): Boolean =
    when (this) {
        TutorialStop.ADD_DECK -> state.hasDecks
        TutorialStop.LEARN, TutorialStop.STUDY, TutorialStop.OPTIONS -> false
        TutorialStop.STATS, TutorialStop.AI -> place.arrived
        else -> true
    }

@Composable
private fun tutorialText(
    state: TutorialState.Showing,
    place: TutorialPlace,
    missing: Boolean,
    onDevice: Boolean,
): TutorialText {
    val (title, body) =
        when (state.stop) {
            TutorialStop.WELCOME -> {
                R.string.tutorial_welcome_title to R.string.tutorial_welcome_body
            }

            TutorialStop.ADD_DECK -> {
                R.string.tutorial_add_title to if (state.hasDecks) R.string.tutorial_add_done else R.string.tutorial_add_body
            }

            TutorialStop.LEARN -> {
                R.string.tutorial_learn_title to if (missing) R.string.tutorial_learn_trial else R.string.tutorial_learn_body
            }

            TutorialStop.STUDY -> {
                if (place.revealed) {
                    R.string.tutorial_answer_title to R.string.tutorial_answer_body
                } else {
                    R.string.tutorial_question_title to R.string.tutorial_question_body
                }
            }

            TutorialStop.OPTIONS -> {
                R.string.tutorial_practice_title to if (missing) R.string.tutorial_options_no_deck else R.string.tutorial_options_body
            }

            TutorialStop.STATS -> {
                R.string.tutorial_stats_title to if (place.arrived) R.string.tutorial_stats_body else R.string.tutorial_stats_open
            }

            TutorialStop.AI -> {
                R.string.tutorial_ai_title to if (place.arrived) R.string.tutorial_ai_body else R.string.tutorial_ai_open
            }

            TutorialStop.AI_SETUP -> {
                if (onDevice) {
                    R.string.tutorial_ai_model_title to R.string.tutorial_ai_model_body
                } else {
                    R.string.tutorial_ai_key_title to R.string.tutorial_ai_key_body
                }
            }

            TutorialStop.UPDATES -> {
                R.string.tutorial_updates_title to
                    when (state.updateCheck) {
                        UpdateCheck.UNDECIDED -> R.string.tutorial_updates_ask
                        UpdateCheck.ON -> R.string.tutorial_updates_on
                        UpdateCheck.OFF -> R.string.tutorial_updates_off
                    }
            }

            TutorialStop.GUIDE -> {
                R.string.tutorial_guide_title to R.string.tutorial_guide_body
            }

            TutorialStop.FINISH -> {
                R.string.tutorial_finish_title to R.string.tutorial_finish_body
            }
        }
    return TutorialText(stringResource(title), stringResource(body))
}

@Composable
private fun UpdateQuestion(actions: TutorialActions) =
    ButtonPair(
        first = { BarButton(stringResource(R.string.update_ask_no), { actions.answerUpdateCheck(false) }, it) },
        second = { BarButton(stringResource(R.string.update_ask_yes), { actions.answerUpdateCheck(true) }, it) },
    )

/**
 * Step, text and buttons of the tutorial, always with „Tutorial überspringen“, which first says where to find it again;
 * with [catchBack] the back gesture asks that too instead of leaving the highlighted place.
 */
@Composable
internal fun TutorialPanel(
    step: Int,
    text: TutorialText,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    area: Modifier = Modifier,
    steps: TutorialSteps? = null,
    catchBack: Boolean = false,
    extra: @Composable () -> Unit = {},
) = Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = area.fillMaxWidth()) {
    Column(
        modifier.contentWidth().padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Header(step, onSkip, catchBack)
        // A new text starts at the top.
        key(text) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                if (text.title.isNotEmpty()) {
                    Text(
                        text.title,
                        style = MaterialTheme.typography.titleMedium,
                        // TalkBack reads the new stop without the learner looking for it.
                        modifier =
                            Modifier.semantics {
                                heading()
                                liveRegion = LiveRegionMode.Polite
                            },
                    )
                }
                Text(text.body, style = MaterialTheme.typography.bodyMedium)
                extra()
            }
        }
        steps?.let { StepButtons(it) }
    }
}

@Composable
private fun StepButtons(steps: TutorialSteps) =
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        val width = Modifier.weight(1f)
        steps.onBack?.let {
            // Read differently from the screen's own „Zurück“.
            val spoken = stringResource(R.string.tutorial_back)
            BarButton(stringResource(R.string.navigate_back), it, width.semantics { contentDescription = spoken })
        }
        val next = stringResource(if (steps.last) R.string.tutorial_finish else R.string.tutorial_next)
        if (steps.nextIsMain) Button(steps.onNext, width) { Text(next) } else BarButton(next, steps.onNext, width)
    }

@Composable
private fun Header(
    step: Int,
    onSkip: () -> Unit,
    catchBack: Boolean,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    BackHandler(catchBack) { asking = true }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.tutorial_step, step, TutorialStop.STEPS), style = MaterialTheme.typography.labelLarge)
        TextButton(onClick = { asking = true }) { Text(stringResource(R.string.tutorial_skip)) }
    }
    if (asking) SkipDialog(onSkip, onStay = { asking = false })
}

@Composable
private fun SkipDialog(
    onSkip: () -> Unit,
    onStay: () -> Unit,
) = AlertDialog(
    onDismissRequest = onStay,
    title = { Text(stringResource(R.string.tutorial_skip_title), modifier = Modifier.semantics { heading() }) },
    text = { Text(stringResource(R.string.tutorial_skip_body), modifier = Modifier.verticalScroll(rememberScrollState())) },
    confirmButton = { TextButton(onClick = onSkip) { Text(stringResource(R.string.tutorial_skip_confirm)) } },
    dismissButton = { TextButton(onClick = onStay) { Text(stringResource(R.string.tutorial_skip_stay)) } },
)

/** An outlined button in the bar's own content colour: the theme's outline hardly shows on the coloured bar. */
@Composable
private fun BarButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
) = OutlinedButton(
    onClick,
    modifier,
    colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalContentColor.current),
    border = BorderStroke(1.dp, LocalContentColor.current),
) { Text(text) }
