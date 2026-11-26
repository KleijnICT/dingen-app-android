package app.dingen.core

import kotlinx.serialization.json.JsonObject

/** An event of a calendar feed (api.md: calendar events), as far as Today and Upcoming need it. */
data class CalendarEvent(
    val id: String,
    val calendarId: String,
    val title: String,
    val location: String?,
    val allDay: Boolean,
    val startTime: String?,
    val endTime: String?,
    val startDate: String,
    val endDate: String,
) {
    companion object {
        fun of(obj: JsonObject): CalendarEvent? {
            val id = obj.string("id") ?: return null
            return CalendarEvent(
                id = id,
                calendarId = obj.string("calendarId") ?: "",
                title = obj.string("title") ?: "",
                location = obj.string("location"),
                allDay = obj.boolean("allDay") ?: false,
                startTime = obj.string("startTime"),
                endTime = obj.string("endTime"),
                startDate = obj.string("startDate") ?: return null,
                endDate = obj.string("endDate") ?: obj.string("startDate") ?: return null,
            )
        }
    }
}

/** Today's shared rules (conformance/today.json). */
object TodayRules {
    const val NONE = "none"
    val SLOTS: List<String> = listOf(NONE, Dayparts.MORNING, Dayparts.AFTERNOON, Dayparts.EVENING)

    /** "Next week" in the When picker: the next Monday; on a Monday the Monday a week later. */
    fun nextWeek(today: String): String {
        val weekday = Dates.weekday(today) // 0 is Sunday
        val toMonday = ((8 - weekday) % 7).let { if (it == 0) 7 else it }
        return Dates.addDays(today, toMonday.toLong())
    }

    /** Tasks per group in the order given: none first, then the dayparts. An unknown daypart counts as none. */
    fun <T> tasksByDaypart(tasks: List<T>, daypart: (T) -> String?): Map<String, List<T>> {
        val groups = SLOTS.associateWith { mutableListOf<T>() }
        for (task in tasks) groups.getValue(daypart(task)?.takeIf { it in SLOTS } ?: NONE) += task
        return groups
    }

    /** `allDay`, `single`, or for a timed event over several days `first`, `middle` or `last`. */
    fun eventSpan(event: CalendarEvent, date: String): String = when {
        event.allDay -> "allDay"
        event.startDate == event.endDate -> "single"
        date == event.startDate -> "first"
        date == event.endDate -> "last"
        else -> "middle"
    }

    /**
     * The events on [date]: all-day events and middle days first, then by
     * time (the start time; 00:00 on the last day), then by title, then by id.
     */
    fun eventsOnDay(events: List<CalendarEvent>, date: String): List<CalendarEvent> {
        val on = events.filter { it.startDate <= date && date <= it.endDate }
        fun timeOf(e: CalendarEvent): String? = when (eventSpan(e, date)) {
            "allDay", "middle" -> null
            "last" -> "00:00"
            else -> e.startTime ?: "00:00"
        }
        return on.sortedWith(
            compareBy<CalendarEvent> { if (timeOf(it) == null) 0 else 1 }
                .thenBy { timeOf(it) ?: "" }
                .thenBy { it.title }
                .thenBy { it.id },
        )
    }

    /** The events of [eventsOnDay] per group: under the daypart of their start when they start that day, else in none. */
    fun eventsByDaypart(events: List<CalendarEvent>, date: String): Map<String, List<CalendarEvent>> {
        val groups = SLOTS.associateWith { mutableListOf<CalendarEvent>() }
        for (event in eventsOnDay(events, date)) {
            val span = eventSpan(event, date)
            val start = if (span == "single" || span == "first") event.startTime else null
            groups.getValue(start?.let { Dayparts.daypartOf(it) } ?: NONE) += event
        }
        return groups
    }

    /**
     * The tasks that are new in Today: open, with a date d where
     * seen < d ≤ today (d = today when seen is null), whose `when` was set
     * on a day before d. [setOn] gives that day per task id, or null.
     */
    fun newInToday(tasks: List<Task>, setOn: (String) -> String?, today: String, seen: String?): List<Task> =
        tasks.filter { task ->
            if (task.deleted || task.isTemplate || task.status != Status.OPEN) return@filter false
            val d = task.whenDate ?: return@filter false
            val inRange = if (seen == null) d == today else seen < d && d <= today
            if (!inRange) return@filter false
            val set = setOn(task.id) ?: return@filter false
            set < d
        }
}
