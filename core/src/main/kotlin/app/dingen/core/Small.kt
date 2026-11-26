package app.dingen.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.util.Locale

/** Dayparts: the afternoon starts at 12:00, the evening at 18:00. */
object Dayparts {
    const val MORNING = "morning"
    const val AFTERNOON = "afternoon"
    const val EVENING = "evening"

    fun daypartOf(time: String): String {
        val hour = time.substringBefore(':').toIntOrNull() ?: 0
        return when {
            hour < 12 -> MORNING
            hour < 18 -> AFTERNOON
            else -> EVENING
        }
    }

    /** The suggested reminder time for a daypart. */
    fun startTime(daypart: String?): String = when (daypart) {
        AFTERNOON -> "13:00"
        EVENING -> "19:00"
        else -> "09:00"
    }
}

/** Estimated durations in minutes. */
object Durations {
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
