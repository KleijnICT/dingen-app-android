package app.dingen.android.ui

import app.dingen.core.Account
import app.dingen.core.ChecklistItem
import app.dingen.core.Entities
import app.dingen.core.EntityTypes
import app.dingen.core.Task
import app.dingen.core.jsonObjectOf
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A new task closed without a title, notes or checklist is deleted (entities.md §6.3). */
class NewTaskTest {
    private val now = "2026-12-28T10:00:00.000Z"

    private fun task(id: String, vararg fields: Pair<String, String>) = Task(
        Entities.new(EntityTypes.TASK, now, jsonObjectOf("order" to JsonPrimitive("a0"), *fields.map { it.first to JsonPrimitive(it.second) }.toTypedArray()), id),
    )

    private fun item(taskId: String, deleted: Boolean = false) = ChecklistItem(
        Entities.new(EntityTypes.CHECKLIST_ITEM, now, jsonObjectOf("taskId" to JsonPrimitive(taskId), "title" to JsonPrimitive("x"), "order" to JsonPrimitive("a0"), "deleted" to JsonPrimitive(deleted)), "i$taskId"),
    )

    @Test
    fun anEmptyNewTaskGoes() {
        assertTrue(isEmptyNewTask("T", Account(tasks = listOf(task("T", "title" to "  ")))))
    }

    @Test
    fun aTitleNotesOrChecklistKeepsIt() {
        assertFalse(isEmptyNewTask("T", Account(tasks = listOf(task("T", "title" to "Buy milk")))))
        assertFalse(isEmptyNewTask("T", Account(tasks = listOf(task("T", "notes" to "at the shop")))))
        assertFalse(isEmptyNewTask("T", Account(tasks = listOf(task("T")), checklist = listOf(item("T")))))
    }

    @Test
    fun aDeletedChecklistItemDoesNotCountNorAnUnknownTask() {
        assertTrue(isEmptyNewTask("T", Account(tasks = listOf(task("T")), checklist = listOf(item("T", deleted = true)))))
        assertFalse(isEmptyNewTask("X", Account()))
    }
}
