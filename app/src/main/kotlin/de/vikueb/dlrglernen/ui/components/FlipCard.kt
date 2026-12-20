package de.vikueb.dlrglernen.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.theme.LocalReducedMotion
import de.vikueb.dlrglernen.ui.theme.Spacing

private const val FLIP_MILLIS = 300
private const val HALF_TURN = 180f
private const val CAMERA_DISTANCE = 12f

/**
 * A question card that turns over once to show the answer below the question. Tapping it reveals, like the
 * button below it; afterwards it is no longer clickable. With reduced motion it switches without rotating. The
 * content is a live region, so TalkBack reads the answer when it appears; [questionModifier] applies to the question.
 */
@Composable
fun FlipCard(
    question: String,
    answer: String,
    revealed: Boolean,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
    questionModifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val rotation by animateFloatAsState(
        targetValue = if (revealed && !reducedMotion) HALF_TURN else 0f,
        animationSpec = tween(FLIP_MILLIS, easing = FastOutSlowInEasing),
        label = "flip",
    )
    val showBack = revealed && (reducedMotion || rotation > HALF_TURN / 2)
    val revealLabel = stringResource(R.string.study_show_answer)
    OutlinedCard(
        shape = MaterialTheme.shapes.large,
        modifier =
            modifier
                .fillMaxWidth()
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = CAMERA_DISTANCE * density
                }.then(if (revealed) Modifier else Modifier.clickable(onClickLabel = revealLabel, role = Role.Button, onClick = onReveal)),
    ) {
        Column(
            Modifier
                .heightIn(min = 200.dp)
                .padding(Spacing.l)
                .graphicsLayer { if (rotation > HALF_TURN / 2) scaleX = -1f } // un-mirror the back while turned
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            CardLabel(R.string.study_question)
            // One question node for both sides, so focus (and [questionModifier]) stays on it when the card turns.
            Text(
                question,
                style = if (showBack) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleLarge,
                color = if (showBack) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                modifier = questionModifier,
            )
            if (showBack) {
                HorizontalDivider(Modifier.padding(vertical = Spacing.s))
                CardLabel(R.string.study_answer)
                Text(answer, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** A small label above card content, e.g. "Frage". */
@Composable
fun CardLabel(
    label: Int,
    modifier: Modifier = Modifier,
) = Text(
    stringResource(label),
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier,
)
