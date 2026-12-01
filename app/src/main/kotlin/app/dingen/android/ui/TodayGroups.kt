package app.dingen.android.ui

import app.dingen.core.Durations
import app.dingen.core.Status
import app.dingen.core.Task
import app.dingen.core.TodayRules

/**
 * Today's tasks in two sections, as the web app shows them: the tasks of the
 * day, then This Evening (entities.md 6.2). Each keeps the order it is given
 * (Today's own order). A stored morning or afternoon reads as none, so those
 * tasks stand among the tasks of the day.
 */
object TodayGroups {
    const val DAY = "day"
    const val EVENING = "evening"
    val SLOTS: List<String> = listOf(DAY, EVENING)

    /** The shared rule of conformance/today.json (`todaySections`). */
    fun of(tasks: List<Task>): TodayRules.Sections<Task> = TodayRules.todaySections(tasks) { it.daypart }

    /** Whether This Evening shows: with a task in it, or while something is dragged (a place to drop). */
    fun showsEvening(tasks: Int, dragging: Boolean): Boolean = dragging || tasks > 0

    /** The estimated minutes of the open tasks among [tasks]. */
    fun openMinutes(tasks: List<Task>): Int = Durations.total(tasks.filter { it.status == Status.OPEN }.map { it.duration })
}
