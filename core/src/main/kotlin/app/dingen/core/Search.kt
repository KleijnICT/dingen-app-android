package app.dingen.core

import java.text.Normalizer
import java.util.Locale

/**
 * Search over the replica: areas, open projects and open tasks (repeat templates included, as the
 * conformance set has it) whose title
 * (or a task's notes) holds every word of the query, ignoring case and
 * accents. Areas and projects first, then tasks that match on the title,
 * then tasks that match only with their notes. Not in the spec; the rules
 * of the web app's `search.ts` (SPEC-GAPS.md).
 */
object Search {
    sealed interface Hit {
        data class OfArea(val area: Area) : Hit
        data class OfProject(val project: Project) : Hit
        data class OfTask(val task: Task) : Hit
    }

    private val MARKS = Regex("\\p{M}+")

    fun fold(text: String): String = MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase(Locale.ROOT)

    fun search(account: Account, query: String, limit: Int = 30): List<Hit> {
        val words = fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        fun has(text: String): Boolean {
            val folded = fold(text)
            return words.all { folded.contains(it) }
        }
        val first = ArrayList<Hit>()
        val second = ArrayList<Hit>()
        val third = ArrayList<Hit>()
        for (area in account.areas) if (!area.deleted && has(area.title)) first += Hit.OfArea(area)
        for (project in account.projects) {
            if (!project.deleted && project.status == Status.OPEN && has(project.title)) first += Hit.OfProject(project)
        }
        for (task in account.tasks) {
            // conformance/search.json counts a repeat template as an open task too.
            if (task.deleted || task.status != Status.OPEN) continue
            when {
                has(task.title) -> second += Hit.OfTask(task)
                has(task.title + " " + task.notes) -> third += Hit.OfTask(task)
            }
        }
        return (first + second + third).take(limit)
    }
}
