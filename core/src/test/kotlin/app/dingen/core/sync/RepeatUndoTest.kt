package app.dingen.core.sync

import app.dingen.core.Actions
import app.dingen.core.Entities
import app.dingen.core.EntityTypes
import app.dingen.core.Status
import app.dingen.core.Task
import app.dingen.core.Write
import app.dingen.core.jsonObjectOf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Check off, undo, check off again on a real replica (entities.md 9.1 and
 * 9.2): the engine's own `fieldTs` decide whether the next instance is
 * untouched, as in the app.
 */
class RepeatUndoTest {
    private object Offline : HttpTransport {
        override fun send(request: HttpRequest): HttpResponse = throw java.io.IOException("offline")
    }

    private var wall = 1_800_000_000_000L
    private val engine = SyncEngine(InMemoryReplicaStore(), DingenApi(Offline, "token"), "1") { wall }
    private val today = "2026-11-30"
    private var minute = 10

    /** One edit as the app makes it: the writes from the replica as it is, then applied. */
    private fun edit(build: Actions.() -> List<Write>): List<Write> {
        val now = "2026-11-30T16:${minute++}:00.000Z"
        wall += 60_000
        val writes = Actions(engine.account(), today, now, fieldTs = engine::fieldTs).build()
        engine.apply(writes)
        return writes
    }

    private fun instances(): List<Task> = engine.account().tasks.filter { it.templateId == "T" }
    private fun open(): List<Task> = instances().filter { it.status == Status.OPEN && !it.deleted }

    private fun seed(basis: String) {
        val created = "2026-11-01T08:00:00.000Z"
        val rule = jsonObjectOf(
            "unit" to JsonPrimitive("day"), "every" to JsonPrimitive(1), "basis" to JsonPrimitive(basis),
            "weekdays" to JsonArray(emptyList()), "start" to JsonPrimitive("2026-11-01"), "until" to JsonNull, "deadlineDays" to JsonNull,
        )
        val date = jsonObjectOf("kind" to JsonPrimitive("date"), "date" to JsonPrimitive(today))
        engine.apply(
            listOf(
                Write.Create(EntityTypes.TASK, Entities.new(EntityTypes.TASK, created, jsonObjectOf("title" to JsonPrimitive("Pills"), "repeat" to rule, "when" to jsonObjectOf("kind" to JsonPrimitive("anytime"))), "T")),
                Write.Create(EntityTypes.CHECKLIST_ITEM, Entities.new(EntityTypes.CHECKLIST_ITEM, created, jsonObjectOf("title" to JsonPrimitive("Water"), "taskId" to JsonPrimitive("T")), "C")),
                Write.Create(EntityTypes.TASK, Entities.new(EntityTypes.TASK, created, jsonObjectOf("title" to JsonPrimitive("Pills"), "templateId" to JsonPrimitive("T"), "when" to date), "R")),
            ),
        )
    }

    @Test fun checkOffUndoCheckOffOnASchedule() = checkOffUndoCheckOff("schedule")

    @Test fun checkOffUndoCheckOffAfterCompletion() = checkOffUndoCheckOff("completion")

    /** Leaves one open next instance: the first is taken back, the second is new. */
    private fun checkOffUndoCheckOff(basis: String) {
        seed(basis)
        edit { toggleTask("R") }
        val next = open().single()
        // The next instance and its checklist item carry the instant of the completion.
        assertEquals(engine.account().tasksById.getValue("R").completedAt, next.createdAt)
        assertEquals(next.createdAt, engine.account().checklist.single { it.taskId == next.id }.createdAt)

        edit { toggleTask("R") }
        assertEquals("the next one is taken back", listOf("R"), open().map { it.id })
        assertTrue(engine.account().tasksById.getValue(next.id).deleted)

        edit { toggleTask("R") }
        val second = open().single()
        assertTrue(second.id != next.id && second.id != "R")
    }

    @Test
    fun aChangedNextInstanceStays() {
        seed("completion")
        edit { toggleTask("R") }
        val next = open().single()
        edit { changeTask(next.id, jsonObjectOf("title" to JsonPrimitive("Pills, the blue ones"))) }
        val writes = edit { toggleTask("R") }
        assertEquals(1, writes.size)
        assertEquals(setOf("R", next.id), open().mapTo(HashSet()) { it.id })
        // And completing one of the two makes no third.
        edit { toggleTask("R") }
        assertEquals(listOf(next.id), open().map { it.id })
    }

    @Test
    fun aTickInTheChecklistOfTheNextInstanceKeepsIt() {
        seed("schedule")
        edit { toggleTask("R") }
        val next = open().single()
        val item = engine.account().checklist.single { it.taskId == next.id }
        edit { listOf(Write.Update(EntityTypes.CHECKLIST_ITEM, item.id, jsonObjectOf("done" to JsonPrimitive(true)))) }
        assertEquals(1, edit { toggleTask("R") }.size)
        assertEquals(2, open().size)
    }

    @Test
    fun aSelectionWithTheInstanceAndItsNextOneTakesTheNextBack() {
        seed("schedule")
        edit { toggleTask("R") }
        val next = open().single()
        edit { toggleTasks(listOf("R", next.id)) }
        assertEquals(listOf("R"), open().map { it.id })
    }
}
