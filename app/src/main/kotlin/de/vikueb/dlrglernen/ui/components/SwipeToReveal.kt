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
import kotlin.math.min
import kotlin.math.roundToInt

/** How far the card must be pushed up for lifting the finger to count. */
private val REVEAL_DISTANCE = 96.dp

/** The finger may go a little beyond that. */
private const val MAX_LIFT = 1.25f

/** The card follows more slowly than the finger, so the question stays in view. */
private const val FOLLOW = 0.3f

/**
 * A scrolling card turned over by swiping up; a badge with [label] says what lifting the finger will do. Scrolling comes
 * first: only a swipe that begins at the end of the [content] counts, so reading a long card never reveals it. The
 * content applies the modifier it gets inside its vertical scroll. A shortcut for the button, also for TalkBack.
 */
@Composable
fun SwipeToReveal(
    label: String,
    enabled: Boolean,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (lifted: Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val distance = with(LocalDensity.current) { REVEAL_DISTANCE.toPx() }
    val swipe = remember(distance) { RevealSwipe(distance, scope) }
    SideEffect {
        swipe.enabled = enabled
        swipe.onReveal = onReveal
    }
    Box(modifier.nestedScroll(swipe)) {
        content(Modifier.offset { IntOffset(0, (swipe.offset * FOLLOW).roundToInt()) })
        val lifted by remember(swipe) { derivedStateOf { swipe.offset < 0f } }
        if (lifted && enabled) {
            SwipeBadge(
                R.drawable.ic_arrow_upward,
                label,
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.onPrimary,
                Modifier.align(Alignment.BottomCenter).padding(Spacing.xl).graphicsLayer { alpha = swipe.progress },
            )
        }
    }
}

/** Takes what the card cannot scroll any more. */
private class RevealSwipe(
    private val distance: Float,
    private val scope: CoroutineScope,
) : NestedScrollConnection {
    var enabled = false
    var onReveal: () -> Unit = {}

    /** How far the finger has pushed, negative: up. */
    var offset by mutableFloatStateOf(0f)
        private set

    /** 0 at rest, 1 once lifting the finger counts. */
    val progress get() = (-offset / distance).coerceIn(0f, 1f)

    /** The finger has scrolled the card: until it lifts, it goes on scrolling only. */
    private var scrolled = false
    private var settling: Job? = null

    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput || offset == 0f || available.y <= 0f) return Offset.Zero
        settling?.cancel()
        val back = min(available.y, -offset)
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
        if (!enabled || scrolled || available.y >= 0f) return Offset.Zero
        settling?.cancel()
        offset = (offset + available.y).coerceAtLeast(-distance * MAX_LIFT)
        return Offset(0f, available.y)
    }

    /** Finger lifted. */
    override suspend fun onPreFling(available: Velocity): Velocity {
        scrolled = false
        if (offset == 0f) return Velocity.Zero
        if (enabled && offset <= -distance) onReveal()
        settling =
            scope.launch {
                animate(offset, 0f, animationSpec = spring(stiffness = Spring.StiffnessMedium)) { value, _ -> offset = value }
            }
        return available
    }
}
