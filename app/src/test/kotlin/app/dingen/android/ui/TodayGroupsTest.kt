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
    fun groupsInOrderAndKeepsTheGivenOrder() {
        val tasks = listOf(task("1", "evening"), task("2", null), task("3", "morning"), task("4", "brunch"), task("5", "morning"))
        val groups = TodayGroups.of(tasks)
        assertEquals(listOf("none", "morning", "afternoon", "evening"), TodayGroups.SLOTS)
        assertEquals(listOf("2", "4"), groups.getValue("none").map { it.id })
        assertEquals(listOf("3", "5"), groups.getValue("morning").map { it.id })
        assertEquals(emptyList<String>(), groups.getValue("afternoon").map { it.id })
        assertEquals(listOf("1"), groups.getValue("evening").map { it.id })
    }

    @Test
    fun totalCountsOpenTasksOnly() {
        val tasks = listOf(task("1", null, 30), task("2", null, 15, status = "completed"), task("3", null))
        assertEquals(30, TodayGroups.openMinutes(tasks))
    }
}
