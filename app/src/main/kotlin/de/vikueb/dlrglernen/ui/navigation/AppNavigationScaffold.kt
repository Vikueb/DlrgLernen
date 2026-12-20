package de.vikueb.dlrglernen.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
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

private val RAIL_MIN_WIDTH = 600.dp

/**
 * Shows the top-level navigation while [current] is a top-level destination: a bottom bar, or a navigation rail
 * from 600 dp width. The [content] keeps its place in the tree, so it is not recreated when the bar appears.
 */
@Composable
fun AppNavigationScaffold(
    current: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    content: @Composable () -> Unit,
) = BoxWithConstraints {
    val rail = maxWidth >= RAIL_MIN_WIDTH
    val showBar = current != null && !rail
    val showRail = current != null && rail
    Row {
        if (showRail) {
            NavigationRail {
                TopLevelDestination.entries.forEach {
                    NavigationRailItem(
                        it == current,
                        { onSelect(it) },
                        icon = { DestinationIcon(it) },
                        label = { Text(stringResource(it.label)) },
                    )
                }
            }
        }
        Column(Modifier.weight(1f)) {
            val consumed =
                when {
                    showBar -> WindowInsets.navigationBars
                    showRail -> WindowInsets.safeDrawing.only(WindowInsetsSides.Start)
                    else -> WindowInsets(0)
                }
            Box(Modifier.weight(1f).consumeWindowInsets(consumed)) { content() }
            if (showBar) {
                NavigationBar {
                    TopLevelDestination.entries.forEach {
                        NavigationBarItem(
                            it == current,
                            { onSelect(it) },
                            icon = { DestinationIcon(it) },
                            label = { Text(stringResource(it.label)) },
                        )
                    }
                }
            }
        }
    }
}

/** Decorative: the label beside it names the destination. */
@Composable
private fun DestinationIcon(destination: TopLevelDestination) = Icon(painterResource(destination.icon), contentDescription = null)
