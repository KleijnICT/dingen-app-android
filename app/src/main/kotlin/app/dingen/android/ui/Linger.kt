package app.dingen.android.ui

import app.dingen.core.Task

/**
 * How long a task whose checkbox was just clicked stays where it is, in
 * milliseconds. Within that time the checkbox puts it back, in place. The
 * same on every client (entities.md 11).
 */
const val CHECKED_LINGER_MS = 4000L

/** The lists while tasks linger (entities.md 11). Pure, so it is tested without a screen. */
object Linger {
    /**
     * [current] with the lingering items of [previous] (what the list showed
     * last) kept where they stood, as they are [now]; an item that is gone
     * for good ([now] gives null) is left out.
     *
     * A lingering item that is still in [current] stays where [current] has
     * it, unless [pin]: the Logbook orders by the time of completion, which
     * the click itself changes.
     */
    fun <T> keep(
        previous: List<T>,
        current: List<T>,
        lingering: Set<String>,
        pin: Boolean = false,
        id: (T) -> String,
        now: (T) -> T?,
    ): List<T> {
        if (lingering.isEmpty()) return current
        val present = current.mapTo(HashSet()) { id(it) }
        val held = previous.withIndex().filter { id(it.value) in lingering && (pin || id(it.value) !in present) }
        if (held.isEmpty()) return current
        val heldIds = held.mapTo(HashSet()) { id(it.value) }
        val result = current.filterTo(ArrayList()) { id(it) !in heldIds }
        for ((index, old) in held) now(old)?.let { result.add(index.coerceAtMost(result.size), it) }
        return result
    }

    /**
     * The day each task of the Logbook stands under: its own ([dayOf]),
     * but a lingering task keeps the day it stood under before the click
     * (from [previous], the result of the last call).
     */
    fun days(previous: Map<String, String>, tasks: List<Task>, lingering: Set<String>, dayOf: (Task) -> String): Map<String, String> =
        tasks.associate { task -> task.id to ((if (task.id in lingering) previous[task.id] else null) ?: dayOf(task)) }
}
