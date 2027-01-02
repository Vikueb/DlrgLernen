package de.vikueb.dlrglernen.ui.tutorial

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.ui.components.AnswerBar
import de.vikueb.dlrglernen.ui.components.BackTopAppBar
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.study.AnswerInputDialog
import de.vikueb.dlrglernen.ui.study.AnswerInputState
import de.vikueb.dlrglernen.ui.study.RevealButton
import de.vikueb.dlrglernen.ui.study.StudyCardContent
import de.vikueb.dlrglernen.ui.study.StudyPhase
import de.vikueb.dlrglernen.ui.theme.Spacing

/**
 * One card to try answering without a deck, with the components of the study screen; the tutorial goes on once it is
 * answered. Its answer is stored nowhere; how to answer, asked at the first revealed card as when studying, is the
 * real setting.
 */
@Composable
fun TrialCardScreen(
    answerInput: AnswerInputState,
    onChooseInput: (AnswerInput) -> Unit,
    onBack: () -> Unit,
) {
    var moment by rememberSaveable { mutableStateOf(StudyMoment.QUESTION) }
    var turnedBack by rememberSaveable { mutableStateOf(false) }
    ReportToTutorial(if (turnedBack) StudyMoment.TURNED_BACK else moment)
    // Turned back, the card shows its question again; the tutorial does not take it for a new card.
    val revealed = moment != StudyMoment.QUESTION && !turnedBack
    val phase = if (revealed) StudyPhase.Answer else StudyPhase.Question
    val onReveal = {
        moment = StudyMoment.REVEALED
        turnedBack = false
    }
    val onAnswer = { _: Boolean -> moment = StudyMoment.ANSWERED }
    if (answerInput.ask && revealed) AnswerInputDialog(onChooseInput)
    Scaffold(
        topBar = {
            BackTopAppBar(
                stringResource(R.string.tutorial_trial_title),
                onBack,
                subtitle = stringResource(R.string.tutorial_trial_subtitle),
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.tutorialTarget(TutorialTarget.STUDY_ANSWERS),
            ) {
                val modifier = Modifier.navigationBarsPadding().contentWidth().padding(Spacing.l)
                if (revealed) {
                    AnswerBar(canBeKnown = true, enabled = true, onAnswer, modifier, input = answerInput.input)
                } else {
                    RevealButton(phase, onReveal, modifier, answerInput.input)
                }
            }
        },
    ) { padding ->
        val card =
            Card(
                CardId("tutorial"),
                QuestionAnswer(stringResource(R.string.tutorial_trial_question), stringResource(R.string.tutorial_trial_answer)),
                Provenance.AUTHOR,
            )
        StudyCardContent(
            card,
            phase,
            onReveal,
            onToggle = {},
            onAnswer,
            Modifier.padding(padding),
            swipe = answerInput.input.swipe,
            onHide = { turnedBack = true },
        )
    }
}
