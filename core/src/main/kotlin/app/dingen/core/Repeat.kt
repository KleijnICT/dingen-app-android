package app.dingen.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A repeat rule (entities.md section 9). */
data class RepeatRule(
    val unit: Unit,
    val every: Int,
    val basis: Basis,
    val weekdays: List<Int>,
    val start: String,
    val until: String?,
    val deadlineDays: Int?,
) {
    enum class Unit { DAY, WEEK, MONTH, YEAR }

    enum class Basis { SCHEDULE, COMPLETION }

    companion object {
        /** Reads a rule from entity data; null when it is absent or not a rule this client understands. */
        fun fromJson(json: kotlinx.serialization.json.JsonElement?): RepeatRule? {
            val obj = json.asObjectOrNull() ?: return null
            val unit = when (obj.string("unit")) {
                "day" -> Unit.DAY
                "week" -> Unit.WEEK
                "month" -> Unit.MONTH
                "year" -> Unit.YEAR
                else -> return null
            }
            val basis = when (obj.string("basis")) {
                "schedule" -> Basis.SCHEDULE
                "completion" -> Basis.COMPLETION
                else -> return null
            }
            val every = obj["every"].asIntOrNull()?.takeIf { it >= 1 } ?: return null
            val start = obj.string("start")?.takeIf { Dates.isValid(it) } ?: return null
            val weekdays = obj.array("weekdays")?.mapNotNull { it.asIntOrNull()?.takeIf { d -> d in 0..6 } } ?: emptyList()
            val until = obj.string("until")?.takeIf { Dates.isValid(it) }
            return RepeatRule(unit, every, basis, weekdays, start, until, obj["deadlineDays"].asIntOrNull())
        }
    }
}

/** Dates of a repeat rule; pinned by conformance/repeat.json. */
object Repeat {
    /** Is [date] in the schedule of [rule]? Only meaningful for rules with basis schedule. */
    fun matches(rule: RepeatRule, date: String): Boolean {
        if (!Dates.isValid(date)) return false
        if (date < rule.start) return false
        if (rule.until != null && date > rule.until) return false
        return when (rule.unit) {
            RepeatRule.Unit.DAY -> Dates.daysBetween(rule.start, date) % rule.every == 0L
            RepeatRule.Unit.WEEK -> {
                val weekdays = rule.weekdays.ifEmpty { listOf(Dates.weekday(rule.start)) }
                if (Dates.weekday(date) !in weekdays) return false
                // "Every n weeks" counts weeks from the Monday of the week of the start.
                val weeks = Dates.daysBetween(Dates.mondayOf(rule.start), Dates.mondayOf(date)) / 7
                weeks % rule.every == 0L
            }
            RepeatRule.Unit.MONTH -> {
                val months = Dates.monthsBetween(rule.start, date)
                months % rule.every == 0L && date == Dates.addMonths(rule.start, months)
            }
            RepeatRule.Unit.YEAR -> {
                val months = Dates.monthsBetween(rule.start, date)
                months % (12L * rule.every) == 0L && date == Dates.addMonths(rule.start, months)
            }
        }
    }

    /** The date one interval after [date]. Months and years take the day of the month of the start. */
    fun addInterval(rule: RepeatRule, date: String): String = when (rule.unit) {
        RepeatRule.Unit.DAY -> Dates.addDays(date, rule.every.toLong())
        RepeatRule.Unit.WEEK -> Dates.addDays(date, 7L * rule.every)
        RepeatRule.Unit.MONTH -> Dates.addMonths(date, rule.every.toLong(), Dates.dayOfMonth(rule.start))
        RepeatRule.Unit.YEAR -> Dates.addYears(date, rule.every.toLong(), Dates.dayOfMonth(rule.start))
    }

    /**
     * Basis schedule: the first date in the schedule after [after] that is
     * not before [notBefore]. Basis completion: one interval after [after]
     * ([notBefore] is not used). Null when the rule has ended.
     */
    fun next(rule: RepeatRule, after: String, notBefore: String): String? {
        if (rule.basis == RepeatRule.Basis.COMPLETION) {
            val date = addInterval(rule, after)
            return date.takeIf { rule.until == null || it <= rule.until }
        }
        val from = maxOf(Dates.addDays(after, 1), notBefore, rule.start)
        return firstScheduledOnOrAfter(rule, from)
    }

