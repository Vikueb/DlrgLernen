package de.vikueb.dlrglernen.ui.stats

import androidx.annotation.ArrayRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.stats.DayCount
import de.vikueb.dlrglernen.domain.stats.StudyStats
import de.vikueb.dlrglernen.ui.components.EmptyState
import de.vikueb.dlrglernen.ui.components.ErrorState
import de.vikueb.dlrglernen.ui.components.LoadingState
import de.vikueb.dlrglernen.ui.components.StateAction
import de.vikueb.dlrglernen.ui.components.TopLevelScaffold
import de.vikueb.dlrglernen.ui.components.contentWidth
import de.vikueb.dlrglernen.ui.theme.Spacing
import java.time.LocalDate

private const val LARGE_FONT_SCALE = 1.3f
private const val WEEK = 7
private const val MONTH_LABEL_EVERY = 7

@Composable
fun StatsScreen(
    state: StatsUiState,
    onGoToDecks: () -> Unit,
    onRetry: () -> Unit,
) = TopLevelScaffold(stringResource(R.string.nav_stats)) { padding ->
    val modifier = Modifier.padding(padding)
    when (state) {
        StatsUiState.Loading -> {
            LoadingState(stringResource(R.string.stats_loading), modifier)
        }

        StatsUiState.LoadFailed -> {
            ErrorState(
                stringResource(R.string.stats_load_failed),
                modifier,
                action = StateAction(stringResource(R.string.retry), onRetry),
            )
        }

        StatsUiState.Empty -> {
            EmptyState(
                stringResource(R.string.stats_empty_title),
                stringResource(R.string.stats_empty_body),
                modifier,
                icon = R.drawable.ic_stats,
                action = StateAction(stringResource(R.string.stats_go_to_decks), onGoToDecks),
            )
        }

        is StatsUiState.Content -> {
            Stats(state.stats, modifier)
        }
    }
}

@Composable
private fun Stats(
    stats: StudyStats,
    modifier: Modifier,
) = Column(
    modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .contentWidth()
        .padding(Spacing.l),
    verticalArrangement = Arrangement.spacedBy(Spacing.m),
) {
    SectionTitle(R.string.stats_today)
    Today(stats)
    SectionTitle(R.string.stats_streak)
    Streak(stats)
    SectionTitle(R.string.stats_history)
    History(stats.history)
    SectionTitle(R.string.stats_forecast)
    Forecast(stats.forecast)
}

@Composable
private fun SectionTitle(title: Int) =
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = Spacing.s).semantics { heading() },
    )

@Composable
private fun Today(stats: StudyStats) {
    val known = stats.knownPercentToday?.let { stringResource(R.string.stats_percent, it) } ?: stringResource(R.string.stats_no_value)
    val metrics: @Composable (Modifier) -> Unit = { itemModifier ->
        Metric(stats.reviewedToday.toString(), R.string.stats_reviewed, itemModifier)
        Metric(stats.newToday.toString(), R.string.stats_new, itemModifier)
        Metric(known, R.string.stats_known, itemModifier)
    }
    if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) { metrics(Modifier) }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) { metrics(Modifier.weight(1f)) }
    }
}

/** A figure with its label, read together ("12 Wiederholt"). */
@Composable
private fun Metric(
    value: String,
    label: Int,
    modifier: Modifier,
) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(value, style = MaterialTheme.typography.displaySmall)
    Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Streak(stats: StudyStats) =
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (stats.streakDays == 0) {
            Text(stringResource(R.string.stats_streak_none), style = MaterialTheme.typography.bodyLarge)
        } else {
            Text(
                pluralStringResource(R.plurals.stats_streak_days, stats.streakDays, stats.streakDays),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (!stats.studiedToday) {
                Text(
                    stringResource(R.string.stats_streak_continue),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

@Composable
private fun History(history: List<DayCount>) {
    var month by rememberSaveable { mutableStateOf(false) }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(false to R.string.stats_range_week, true to R.string.stats_range_month).forEachIndexed { index, (isMonth, label) ->
            SegmentedButton(
                selected = month == isMonth,
                onClick = { month = isMonth },
                shape = SegmentedButtonDefaults.itemShape(index, 2),
            ) { Text(stringResource(label)) }
        }
    }
    val weekday = weekdayNames(R.array.weekdays_short)
    val spokenWeekday = weekdayNames(R.array.weekdays_long)
    if (month) {
        val dates = history.mapIndexed { index, day -> if ((history.size - 1 - index) % MONTH_LABEL_EVERY == 0) day.date else null }
        BarChart(
            history.map { it.count },
            dates.map { date -> date?.let { shortDate(it) } },
            stringResource(R.string.stats_chart_month, history.sumOf { it.count }, history.maxOf { it.count }),
        )
    } else {
        val week = history.takeLast(WEEK)
        val days =
            week.mapIndexed { index, day ->
                val format = if (index == week.lastIndex) R.string.stats_chart_today else R.string.stats_chart_day
                stringResource(format, spokenWeekday(day.date), day.count)
            }
        BarChart(
            week.map { it.count },
            week.map { weekday(it.date) },
            stringResource(R.string.stats_chart_week, days.joinToString(", ")),
        )
    }
}

@Composable
private fun Forecast(forecast: List<DayCount>) {
    val weekday = weekdayNames(R.array.weekdays_short)
    Column {
        forecast.forEachIndexed { index, day ->
            val label =
                when (index) {
                    0 -> stringResource(R.string.stats_today)
                    1 -> stringResource(R.string.stats_tomorrow)
                    else -> stringResource(R.string.stats_forecast_day, weekday(day.date), shortDate(day.date))
                }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(day.count.toString(), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Names the weekday of a date from a Monday-first string array. */
@Composable
private fun weekdayNames(
    @ArrayRes names: Int,
): (LocalDate) -> String {
    val weekdays = stringArrayResource(names)
    return { date -> weekdays[date.dayOfWeek.value - 1] }
}

@Composable
private fun shortDate(date: LocalDate) = stringResource(R.string.date_day_month, date.dayOfMonth, date.monthValue)
