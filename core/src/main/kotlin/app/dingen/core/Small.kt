package app.dingen.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.util.Locale

/**
 * Dayparts (entities.md 6.1): a task with a date is planned for that day or
 * for its evening. The stored field still allows `morning` and `afternoon`
 * (older clients wrote them), but they read as no daypart everywhere and are
 * never written: every reader and writer goes through [eveningOnly].
 */
object Dayparts {
    const val EVENING = "evening"

    /** The evening starts at this time. */
    const val EVENING_FROM = "18:00"

    /** A stored daypart as it reads: `evening`, or null for `morning`, `afternoon` and none. */
    fun eveningOnly(daypart: String?): String? = if (daypart == EVENING) EVENING else null

    /** The daypart a clock time falls in: `evening` from 18:00, else none. */
    fun daypartOf(time: String): String? {
        val hour = time.substringBefore(':').toIntOrNull() ?: 0
        return if (hour >= 18) EVENING else null
    }

    /** The suggested time for a new reminder: 19:00 for the evening, else 09:00. */
    fun startTime(daypart: String?): String = if (eveningOnly(daypart) != null) "19:00" else "09:00"
}

/** Estimated durations in minutes. */
object Durations {
    /** The largest duration a task may carry (entities.md). */
    const val MAX = 1440

    /** The choices of the duration picker, as in the web app. */
    val CHOICES: List<Int> = listOf(5, 15, 30, 60, 120)

    /** The choices of the duration filter, as in the web app. */
    val FILTERS: List<Int> = listOf(5, 15, 30, 60)

    private val PLAIN = Regex("^(\\d+)(m|min)?$")
    private val CLOCK = Regex("^(\\d+):(\\d{1,2})$")
    private val HOURS = Regex("^(\\d+(?:\\.\\d+)?)[uh](?:(\\d{1,2})m?)?$")

    /**
     * A typed duration in minutes, or null when it is not one. Plain numbers
     * are minutes; `1u30`, `1h30`, `2u`, `1:30`, `45m` and `1,5u` are read
     * too. Not in the spec; the rules of the web app (SPEC-GAPS.md).
     */
    fun parse(input: String): Int? {
        val text = input.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), "").replaceFirst(',', '.')
        if (text.isEmpty()) return null
        val minutes: Double = PLAIN.matchEntire(text)?.let { it.groupValues[1].toDouble() }
            ?: CLOCK.matchEntire(text)?.let { it.groupValues[1].toDouble() * 60 + it.groupValues[2].toDouble() }
            ?: HOURS.matchEntire(text)?.let { m -> m.groupValues[1].toDouble() * 60 + (m.groupValues[2].takeIf { it.isNotEmpty() }?.toDouble() ?: 0.0) }
            ?: return null
        val rounded = Math.round(minutes).toInt()
        return if (rounded in 1..MAX) rounded else null
    }

    /** The short form: `15m`, `1h`, `1h30`. [hourUnit] is the letter for hours (`h`, or `u` in Dutch). */
    fun format(minutes: Int, hourUnit: String = "h"): String {
        if (minutes < 60) return "${minutes}m"
        val hours = minutes / 60
        val rest = minutes % 60
        return if (rest == 0) "$hours$hourUnit" else "$hours$hourUnit${rest.toString().padStart(2, '0')}"
    }

    fun total(durations: List<Int?>): Int = durations.sumOf { it ?: 0 }

    /** Does a task with this duration pass the filter "at most [max] minutes"? */
    fun fits(duration: Int?, max: Int?): Boolean {
        if (max == null) return true
        if (duration == null) return false
        return duration <= max
    }
}

/** Tag titles: trimmed, inner white space collapsed to one space, lower case. */
object Tags {
    // The white space JavaScript's \s and trim() know, which the server uses.
    private val WHITESPACE = Regex("[\\s\\u000B\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+")

    fun normalize(title: String): String =
        title.replace(WHITESPACE, " ").trim(' ').lowercase(Locale.ROOT)

    fun same(a: String, b: String): Boolean = normalize(a) == normalize(b)
}

/** Reminders: a number of days before the task's date, at a time on the device's clock. */
object Reminders {
    data class Moment(val date: String, val time: String)

    /** When the reminder of this task is due in local clock time, or null when there is nothing to remind. */
    fun moment(task: Task): Moment? {
        if (task.deleted || task.status != Status.OPEN || task.isTemplate) return null
        val date = task.whenDate ?: return null
        val reminder = task.reminder ?: return null
        return Moment(Dates.addDays(date, -reminder.daysBefore.toLong()), reminder.time)
    }

    /** The fields to write to set [reminder] on [task]; empty when nothing changes or the task has no date. */
    fun fields(task: Task, reminder: JsonElement?): JsonObject {
        if (task.whenDate == null) return JsonObject(emptyMap())
        val current = task.data["reminder"]
        if (jsonEquals(current, reminder)) return JsonObject(emptyMap())
        return jsonObjectOf("reminder" to (reminder ?: kotlinx.serialization.json.JsonNull))
    }
}
