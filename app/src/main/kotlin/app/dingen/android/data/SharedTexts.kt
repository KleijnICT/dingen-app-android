package app.dingen.android.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * Text shared from another app, waiting to become an Inbox task
 * (standalone.md §8). It is kept on the device until a profile takes it:
 * on a fresh install the first screen shows first, and the app may close
 * before the user has chosen. [first] is the oldest waiting text, as
 * (subject, text); the screen of a profile takes it with [taken].
 */
class SharedTexts(context: Context) {
    private val prefs = context.getSharedPreferences("shared-texts", Context.MODE_PRIVATE)
    private val waiting = ArrayDeque(load())
    private val _first = MutableStateFlow(waiting.firstOrNull())
    val first: StateFlow<Pair<String, String>?> = _first.asStateFlow()

    @Synchronized
    fun add(subject: String, text: String) {
        waiting.addLast(subject to text)
        save()
    }

    /** The text [item] became a task (or opened one); the next one, if any, follows. */
    @Synchronized
    fun taken(item: Pair<String, String>) {
        if (waiting.firstOrNull() == item) waiting.removeFirst()
        save()
    }

    private fun save() {
        val json = JsonArray(waiting.map { JsonArray(listOf(JsonPrimitive(it.first), JsonPrimitive(it.second))) })
        prefs.edit().putString(KEY, json.toString()).commit()
        _first.value = waiting.firstOrNull()
    }

    private fun load(): List<Pair<String, String>> = runCatching {
        val json = app.dingen.core.parseJsonOrNull(prefs.getString(KEY, null) ?: return emptyList()) as? JsonArray ?: return emptyList()
        json.map { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.content }
    }.getOrDefault(emptyList())

    private companion object {
        const val KEY = "waiting"
    }
}
