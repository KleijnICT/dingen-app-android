package app.dingen.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The schema of every entity type (entities.md): which fields exist, which
 * have a default, and what values the server accepts.
 */
object Entities {
    private typealias Check = (JsonElement) -> Boolean

    private class Field(val name: String, val check: Check, val default: JsonElement? = null) {
        val required: Boolean get() = default == null
    }

    private val INSTANT = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2}(\\.\\d+)?)?(Z|[+-]\\d{2}:\\d{2})$")
    private val TIME_OF_DAY = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
    private val MEMBER_ID = Regex("^(user|agent):.+$")

    private val string: Check = { it.asStringOrNull() != null }
    private val boolean: Check = { it.asBooleanOrNull() != null }
    private val id: Check = { e -> e.asStringOrNull()?.let { Ids.isUlid(it) } ?: false }
    private val instant: Check = { e -> e.asStringOrNull()?.let { INSTANT.matches(it) && parseInstantLenient(it) } ?: false }
    private val date: Check = { e -> e.asStringOrNull()?.let { Dates.isValid(it) } ?: false }
    private val timeOfDay: Check = { e -> e.asStringOrNull()?.let { TIME_OF_DAY.matches(it) } ?: false }
    private val order: Check = { e -> e.asStringOrNull()?.isNotEmpty() ?: false }
    private val status: Check = { it.asStringOrNull() in setOf("open", "completed", "canceled") }
    private val daypart: Check = { it.asStringOrNull() in setOf("morning", "afternoon", "evening") }
    private val memberId: Check = { e -> e.asStringOrNull()?.let { MEMBER_ID.matches(it) } ?: false }

    private fun nullable(check: Check): Check = { it is JsonNull || check(it) }

    private fun arrayOf(check: Check): Check = { e -> (e as? JsonArray)?.all(check) ?: false }

    private fun intIn(range: IntRange): Check = { e -> e.asLongOrNull()?.let { it >= range.first && it <= range.last } ?: false }

    /** An object with exactly these keys, each passing its check. */
    private fun strictObject(vararg fields: Pair<String, Check>): Check = { e ->
        val obj = e as? JsonObject
        obj != null && obj.keys.all { key -> fields.any { it.first == key } } &&
            fields.all { (key, check) -> obj[key]?.let(check) ?: false }
    }

    private val whenValue: Check = { e ->
        val obj = e as? JsonObject
        when (obj?.string("kind")) {
            "inbox", "anytime", "someday" -> obj.keys == setOf("kind")
            "date" -> obj.keys == setOf("kind", "date") && date(obj.getValue("date"))
            else -> false
        }
    }

    private val reminder: Check = strictObject("daysBefore" to intIn(0..365), "time" to timeOfDay)

    private val reviewEvery: Check = strictObject(
        "n" to intIn(1..999),
        "unit" to { it.asStringOrNull() in setOf("day", "week", "month", "year") },
    )

    private val repeat: Check = strictObject(
        "unit" to { it.asStringOrNull() in setOf("day", "week", "month", "year") },
        "every" to intIn(1..999),
        "basis" to { it.asStringOrNull() in setOf("schedule", "completion") },
        "weekdays" to arrayOf(intIn(0..6)),
        "start" to date,
        "until" to nullable(date),
        "deadlineDays" to nullable(intIn(0..3650)),
    )

    private val COMMON = listOf(
        Field("id", id),
        Field("createdAt", instant),
        Field("deleted", boolean),
    )

    private val SCHEMAS: Map<String, List<Field>> = mapOf(
        EntityTypes.AREA to COMMON + listOf(
            Field("title", string),
            Field("order", order),
            Field("icon", nullable(string), JsonNull),
            Field("color", nullable(string), JsonNull),
            Field("reviewedAt", nullable(instant), JsonNull),
            Field("reviewEvery", nullable(reviewEvery), JsonNull),
        ),
        EntityTypes.PROJECT to COMMON + listOf(
            Field("title", string),
            Field("notes", string),
            Field("areaId", nullable(id)),
            Field("status", status),
            Field("when", whenValue),
            Field("deadline", nullable(date)),
            Field("tagIds", arrayOf(id)),
            Field("order", order),
            Field("completedAt", nullable(instant)),
            Field("reviewedAt", nullable(instant), JsonNull),
            Field("reviewEvery", nullable(reviewEvery), JsonNull),
        ),
        EntityTypes.HEADING to COMMON + listOf(
            Field("projectId", id),
            Field("title", string),
            Field("order", order),
        ),
        EntityTypes.TASK to COMMON + listOf(
            Field("title", string),
            Field("notes", string),
            Field("status", status),
            Field("projectId", nullable(id)),
            Field("headingId", nullable(id)),
            Field("areaId", nullable(id)),
            Field("when", whenValue),
            Field("daypart", nullable(daypart), JsonNull),
            Field("duration", nullable(intIn(1..1440)), JsonNull),
            Field("reminder", nullable(reminder), JsonNull),
            Field("deadline", nullable(date)),
            Field("tagIds", arrayOf(id)),
            Field("repeat", nullable(repeat)),
            Field("templateId", nullable(id), JsonNull),
            Field("order", order),
            Field("todayOrder", nullable(order), JsonNull),
            Field("completedAt", nullable(instant)),
            Field("assigneeId", nullable(memberId), JsonNull),
        ),
        EntityTypes.CHECKLIST_ITEM to COMMON + listOf(
            Field("taskId", id),
            Field("title", string),
            Field("done", boolean),
            Field("order", order),
        ),
        EntityTypes.TAG to COMMON + listOf(
            Field("title", string),
            Field("parentId", nullable(id)),
            Field("order", order),
        ),
    )

    /** Retired task fields from protocol 2: ignored when read, never written. */
    val RETIRED_TASK_FIELDS: Set<String> = setOf("evening", "time")

    private fun parseInstantLenient(text: String): Boolean {
        // Seconds are optional in the pattern; java.time accepts that form too.
        return try {
            java.time.OffsetDateTime.parse(text)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun knownFields(entityType: String): Set<String> =
        SCHEMAS[entityType]?.mapTo(LinkedHashSet()) { it.name } ?: emptySet()

    /** The data with every absent default field filled in. Unknown fields are kept. */
    fun withDefaults(entityType: String, data: JsonObject): JsonObject {
        val schema = SCHEMAS[entityType] ?: return data
        val missing = schema.filter { it.default != null && !data.containsKey(it.name) }
        if (missing.isEmpty()) return data
        val map = LinkedHashMap<String, JsonElement>(data)
        for (field in missing) map[field.name] = field.default!!
        return JsonObject(map)
    }

    /** Does the data carry every required field of its type? Values are not checked. */
    fun isComplete(entityType: String, data: JsonObject): Boolean {
        val schema = SCHEMAS[entityType] ?: return false
        return schema.all { !it.required || data.containsKey(it.name) }
    }

    /**
     * Checks data against the schema of its type. With [strict] an unknown
     * field fails, as it does on the server; without it unknown fields pass.
     */
    fun isValid(entityType: String, data: JsonObject, strict: Boolean): Boolean {
        val schema = SCHEMAS[entityType] ?: return false
        for (field in schema) {
            val value = data[field.name]
            if (value == null) {
                if (field.required) return false
            } else if (!field.check(value)) {
                return false
            }
        }
        if (strict && data.keys.any { key -> schema.none { it.name == key } }) return false
        return true
    }

    /**
     * Reads entity data: the entity with defaults filled in, or null when it
     * is not a valid entity of this type. Fields this client does not know
     * are kept.
     */
    fun parse(entityType: String, data: JsonObject): JsonObject? {
        if (!isValid(entityType, data, strict = false)) return null
        return withDefaults(entityType, data)
    }

    /**
     * Would the server accept this change (protocol.md 4.2)? [existing] is the
     * stored entity data, or null for a create, which must then form a
     * complete entity. Unknown fields are refused.
     */
    fun validateChange(entityType: String, entityId: String, fields: JsonObject, existing: JsonObject?): Boolean {
        if (!EntityTypes.isKnown(entityType)) return false
        val merged = LinkedHashMap<String, JsonElement>()
        if (existing != null) {
            for ((key, value) in existing) {
                if (entityType == EntityTypes.TASK && key in RETIRED_TASK_FIELDS) continue
                merged[key] = value
            }
        }
        merged["id"] = JsonPrimitive(entityId)
        for ((key, value) in fields) {
            when (key) {
                "id" -> if (value.asStringOrNull() != entityId) return false
                // Not an entity field: it names the space (protocol.md 4.2).
                "spaceId" -> if (value.asStringOrNull().isNullOrEmpty()) return false
                else -> merged[key] = value
            }
        }
        return isValid(entityType, JsonObject(merged), strict = true)
    }

    /**
     * A new entity with the defaults of Dingen: a new task is in the Inbox,
     * a new project is Anytime. [fields] override the defaults.
     */
    fun new(entityType: String, now: String, fields: JsonObject, id: String = Ids.ulid()): JsonObject {
        val map = LinkedHashMap<String, JsonElement>()
        map["id"] = JsonPrimitive(id)
        map["createdAt"] = JsonPrimitive(now)
        map["deleted"] = JsonPrimitive(false)
        val empty = JsonPrimitive("")
        val first = JsonPrimitive("a0")
        when (entityType) {
            EntityTypes.TASK -> {
                map["notes"] = empty
                map["status"] = JsonPrimitive("open")
                map["projectId"] = JsonNull
                map["headingId"] = JsonNull
                map["areaId"] = JsonNull
                map["when"] = jsonObjectOf("kind" to JsonPrimitive("inbox"))
                map["daypart"] = JsonNull
                map["duration"] = JsonNull
                map["reminder"] = JsonNull
                map["deadline"] = JsonNull
                map["tagIds"] = JsonArray(emptyList())
                map["repeat"] = JsonNull
                map["templateId"] = JsonNull
                map["order"] = first
                map["todayOrder"] = JsonNull
                map["completedAt"] = JsonNull
                map["assigneeId"] = JsonNull
            }
            EntityTypes.PROJECT -> {
                map["notes"] = empty
                map["areaId"] = JsonNull
                map["status"] = JsonPrimitive("open")
                map["when"] = jsonObjectOf("kind" to JsonPrimitive("anytime"))
                map["deadline"] = JsonNull
                map["tagIds"] = JsonArray(emptyList())
                map["order"] = first
                map["completedAt"] = JsonNull
                map["reviewedAt"] = JsonNull
                map["reviewEvery"] = JsonNull
            }
            EntityTypes.AREA -> {
                map["order"] = first
                map["icon"] = JsonNull
                map["color"] = JsonNull
                map["reviewedAt"] = JsonNull
                map["reviewEvery"] = JsonNull
            }
            EntityTypes.HEADING -> map["order"] = first
            EntityTypes.CHECKLIST_ITEM -> {
                map["done"] = JsonPrimitive(false)
                map["order"] = first
            }
            EntityTypes.TAG -> {
                map["parentId"] = JsonNull
                map["order"] = first
            }
            else -> throw IllegalArgumentException("unknown entity type: $entityType")
        }
        for ((key, value) in fields) {
            if (key == "id") continue
            map[key] = if (entityType == EntityTypes.TAG && key == "title") {
                value.asStringOrNull()?.let { JsonPrimitive(Tags.normalize(it)) } ?: value
            } else {
                value
            }
        }
        return JsonObject(map)
    }
}
