package de.vikueb.dlrglernen.ui.stats

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.components.EmptyState
import de.vikueb.dlrglernen.ui.components.TopLevelScaffold

/** Placeholder until the statistics (TODO 3.5). */
@Composable
fun StatsScreen() =
    TopLevelScaffold(stringResource(R.string.nav_stats)) { padding ->
        EmptyState(
            stringResource(R.string.stats_coming_title),
            stringResource(R.string.coming_soon),
            Modifier.padding(padding),
            icon = R.drawable.ic_stats,
        )
    }
