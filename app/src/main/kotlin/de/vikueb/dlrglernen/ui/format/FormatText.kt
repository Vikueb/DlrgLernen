package de.vikueb.dlrglernen.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R

/** Short form for buttons, e.g. "3 T.". */
@Composable
fun Interval.shortText(): String =
    when (this) {
        Interval.LessThanMinute -> stringResource(R.string.interval_less_than_minute_short)
        is Interval.Minutes -> stringResource(R.string.interval_minutes_short, count)
        is Interval.Hours -> stringResource(R.string.interval_hours_short, count)
        is Interval.Days -> stringResource(R.string.interval_days_short, count)
        is Interval.Months -> stringResource(R.string.interval_months_short, count)
        is Interval.Years -> stringResource(R.string.interval_years_short, text)
    }

/** Spelled out for TalkBack, e.g. "3 Tagen" (dative, follows "in"). */
@Composable
fun Interval.description(): String =
    when (this) {
        Interval.LessThanMinute -> stringResource(R.string.interval_less_than_minute)
        is Interval.Minutes -> pluralStringResource(R.plurals.interval_minutes, count, count)
        is Interval.Hours -> pluralStringResource(R.plurals.interval_hours, count, count)
        is Interval.Days -> pluralStringResource(R.plurals.interval_days, count, count)
        is Interval.Months -> pluralStringResource(R.plurals.interval_months, count, count)
        is Interval.Years -> pluralStringResource(R.plurals.interval_years, if (isOne) 1 else 2, text)
    }

@Composable
fun NextDue.text(): String =
    when (this) {
        NextDue.None -> stringResource(R.string.next_due_none)
        is NextDue.InMinutes -> stringResource(R.string.next_due_minutes, count)
        is NextDue.InHours -> stringResource(R.string.next_due_hours, count)
        NextDue.Tomorrow -> stringResource(R.string.next_due_tomorrow)
        is NextDue.InDays -> pluralStringResource(R.plurals.next_due_days, count, count)
    }
