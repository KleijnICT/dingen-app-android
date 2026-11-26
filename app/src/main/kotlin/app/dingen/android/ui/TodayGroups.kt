package app.dingen.android.ui

import app.dingen.core.TodayRules
import app.dingen.core.Durations
import app.dingen.core.Status
import app.dingen.core.Task

/**
 * Today in groups, as the web app shows it: first the tasks without a
 * daypart, then Morning, Afternoon and Evening. Each group keeps the order
 * it is given (Today's own order).
 */
object TodayGroups {
    const val NONE = TodayRules.NONE
    val SLOTS: List<String> = TodayRules.SLOTS

    /** The shared rule of conformance/today.json (`tasksByDaypart`). */
    fun of(tasks: List<Task>): Map<String, List<Task>> = TodayRules.tasksByDaypart(tasks) { it.daypart }

    /** The estimated minutes of the open tasks among [tasks]. */
    fun openMinutes(tasks: List<Task>): Int = Durations.total(tasks.filter { it.status == Status.OPEN }.map { it.duration })
}
