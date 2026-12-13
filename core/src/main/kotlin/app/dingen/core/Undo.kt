package app.dingen.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Undoing an action on a selection (entities.md §11, "What Undo puts back").
 * The writes of one edit were all made from [Account] as it was before it, so
 * what each written field held then is in that account. Undo writes those
 * values back, on every entity the edit wrote (the selected tasks, the
 * template of a series, renumbered neighbours), and deletes every entity it
 * created (the next instance of a repeating task). Undo writes nothing else.
 */
object Undo {
    fun inverse(before: Account, writes: List<Write>): List<Write> {
        val created = linkedSetOf<Pair<String, String>>()
        val fields = linkedMapOf<Pair<String, String>, LinkedHashSet<String>>()
        for (w in writes) {
            when (w) {
                is Write.Create -> if (before.entity(w.entityType, w.id) == null) created += w.entityType to w.id
                is Write.Update -> fields.getOrPut(w.entityType to w.entityId) { linkedSetOf() } += w.fields.keys
            }
        }
        val out = mutableListOf<Write>()
        for ((type, id) in created) {
            out += Write.Update(type, id, jsonObjectOf("deleted" to JsonPrimitive(true)))
        }
        for ((key, names) in fields) {
            if (key in created) continue
            val data = before.entity(key.first, key.second)?.data ?: continue
            // A field the record did not have is left alone, as in the web app.
            val back = names.filter { it in data }.associateWith { data.getValue(it) }
            if (back.isNotEmpty()) out += Write.Update(key.first, key.second, JsonObject(back))
        }
        return out
    }
}

/** The entity of [type] with [id], deleted ones included. */
fun Account.entity(type: String, id: String): Entity? = when (type) {
    EntityTypes.TASK -> tasksById[id]
    EntityTypes.PROJECT -> projectsById[id]
    EntityTypes.AREA -> areasById[id]
    EntityTypes.HEADING -> headingsById[id]
    EntityTypes.TAG -> tagsById[id]
    EntityTypes.CHECKLIST_ITEM -> checklist.firstOrNull { it.id == id }
    else -> null
}
