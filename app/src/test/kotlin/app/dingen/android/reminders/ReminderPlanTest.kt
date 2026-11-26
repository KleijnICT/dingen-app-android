package app.dingen.android.reminders

import app.dingen.core.Account
import app.dingen.core.Entities
import app.dingen.core.EntityTypes
import app.dingen.core.Task
import app.dingen.core.jsonObjectOf
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderPlanTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private fun millis(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun task(id: String, date: String?, daysBefore: Int, time: String, status: String = "open") = Task(
        Entities.new(
            EntityTypes.TASK,
            "2026-11-26T10:00:00.000Z",
            jsonObjectOf(
                "title" to JsonPrimitive(id),
                "order" to JsonPrimitive("a0"),
                "status" to JsonPrimitive(status),
                "when" to (date?.let { jsonObjectOf("kind" to JsonPrimitive("date"), "date" to JsonPrimitive(it)) } ?: jsonObjectOf("kind" to JsonPrimitive("anytime"))),
                "reminder" to jsonObjectOf("daysBefore" to JsonPrimitive(daysBefore), "time" to JsonPrimitive(time)),
            ),
            id,
        ),
    )

    @Test
    fun plansFutureMomentsOfOpenTasksOnTheLocalClockSoonestFirst() {
        val account = Account(
            tasks = listOf(
                task("later", "2026-11-28", 0, "09:00"),
                task("dayBefore", "2026-11-28", 1, "18:30"),
                task("past", "2026-11-26", 0, "08:00"),
                task("done", "2026-11-28", 0, "09:00", status = "completed"),
                task("noDate", null, 0, "09:00"),
            ),
        )
        val plan = ReminderPlan.plan(account, millis("2026-11-26T12:00"), zone)
        assertEquals(listOf("dayBefore", "later"), plan.map { it.taskId })
        assertEquals(millis("2026-11-27T18:30"), plan[0].atMillis)
    }

    @Test
    fun keepsToTheLimit() {
        val account = Account(tasks = (10..30).map { task("t$it", "2026-12-$it", 0, "09:00") })
        assertEquals(listOf("t10", "t11", "t12"), ReminderPlan.plan(account, millis("2026-11-26T12:00"), zone, limit = 3).map { it.taskId })
    }
}
