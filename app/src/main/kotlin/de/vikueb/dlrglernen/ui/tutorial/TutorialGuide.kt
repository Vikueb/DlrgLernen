package de.vikueb.dlrglernen.ui.tutorial

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.ai.GenerationAccess

/** With large fonts the text above a sheet's content scrolls instead of pushing that out. */
private const val PANEL_MAX_SHARE = 0.45f

/** Where the learner is with the card on the screen; [TURNED_BACK]: its answer was seen, the question shows again. */
enum class StudyMoment { QUESTION, REVEALED, TURNED_BACK, ANSWERED }

/** The running tutorial, for the few screens that take part beyond a [tutorialTarget]. */
class TutorialGuide(
    val stop: TutorialStop,
    val onStudyMoment: (StudyMoment) -> Unit,
    val onNext: () -> Unit,
    val onSkip: () -> Unit,
)

/** Null while no tutorial shows. */
val LocalTutorialGuide = staticCompositionLocalOf<TutorialGuide?> { null }

/** A sheet's state; at [stop] it opens fully, so the tutorial's text on top leaves nothing below the fold. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun tutorialSheetState(stop: TutorialStop): SheetState =
    rememberBottomSheetState(
        SheetValue.Hidden,
        if (LocalTutorialGuide.current?.stop == stop) {
            setOf(SheetValue.Hidden, SheetValue.Expanded)
        } else {
            setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded)
        },
    )

/** Tells the tutorial what happens with the card, so it goes on when the learner does. */
@Composable
fun ReportToTutorial(moment: StudyMoment) {
    val guide = LocalTutorialGuide.current ?: return
    LaunchedEffect(moment) { guide.onStudyMoment(moment) }
}

/**
 * In „Deck hinzufügen“ the import is usable and, if [generation] allows it, creating cards with the AI; without a file
 * the tutorial goes on after [onClose].
 */
@Composable
fun AddDeckTutorial(
    generation: GenerationAccess,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) = SheetTutorial(
    TutorialStop.ADD_DECK,
    SpotlightFocus(setOf(TutorialTarget.IMPORT_FILE, TutorialTarget.GENERATE_FILE)),
    TutorialText(
        stringResource(R.string.tutorial_import_title),
        stringResource(
            when (generation) {
                GenerationAccess.AVAILABLE -> R.string.tutorial_import_or_ai
                GenerationAccess.NEEDS_KEY -> R.string.tutorial_import_needs_key
                GenerationAccess.NOT_WITH_PROVIDER -> R.string.tutorial_import_not_on_device
            },
        ),
    ),
    onClose,
    content,
)

/** „Lernoptionen“ can be looked at and scrolled; going on or back closes them. */
@Composable
fun DeckOptionsTutorial(
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) = SheetTutorial(
    TutorialStop.OPTIONS,
    SpotlightFocus(emptySet(), usable = false, dimmed = false),
    TutorialText(stringResource(R.string.tutorial_practice_title), stringResource(R.string.tutorial_practice_body)),
    onClose,
    content,
)

/** The [content] of a sheet, at [stop] below the tutorial's text: a sheet is its own window, over the tutorial's bar. */
@Composable
private fun SheetTutorial(
    stop: TutorialStop,
    focus: SpotlightFocus,
    text: TutorialText,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val guide = LocalTutorialGuide.current
    if (guide?.stop != stop) return content()
    val spotlight = remember { Spotlight() }
    val maxHeight = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * PANEL_MAX_SHARE).toDp() }
    SpotlightBox(focus, spotlight) {
        Column {
            TutorialPanel(
                guide.stop.step,
                text,
                guide.onSkip,
                Modifier.heightIn(max = maxHeight),
                Modifier.tutorialBarArea(spotlight),
                TutorialSteps(
                    onBack = onClose,
                    onNext = {
                        onClose()
                        guide.onNext()
                    },
                    nextIsMain = !focus.usable,
                ),
            )
            Box(Modifier.weight(1f, fill = false)) { content() }
        }
    }
}
