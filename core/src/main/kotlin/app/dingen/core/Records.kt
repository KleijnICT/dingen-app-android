package app.dingen.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A record in the replica (protocol.md 4.3): the field values and, per
 * field, the timestamp of the change that last set it. Both are open maps.
 */
data class Record(
    val entityType: String,
    val id: String,
    val data: JsonObject,
    val fieldTs: JsonObject,
) {
    fun toJson(): JsonObject = jsonObjectOf(
        "entityType" to JsonPrimitive(entityType),
        "id" to JsonPrimitive(id),
        "data" to data,
        "fieldTs" to fieldTs,
    )

    companion object {
        fun fromJson(json: JsonElement?): Record? {
            val obj = json.asObjectOrNull() ?: return null
            val type = obj.string("entityType") ?: return null
            val id = obj.string("id") ?: return null
            val data = obj.obj("data") ?: return null
            val fieldTs = obj.obj("fieldTs") ?: return null
            return Record(type, id, data, fieldTs)
        }
    }
}

/** A change: a set of field values for one entity with an HLC timestamp (protocol.md 4.1). */
data class Change(
    val id: String,
    val entityType: String,
    val entityId: String,
    val fields: JsonObject,
    val ts: String,
    val clientId: String,
) {
    fun toJson(): JsonObject = jsonObjectOf(
        "id" to JsonPrimitive(id),
        "entityType" to JsonPrimitive(entityType),
        "entityId" to JsonPrimitive(entityId),
        "fields" to fields,
        "ts" to JsonPrimitive(ts),
        "clientId" to JsonPrimitive(clientId),
    )

    companion object {
        fun fromJson(json: JsonElement?): Change? {
            val obj = json.asObjectOrNull() ?: return null
            return Change(
                id = obj.string("id") ?: return null,
                entityType = obj.string("entityType") ?: return null,
                entityId = obj.string("entityId") ?: return null,
                fields = obj.obj("fields") ?: return null,
                ts = obj.string("ts") ?: return null,
                clientId = obj.string("clientId") ?: "",
            )
        }
    }
}

object Changes {
    /**
     * Applies a change to a record, or to nothing when the entity is new:
     * per field, the value with the highest timestamp wins; on a tie the
     * value already there stays. `id` and `spaceId` are not entity fields.
     */
    fun apply(existing: Record?, change: Change): Record {
        val data = LinkedHashMap<String, JsonElement>(existing?.data ?: jsonObjectOf("id" to JsonPrimitive(change.entityId)))
        val fieldTs = LinkedHashMap<String, JsonElement>(existing?.fieldTs ?: emptyMap())
        for ((field, value) in change.fields) {
            if (field == "id" || field == "spaceId") continue
            val current = fieldTs[field].asStringOrNull()
            if (current == null || change.ts > current) {
                data[field] = value
                fieldTs[field] = JsonPrimitive(change.ts)
            }
        }
        return Record(change.entityType, change.entityId, JsonObject(data), JsonObject(fieldTs))
    }
}
