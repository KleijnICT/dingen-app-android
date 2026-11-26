package app.dingen.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Calendar dates: `YYYY-MM-DD` strings without a time zone. They compare as
 * plain strings. Weekdays are 0 (Sunday) to 6 (Saturday).
 */
object Dates {
    private val PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun parseOrNull(date: String?): LocalDate? {
        if (date == null || !PATTERN.matches(date)) return null
        return try {
            LocalDate.parse(date)
        } catch (_: Exception) {
            null
        }
    }

    fun isValid(date: String): Boolean = parseOrNull(date) != null

    private fun parse(date: String): LocalDate =
        parseOrNull(date) ?: throw IllegalArgumentException("not a calendar date: $date")

    fun addDays(date: String, days: Long): String = parse(date).plusDays(days).toString()

    /**
     * The same day of the month [months] later, or [dayOfMonth] when given;
     * shortened to the last day when the month is shorter.
     */
    fun addMonths(date: String, months: Long, dayOfMonth: Int? = null): String {
        val from = parse(date)
        val first = from.withDayOfMonth(1).plusMonths(months)
        val day = minOf(dayOfMonth ?: from.dayOfMonth, first.lengthOfMonth())
        return first.withDayOfMonth(day).toString()
    }

    fun addYears(date: String, years: Long, dayOfMonth: Int? = null): String =
        addMonths(date, years * 12, dayOfMonth)

    fun weekday(date: String): Int = parse(date).dayOfWeek.value % 7

    fun dayOfMonth(date: String): Int = parse(date).dayOfMonth

    /** Whole days from [from] to [to]; negative when [to] is earlier. */
    fun daysBetween(from: String, to: String): Long = ChronoUnit.DAYS.between(parse(from), parse(to))

    /** Whole months between the months of two dates, ignoring the day. */
    internal fun monthsBetween(from: String, to: String): Long {
        val a = parse(from)
        val b = parse(to)
        return (b.year - a.year) * 12L + (b.monthValue - a.monthValue)
    }

    /** The Monday of the week of [date]. Weeks run from Monday. */
    internal fun mondayOf(date: String): String {
        val d = parse(date)
        return d.minusDays((d.dayOfWeek.value - 1).toLong()).toString()
    }
}
