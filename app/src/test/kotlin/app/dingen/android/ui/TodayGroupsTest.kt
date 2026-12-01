package app.dingen.android.ui

import app.dingen.core.Task
import app.dingen.core.jsonObjectOf
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayGroupsTest {
    private fun task(id: String, daypart: String?, duration: Int? = null, status: String = "open") = Task(
        jsonObjectOf(
            "id" to JsonPrimitive(id),
            "daypart" to (daypart?.let { JsonPrimitive(it) } ?: JsonNull),
            "duration" to (duration?.let { JsonPrimitive(it) } ?: JsonNull),
            "status" to JsonPrimitive(status),
        ),
    )

    @Test
    fun theDayThenThisEveningEachInTheGivenOrder() {
        // A stored morning or afternoon (and anything unknown) reads as none: among the tasks of the day.
        val tasks = listOf(task("1", "evening"), task("2", null), task("3", "morning"), task("4", "brunch"), task("5", "afternoon"), task("6", "evening"))
        val sections = TodayGroups.of(tasks)
        assertEquals(listOf("day", "evening"), TodayGroups.SLOTS)
        assertEquals(listOf("2", "3", "4", "5"), sections.day.map { it.id })
        assertEquals(listOf("1", "6"), sections.evening.map { it.id })
    }

    @Test
    fun thisEveningShowsWithATaskOrWhileDragging() {
        assertEquals(false, TodayGroups.showsEvening(0, dragging = false))
        assertEquals(true, TodayGroups.showsEvening(1, dragging = false))
        assertEquals(true, TodayGroups.showsEvening(0, dragging = true))
    }

    @Test
    fun totalCountsOpenTasksOnly() {
        val tasks = listOf(task("1", null, 30), task("2", null, 15, status = "completed"), task("3", null))
        assertEquals(30, TodayGroups.openMinutes(tasks))
    }
}
