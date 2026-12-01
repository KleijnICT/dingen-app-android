package app.dingen.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.dingen.android.R
import app.dingen.core.Dates
import app.dingen.core.Dayparts
import app.dingen.core.Reminder
import app.dingen.core.RepeatRule
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** A calendar date as people say it: Today, Tomorrow, a weekday this week, else the day and month. */
@Composable
fun formatDate(date: String, today: String): String {
    val parsed = Dates.parseOrNull(date) ?: return date
    val days = Dates.parseOrNull(today)?.let { Dates.daysBetween(today, date) }
    val locale = currentLocale()
    return when {
        days == 0L -> stringResource(R.string.date_today)
        days == 1L -> stringResource(R.string.date_tomorrow)
        days == -1L -> stringResource(R.string.date_yesterday)
        days != null && days in 2..6 -> parsed.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        else -> formatDayMonth(parsed, today, locale)
    }
}

/** The heading of a day in Upcoming: "Tomorrow", or "Friday 13 Mar". */
@Composable
fun formatDayHeading(date: String, today: String): String {
    val parsed = Dates.parseOrNull(date) ?: return date
    if (Dates.parseOrNull(today) != null && Dates.daysBetween(today, date) == 1L) return stringResource(R.string.date_tomorrow)
    val locale = currentLocale()
    return parsed.dayOfWeek.getDisplayName(TextStyle.FULL, locale) + " " + formatDayMonth(parsed, today, locale)
}

private fun formatDayMonth(date: LocalDate, today: String, locale: Locale): String {
    val sameYear = today.take(4) == date.year.toString().padStart(4, '0')
    return date.format(DateTimeFormatter.ofPattern(if (sameYear) "d MMM" else "d MMM yyyy", locale))
}

/** The local calendar date of an instant, or null when it cannot be read. */
fun localDateOf(instant: String?): String? =
    try {
        instant?.let { OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate().toString() }
    } catch (_: Exception) {
        null
    }

/** The small evening mark of a dated task: "evening". */
@Composable
fun eveningMark(): String = stringResource(R.string.daypart_evening).lowercase(currentLocale())

/** A daypart in the history, which says what was written, also a morning or afternoon from before. */
@Composable
fun activityDaypart(daypart: String): String = when (daypart) {
    "morning" -> stringResource(R.string.activity_daypart_morning)
    "afternoon" -> stringResource(R.string.activity_daypart_afternoon)
    Dayparts.EVENING -> stringResource(R.string.activity_daypart_evening)
    else -> daypart
}

@Composable
fun formatReminder(reminder: Reminder): String =
    if (reminder.daysBefore == 0) {
        stringResource(R.string.reminder_same_day, reminder.time)
    } else {
        pluralStringResource(R.plurals.reminder_days_before, reminder.daysBefore, reminder.daysBefore, reminder.time)
    }

@Composable
fun formatRepeat(rule: RepeatRule, today: String): String {
    val every = when (rule.unit) {
        RepeatRule.Unit.DAY -> pluralStringResource(R.plurals.repeat_days, rule.every, rule.every)
        RepeatRule.Unit.WEEK -> pluralStringResource(R.plurals.repeat_weeks, rule.every, rule.every)
        RepeatRule.Unit.MONTH -> pluralStringResource(R.plurals.repeat_months, rule.every, rule.every)
        RepeatRule.Unit.YEAR -> pluralStringResource(R.plurals.repeat_years, rule.every, rule.every)
    }
    val locale = currentLocale()
    // Weekdays are 0 (Sunday) to 6 (Saturday); shown from Monday.
    val days = if (rule.unit == RepeatRule.Unit.WEEK && rule.weekdays.isNotEmpty()) {
        " (" + rule.weekdays.distinct().sortedBy { (it + 6) % 7 }.joinToString(", ") {
            java.time.DayOfWeek.of(if (it == 0) 7 else it).getDisplayName(TextStyle.SHORT, locale)
        } + ")"
    } else {
        ""
    }
    var text = every + days
    if (rule.basis == RepeatRule.Basis.COMPLETION) text = stringResource(R.string.repeat_after_completion, text)
    val until = rule.until
    if (until != null) text = stringResource(R.string.repeat_until, text, formatDate(until, today))
    return text
}

/** A duration in the hour unit of the language: `1h30` in English, `1u30` in Dutch. */
@Composable
fun formatDuration(minutes: Int): String = app.dingen.core.Durations.format(minutes, stringResource(R.string.duration_hour_unit))

/** The locale of the configuration, so text follows a change of language. */
@Composable
fun currentLocale(): Locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0] ?: Locale.ROOT
