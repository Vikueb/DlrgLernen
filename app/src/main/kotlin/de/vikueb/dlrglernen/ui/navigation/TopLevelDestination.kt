package de.vikueb.dlrglernen.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import de.vikueb.dlrglernen.R

/** The destinations of the bottom bar / navigation rail. */
enum class TopLevelDestination(
    val route: Any,
    @param:DrawableRes val icon: Int,
    @param:StringRes val label: Int,
) {
    DECKS(DecksRoute, R.drawable.ic_decks, R.string.nav_decks),
    STATS(StatsRoute, R.drawable.ic_stats, R.string.nav_stats),
    SETTINGS(SettingsRoute, R.drawable.ic_settings, R.string.nav_settings),
}
