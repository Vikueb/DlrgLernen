package de.vikueb.dlrglernen.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.ui.tutorial.TutorialTarget
import de.vikueb.dlrglernen.ui.tutorial.tutorialTarget

private val RAIL_MIN_WIDTH = 600.dp

/** The banner leaves the app at least the rest of the height. */
private const val BANNER_MAX_SHARE = 0.55f

/**
 * Shows the top-level navigation while [current] is a top-level destination: a bottom bar, or a navigation rail
 * from 600 dp width. The [content] keeps its place in the tree, so it is not recreated when the bar appears. A
 * [banner] (the tutorial) stays below the content on every screen, above the keyboard; its modifier keeps it clear of
 * the system bars.
 */
@Composable
fun AppNavigationScaffold(
    current: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    banner: (@Composable (Modifier) -> Unit)? = null,
    content: @Composable () -> Unit,
) = BoxWithConstraints {
    val rail = maxWidth >= RAIL_MIN_WIDTH
    val showBar = current != null && !rail
    val showRail = current != null && rail
    val bannerMaxHeight = maxHeight * BANNER_MAX_SHARE
    Row(if (banner != null) Modifier.imePadding() else Modifier) {
        if (showRail) {
            NavigationRail {
                TopLevelDestination.entries.forEach {
                    NavigationRailItem(
                        it == current,
                        { onSelect(it) },
                        modifier = Modifier.tutorialTarget(it),
                        icon = { DestinationIcon(it) },
                        label = { Text(stringResource(it.label)) },
                    )
                }
            }
        }
        val rowInsets = if (showRail) WindowInsets.safeDrawing.only(WindowInsetsSides.Start) else WindowInsets(0)
        Column(Modifier.weight(1f).consumeWindowInsets(rowInsets)) {
            val consumed =
                when {
                    showBar -> WindowInsets.navigationBars
                    banner != null -> WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                    else -> WindowInsets(0)
                }
            Box(Modifier.weight(1f).consumeWindowInsets(consumed)) { content() }
            banner?.let {
                val sides = WindowInsetsSides.Horizontal
                Box(Modifier.heightIn(max = bannerMaxHeight)) {
                    it(
                        Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(if (showBar) sides else sides + WindowInsetsSides.Bottom),
                        ),
                    )
                }
            }
            if (showBar) {
                NavigationBar {
                    TopLevelDestination.entries.forEach {
                        NavigationBarItem(
                            it == current,
                            { onSelect(it) },
                            modifier = Modifier.tutorialTarget(it),
                            icon = { DestinationIcon(it) },
                            label = { Text(stringResource(it.label)) },
                        )
                    }
                }
            }
        }
    }
}

/** The tabs the tutorial leads to. */
@Composable
private fun Modifier.tutorialTarget(destination: TopLevelDestination): Modifier =
    when (destination) {
        TopLevelDestination.DECKS -> this
        TopLevelDestination.STATS -> tutorialTarget(TutorialTarget.STATS_TAB)
        TopLevelDestination.SETTINGS -> tutorialTarget(TutorialTarget.SETTINGS_TAB)
    }

/** Decorative: the label beside it names the destination. */
@Composable
private fun DestinationIcon(destination: TopLevelDestination) = Icon(painterResource(destination.icon), contentDescription = null)
