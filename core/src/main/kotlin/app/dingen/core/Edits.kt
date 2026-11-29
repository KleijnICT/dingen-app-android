package app.dingen.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The writes for what [Actions] does not cover: creating entities, placing
 * tasks in a row, moving several tasks at once, and the small edits of
 * projects, areas, headings, tags and checklist items.
 *
 * The spec says which space a new entity goes to (protocol.md 6.3) but not
 * where it lands in the order nor which fields it starts with. The rules
 * here follow the web app, the reference client; SPEC-GAPS.md lists them.
 */
class Edits(
    private val account: Account,
    private val today: String,
    private val now: String,
    private val newId: () -> String = { Ids.ulid() },
) {
    private val actions = Actions(account, today, now, newId)

    private fun create(type: String, fields: JsonObject, id: String = newId()): Write.Create =
        Write.Create(type, Entities.new(type, now, fields, id))

    private fun update(type: String, id: String, vararg fields: Pair<String, JsonElement>): Write =
        Write.Update(type, id, jsonObjectOf(*fields))

    private fun tagArray(tagIds: List<String>): JsonArray = JsonArray(tagIds.map { JsonPrimitive(it) })

    private val liveTasks: List<Task> get() = account.tasks.filter { !it.deleted && !it.isTemplate }

    // --- Creating ----------------------------------------------------------

    /** A new task in the Inbox, after the last task there. */
    fun newInboxTask(title: String, tagIds: List<String> = emptyList()): Write.Create {
        val last = liveTasks
            .filter { it.status == Status.OPEN && it.projectId == null && it.areaId == null }
            .maxOfOrNull { it.order }
        return create(
            EntityTypes.TASK,
            jsonObjectOf(
                "title" to JsonPrimitive(title),
                "when" to jsonObjectOf("kind" to JsonPrimitive("inbox")),
                "tagIds" to tagArray(tagIds),
                "order" to JsonPrimitive(OrderKeys.after(last)),
            ),
        )
    }

    /**
     * A new task in a project (under [headingId], or without a heading) or
     * an area. It is Anytime, so it counts as processed, and goes after the
     * last open task in the same place.
     */
    fun newListTask(
        title: String,
        projectId: String?,
        areaId: String?,
        headingId: String? = null,
        tagIds: List<String> = emptyList(),
    ): Write.Create {
        require(projectId != null || areaId != null) { "a list task needs a project or an area" }
        val last = liveTasks
            .filter { it.status == Status.OPEN }
            .filter {
                if (projectId != null) it.projectId == projectId && it.headingId == headingId
                else it.projectId == null && it.areaId == areaId
            }
            .maxOfOrNull { it.order }
        return create(
            EntityTypes.TASK,
            jsonObjectOf(
                "title" to JsonPrimitive(title),
                "projectId" to jsonString(projectId),
                "headingId" to jsonString(if (projectId != null) headingId else null),
                "areaId" to jsonString(if (projectId == null) areaId else null),
                "when" to jsonObjectOf("kind" to JsonPrimitive("anytime")),
                "tagIds" to tagArray(tagIds),
                "order" to JsonPrimitive(OrderKeys.after(last)),
            ),
        )
    }

    /** A new project in [areaId] (or without an area), after the last open project there. */
    fun newProject(title: String, areaId: String?): Write.Create {
        val last = account.projects
            .filter { !it.deleted && it.status == Status.OPEN && it.areaId == areaId }
            .maxOfOrNull { it.order }
        return create(
            EntityTypes.PROJECT,
            jsonObjectOf(
                "title" to JsonPrimitive(title),
                "areaId" to jsonString(areaId),
                "order" to JsonPrimitive(OrderKeys.after(last)),
            ),
        )
    }

    /** A new area after the last one. */
    fun newArea(title: String): Write.Create {
        val last = account.areas.filter { !it.deleted }.maxOfOrNull { it.order }
        return create(EntityTypes.AREA, jsonObjectOf("title" to JsonPrimitive(title), "order" to JsonPrimitive(OrderKeys.after(last))))
    }

    /** A new heading at the end of a project. */
    fun newHeading(projectId: String, title: String): Write.Create {
        val last = account.headings.filter { !it.deleted && it.projectId == projectId }.maxOfOrNull { it.order }
        return create(
            EntityTypes.HEADING,
            jsonObjectOf(
                "title" to JsonPrimitive(title),
                "projectId" to JsonPrimitive(projectId),
                "order" to JsonPrimitive(OrderKeys.after(last)),
            ),
        )
    }

    /** The tag for what the user typed: an existing one with the same title, or a new one. Null for an empty title. */
    fun tagFor(typed: String): TagChoice? {
        val title = Tags.normalize(typed)
        if (title.isEmpty()) return null
        account.tags.firstOrNull { !it.deleted && Tags.same(it.title, title) }?.let { return TagChoice(it.id, null) }
        // After the last tag, deleted ones included, as the web app does.
        val last = account.tags.maxOfOrNull { it.order }
        val write = create(EntityTypes.TAG, jsonObjectOf("title" to JsonPrimitive(title), "order" to JsonPrimitive(OrderKeys.after(last))))
        return TagChoice(write.id, write)
    }

    /** A tag to use, and the write that creates it when it is new. */
    data class TagChoice(val tagId: String, val create: Write.Create?)

    // --- Checklist ---------------------------------------------------------

    private fun checklistOf(taskId: String): List<ChecklistItem> =
        OrderKeys.sorted(account.checklist.filter { !it.deleted && it.taskId == taskId }, { it.order }, { it.id })

    /** The writes for a new checklist item at the end, mirrored to the template of an open instance. */
    fun addChecklistItem(taskId: String, title: String): List<Write> {
        val items = checklistOf(taskId)
        val write = create(
            EntityTypes.CHECKLIST_ITEM,
            jsonObjectOf(
                "title" to JsonPrimitive(title),
                "taskId" to JsonPrimitive(taskId),
                "order" to JsonPrimitive(OrderKeys.after(items.maxOfOrNull { it.order })),
            ),
        )
        return listOf(write) + actions.changeChecklist(taskId, items + ChecklistItem(write.entity))
    }

    /** Changed fields of a checklist item (title, done), mirrored to the template where the title changes. */
    fun changeChecklistItem(itemId: String, fields: JsonObject): List<Write> {
        val item = account.checklist.firstOrNull { it.id == itemId && !it.deleted } ?: return emptyList()
        val write = Write.Update(EntityTypes.CHECKLIST_ITEM, itemId, fields)
        val changed = ChecklistItem(JsonObject(item.data + fields))
        val items = checklistOf(item.taskId).map { if (it.id == itemId) changed else it }
        return listOf(write) + actions.changeChecklist(item.taskId, items)
    }

    fun removeChecklistItem(itemId: String): List<Write> {
        val item = account.checklist.firstOrNull { it.id == itemId && !it.deleted } ?: return emptyList()
        val items = checklistOf(item.taskId).filter { it.id != itemId }
        return listOf(update(EntityTypes.CHECKLIST_ITEM, itemId, "deleted" to JsonPrimitive(true))) +
            actions.changeChecklist(item.taskId, items)
    }

    /** Moves a checklist item to [index] among the others. */
    fun moveChecklistItem(itemId: String, index: Int): List<Write> {
        val item = account.checklist.firstOrNull { it.id == itemId && !it.deleted } ?: return emptyList()
        val others = checklistOf(item.taskId).filter { it.id != itemId }
        val placement = OrderKeys.place(others.map { OrderKeys.Sibling(it.id, it.order) }, index, 1)
        val writes = mutableListOf<Write>()
        for ((id, order) in placement.renumber) writes += update(EntityTypes.CHECKLIST_ITEM, id, "order" to JsonPrimitive(order))
        writes += update(EntityTypes.CHECKLIST_ITEM, itemId, "order" to JsonPrimitive(placement.orders[0]))
        val renumbered = others.map { o -> placement.renumber[o.id]?.let { ChecklistItem(o.data.with("order" to JsonPrimitive(it))) } ?: o }
        val moved = ChecklistItem(item.data.with("order" to JsonPrimitive(placement.orders[0])))
        return writes + actions.changeChecklist(item.taskId, renumbered + moved)
    }

    // --- Order -------------------------------------------------------------

    /** Which key orders a row: `order`, or Today's own `todayOrder`. */
    enum class OrderField(val key: String) { ORDER("order"), TODAY("todayOrder") }

    private fun keyOf(task: Task, field: OrderField): String = if (field == OrderField.TODAY) task.todayKey else task.order

    /**
     * Puts [moving] (top to bottom) at [index] of [row], a sorted row of
     * tasks that may still contain the moving ones. Only the order changes;
     * a neighbour gets a new key only when no key fits (protocol.md 5.3).
     */
    fun placeTasks(row: List<Task>, moving: List<String>, index: Int, field: OrderField): List<Write> {
        val movingSet = moving.toSet()
        val stay = row.filter { it.id !in movingSet }
        // The index counts the rows above the drop place, moving ones included.
        val at = row.take(index.coerceIn(0, row.size)).count { it.id !in movingSet }
        val placement = OrderKeys.place(stay.map { OrderKeys.Sibling(it.id, keyOf(it, field)) }, at, moving.size)
        val writes = mutableListOf<Write>()
        for ((id, key) in placement.renumber) writes += update(EntityTypes.TASK, id, field.key to JsonPrimitive(key))
        moving.forEachIndexed { i, id -> writes += update(EntityTypes.TASK, id, field.key to JsonPrimitive(placement.orders[i])) }
        return writes
    }

    /** Puts a project, area or heading at [index] of its sorted [row] (which may contain it). */
    fun placeItem(entityType: String, id: String, row: List<Pair<String, String>>, index: Int): List<Write> {
        val stay = row.filter { it.first != id }
        val at = row.take(index.coerceIn(0, row.size)).count { it.first != id }
        val placement = OrderKeys.place(stay.map { OrderKeys.Sibling(it.first, it.second) }, at, 1)
        val writes = mutableListOf<Write>()
        for ((other, key) in placement.renumber) writes += update(entityType, other, "order" to JsonPrimitive(key))
        writes += update(entityType, id, "order" to JsonPrimitive(placement.orders[0]))
        return writes
    }

    /**
     * Moves several tasks to the same place, in the order given. Each task
     * that gets an `order` lands after the one before it, so they keep their
     * order among themselves (the web app's `batchFields`).
     */
    fun moveTasks(taskIds: List<String>, target: MoveTarget): List<Write> {
        var last: String? = null
        val writes = mutableListOf<Write>()
        for (id in taskIds) {
            for (write in actions.moveTask(id, target)) {
                if (write is Write.Update && write.entityId == id) {
                    val order = write.fields.string("order")
                    if (order != null) {
                        val fixed = if (last != null && order <= last!!) OrderKeys.after(last) else order
                        last = fixed
                        writes += Write.Update(write.entityType, id, write.fields.with("order" to JsonPrimitive(fixed)))
                        continue
                    }
                }
                writes += write
            }
        }
        return writes
    }

    // --- Small edits -------------------------------------------------------

    /** Changed fields of a project, area, heading or tag. */
    fun change(entityType: String, id: String, fields: JsonObject): List<Write> =
        if (fields.isEmpty()) emptyList() else listOf(Write.Update(entityType, id, fields))

    /** Moves a project to [areaId] (or out of every area), at the end there. */
    fun moveProject(projectId: String, areaId: String?): List<Write> {
        val project = account.projectsById[projectId] ?: return emptyList()
        if (project.areaId == areaId) return emptyList()
        val last = account.projects
            .filter { !it.deleted && it.status == Status.OPEN && it.areaId == areaId && it.id != projectId }
            .maxOfOrNull { it.order }
        return listOf(update(EntityTypes.PROJECT, projectId, "areaId" to jsonString(areaId), "order" to JsonPrimitive(OrderKeys.after(last))))
    }

    private fun openProjectsOf(areaId: String?): List<Project> =
        OrderKeys.sorted(account.projects.filter { !it.deleted && it.status == Status.OPEN && it.areaId == areaId }, { it.order }, { it.id })

    /** A project dropped on another in the menu: it takes that place, in that project's area. */
    fun dropProjectOnProject(projectId: String, overId: String, below: Boolean): List<Write> {
        val over = account.projectsById[overId] ?: return emptyList()
        if (projectId == overId) return emptyList()
        val siblings = openProjectsOf(over.areaId).filter { it.id != projectId }
        val index = siblings.indexOfFirst { it.id == overId }
        if (index < 0) return emptyList()
        val placement = OrderKeys.place(siblings.map { OrderKeys.Sibling(it.id, it.order) }, if (below) index + 1 else index, 1)
        val writes = mutableListOf<Write>()
        for ((id, key) in placement.renumber) writes += update(EntityTypes.PROJECT, id, "order" to JsonPrimitive(key))
        writes += update(EntityTypes.PROJECT, projectId, "areaId" to jsonString(over.areaId), "order" to JsonPrimitive(placement.orders[0]))
        return writes
    }

    /** A project dropped on an area in the menu: into that area, at the end. */
    fun dropProjectOnArea(projectId: String, areaId: String): List<Write> = moveProject(projectId, areaId)

    /** An area dropped on another in the menu: it takes that place among the areas. */
    fun dropArea(areaId: String, overId: String, below: Boolean): List<Write> {
        if (areaId == overId) return emptyList()
        val siblings = OrderKeys.sorted(account.areas.filter { !it.deleted && it.id != areaId }, { it.order }, { it.id })
        val index = siblings.indexOfFirst { it.id == overId }
        if (index < 0) return emptyList()
        val placement = OrderKeys.place(siblings.map { OrderKeys.Sibling(it.id, it.order) }, if (below) index + 1 else index, 1)
        val writes = mutableListOf<Write>()
        for ((id, key) in placement.renumber) writes += update(EntityTypes.AREA, id, "order" to JsonPrimitive(key))
        writes += update(EntityTypes.AREA, areaId, "order" to JsonPrimitive(placement.orders[0]))
        return writes
    }

    /** Deletes a heading; its tasks stay in the project without a heading. */
    fun deleteHeading(headingId: String): List<Write> {
        val writes = mutableListOf<Write>()
        for (task in account.tasks) {
            if (!task.deleted && task.headingId == headingId) writes += update(EntityTypes.TASK, task.id, "headingId" to JsonNull)
        }
        writes += update(EntityTypes.HEADING, headingId, "deleted" to JsonPrimitive(true))
        return writes
    }

    /** Deletes a tag; tasks and projects lose it, and its children move to the top level. */
    fun deleteTag(tagId: String): List<Write> {
        if (account.tagsById[tagId] == null) return emptyList()
        val writes = mutableListOf<Write>()
        for (task in account.tasks) {
            if (!task.deleted && tagId in task.tagIds) {
                writes += update(EntityTypes.TASK, task.id, "tagIds" to tagArray(task.tagIds.filter { it != tagId }))
            }
        }
        for (project in account.projects) {
            if (!project.deleted && tagId in project.tagIds) {
                writes += update(EntityTypes.PROJECT, project.id, "tagIds" to tagArray(project.tagIds.filter { it != tagId }))
            }
        }
        for (child in account.tags) {
            if (!child.deleted && child.parentId == tagId) writes += update(EntityTypes.TAG, child.id, "parentId" to JsonNull)
        }
        writes += update(EntityTypes.TAG, tagId, "deleted" to JsonPrimitive(true))
        return writes
    }
}
