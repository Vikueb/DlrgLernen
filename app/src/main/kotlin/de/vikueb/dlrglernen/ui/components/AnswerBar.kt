package de.vikueb.dlrglernen.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.format.description
import de.vikueb.dlrglernen.ui.format.shortText
import de.vikueb.dlrglernen.ui.theme.LocalKnownColors

/**
 * „Nicht gewusst“ and „Gewusst“, the same as swiping the card left or right ([SwipeToAnswer]); each with the interval
 * it would schedule, if given. Without [canBeKnown] (a wrong multiple-choice answer) only „Weiter“, which counts as
 * not known. Disabled while not [enabled] (an answer is being saved). If
 * the [input] has no buttons, a hint how to swipe stands here, but with TalkBack the buttons stay: it cannot swipe cards.
 */
@Composable
fun AnswerBar(
    canBeKnown: Boolean,
    enabled: Boolean,
    onAnswer: (knew: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    notKnownInterval: Interval? = null,
    knownInterval: Interval? = null,
    input: AnswerInput = AnswerInput.DEFAULT,
) {
    if (!input.showsButtons()) {
        SwipeHint(if (canBeKnown) R.string.answer_swipe_hint else R.string.answer_swipe_hint_wrong, modifier)
    } else if (canBeKnown) {
        ButtonPair(
            first = {
                val label = answerLabel(R.string.answer_not_known, notKnownInterval)
                OutlinedButton({ onAnswer(false) }, it.answerButton(label), enabled) { AnswerText(label) }
            },
            second = {
                val label = answerLabel(R.string.answer_known, knownInterval)
                // Green as in the swipe: the brand red of a primary button would look like „Nicht gewusst“.
                val known = LocalKnownColors.current
                Button(
                    onClick = { onAnswer(true) },
                    modifier = it.answerButton(label),
                    enabled = enabled,
                    colors = ButtonDefaults.buttonColors(containerColor = known.color, contentColor = known.onColor),
                ) { AnswerText(label) }
            },
            modifier = modifier,
        )
    } else {
        val label = answerLabel(R.string.answer_continue, notKnownInterval)
        Button({ onAnswer(false) }, modifier.fillMaxWidth().answerButton(label), enabled) { AnswerText(label) }
    }
}

/** With TalkBack the buttons stay, whatever the learner chose. */
@Composable
internal fun AnswerInput.showsButtons(): Boolean = buttons || touchExplorationEnabled()

/** How to swipe, in place of the buttons. */
@Composable
internal fun SwipeHint(
    @StringRes text: Int,
    modifier: Modifier,
) = Text(
    stringResource(text),
    style = MaterialTheme.typography.bodyMedium,
    textAlign = TextAlign.Center,
    modifier = modifier.fillMaxWidth(),
)

/** [description] spells out the interval for TalkBack; null without one. */
private class AnswerLabel(
    val text: String,
    val interval: String?,
    val description: String?,
)

@Composable
private fun answerLabel(
    @StringRes text: Int,
    interval: Interval?,
): AnswerLabel {
    val label = stringResource(text)
    return AnswerLabel(label, interval?.shortText(), interval?.let { stringResource(R.string.answer_description, label, it.description()) })
}

private fun Modifier.answerButton(label: AnswerLabel) =
    heightIn(min = 56.dp).then(
        if (label.description == null) Modifier else Modifier.semantics { contentDescription = label.description },
    )

@Composable
private fun AnswerText(label: AnswerLabel) =
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.text, textAlign = TextAlign.Center)
        label.interval?.let { Text(it, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) }
    }
