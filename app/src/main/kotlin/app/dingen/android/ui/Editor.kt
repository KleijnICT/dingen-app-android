package app.dingen.android.ui

import app.dingen.android.data.Repository
import app.dingen.core.Edits
import app.dingen.core.EntityTypes
import app.dingen.core.MoveTarget
import app.dingen.core.Reminders
import app.dingen.core.Task
import app.dingen.core.Write
import app.dingen.core.jsonObjectOf
import app.dingen.core.jsonString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What the screens can change. Every call is one local edit: the writes
 * come from the core ([app.dingen.core.Actions], [Edits]), go into the
 * replica and the queue at once, and are pushed shortly after.
 */
class Editor(private val repository: Repository, private val completed: (List<Write>) -> Unit = {}) {
    /** A toggle by the user: its writes go to the completion sound (entities.md 11). */
    private fun toggled(build: (Repository.EditContext) -> List<Write>): List<Write> = edit(build).also(completed)

    private fun edit(build: (Repository.EditContext) -> List<Write>): List<Write> = repository.edit(build)

    /**
     * An action on [count] selected tasks (entities.md §11): with two or more
     * it offers Undo, which puts back what the writes changed. [sound] for a
     * completion by the user, as [toggled].
     */
    private fun bulk(kind: BulkKind, count: Int, sound: Boolean = false, build: (Repository.EditContext) -> List<Write>): List<Write> {
        if (count < 2) return if (sound) toggled(build) else edit(build)
        var undo = emptyList<Write>()
        val writes = edit { c -> build(c).also { undo = app.dingen.core.Undo.inverse(c.account, it) } }
        if (sound) completed(writes)
        if (writes.isNotEmpty() && undo.isNotEmpty()) UndoNotices.show(kind, count, undo)
        return writes
    }

    /** Undo for the notice that shows: no sound, no notice of its own. */
    fun undoLatest() {
        val notice = UndoNotices.take() ?: return
        edit { notice.undo }
    }

    private fun createdId(writes: List<Write>, type: String): String? =
        writes.filterIsInstance<Write.Create>().firstOrNull { it.entityType == type }?.id

    // --- Tasks ---------------------------------------------------------------

    /** A new task in the Inbox; returns its id. */
    fun newInboxTask(title: String, tagIds: List<String> = emptyList()): String? =
        createdId(edit { listOf(it.edits.newInboxTask(title, tagIds)) }, EntityTypes.TASK)

    /** A new task in a project (optionally under a heading) or an area; returns its id. */
    fun newListTask(title: String, projectId: String?, areaId: String?, headingId: String? = null, tagIds: List<String> = emptyList()): String? =
        createdId(edit { listOf(it.edits.newListTask(title, projectId, areaId, headingId, tagIds)) }, EntityTypes.TASK)

    fun toggleTask(id: String) = toggled { it.actions.toggleTask(id) }

    /** Completes the open tasks of a selection (all of [ids] are open). */
    fun completeTasks(ids: List<String>) = bulk(BulkKind.COMPLETED, ids.size, sound = true) { it.actions.toggleTasks(ids) }

    /** One edit for all; the core keeps a repeating task going when all its open instances go at once. */
    fun deleteTasks(ids: List<String>) = bulk(BulkKind.DELETED, ids.size) { it.actions.deleteTasks(ids) }

    /** Deletes a new task left without a title, notes or checklist (entities.md §6.3). */
    fun deleteIfEmpty(id: String) = edit { c ->
        if (isEmptyNewTask(id, c.account)) c.actions.deleteTasks(listOf(id)) else emptyList()
    }

    fun duplicateTask(id: String): String? = createdId(edit { it.actions.duplicateTask(id) }, EntityTypes.TASK)

    /** Returns the id of the new project. */
    fun convertToProject(id: String): String? = createdId(edit { it.actions.convertTaskToProject(id) }, EntityTypes.PROJECT)

    fun changeTask(id: String, fields: JsonObject) = edit { it.actions.changeTask(id, fields) }

    fun setTitle(id: String, title: String) = changeTask(id, jsonObjectOf("title" to JsonPrimitive(title)))

    fun setNotes(id: String, notes: String) = changeTask(id, jsonObjectOf("notes" to JsonPrimitive(notes)))

