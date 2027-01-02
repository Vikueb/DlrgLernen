package de.vikueb.dlrglernen.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.theme.Spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/** How far the card must be pushed up for lifting the finger to count. */
private val REVEAL_DISTANCE = 96.dp

/** The finger may go a little beyond that. */
private const val MAX_LIFT = 1.25f

/** The card follows more slowly than the finger, so the text stays in view. */
private const val FOLLOW = 0.3f

/** Turning a revealed card back by swiping down, with a badge saying so; only while [enabled]. */
class SwipeBack(
    val label: String,
    val enabled: Boolean,
    val onHide: () -> Unit,
)

/**
 * A scrolling card turned over by swiping up and, with [hiding], back by swiping down. While the finger pushes, the card
 * turns blue (neither green nor red: it is no answer) and a badge says what lifting the finger will do. Scrolling comes
 * first: only a swipe that begins at the end of the [content] counts (at its start when swiping down), so reading a
 * long card never turns it. The content applies the modifier it gets inside its vertical scroll. A shortcut for the
 * buttons, also for TalkBack.
 */
@Composable
fun SwipeToReveal(
    label: String,
    enabled: Boolean,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
    hiding: SwipeBack? = null,
    content: @Composable (lifted: Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val distance = with(LocalDensity.current) { REVEAL_DISTANCE.toPx() }
    val swipe = remember(distance) { RevealSwipe(distance, scope) }
    SideEffect {
        swipe.upEnabled = enabled
        swipe.onReveal = onReveal
        swipe.downEnabled = hiding?.enabled == true
        swipe.onHide = hiding?.onHide ?: {}
    }
    val tint = MaterialTheme.colorScheme.secondary
    Box(modifier.nestedScroll(swipe)) {
        Box(
            Modifier.drawWithContent {
                drawContent()
                if (swipe.offset != 0f) drawRect(tint, alpha = swipe.progress * MAX_TINT)
            },
        ) { content(Modifier.offset { IntOffset(0, (swipe.offset * FOLLOW).roundToInt()) }) }
        val direction by remember(swipe) { derivedStateOf { sign(swipe.offset) } }
        val badge =
            when {
                direction < 0f && enabled -> Triple(R.drawable.ic_arrow_upward, label, Alignment.BottomCenter)
                direction > 0f && hiding?.enabled == true -> Triple(R.drawable.ic_arrow_downward, hiding.label, Alignment.TopCenter)
                else -> null
            }
        badge?.let { (icon, text, alignment) ->
            SwipeBadge(
                icon,
                text,
                tint,
                MaterialTheme.colorScheme.onSecondary,
                Modifier.align(alignment).padding(Spacing.xl).graphicsLayer { alpha = swipe.progress },
            )
        }
    }
}

/** Takes what the card cannot scroll any more. */
private class RevealSwipe(
    private val distance: Float,
    private val scope: CoroutineScope,
) : NestedScrollConnection {
    var upEnabled = false
    var onReveal: () -> Unit = {}
    var downEnabled = false
    var onHide: () -> Unit = {}

    /** How far the finger has pushed: negative up, positive down. */
    var offset by mutableFloatStateOf(0f)
        private set

    /** 0 at rest, 1 once lifting the finger counts. */
    val progress get() = (abs(offset) / distance).coerceIn(0f, 1f)

    /** The finger has scrolled the card: until it lifts, it goes on scrolling only. */
    private var scrolled = false
    private var settling: Job? = null

    /** A finger going back first undoes the push, then scrolls. */
    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput || offset == 0f || sign(available.y) != -sign(offset)) return Offset.Zero
        settling?.cancel()
        val back = if (offset < 0f) min(available.y, -offset) else max(available.y, -offset)
        offset += back
        return Offset(0f, back)
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (consumed.y != 0f) scrolled = true
        val allowed = if (available.y < 0f) upEnabled else available.y > 0f && downEnabled
        if (scrolled || !allowed) return Offset.Zero
        settling?.cancel()
        val limit = distance * MAX_LIFT
        offset = (offset + available.y).coerceIn(-limit, limit)
        return Offset(0f, available.y)
    }

    /** Finger lifted. */
    override suspend fun onPreFling(available: Velocity): Velocity {
        scrolled = false
        if (offset == 0f) return Velocity.Zero
        if (upEnabled && offset <= -distance) onReveal()
        if (downEnabled && offset >= distance) onHide()
        settling =
            scope.launch {
                animate(offset, 0f, animationSpec = spring(stiffness = Spring.StiffnessMedium)) { value, _ -> offset = value }
            }
        return available
    }
}
