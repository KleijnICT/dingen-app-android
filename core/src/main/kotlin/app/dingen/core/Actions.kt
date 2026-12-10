package app.dingen.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One write of an action. Each write becomes one change in the sync log. */
sealed interface Write {
    val entityType: String

    /** A new entity, complete. */
    data class Create(override val entityType: String, val entity: JsonObject) : Write {
        val id: String get() = entity.string("id") ?: ""
    }

    /** Changed fields of an existing entity. */
    data class Update(override val entityType: String, val entityId: String, val fields: JsonObject) : Write
}

/** Where a task is moved to. */
sealed interface MoveTarget {
    /** To a list. A null [daypart] with [keepDaypart] means: keep the task's own. */
    data class ToWhen(val whenValue: JsonObject, val daypart: String?, val keepDaypart: Boolean) : MoveTarget
    data class ToProject(val projectId: String, val headingId: String?) : MoveTarget
    data class ToArea(val areaId: String) : MoveTarget
    data object None : MoveTarget
}

/**
 * What a client writes when the user does something. Every client must
 * write the same changes; conformance/actions.json pins them.
 *
 * [today] is the user's calendar date, [now] the instant for `createdAt` and
 * `completedAt`. Nothing here reads the system clock.
 */
class Actions(
    private val account: Account,
    private val today: String,
    private val now: String,
    private val newId: () -> String = { Ids.ulid() },
    /**
     * The `fieldTs` of a record in the replica (protocol.md 4.3), by entity
     * type and id; null when it is not known. Only reopening an instance
     * reads it (entities.md 9.2).
     */
    private val fieldTs: (entityType: String, id: String) -> JsonObject? = { _, _ -> null },
) {
    private fun str(value: String?): JsonElement = jsonString(value)

    private fun whenDate(date: String): JsonObject =
        jsonObjectOf("kind" to JsonPrimitive("date"), "date" to JsonPrimitive(date))

    private val anytime: JsonObject = jsonObjectOf("kind" to JsonPrimitive("anytime"))

    private fun update(type: String, id: String, vararg fields: Pair<String, JsonElement>): Write =
        Write.Update(type, id, jsonObjectOf(*fields))

    /** The live template of an instance, or null when the task is not one or its template is gone. */
    private fun templateOf(task: Task): Task? {
        val template = task.templateId?.let { account.tasksById[it] } ?: return null
        return template.takeIf { !it.deleted && it.repeat != null }
    }

    private fun liveChecklist(taskId: String): List<ChecklistItem> =
        OrderKeys.sorted(account.checklist.filter { !it.deleted && it.taskId == taskId }, { it.order }, { it.id })

    /**
     * The highest order among the tasks that share a container: the same
     * project and heading, the same area, or neither. Templates and deleted
     * tasks do not count, and neither do the tasks in [except].
     */
    private fun lastSiblingOrder(projectId: String?, headingId: String?, areaId: String?, except: Set<String>): String? =
        account.tasks
            .filter { !it.deleted && !it.isTemplate && it.id !in except }
            .filter {
                if (projectId != null) it.projectId == projectId && it.headingId == headingId
                else it.projectId == null && it.areaId == areaId
            }
            .maxOfOrNull { it.order }

    /** The next instance of [template], created when [instance] is completed, deleted or converted. */
    private fun nextInstance(template: Task, instance: Task): List<Write> {
        val rule = template.repeat ?: return emptyList()
        // While another instance is open, nothing is created (entities.md
        // 9.1). The new instance and its checklist items get [now] as their
        // `createdAt`, the very string written as `completedAt`: reopening
        // finds the next instance by it (9.2).
        if (account.tasks.any { it.templateId == template.id && it.id != instance.id && it.status == Status.OPEN && !it.deleted }) {
            return emptyList()
        }
        // Completion counts from today; a schedule from the instance's own
        // date. An instance without a date counts from today as well.
        val after = if (rule.basis == RepeatRule.Basis.COMPLETION) today else instance.whenDate ?: today
        val date = Repeat.next(rule, after, today) ?: return emptyList()
        val id = newId()
        val order = OrderKeys.after(
            lastSiblingOrder(template.projectId, template.headingId, template.areaId, setOf(instance.id)),
        )
        val t = template.data
        val task = Entities.new(
            EntityTypes.TASK,
            now,
            jsonObjectOf(
                "notes" to JsonPrimitive(template.notes),
                "projectId" to str(template.projectId),
                "headingId" to str(template.headingId),
                "areaId" to str(template.areaId),
                "when" to whenDate(date),
                "daypart" to str(Dayparts.eveningOnly(t.string("daypart"))),
                "duration" to (t["duration"] ?: JsonNull),
                "reminder" to (t["reminder"] ?: JsonNull),
                "deadline" to str(rule.deadlineDays?.let { Dates.addDays(date, it.toLong()) }),
                "tagIds" to (t["tagIds"] ?: JsonArray(emptyList())),
                "templateId" to JsonPrimitive(template.id),
                "order" to JsonPrimitive(order),
                "assigneeId" to (t["assigneeId"] ?: JsonNull),
                "title" to JsonPrimitive(template.title),
            ),
            id,
        )
        return listOf(Write.Create(EntityTypes.TASK, task)) + copyChecklist(template.id, id)
    }

    /** Fresh, unticked copies of the checklist of [fromTaskId] for [toTaskId], in the same order. */
    private fun copyChecklist(fromTaskId: String, toTaskId: String): List<Write> =
        liveChecklist(fromTaskId).map { item ->
            Write.Create(
                EntityTypes.CHECKLIST_ITEM,
                Entities.new(
                    EntityTypes.CHECKLIST_ITEM,
                    now,
                    jsonObjectOf(
                        "order" to JsonPrimitive(item.order),
                        "title" to JsonPrimitive(item.title),
                        "taskId" to JsonPrimitive(toTaskId),
                    ),
                    newId(),
                ),
            )
        }

    /**
     * Complete an open task, or reopen a completed or canceled one.
     * Completing an instance creates the next one; reopening it takes that
     * one back when it is untouched (entities.md 9.1 and 9.2).
     */
    fun toggleTask(taskId: String): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        if (task.status != Status.OPEN) {
            val writes = mutableListOf(update(EntityTypes.TASK, taskId, "status" to JsonPrimitive("open"), "completedAt" to JsonNull))
            nextMadeBy(task)?.takeIf(::untouched)?.let { writes += update(EntityTypes.TASK, it.id, "deleted" to JsonPrimitive(true)) }
            return writes
        }
        return close(task, "completed")
    }

    /** Cancel an open task. Canceling an instance creates the next one, as completing does. */
    fun cancelTask(taskId: String): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        if (task.status != Status.OPEN) return emptyList()
        return close(task, "canceled")
    }

    private fun close(task: Task, status: String): List<Write> {
        val writes = mutableListOf(
            update(EntityTypes.TASK, task.id, "status" to JsonPrimitive(status), "completedAt" to JsonPrimitive(now)),
        )
        templateOf(task)?.let { writes += nextInstance(it, task) }
        return writes
    }

    /**
     * The next instance that the completion of [reopened] made: the instance
     * of the same template whose `createdAt` is the `completedAt` of
     * [reopened], compared as strings (entities.md 9.2).
     */
    private fun nextMadeBy(reopened: Task): Task? {
        val templateId = reopened.templateId ?: return null
        val completedAt = reopened.completedAt ?: return null
        return account.tasks.firstOrNull {
            it.templateId == templateId && !it.isTemplate && it.id != reopened.id && it.createdAt == completedAt
        }
    }

    /** All entries of a record's `fieldTs` are one timestamp: nothing was written since the change that created it. */
    private fun writtenOnce(entityType: String, id: String): Boolean {
        val stamps = fieldTs(entityType, id)?.values ?: return false
        return stamps.isNotEmpty() && stamps.all { it == stamps.first() }
    }

    /** Open, not deleted, never written since it was created, and so is its checklist (entities.md 9.2). */
    private fun untouched(next: Task): Boolean =
        next.status == Status.OPEN && !next.deleted && writtenOnce(EntityTypes.TASK, next.id) &&
            account.checklist.filter { it.taskId == next.id }.all {
                it.createdAt == next.createdAt && writtenOnce(EntityTypes.CHECKLIST_ITEM, it.id)
            }

    /** Delete a task. Deleting an open instance skips that occurrence. */
    fun deleteTask(taskId: String): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        val writes = mutableListOf(update(EntityTypes.TASK, taskId, "deleted" to JsonPrimitive(true)))
        if (task.status == Status.OPEN) templateOf(task)?.let { writes += nextInstance(it, task) }
        return writes
    }

    /** [toggleTask] for several tasks in one go (entities.md 9.3). */
    fun toggleTasks(taskIds: List<String>): List<Write> = each(taskIds) { toggleTask(it) }

    /** [cancelTask] for several tasks in one go (entities.md 9.3). */
    fun cancelTasks(taskIds: List<String>): List<Write> = each(taskIds) { cancelTask(it) }

    /** [deleteTask] for several tasks in one go (entities.md 9.3). */
    fun deleteTasks(taskIds: List<String>): List<Write> = each(taskIds) { deleteTask(it) }

    /**
     * One action for several tasks (entities.md 9.3): one after another in
     * the order given, each against the account as the ones before left it,
     * with the same [now]. A task listed twice is taken once; one that an
     * earlier step deleted is left out; a record an earlier step wrote is
     * no longer untouched.
     */
    private fun each(taskIds: List<String>, step: Actions.(String) -> List<Write>): List<Write> {
        val all = ArrayList<Write>()
        val written = HashSet<Pair<String, String>>()
        val deleted = HashSet<String>()
        var current = account
        for (id in taskIds.distinct()) {
            if (id in deleted) continue
            val stamps = { type: String, entityId: String -> if ((type to entityId) in written) null else fieldTs(type, entityId) }
            val writes = Actions(current, today, now, newId, stamps).step(id)
            for (write in writes) {
                when (write) {
                    is Write.Create -> written += write.entityType to write.id
                    is Write.Update -> {
                        written += write.entityType to write.entityId
                        if (write.entityType == EntityTypes.TASK && write.fields["deleted"] == JsonPrimitive(true)) deleted += write.entityId
                    }
                }
            }
            all += writes
            current = current.after(writes)
        }
        return all
    }

    /** Any edit of task fields. Content fields of an open instance are mirrored to its template. */
    fun changeTask(taskId: String, fields: JsonObject): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        if (fields.isEmpty()) return emptyList()
        // Morning and afternoon are not written any more: they read as none.
        val fields = if (fields.string("daypart").let { it != null && Dayparts.eveningOnly(it) == null }) {
            JsonObject(fields + ("daypart" to JsonNull))
        } else {
            fields
        }
        val own = LinkedHashMap<String, JsonElement>(fields)
        val newWhen = fields["when"].asObjectOrNull()
        if (newWhen != null && newWhen.string("kind") != "date") {
            // Without a date a task has no daypart and no reminder.
            if (!task.data["daypart"].isNullish() || !fields["daypart"].isNullish()) own["daypart"] = JsonNull
            if (!task.data["reminder"].isNullish() || !fields["reminder"].isNullish()) own["reminder"] = JsonNull
        }
        val writes = mutableListOf<Write>(Write.Update(EntityTypes.TASK, taskId, JsonObject(own)))
        if (task.status == Status.OPEN) {
            templateOf(task)?.let { template ->
                val mirrored = mirroredFields(fields)
                if (mirrored.isNotEmpty()) writes += Write.Update(EntityTypes.TASK, template.id, JsonObject(mirrored))
            }
        }
        return writes
    }

    /**
     * Move a task to a list, a project, an area, or out of every container.
     * An open instance of a repeating task takes its template along: the
     * place fields and the daypart go to the template too, so the whole
     * series moves (entities.md 9); its `when` and `order` stay. To the
     * Inbox, Anytime or Someday the instance loses its daypart and reminder
     * but the template keeps them ([mirroredFields]). A completed or
     * canceled instance never touches the template.
     */
    fun moveTask(taskId: String, target: MoveTarget): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        val writes = moveOwn(task, target)
        if (task.status != Status.OPEN) return writes
        val template = templateOf(task) ?: return writes
        val own = writes.firstOrNull { it is Write.Update && it.entityId == taskId } as Write.Update? ?: return writes
        val mirrored = mirroredFields(own.fields)
        return if (mirrored.isEmpty()) writes else writes + Write.Update(EntityTypes.TASK, template.id, JsonObject(mirrored))
    }

    /**
     * The fields of a change to an open instance that its template gets too.
     * A `when` without a date clears the instance's daypart and reminder
     * (there is no day for them), but the series keeps its own: later
     * instances that do get a date start with them (entities.md 9).
     */
    private fun mirroredFields(fields: JsonObject): JsonObject {
        val newWhen = fields["when"]
        val keepsSchedule = newWhen is JsonObject && newWhen.string("kind") != "date"
        return JsonObject(fields.filterKeys { it in MIRRORED_FIELDS && !(keepsSchedule && (it == "daypart" || it == "reminder")) })
    }

    private fun moveOwn(task: Task, target: MoveTarget): List<Write> {
        val taskId = task.id
        val except = setOf(taskId)
        return when (target) {
            is MoveTarget.ToProject -> {
                if (task.projectId == target.projectId && task.headingId == target.headingId) return emptyList()
                val order = OrderKeys.after(lastSiblingOrder(target.projectId, target.headingId, null, except))
                val fields = linkedMapOf<String, JsonElement>(
                    "projectId" to JsonPrimitive(target.projectId),
                    "headingId" to str(target.headingId),
                    "areaId" to JsonNull,
                    "order" to JsonPrimitive(order),
                )
                // A task in a container is not in the Inbox.
                if (task.whenValue == When.Inbox) fields["when"] = anytime
                listOf(Write.Update(EntityTypes.TASK, taskId, JsonObject(fields)))
            }
            is MoveTarget.ToArea -> {
                if (task.projectId == null && task.areaId == target.areaId) return emptyList()
                val order = OrderKeys.after(lastSiblingOrder(null, null, target.areaId, except))
                val fields = linkedMapOf<String, JsonElement>(
                    "areaId" to JsonPrimitive(target.areaId),
                    "projectId" to JsonNull,
                    "headingId" to JsonNull,
                    "order" to JsonPrimitive(order),
                )
                if (task.whenValue == When.Inbox) fields["when"] = anytime
                listOf(Write.Update(EntityTypes.TASK, taskId, JsonObject(fields)))
            }
            is MoveTarget.None -> {
                if (task.projectId == null && task.areaId == null && task.headingId == null) return emptyList()
                listOf(update(EntityTypes.TASK, taskId, "projectId" to JsonNull, "areaId" to JsonNull, "headingId" to JsonNull))
            }
            is MoveTarget.ToWhen -> {
                val isDate = target.whenValue.string("kind") == "date"
                val daypart: String? = when {
                    !isDate -> null
                    target.keepDaypart -> task.daypart
                    else -> Dayparts.eveningOnly(target.daypart)
                }
                if (jsonEquals(task.data["when"], target.whenValue) && daypart == task.daypart) return emptyList()
                val fields = linkedMapOf<String, JsonElement>(
                    "when" to target.whenValue,
                    "daypart" to str(daypart),
                )
                if (target.whenValue.string("kind") == "inbox" &&
                    (task.projectId != null || task.areaId != null || task.headingId != null)
                ) {
                    // Back to the Inbox: the task leaves its container too.
                    fields["projectId"] = JsonNull
                    fields["areaId"] = JsonNull
                    fields["headingId"] = JsonNull
                }
                if (!isDate && !task.data["reminder"].isNullish()) fields["reminder"] = JsonNull
                listOf(Write.Update(EntityTypes.TASK, taskId, JsonObject(fields)))
            }
        }
    }

    /** Give a task a repeat rule, or change the rule of an instance. */
    fun setRepeat(taskId: String, ruleJson: JsonObject): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        val rule = RepeatRule.fromJson(ruleJson) ?: return emptyList()
        // A rule that has already ended still puts the task on its start date.
        val date = Repeat.first(rule, today) ?: rule.start
        val own = arrayOf(
            "when" to whenDate(date),
            "deadline" to str(rule.deadlineDays?.let { Dates.addDays(date, it.toLong()) }),
        )
        val template = templateOf(task)
        if (template != null) {
            return listOf(
                update(EntityTypes.TASK, template.id, "repeat" to ruleJson),
                update(EntityTypes.TASK, taskId, *own),
            )
        }
        val templateId = newId()
        val t = task.data
        val templateTask = Entities.new(
            EntityTypes.TASK,
            now,
            jsonObjectOf(
                "notes" to JsonPrimitive(task.notes),
                "projectId" to str(task.projectId),
                "headingId" to str(task.headingId),
                "areaId" to str(task.areaId),
                "when" to anytime,
                "daypart" to str(Dayparts.eveningOnly(t.string("daypart"))),
                "duration" to (t["duration"] ?: JsonNull),
                "reminder" to (t["reminder"] ?: JsonNull),
                "tagIds" to (t["tagIds"] ?: JsonArray(emptyList())),
                "repeat" to ruleJson,
                "order" to JsonPrimitive(task.order),
                "assigneeId" to (t["assigneeId"] ?: JsonNull),
                "title" to JsonPrimitive(task.title),
            ),
            templateId,
        )
        return listOf<Write>(Write.Create(EntityTypes.TASK, templateTask)) +
            copyChecklist(taskId, templateId) +
            update(EntityTypes.TASK, taskId, "templateId" to JsonPrimitive(templateId), *own)
    }

    /** End the repetition; the instance stays as a plain task. */
    fun stopRepeat(taskId: String): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        if (task.templateId == null) return emptyList()
        val writes = mutableListOf<Write>()
        templateOf(task)?.let { writes += update(EntityTypes.TASK, it.id, "deleted" to JsonPrimitive(true)) }
        writes += update(EntityTypes.TASK, taskId, "templateId" to JsonNull)
        return writes
    }

    /** A copy right below the task, in its list and in Today. */
    fun duplicateTask(taskId: String): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        val others = account.tasks.filter { !it.deleted && it.id != taskId }
        val nextOrder = others.map { it.order }.filter { it > task.order }.minOrNull()
        val todayOrder = task.todayOrder?.let { own ->
            val next = others.map { it.todayKey }.filter { it > own }.minOrNull()
            keyBetween(own, next)
        }
        val id = newId()
        val t = task.data
        val copy = Entities.new(
            EntityTypes.TASK,
            now,
            jsonObjectOf(
                "notes" to JsonPrimitive(task.notes),
                "projectId" to str(task.projectId),
                "headingId" to str(task.headingId),
                "areaId" to str(task.areaId),
                "when" to (t["when"] ?: jsonObjectOf("kind" to JsonPrimitive("inbox"))),
                "daypart" to str(Dayparts.eveningOnly(t.string("daypart"))),
                "duration" to (t["duration"] ?: JsonNull),
                "reminder" to (t["reminder"] ?: JsonNull),
                "deadline" to (t["deadline"] ?: JsonNull),
                "tagIds" to (t["tagIds"] ?: JsonArray(emptyList())),
                "order" to JsonPrimitive(keyBetween(task.order, nextOrder)),
                "todayOrder" to str(todayOrder),
                "title" to JsonPrimitive(task.title),
            ),
            id,
        )
        return listOf<Write>(Write.Create(EntityTypes.TASK, copy)) + copyChecklist(taskId, id)
    }

    private fun keyBetween(a: String, b: String?): String =
        try {
            OrderKeys.between(a, b)
        } catch (_: OrderKeys.InvalidKeyException) {
            // A key from older data that is no fractional index: a longer
            // string with the same prefix sorts right after it.
            a + "V"
        }

    /** The task becomes a project; its checklist items become tasks. */
    fun convertTaskToProject(taskId: String): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        val areaId = task.areaId ?: task.projectId?.let { account.projectsById[it] }?.areaId
        val lastProject = account.projects.filter { !it.deleted && it.areaId == areaId }.maxOfOrNull { it.order }
        val projectId = newId()
        val t = task.data
        val project = Entities.new(
            EntityTypes.PROJECT,
            now,
            jsonObjectOf(
                "notes" to JsonPrimitive(task.notes),
                "areaId" to str(areaId),
                // Clients do not put a project in the Inbox.
                "when" to (if (task.whenValue == When.Inbox) anytime else t["when"] ?: anytime),
                "deadline" to (t["deadline"] ?: JsonNull),
                "tagIds" to (t["tagIds"] ?: JsonArray(emptyList())),
                "order" to JsonPrimitive(OrderKeys.after(lastProject)),
                "title" to JsonPrimitive(task.title),
            ),
            projectId,
        )
        val writes = mutableListOf<Write>(Write.Create(EntityTypes.PROJECT, project))
        for (item in liveChecklist(taskId)) {
            writes += Write.Create(
                EntityTypes.TASK,
                Entities.new(
                    EntityTypes.TASK,
                    now,
                    jsonObjectOf(
                        "status" to JsonPrimitive(if (item.done) "completed" else "open"),
                        "projectId" to JsonPrimitive(projectId),
                        "when" to anytime,
                        "order" to JsonPrimitive(item.order),
                        "completedAt" to (if (item.done) JsonPrimitive(now) else JsonNull),
                        "title" to JsonPrimitive(item.title),
                    ),
                    newId(),
                ),
            )
        }
        writes += deleteTask(taskId)
        return writes
    }

    /**
     * The checklist of the task is now [items]: what to write to the
     * checklist of its template. The writes to the task's own items are the
     * caller's.
     */
    fun changeChecklist(taskId: String, items: List<ChecklistItem>): List<Write> {
        val task = account.tasksById[taskId] ?: return emptyList()
        if (task.status != Status.OPEN) return emptyList()
        val template = templateOf(task) ?: return emptyList()
        fun lines(list: List<ChecklistItem>) = list.map { Repeat.ChecklistLine(it.id, it.title, it.order) }
        val instanceItems = OrderKeys.sorted(items.filter { !it.deleted }, { it.order }, { it.id })
        val mirror = Repeat.checklistMirror(lines(liveChecklist(template.id)), lines(instanceItems))
        val writes = mutableListOf<Write>()
        for ((id, fields) in mirror.update) writes += Write.Update(EntityTypes.CHECKLIST_ITEM, id, fields)
        for ((title, order) in mirror.create) {
            writes += Write.Create(
                EntityTypes.CHECKLIST_ITEM,
                Entities.new(
                    EntityTypes.CHECKLIST_ITEM,
                    now,
                    jsonObjectOf(
                        "order" to JsonPrimitive(order),
                        "title" to JsonPrimitive(title),
                        "taskId" to JsonPrimitive(template.id),
                    ),
                    newId(),
                ),
            )
        }
        for (id in mirror.remove) writes += update(EntityTypes.CHECKLIST_ITEM, id, "deleted" to JsonPrimitive(true))
        return writes
    }

    /** Complete or reopen a project. Its tasks are not touched. */
    fun toggleProject(projectId: String): List<Write> {
        val project = account.projectsById[projectId] ?: return emptyList()
        return if (project.status == Status.OPEN) {
            listOf(update(EntityTypes.PROJECT, projectId, "status" to JsonPrimitive("completed"), "completedAt" to JsonPrimitive(now)))
        } else {
            listOf(update(EntityTypes.PROJECT, projectId, "status" to JsonPrimitive("open"), "completedAt" to JsonNull))
        }
    }

    /** Delete a project with its headings and tasks. */
    fun deleteProject(projectId: String): List<Write> {
        val deleted = "deleted" to JsonPrimitive(true)
        val writes = mutableListOf<Write>()
        for (task in account.tasks) if (!task.deleted && task.projectId == projectId) writes += update(EntityTypes.TASK, task.id, deleted)
        for (heading in account.headings) if (!heading.deleted && heading.projectId == projectId) writes += update(EntityTypes.HEADING, heading.id, deleted)
        writes += update(EntityTypes.PROJECT, projectId, deleted)
        return writes
    }

    /** Delete an area with its projects and tasks. */
    fun deleteArea(areaId: String): List<Write> {
        val deleted = "deleted" to JsonPrimitive(true)
        val writes = mutableListOf<Write>()
        for (project in account.projects) if (!project.deleted && project.areaId == areaId) writes += deleteProject(project.id)
        for (task in account.tasks) {
            if (!task.deleted && task.areaId == areaId && task.projectId == null) writes += update(EntityTypes.TASK, task.id, deleted)
        }
        writes += update(EntityTypes.AREA, areaId, deleted)
        return writes
    }

    companion object {
        /** The fields an open instance shares with its template. */
        val MIRRORED_FIELDS: Set<String> = setOf("title", "notes", "tagIds", "projectId", "headingId", "areaId", "daypart", "duration", "reminder")
    }
}

