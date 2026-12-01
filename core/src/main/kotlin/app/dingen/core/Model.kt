package app.dingen.core

import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.OffsetDateTime

/** The six entity types of protocol 4. Names are case-sensitive. */
object EntityTypes {
    const val AREA = "area"
    const val PROJECT = "project"
    const val HEADING = "heading"
    const val TASK = "task"
    const val CHECKLIST_ITEM = "checklistItem"
    const val TAG = "tag"

    val ALL: Set<String> = linkedSetOf(AREA, PROJECT, HEADING, TASK, CHECKLIST_ITEM, TAG)

    fun isKnown(type: String): Boolean = type in ALL
}

enum class Status {
    OPEN, COMPLETED, CANCELED;

    companion object {
        fun of(value: String?): Status = when (value) {
            "completed" -> COMPLETED
            "canceled" -> CANCELED
            // An unknown status (a newer server) reads as open, so the item stays visible.
            else -> OPEN
        }
    }
}

/** `when`: where an item sits in time. */
sealed interface When {
    data object Inbox : When
    data object Anytime : When
    data object Someday : When
    data class OnDate(val date: String) : When

    companion object {
        fun of(obj: JsonObject?, fallback: When): When = when (obj?.string("kind")) {
            "inbox" -> Inbox
            "anytime" -> Anytime
            "someday" -> Someday
            "date" -> obj.string("date")?.takeIf { Dates.isValid(it) }?.let { OnDate(it) } ?: fallback
            else -> fallback
        }
    }
}

data class Reminder(val daysBefore: Int, val time: String)

/**
 * Read-only views over entity data. The data stays an open JSON object;
 * these classes only read the fields this client understands, and read an
 * absent field as its default (entities.md section 1).
 */
sealed class Entity(val data: JsonObject) {
    val id: String get() = data.string("id") ?: ""
    val deleted: Boolean get() = data.boolean("deleted") ?: false
    val createdAt: String? get() = data.string("createdAt")

    override fun equals(other: Any?): Boolean = other is Entity && other::class == this::class && other.data == data
    override fun hashCode(): Int = data.hashCode()
    override fun toString(): String = "${this::class.simpleName}($data)"
}

class Area(data: JsonObject) : Entity(data) {
    val title: String get() = data.string("title") ?: ""
    val order: String get() = data.string("order") ?: ""
    val icon: String? get() = data.string("icon")
    val color: String? get() = data.string("color")
    val reviewedAt: String? get() = data.string("reviewedAt")
    val reviewEvery: ReviewEvery? get() = ReviewEvery.of(data.obj("reviewEvery"))
}

/** How often an area or project comes up for review; null means every week. */
data class ReviewEvery(val n: Int, val unit: String) {
    companion object {
        fun of(obj: JsonObject?): ReviewEvery? {
            val n = obj?.get("n").asIntOrNull()?.takeIf { it >= 1 } ?: return null
            val unit = obj?.string("unit")?.takeIf { it in setOf("day", "week", "month", "year") } ?: return null
            return ReviewEvery(n, unit)
        }
    }
}

class Project(data: JsonObject) : Entity(data) {
    val title: String get() = data.string("title") ?: ""
    val notes: String get() = data.string("notes") ?: ""
    val areaId: String? get() = data.string("areaId")
    val status: Status get() = Status.of(data.string("status"))
    val whenValue: When get() = When.of(data.obj("when"), When.Anytime)
    val whenDate: String? get() = (whenValue as? When.OnDate)?.date
    val deadline: String? get() = data.string("deadline")?.takeIf { Dates.isValid(it) }
    val tagIds: List<String> get() = data.array("tagIds")?.mapNotNull { it.asStringOrNull() } ?: emptyList()
    val order: String get() = data.string("order") ?: ""
    val completedAt: String? get() = data.string("completedAt")
    val reviewedAt: String? get() = data.string("reviewedAt")
    val reviewEvery: ReviewEvery? get() = ReviewEvery.of(data.obj("reviewEvery"))
}

class Heading(data: JsonObject) : Entity(data) {
    val projectId: String get() = data.string("projectId") ?: ""
    val title: String get() = data.string("title") ?: ""
    val order: String get() = data.string("order") ?: ""
}

class Task(data: JsonObject) : Entity(data) {
    val title: String get() = data.string("title") ?: ""
    val notes: String get() = data.string("notes") ?: ""
    val status: Status get() = Status.of(data.string("status"))
    val projectId: String? get() = data.string("projectId")
    val headingId: String? get() = data.string("headingId")
    val areaId: String? get() = data.string("areaId")
    val whenValue: When get() = When.of(data.obj("when"), When.Inbox)
    val whenDate: String? get() = (whenValue as? When.OnDate)?.date
    /** The daypart as it reads: `evening` or none (entities.md 6.1). */
    val daypart: String? get() = Dayparts.eveningOnly(data.string("daypart"))
    val duration: Int? get() = data["duration"].asIntOrNull()
    val reminder: Reminder? get() {
        val obj = data.obj("reminder") ?: return null
        val days = obj["daysBefore"].asIntOrNull() ?: return null
        val time = obj.string("time") ?: return null
        return Reminder(days, time)
    }
    val deadline: String? get() = data.string("deadline")?.takeIf { Dates.isValid(it) }
    val tagIds: List<String> get() = data.array("tagIds")?.mapNotNull { it.asStringOrNull() } ?: emptyList()
    val repeat: RepeatRule? get() = RepeatRule.fromJson(data["repeat"])

    /** A task with a repeat rule is a template: hidden, in no list. */
    val isTemplate: Boolean get() = !data["repeat"].isNullish()
    val templateId: String? get() = data.string("templateId")
    val order: String get() = data.string("order") ?: ""
    val todayOrder: String? get() = data.string("todayOrder")
    val completedAt: String? get() = data.string("completedAt")
    val assigneeId: String? get() = data.string("assigneeId")

    /** The key that places the task in Today: its own, or `order`. */
    val todayKey: String get() = todayOrder ?: order
}

class ChecklistItem(data: JsonObject) : Entity(data) {
    val taskId: String get() = data.string("taskId") ?: ""
    val title: String get() = data.string("title") ?: ""
    val done: Boolean get() = data.boolean("done") ?: false
    val order: String get() = data.string("order") ?: ""
}

class Tag(data: JsonObject) : Entity(data) {
    val title: String get() = data.string("title") ?: ""
    val parentId: String? get() = data.string("parentId")
    val order: String get() = data.string("order") ?: ""
}

/** Everything the user can see, as the views and actions need it. Deleted entities are included. */
data class Account(
    val areas: List<Area> = emptyList(),
    val projects: List<Project> = emptyList(),
    val headings: List<Heading> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
    val tags: List<Tag> = emptyList(),
) {
    val projectsById: Map<String, Project> by lazy { projects.associateBy { it.id } }
    val tasksById: Map<String, Task> by lazy { tasks.associateBy { it.id } }
    val areasById: Map<String, Area> by lazy { areas.associateBy { it.id } }
    val headingsById: Map<String, Heading> by lazy { headings.associateBy { it.id } }
    val tagsById: Map<String, Tag> by lazy { tags.associateBy { it.id } }
}

/** Instants are ISO 8601 with `Z` or an offset; null when the text is not one. */
internal fun parseInstant(text: String?): Instant? {
    if (text == null) return null
    return try {
        OffsetDateTime.parse(text).toInstant()
    } catch (_: Exception) {
        null
    }
}
