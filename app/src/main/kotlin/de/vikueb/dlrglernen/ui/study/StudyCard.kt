package de.vikueb.dlrglernen.ui.study

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.ui.components.ContentFlagBanners
import de.vikueb.dlrglernen.ui.components.FlipCard
import de.vikueb.dlrglernen.ui.components.IconNote
import de.vikueb.dlrglernen.ui.components.SourceReference
import de.vikueb.dlrglernen.ui.components.SwipeToAnswer
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing
import de.vikueb.dlrglernen.ui.tutorial.TutorialTarget
import de.vikueb.dlrglernen.ui.tutorial.tutorialTarget

/**
 * A card being studied or practised, scrolling: the question (focused for keyboard and TalkBack), the answer or the
 * checked options once revealed, then its flags and source; before that only a teaser for a warning. A revealed card
 * is answered by swiping it away (with [swipe]), unless [saving]; a new [failedSave] brings it back.
 */
@Composable
fun StudyCardContent(
    card: Card,
    phase: StudyPhase,
    onReveal: () -> Unit,
    onToggle: (Int) -> Unit,
    onAnswer: (knew: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    saving: Boolean = false,
    failedSave: FailedSave? = null,
    swipe: Boolean = true,
) = SwipeToAnswer(
    phase.canBeKnown(card.content),
    enabled = swipe && phase.revealed && !saving,
    onAnswer,
    resetKey = failedSave,
    modifier.tutorialTarget(TutorialTarget.STUDY_CARD),
) {
    CardColumn(card, phase, onReveal, onToggle)
}

@Composable
private fun CardColumn(
    card: Card,
    phase: StudyPhase,
    onReveal: () -> Unit,
    onToggle: (Int) -> Unit,
) = Column(
    Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .contentWidth()
        .padding(Spacing.l),
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    // Keyboard and TalkBack users land on the new question, read as a heading.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val question = Modifier.focusRequester(focus).focusable().semantics { heading() }
    when (val content = card.content) {
        is QuestionAnswer -> FlipCard(content.question, content.answer, phase.revealed, onReveal, questionModifier = question)
        is MultipleChoice -> MultipleChoiceQuestion(content, phase, onToggle, questionModifier = question)
    }
    if (phase.revealed) {
        ContentFlagBanners(card.contentFlags)
        card.sourceReference?.let { SourceReference(it) }
    } else if (card.contentFlags.any { it.severity == ContentFlag.Severity.WARNING }) {
        IconNote(R.drawable.ic_warning, stringResource(R.string.study_flag_teaser))
    }
}

/** „Antwort zeigen“, or „Prüfen“ for a multiple-choice card (enabled once something is selected). */
@Composable
fun RevealButton(
    phase: StudyPhase,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val choosing = phase as? StudyPhase.Choosing
    Button(onClick = onReveal, enabled = choosing?.selected?.isNotEmpty() ?: true, modifier = modifier.fillMaxWidth()) {
        Text(stringResource(if (choosing != null) R.string.study_check else R.string.study_show_answer))
    }
}

/** Opens the card chat; a dot marks an existing chat. */
@Composable
fun ChatAction(
    hasChat: Boolean,
    onClick: () -> Unit,
) = IconButton(onClick = onClick) {
    val description = stringResource(if (hasChat) R.string.chat_open_has_history else R.string.chat_title)
    BadgedBox(badge = { if (hasChat) Badge() }) {
        Icon(painterResource(R.drawable.ic_chat), contentDescription = description)
    }
}