    fun setAssignee(id: String, memberId: String?) = changeTask(id, jsonObjectOf("assigneeId" to jsonString(memberId)))

    fun setDeadline(id: String, date: String?) = changeTask(id, jsonObjectOf("deadline" to jsonString(date)))

    fun setDuration(ids: List<String>, minutes: Int?) = edit { c ->
        ids.flatMap { c.actions.changeTask(it, jsonObjectOf("duration" to (minutes?.let { m -> JsonPrimitive(m) } ?: JsonNull))) }
    }

    fun setReminder(task: Task, daysBefore: Int?, time: String?) = edit { c ->
        val value: JsonElement? = if (daysBefore != null && time != null) {
            jsonObjectOf("daysBefore" to JsonPrimitive(daysBefore), "time" to JsonPrimitive(time))
        } else {
            null
        }
        val current = c.account.tasksById[task.id] ?: return@edit emptyList()
        val fields = Reminders.fields(current, value)
        if (fields.isEmpty()) emptyList() else c.actions.changeTask(task.id, fields)
    }

    /**
     * When for one or more tasks. With [keepOwnDaypart] (several tasks and
     * only a date chosen) each task keeps its own daypart, as in the web app.
     */
    fun setWhen(ids: List<String>, whenValue: JsonObject, daypart: String?, keepOwnDaypart: Boolean = false) = bulk(BulkKind.RESCHEDULED, ids.size) { c ->
        c.edits.moveTasks(ids, MoveTarget.ToWhen(whenValue, daypart, keepOwnDaypart))
    }

    fun move(ids: List<String>, target: MoveTarget) = bulk(BulkKind.MOVED, ids.size) { it.edits.moveTasks(ids, target) }

    fun setTags(id: String, tagIds: List<String>) =
        changeTask(id, jsonObjectOf("tagIds" to JsonArray(tagIds.distinct().map { JsonPrimitive(it) })))

    /** Adds the tag the user typed (made when new) to every task in [ids]. Returns its id. */
    fun addTag(ids: List<String>, typed: String): String? {
        var tagId: String? = null
        edit { c ->
            val choice = c.edits.tagFor(typed) ?: return@edit emptyList()
            tagId = choice.tagId
            listOfNotNull(choice.create) + ids.flatMap { id ->
                val task = c.account.tasksById[id] ?: return@flatMap emptyList()
                if (choice.tagId in task.tagIds) emptyList()
                else c.actions.changeTask(id, jsonObjectOf("tagIds" to JsonArray((task.tagIds + choice.tagId).map { JsonPrimitive(it) })))
            }
        }
        return tagId
    }

    /** Adds or removes an existing tag on every task in [ids]. */
    fun toggleTag(ids: List<String>, tagId: String, on: Boolean) = edit { c ->
        ids.flatMap { id ->
            val task = c.account.tasksById[id] ?: return@flatMap emptyList()
            val has = tagId in task.tagIds
            if (has == on) return@flatMap emptyList()
            val next = if (on) task.tagIds + tagId else task.tagIds - tagId
            c.actions.changeTask(id, jsonObjectOf("tagIds" to JsonArray(next.map { JsonPrimitive(it) })))
        }
    }

    fun setRepeat(id: String, rule: JsonObject) = edit { it.actions.setRepeat(id, rule) }

    fun stopRepeat(id: String) = edit { it.actions.stopRepeat(id) }

    // --- Order ---------------------------------------------------------------

    /**
     * Drops [moving] at [index] of [row]. In Today the row is sorted by
     * Today's own order and a drop into another daypart also gives the tasks
     * that daypart and today's date.
     */
    fun place(
        row: List<Task>,
        moving: List<String>,
        index: Int,
        field: Edits.OrderField,
        daypart: String? = null,
        today: Boolean = false,
        target: MoveTarget? = null,
    ) = bulk(BulkKind.MOVED, moving.size) { c ->
        val writes = mutableListOf<Write>()
        // From another group: the task takes on what the group means first.
        if (target != null) writes += c.edits.moveTasks(moving, target)
        if (today) {
            val whenToday = jsonObjectOf("kind" to JsonPrimitive("date"), "date" to JsonPrimitive(c.today))
            val toMove = moving.filter { id -> c.account.tasksById[id]?.let { it.daypart != daypart } == true }
            for (id in toMove) writes += c.actions.moveTask(id, MoveTarget.ToWhen(whenToday, daypart, keepDaypart = false))
        }
        writes + c.edits.placeTasks(row, moving, index, field)
    }

