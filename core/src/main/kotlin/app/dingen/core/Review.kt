package app.dingen.core

import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * The weekly review (conformance/review.json): when an area or project is
 * due, the queue in menu order, what to select after marking one
 * reviewed, how long ago a review was, and the open tasks of an entry.
 */
object Review {
    enum class Kind(val key: String) { AREA("area"), PROJECT("project") }

    data class Entry(val kind: Kind, val id: String, val nextReviewOn: String)

    data class Age(val n: Long, val unit: String)

    /** The calendar date of an instant on the device's clock ([zone]). */
    fun dateOf(instant: String?, zone: ZoneId = ZoneId.systemDefault()): String? =
        try {
            instant?.let { OffsetDateTime.parse(it).atZoneSameInstant(zone).toLocalDate().toString() }
        } catch (_: Exception) {
            null
        }

    /** From this date the item is due: the review date plus the frequency (every week by default), or [today] when never reviewed. */
    fun nextReviewOn(reviewedAt: String?, every: ReviewEvery?, today: String, zone: ZoneId = ZoneId.systemDefault()): String {
        val reviewed = dateOf(reviewedAt, zone) ?: return today
        val n = (every?.n ?: 1).toLong()
        return when (every?.unit ?: "week") {
            "day" -> Dates.addDays(reviewed, n)
            "month" -> Dates.addMonths(reviewed, n)
            "year" -> Dates.addYears(reviewed, n)
            else -> Dates.addDays(reviewed, 7 * n)
        }
    }

    fun nextReviewOn(area: Area, today: String, zone: ZoneId = ZoneId.systemDefault()) = nextReviewOn(area.reviewedAt, area.reviewEvery, today, zone)

    fun nextReviewOn(project: Project, today: String, zone: ZoneId = ZoneId.systemDefault()) = nextReviewOn(project.reviewedAt, project.reviewEvery, today, zone)

    fun isDue(area: Area, today: String, zone: ZoneId = ZoneId.systemDefault()): Boolean = !area.deleted && nextReviewOn(area, today, zone) <= today

    fun isDue(project: Project, today: String, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        !project.deleted && project.status == Status.OPEN && nextReviewOn(project, today, zone) <= today

    /** The due items in menu order: projects without an area, then each area followed by its projects. */
    fun queue(areas: List<Area>, projects: List<Project>, today: String, zone: ZoneId = ZoneId.systemDefault()): List<Entry> {
        val result = mutableListOf<Entry>()
        val live = projects.filter { !it.deleted }
        fun addProjects(areaId: String?) {
            for (p in OrderKeys.sorted(live.filter { it.areaId == areaId }, { it.order }, { it.id })) {
                if (isDue(p, today, zone)) result += Entry(Kind.PROJECT, p.id, nextReviewOn(p, today, zone))
            }
        }
        addProjects(null)
        for (area in OrderKeys.sorted(areas.filter { !it.deleted }, { it.order }, { it.id })) {
            if (isDue(area, today, zone)) result += Entry(Kind.AREA, area.id, nextReviewOn(area, today, zone))
            addProjects(area.id)
        }
        return result
    }

    /** What to select after [id] is marked reviewed: the next one, else the one before; the first when [id] is not in the queue. */
    fun selectAfter(queue: List<String>, id: String): String? {
        val at = queue.indexOf(id)
        if (at < 0) return queue.firstOrNull()
        return queue.getOrNull(at + 1) ?: queue.getOrNull(at - 1)
    }

    /** How long ago, in the largest whole unit; null when never reviewed. */
    fun age(reviewedAt: String?, today: String, zone: ZoneId = ZoneId.systemDefault()): Age? {
        val date = dateOf(reviewedAt, zone) ?: return null
        val days = maxOf(0L, Dates.daysBetween(date, today))
        return when {
            days < 7 -> Age(days, "day")
            days < 30 -> Age(days / 7, "week")
            days < 365 -> Age(days / 30, "month")
            else -> Age(days / 365, "year")
        }
    }

    /** Open tasks (not deleted, not templates) of a project, or of an area without a project. */
    fun openCount(kind: Kind, id: String, tasks: List<Task>): Int =
        tasks.count { t ->
            !t.deleted && !t.isTemplate && t.status == Status.OPEN &&
                if (kind == Kind.PROJECT) t.projectId == id else t.areaId == id && t.projectId == null
        }
}
