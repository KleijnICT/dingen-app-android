package app.dingen.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A repeating task with more than one open instance, as an account can
 * hold after the rule of entities.md 9 was not yet followed: "every day
 * after completion", two open instances for tomorrow, older completed and
 * deleted ones beside them.
 */
class RepeatInstancesTest {
    private val now = "2026-11-30T16:10:00.000Z"
    private val today = "2026-11-30"
    private val tomorrow = "2026-12-01"
    private var counter = 0
    private fun id(): String = "01M8BQBA9TE7AVBA0ZYP8N7" + (counter++).toString().padStart(3, '0')

    private val rule = jsonObjectOf(
        "unit" to JsonPrimitive("day"), "every" to JsonPrimitive(1), "basis" to JsonPrimitive("completion"),
        "weekdays" to kotlinx.serialization.json.JsonArray(emptyList()), "start" to JsonPrimitive("2026-11-01"),
        "until" to JsonNull, "deadlineDays" to JsonNull,
    )

    private fun task(id: String, vararg fields: Pair<String, kotlinx.serialization.json.JsonElement>) = Task(
        Entities.new(
            EntityTypes.TASK, now,
            JsonObject(
                mapOf(
                    "title" to JsonPrimitive("Pills"), "areaId" to JsonPrimitive("A"), "order" to JsonPrimitive("a$id"),
                    "daypart" to JsonPrimitive("morning"),
                    "reminder" to jsonObjectOf("daysBefore" to JsonPrimitive(0), "time" to JsonPrimitive("08:00")),
                ) + fields,
            ),
            id,
        ),
    )

    private fun date(d: String) = "when" to jsonObjectOf("kind" to JsonPrimitive("date"), "date" to JsonPrimitive(d))
    private fun instance(id: String, d: String, vararg fields: Pair<String, kotlinx.serialization.json.JsonElement>) =
        task(id, "templateId" to JsonPrimitive("T"), date(d), *fields)

    private val template = task("T", "repeat" to rule, "when" to jsonObjectOf("kind" to JsonPrimitive("anytime")))
    private val done = arrayOf("status" to JsonPrimitive("completed"), "completedAt" to JsonPrimitive("2026-11-30T15:36:00.000Z"))

    /** The state of the report: two open instances for tomorrow among completed and deleted ones. */
    private fun stuck(template: Task? = this.template) = Account(
        tasks = listOfNotNull(
            template,
            instance("1", tomorrow),
            instance("2", tomorrow),
            instance("3", today, *done),
            instance("4", today, *done),
            instance("5", tomorrow, *done),
            instance("6", tomorrow, "deleted" to JsonPrimitive(true)),
        ),
    )

    private fun actions(account: Account) = Actions(account, today, now, ::id)
    private fun creates(writes: List<Write>) = writes.filterIsInstance<Write.Create>()
    private fun updates(writes: List<Write>): Map<String, JsonObject> =
        writes.filterIsInstance<Write.Update>().associate { w -> w.entityId to w.fields }

    @Test
    fun completingOneOfTwoOpenInstancesCompletesItAndMakesNoOther() {
        val writes = actions(stuck()).toggleTask("1")
        assertEquals(JsonPrimitive("completed"), updates(writes).getValue("1")["status"])
        assertTrue(creates(writes).isEmpty())
    }

    @Test
    fun deletingOneOfTwoOpenInstancesDeletesItAndMakesNoOther() {
        val writes = actions(stuck()).deleteTask("1")
        assertEquals(JsonPrimitive(true), updates(writes).getValue("1")["deleted"])
        assertTrue(creates(writes).isEmpty())
    }

    @Test
    fun completingTheLastOpenInstanceMakesTheNext() {
        val account = stuck().let { a -> a.copy(tasks = a.tasks.filter { it.id != "2" }) }
        val writes = actions(account).toggleTask("1")
        assertEquals(JsonPrimitive("completed"), updates(writes).getValue("1")["status"])
        val next = creates(writes).single()
        assertEquals(tomorrow, Task(next.entity).whenDate)
        assertEquals("T", Task(next.entity).templateId)
    }

    @Test
    fun anInstanceWhoseTemplateIsDeletedOrMissingIsCompletedAndDeletedLikeAnyTask() {
        val deleted = task("T", "repeat" to rule, "deleted" to JsonPrimitive(true))
        for (account in listOf(stuck(deleted), stuck(null))) {
            val completed = actions(account).toggleTask("1")
            assertEquals(JsonPrimitive("completed"), updates(completed).getValue("1")["status"])
            assertTrue(creates(completed).isEmpty())
            val gone = actions(account).deleteTask("1")
            assertEquals(JsonPrimitive(true), updates(gone).getValue("1")["deleted"])
            assertTrue(creates(gone).isEmpty())
        }
    }

    /** Check, undo, check, undo ...: one next instance, however often (entities.md 9 and 11). */
    @Test
    fun tappingTheCheckboxAgainAndAgainMakesOneNextInstance() {
        var account = stuck().let { a -> a.copy(tasks = a.tasks.filter { it.id != "2" }) }
        var created = 0
        repeat(6) {
            val writes = actions(account).toggleTask("1")
            created += creates(writes).size
            account = account.copy(
                tasks = account.tasks.map { t ->
                    updates(writes)[t.id]?.let { Task(JsonObject(t.data + it)) } ?: t
                } + creates(writes).map { Task(it.entity) },
            )
        }
        assertEquals(1, created)
        assertEquals(Status.OPEN, account.tasksById.getValue("1").status)
    }

    @Test
    fun completingAllOpenInstancesAtOnceKeepsTheSeriesGoing() {
        val writes = actions(stuck()).toggleTasks(listOf("1", "2"))
        assertEquals(JsonPrimitive("completed"), updates(writes).getValue("1")["status"])
        assertEquals(JsonPrimitive("completed"), updates(writes).getValue("2")["status"])
        assertEquals(1, creates(writes).size)
    }

    @Test
    fun deletingAllOpenInstancesAtOnceKeepsTheSeriesGoing() {
        val writes = actions(stuck()).deleteTasks(listOf("1", "2"))
        assertEquals(setOf("1", "2"), updates(writes).keys)
        assertEquals(1, creates(writes).size)
    }

    @Test
    fun completingSomeOfTheOpenInstancesAtOnceMakesNoOther() {
        val third = stuck().let { it.copy(tasks = it.tasks + instance("7", tomorrow)) }
        assertTrue(creates(actions(third).toggleTasks(listOf("1", "2"))).isEmpty())
        assertTrue(creates(actions(third).deleteTasks(listOf("1", "2"))).isEmpty())
    }

    @Test
    fun aSelectionOfOpenAndDoneTasksTogglesEach() {
        val writes = actions(stuck()).toggleTasks(listOf("3", "1"))
        assertEquals(JsonPrimitive("open"), updates(writes).getValue("3")["status"])
        assertEquals(JsonPrimitive("completed"), updates(writes).getValue("1")["status"])
        assertTrue(creates(writes).isEmpty())
    }
}
