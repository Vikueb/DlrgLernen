package de.vikueb.dlrglernen.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.theme.LocalKnownColors
import de.vikueb.dlrglernen.ui.theme.Spacing
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** The share of the width the card must be moved for the answer to count. */
private const val ANSWER_SHARE = 1f / 3

/** How far the card leaves, in widths. */
private const val LEAVE_WIDTHS = 1.1f
private const val LEAVE_MILLIS = 180

/** How strongly a card pushed far enough is tinted. */
internal const val MAX_TINT = 0.22f

/**
 * A card answered by swiping it away: right = known, left = not known. It follows the finger, turning greener or
 * redder with a badge (icon and text, never colour alone); only lifting the finger beyond a third of the width counts,
 * otherwise it springs back. Without [canBeKnown] it only moves left. A new [resetKey] brings the card back
 * (saving failed). Swiping is a shortcut: the buttons of [AnswerBar] do the same, also for TalkBack.
 */
@Composable
fun SwipeToAnswer(
    canBeKnown: Boolean,
    enabled: Boolean,
    onAnswer: (knew: Boolean) -> Unit,
    resetKey: Any?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val swipe = remember { SwipeState() }
    val scope = rememberCoroutineScope()
    val currentOnAnswer by rememberUpdatedState(onAnswer)
    swipe.maxThreshold = with(LocalDensity.current) { Spacing.maxContentWidth.toPx() } * ANSWER_SHARE
    LaunchedEffect(resetKey) { swipe.reset() }
    Box(
        modifier
            .onSizeChanged { swipe.width = it.width }
            .draggable(
                rememberDraggableState { swipe.drag(it, canBeKnown) },
                Orientation.Horizontal,
                enabled = enabled && !swipe.leaving,
                onDragStarted = { swipe.settling?.cancel() },
                onDragStopped = { swipe.settling = scope.launch { swipe.release()?.let(currentOnAnswer) } },
            ),
    ) {
        val known = LocalKnownColors.current.color
        val notKnown = MaterialTheme.colorScheme.error
        Box(
            Modifier
                .offset { IntOffset(swipe.offset.roundToInt(), 0) }
                .drawWithContent {
                    drawContent()
                    if (swipe.offset != 0f) drawRect(if (swipe.offset > 0) known else notKnown, alpha = swipe.progress * MAX_TINT)
                },
        ) { content() }
        val direction by remember { derivedStateOf { sign(swipe.offset) } }
        if (direction != 0f) {
            val knew = direction > 0
            AnswerBadge(
                knew,
                Modifier
                    .align(if (knew) Alignment.TopStart else Alignment.TopEnd)
                    .padding(Spacing.xl)
                    .graphicsLayer { alpha = swipe.progress },
            )
        }
    }
}

@Composable
private fun AnswerBadge(
    knew: Boolean,
    modifier: Modifier,
) = SwipeBadge(
    if (knew) R.drawable.ic_check else R.drawable.ic_close,
    stringResource(if (knew) R.string.answer_known else R.string.answer_not_known),
    if (knew) LocalKnownColors.current.color else MaterialTheme.colorScheme.error,
    if (knew) LocalKnownColors.current.onColor else MaterialTheme.colorScheme.onError,
    modifier,
)

/** What lifting the finger will do; hidden from TalkBack, which uses the buttons. */
@Composable
internal fun SwipeBadge(
    @DrawableRes icon: Int,
    label: String,
    color: Color,
    onColor: Color,
    modifier: Modifier,
) = Surface(
    color = color,
    contentColor = onColor,
    shape = MaterialTheme.shapes.medium,
    shadowElevation = Spacing.xs,
    modifier = modifier.clearAndSetSemantics {},
) {
    Row(
        Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(painterResource(icon), contentDescription = null)
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

private class SwipeState {
    var offset by mutableFloatStateOf(0f)
        private set
    var width by mutableIntStateOf(0)
    var maxThreshold = Float.MAX_VALUE

    /** The card is on its way out (or gone): no further drags until [reset]. */
    var leaving by mutableStateOf(false)
        private set
    var settling: Job? = null

    private val threshold get() = (width * ANSWER_SHARE).coerceIn(1f, maxThreshold)

    /** 0 at rest, 1 once lifting the finger counts. */
    val progress get() = (abs(offset) / threshold).coerceAtMost(1f)

    fun drag(
        delta: Float,
        canBeKnown: Boolean,
    ) {
        offset = (offset + delta).coerceAtMost(if (canBeKnown) Float.MAX_VALUE else 0f)
    }

    /** Finger lifted: moves the card out and returns the answer, or back to rest and returns null. */
    suspend fun release(): Boolean? {
        if (abs(offset) < threshold) {
            animate(offset, 0f, animationSpec = spring(stiffness = Spring.StiffnessMedium)) { value, _ -> offset = value }
            return null
        }
        leaving = true
        val knew = offset > 0
        animate(offset, sign(offset) * width * LEAVE_WIDTHS, animationSpec = tween(LEAVE_MILLIS)) { value, _ -> offset = value }
        return knew
    }

    fun reset() {
        settling?.cancel()
        offset = 0f
        leaving = false
    }
}