/** The account as [writes] leave it: the entities in place, new ones at the end. */
internal fun Account.after(writes: List<Write>): Account {
    if (writes.isEmpty()) return this
    fun <T : Entity> merge(list: List<T>, type: String, make: (JsonObject) -> T): List<T> {
        val mine = writes.filter { it.entityType == type }
        if (mine.isEmpty()) return list
        val fields = HashMap<String, MutableMap<String, JsonElement>>()
        val created = ArrayList<T>()
        for (write in mine) {
            when (write) {
                is Write.Create -> created += make(write.entity)
                is Write.Update -> fields.getOrPut(write.entityId) { LinkedHashMap() }.putAll(write.fields)
            }
        }
        return (list + created).map { entity -> fields[entity.id]?.let { make(JsonObject(entity.data + it)) } ?: entity }
    }
    return copy(
        areas = merge(areas, EntityTypes.AREA, ::Area),
        projects = merge(projects, EntityTypes.PROJECT, ::Project),
        headings = merge(headings, EntityTypes.HEADING, ::Heading),
        tasks = merge(tasks, EntityTypes.TASK, ::Task),
        checklist = merge(checklist, EntityTypes.CHECKLIST_ITEM, ::ChecklistItem),
        tags = merge(tags, EntityTypes.TAG, ::Tag),
    )
}