    /** The date of the first instance of a new rule, or null when there is none. */
    fun first(rule: RepeatRule, today: String): String? {
        if (rule.basis == RepeatRule.Basis.COMPLETION) {
            val date = maxOf(rule.start, today)
            return date.takeIf { rule.until == null || it <= rule.until }
        }
        // A start date that is in the schedule is the first instance, also
        // when it has passed. Otherwise the first scheduled date from today.
        if (matches(rule, rule.start)) return rule.start
        return firstScheduledOnOrAfter(rule, maxOf(rule.start, today))
    }

    private fun firstScheduledOnOrAfter(rule: RepeatRule, from: String): String? {
        val candidate: String? = when (rule.unit) {
            RepeatRule.Unit.DAY -> {
                val days = Dates.daysBetween(rule.start, from)
                val steps = (days + rule.every - 1) / rule.every
                Dates.addDays(rule.start, steps * rule.every)
            }
            RepeatRule.Unit.WEEK -> {
                // Within one cycle of `every` weeks at least one date fits.
                var date = from
                var found: String? = null
                for (i in 0..(7L * rule.every + 7)) {
                    if (matchesIgnoringUntil(rule, date)) {
                        found = date
                        break
                    }
                    date = Dates.addDays(date, 1)
                }
                found
            }
            RepeatRule.Unit.MONTH, RepeatRule.Unit.YEAR -> {
                val step = if (rule.unit == RepeatRule.Unit.MONTH) rule.every.toLong() else 12L * rule.every
                var steps = maxOf(0L, Dates.monthsBetween(rule.start, from) / step)
                var date = Dates.addMonths(rule.start, steps * step)
                while (date < from) {
                    steps += 1
                    date = Dates.addMonths(rule.start, steps * step)
                }
                date
            }
        }
        return candidate?.takeIf { rule.until == null || it <= rule.until }
    }

    private fun matchesIgnoringUntil(rule: RepeatRule, date: String): Boolean =
        matches(rule.copy(until = null), date)

    data class ChecklistLine(val id: String, val title: String, val order: String)

    data class ChecklistMirror(
        val update: List<Pair<String, JsonObject>>,
        val create: List<Pair<String, String>>,
        val remove: List<String>,
    )

    /**
     * What to do to the template's checklist so it matches the instance's,
     * matched by position. Both lists hold live items sorted by order. Ticks
     * are never copied.
     */
    fun checklistMirror(templateItems: List<ChecklistLine>, instanceItems: List<ChecklistLine>): ChecklistMirror {
        val update = mutableListOf<Pair<String, JsonObject>>()
        val create = mutableListOf<Pair<String, String>>()
        val remove = mutableListOf<String>()
        for (i in 0 until maxOf(templateItems.size, instanceItems.size)) {
            val template = templateItems.getOrNull(i)
            val instance = instanceItems.getOrNull(i)
            when {
                template != null && instance != null -> {
                    val fields = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>()
                    if (template.title != instance.title) fields["title"] = JsonPrimitive(instance.title)
                    if (template.order != instance.order) fields["order"] = JsonPrimitive(instance.order)
                    if (fields.isNotEmpty()) update.add(template.id to JsonObject(fields))
                }
                instance != null -> create.add(instance.title to instance.order)
                template != null -> remove.add(template.id)
            }
        }
        return ChecklistMirror(update, create, remove)
    }

    internal fun toJson(rule: RepeatRule): JsonObject = jsonObjectOf(
        "unit" to JsonPrimitive(rule.unit.name.lowercase()),
        "every" to JsonPrimitive(rule.every),
        "basis" to JsonPrimitive(rule.basis.name.lowercase()),
        "weekdays" to JsonArray(rule.weekdays.map { JsonPrimitive(it) }),
        "start" to JsonPrimitive(rule.start),
        "until" to (rule.until?.let { JsonPrimitive(it) } ?: JsonNull),
        "deadlineDays" to (rule.deadlineDays?.let { JsonPrimitive(it) } ?: JsonNull),
    )
}
