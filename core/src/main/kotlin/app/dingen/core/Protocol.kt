package app.dingen.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Constants and small rules of the sync protocol (protocol.md). */
object Protocol {
    const val VERSION = 4
    const val HEADER = "x-dingen-protocol"
    const val MAX_PUSH_CHANGES = 1000
    const val SESSION_COOKIE = "dingen_session"

    private val DIGITS = Regex("^\\d+$")

    /** The protocol number the server reads from the header; 0 when it names none. */
    fun requestProtocol(header: String?): Int {
        if (header == null || !DIGITS.matches(header)) return 0
        return header.toIntOrNull() ?: 0
    }
}

/** A cursor: per space the highest `seq` applied (protocol.md 6.5). Values are only compared and stored. */
typealias Cursor = Map<String, Long>

object Cursors {
    /** The cursor with the highest `seq` per space. */
    fun merge(base: Cursor, update: Cursor?): Cursor {
        if (update == null) return base
        val result = LinkedHashMap(base)
        for ((space, seq) in update) {
            val current = result[space]
            if (current == null || seq > current) result[space] = seq
        }
        return result
    }

    /** Parses a cursor as the server accepts it; null when it is not valid. */
    fun parse(raw: String): Cursor? = fromJson(parseJsonOrNull(raw))

    fun fromJson(json: JsonElement?): Cursor? {
        val obj = json as? JsonObject ?: return null
        val result = LinkedHashMap<String, Long>()
        for ((space, value) in obj) {
            if (space.isEmpty() || space.length > 64) return null
            val primitive = value as? JsonPrimitive ?: return null
            if (primitive.isString) return null
            val seq = primitive.content.toLongOrNull() ?: return null
            if (seq < 0) return null
            result[space] = seq
        }
        return result
    }

    fun toJson(cursor: Cursor): JsonObject = JsonObject(cursor.mapValues { JsonPrimitive(it.value) })
}