    // --- Checklist -------------------------------------------------------------

    fun addChecklistItem(taskId: String, title: String) = edit { it.edits.addChecklistItem(taskId, title) }

    /** Ticking an open item off is a toggle for the sound (a higher tone); unticking is not. */
    fun setChecklistDone(itemId: String, done: Boolean): List<Write> {
        var ticked = false
        val writes = edit { c ->
            ticked = done && c.account.checklist.any { it.id == itemId && !it.deleted && !it.done }
            c.edits.changeChecklistItem(itemId, jsonObjectOf("done" to JsonPrimitive(done)))
        }
        if (ticked) completed(writes)
        return writes
    }

    fun renameChecklistItem(itemId: String, title: String) =
        edit { it.edits.changeChecklistItem(itemId, jsonObjectOf("title" to JsonPrimitive(title))) }

    fun removeChecklistItem(itemId: String) = edit { it.edits.removeChecklistItem(itemId) }

    fun moveChecklistItem(itemId: String, index: Int) = edit { it.edits.moveChecklistItem(itemId, index) }

    // --- Projects, areas, headings, tags ---------------------------------------

    fun newProject(title: String, areaId: String?): String? = createdId(edit { listOf(it.edits.newProject(title, areaId)) }, EntityTypes.PROJECT)

    fun newArea(title: String): String? = createdId(edit { listOf(it.edits.newArea(title)) }, EntityTypes.AREA)

    fun newHeading(projectId: String, title: String): String? = createdId(edit { listOf(it.edits.newHeading(projectId, title)) }, EntityTypes.HEADING)

    fun change(entityType: String, id: String, vararg fields: Pair<String, JsonElement>) =
        edit { it.edits.change(entityType, id, jsonObjectOf(*fields)) }

    fun rename(entityType: String, id: String, title: String) = change(entityType, id, "title" to JsonPrimitive(title))

    fun toggleProject(id: String) = toggled { it.actions.toggleProject(id) }

    fun deleteProject(id: String) = edit { it.actions.deleteProject(id) }

    fun moveProject(id: String, areaId: String?) = edit { it.edits.moveProject(id, areaId) }

    fun deleteArea(id: String) = edit { it.actions.deleteArea(id) }

    fun deleteHeading(id: String) = edit { it.edits.deleteHeading(id) }

    fun deleteTag(id: String) = edit { it.edits.deleteTag(id) }

    /** A new tag at the top level (nothing when the name is empty or already a tag). */
    fun newTag(typed: String) = edit { c -> listOfNotNull(c.edits.tagFor(typed)?.create) }

    /** A project or area dropped in the menu on another project or area (keys `p:<id>`, `a:<id>`). */
    fun dropInMenu(dragged: String, over: String, below: Boolean) = edit { c ->
        val (kind, id) = dragged.split(':', limit = 2).let { it[0] to it[1] }
        val (overKind, overId) = over.split(':', limit = 2).let { it[0] to it[1] }
        when {
            kind == "p" && overKind == "p" -> c.edits.dropProjectOnProject(id, overId, below)
            kind == "p" && overKind == "a" -> c.edits.dropProjectOnArea(id, overId)
            kind == "a" && overKind == "a" -> c.edits.dropArea(id, overId, below)
            else -> emptyList()
        }
    }

    /** Puts a project, area or heading at [index] of its sorted row. */
    fun placeItem(entityType: String, id: String, row: List<Pair<String, String>>, index: Int) =
        edit { it.edits.placeItem(entityType, id, row, index) }
}

/** A task with no title, no notes and no checklist, not yet deleted: a new one left so is deleted (entities.md §6.3). */
internal fun isEmptyNewTask(id: String, account: app.dingen.core.Account): Boolean {
    val task = account.tasksById[id] ?: return false
    return !task.deleted && task.title.isBlank() && task.notes.isBlank() &&
        account.checklist.none { it.taskId == id && !it.deleted }
}
