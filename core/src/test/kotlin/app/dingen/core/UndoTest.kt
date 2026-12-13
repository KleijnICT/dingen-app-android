package app.dingen.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Undo after an action on a selection puts back exactly what was there (entities.md §11). */
class UndoTest {
    private val now = "2026-12-13T16:00:00.000Z"
    private val today = "2026-12-13"
    private var counter = 0
    private fun id(): String = "01M8BQBA9TE7AVBA0ZYP8U7" + (counter++).toString().padStart(3, '0')

    private val rule = jsonObjectOf(
        "unit" to JsonPrimitive("day"), "every" to JsonPrimitive(1), "basis" to JsonPrimitive("completion"),
        "weekdays" to kotlinx.serialization.json.JsonArray(emptyList()), "start" to JsonPrimitive("2026-12-01"),
        "until" to JsonNull, "deadlineDays" to JsonNull,
    )

    private fun task(id: String, order: String, vararg fields: Pair<String, kotlinx.serialization.json.JsonElement>) = Task(
        Entities.new(
            EntityTypes.TASK, now,
            JsonObject(mapOf("title" to JsonPrimitive(id), "areaId" to JsonPrimitive("A"), "order" to JsonPrimitive(order)) + fields),
            id,
        ),
    )

    private fun date(d: String) = "when" to jsonObjectOf("kind" to JsonPrimitive("date"), "date" to JsonPrimitive(d))
    private val evening = "daypart" to JsonPrimitive("evening")

    private fun area(id: String) =
        Area(Entities.new(EntityTypes.AREA, now, jsonObjectOf("title" to JsonPrimitive(id), "order" to JsonPrimitive("a$id")), id))

    private val before = Account(
        areas = listOf(area("A"), area("B")),
        tasks = listOf(
            task("T", "a0", "repeat" to rule, "when" to jsonObjectOf("kind" to JsonPrimitive("anytime"))),
            task("1", "a1", "templateId" to JsonPrimitive("T"), date(today), evening),
            task("2", "a2", date(today), evening),
            task("3", "a3", date(today)),
        ),
    )

    /** The account with [writes] applied, as the replica would hold it. */
    private fun Account.with(writes: List<Write>): Account {
        val data = linkedMapOf<String, JsonObject>()
        tasks.forEach { data[it.id] = it.data }
        for (w in writes) {
            when (w) {
                is Write.Create -> data[w.id] = w.entity
                is Write.Update -> data[w.entityId] = JsonObject(data.getValue(w.entityId) + w.fields)
            }
        }
        return copy(tasks = data.values.map(::Task))
    }

    private fun assertPutBack(writes: List<Write>) {
        assertTrue("the action wrote something", writes.isNotEmpty())
        val after = before.with(writes)
        val undone = after.with(Undo.inverse(before, writes))
        for (t in before.tasks) assertEquals(t.data, undone.tasksById.getValue(t.id).data)
        // What the action made is deleted again.
        for (t in undone.tasks.filter { it.id !in before.tasksById }) assertTrue(t.deleted)
    }

    private fun actions() = Actions(before, today, now, ::id)

    @Test
    fun completingTakesBackStatusAndTheNextInstance() {
        val writes = actions().toggleTasks(listOf("1", "2", "3"))
        assertTrue("completing the instance made the next one", writes.any { it is Write.Create })
        assertPutBack(writes)
    }

    @Test
    fun deletingBringsThemBack() = assertPutBack(actions().deleteTasks(listOf("1", "2", "3")))

    @Test
    fun movingToSomedayPutsBackDateEveningAndTheSeries() =
        assertPutBack(Edits(before, today, now, ::id).moveTasks(listOf("1", "2"), MoveTarget.ToWhen(jsonObjectOf("kind" to JsonPrimitive("someday")), null, false)))

    @Test
    fun movingToAnotherAreaPutsBackTheTemplateToo() =
        assertPutBack(Edits(before, today, now, ::id).moveTasks(listOf("1", "3"), MoveTarget.ToArea("B")))

    @Test
    fun undoWritesNothingElse() {
        val writes = actions().toggleTasks(listOf("2", "3"))
        val undo = Undo.inverse(before, writes)
        assertTrue(undo.all { it is Write.Update })
        assertEquals(setOf("2", "3"), undo.map { (it as Write.Update).entityId }.toSet())
    }
}
