package de.vikueb.dlrglernen.ui.tutorial

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

private const val SCRIM_ALPHA = 0.6f
private val RING_WIDTH = 4.dp

/** Stands out from the scrim and the surfaces of both themes; red and green already mean something on cards. */
private val RING_COLOR = Color(0xFFFFB300)
private val RING_GAP = 2.dp
private val RING_RADIUS = 12.dp

/**
 * What stays usable under the tutorial: only the [targets], or nothing but scrolling if they are not [usable].
 * [dimmed]: everything else is darkened.
 */
data class SpotlightFocus(
    val targets: Set<TutorialTarget>,
    val usable: Boolean = true,
    val dimmed: Boolean = true,
)

/** Where the targets of one window are; a sheet is a window with a spotlight of its own. */
@Stable
class Spotlight {
    /** Null: no tutorial here, everything is usable. */
    var focus by mutableStateOf<SpotlightFocus?>(null)
        internal set
    private val bounds = mutableStateMapOf<TutorialTarget, Rect>()

    /** The tutorial's own bar, always usable. */
    private var bar by mutableStateOf(Rect.Zero)
    internal var origin by mutableStateOf(Offset.Zero)

    fun shows(target: TutorialTarget): Boolean = target in bounds

    internal fun place(
        target: TutorialTarget,
        rect: Rect,
    ) {
        if (rect.isEmpty) bounds.remove(target) else bounds[target] = rect
    }

    internal fun remove(target: TutorialTarget) {
        bounds.remove(target)
    }

    internal fun placeBar(rect: Rect) {
        bar = rect
    }

    internal fun highlighted(): List<Rect> = focus?.targets.orEmpty().mapNotNull { bounds[it]?.translate(-origin) }

    internal fun barArea(): Rect = bar.translate(-origin)
}

internal val LocalSpotlight = staticCompositionLocalOf<Spotlight?> { null }

/** Marks a part of a screen the tutorial can highlight; it scrolls into view when its turn comes. */
@Composable
fun Modifier.tutorialTarget(
    target: TutorialTarget,
    enabled: Boolean = true,
): Modifier {
    val spotlight = LocalSpotlight.current
    if (spotlight == null || !enabled) return this
    val requester = remember { BringIntoViewRequester() }
    var cut by remember { mutableStateOf(false) }
    val active = spotlight.focus?.targets?.contains(target) == true
    LaunchedEffect(active, cut) {
        if (active) {
            // The bar has its new height only after the next layout.
            withFrameNanos {}
            requester.bringIntoView()
        }
    }
    DisposableEffect(spotlight, target) { onDispose { spotlight.remove(target) } }
    return bringIntoViewRequester(requester).onGloballyPositioned {
        val visible = it.boundsInRoot()
        cut = visible.height < it.size.height - 1
        spotlight.place(target, visible)
    }
}

/** Marks the tutorial's own bar in the window of [spotlight]. */
internal fun Modifier.tutorialBarArea(spotlight: Spotlight): Modifier = onGloballyPositioned { spotlight.placeBar(it.boundsInRoot()) }

/**
 * [content] with only the [focus] usable and the rest darkened; without a focus nothing changes, and the content keeps
 * its place in the tree. Touches elsewhere are swallowed before anything below sees them. TalkBack acts on elements
 * directly, so there it only guides.
 */
@Composable
internal fun SpotlightBox(
    focus: SpotlightFocus?,
    spotlight: Spotlight,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SideEffect { spotlight.focus = focus }
    CompositionLocalProvider(LocalSpotlight provides spotlight) {
        Box(
            modifier
                .onGloballyPositioned { spotlight.origin = it.positionInRoot() }
                .pointerInput(spotlight) { swallowOutside(spotlight) }
                .drawWithContent {
                    drawContent()
                    if (spotlight.focus?.dimmed == true) dimAround(spotlight.highlighted(), spotlight.barArea())
                },
        ) { content() }
    }
}

/** A finger that comes down outside is ignored until it lifts; one that starts on a target may leave it (swiping). */
private suspend fun PointerInputScope.swallowOutside(spotlight: Spotlight) {
    awaitPointerEventScope {
        val blocked = mutableSetOf<PointerId>()
        val lookOnly = mutableSetOf<PointerId>()
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { change ->
                if (change.changedToDown()) {
                    val focus = spotlight.focus
                    val onBar = spotlight.barArea().contains(change.position)
                    when {
                        focus == null || onBar -> {}

                        // Nothing to tap, but it may be scrolled.
                        !focus.usable -> {
                            lookOnly += change.id
                        }

                        spotlight.highlighted().none { it.contains(change.position) } -> {
                            blocked += change.id
                        }
                    }
                }
                if (change.id in blocked || (change.id in lookOnly && !change.pressed)) change.consume()
                if (!change.pressed) {
                    blocked -= change.id
                    lookOnly -= change.id
                }
            }
        }
    }
}

private fun ContentDrawScope.dimAround(
    targets: List<Rect>,
    bar: Rect,
) {
    val radius = CornerRadius(RING_RADIUS.toPx())
    // Not cut off at the edge of the screen or sheet.
    val inside = size.toRect().deflate(RING_WIDTH.toPx() / 2)
    // One frame around parts that belong together (the card and its buttons).
    val ring =
        targets
            .reduceOrNull {
                all,
                next,
                ->
                Rect(min(all.left, next.left), min(all.top, next.top), max(all.right, next.right), max(all.bottom, next.bottom))
            }?.let { RoundRect(it.inflate(RING_GAP.toPx()).intersect(inside), radius) }
    val scrim =
        Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(size.toRect())
            addRect(bar)
            ring?.let { addRoundRect(it) }
        }
    drawPath(scrim, Color.Black, alpha = SCRIM_ALPHA)
    ring?.let { drawPath(Path().apply { addRoundRect(it) }, RING_COLOR, style = Stroke(RING_WIDTH.toPx())) }
}
