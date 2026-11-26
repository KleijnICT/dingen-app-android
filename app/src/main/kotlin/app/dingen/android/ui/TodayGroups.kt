package app.dingen.android.ui

import app.dingen.core.Dayparts
import app.dingen.core.Durations
import app.dingen.core.Status
import app.dingen.core.Task

/**
 * Today in groups, as the web app shows it: first the tasks without a
 * daypart, then Morning, Afternoon and Evening. Each group keeps the order
 * it is given (Today's own order). The grouping is not in the spec; see
 * SPEC-GAPS.md.
 */
object TodayGroups {
    const val NONE = "none"
    val SLOTS: List<String> = listOf(NONE, Dayparts.MORNING, Dayparts.AFTERNOON, Dayparts.EVENING)

    fun of(tasks: List<Task>): Map<String, List<Task>> {
        val groups = SLOTS.associateWith { mutableListOf<Task>() }
        // A daypart this client does not know (a newer server) counts as none.
        for (task in tasks) groups.getValue(task.daypart?.takeIf { it in SLOTS } ?: NONE) += task
        return groups
    }

    /** The estimated minutes of the open tasks among [tasks]. */
    fun openMinutes(tasks: List<Task>): Int = Durations.total(tasks.filter { it.status == Status.OPEN }.map { it.duration })
}
