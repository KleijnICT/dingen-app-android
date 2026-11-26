package app.dingen.android.reminders

import app.dingen.core.Account
import app.dingen.core.Reminders
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** One notification to show: which task, and when in milliseconds since the epoch. */
data class PlannedReminder(val taskId: String, val atMillis: Long, val title: String)

/**
 * Which reminders to schedule on this device: every open task with a
 * reminder moment (conformance/reminders.json: a number of days before the
 * task's date, at a time on the device's clock) that is still to come, the
 * soonest first. Android limits the alarms of an app, so at most [limit].
 */
object ReminderPlan {
    const val LIMIT = 200

    fun plan(account: Account, nowMillis: Long, zone: ZoneId, limit: Int = LIMIT): List<PlannedReminder> =
        account.tasks.mapNotNull { task ->
            val moment = Reminders.moment(task) ?: return@mapNotNull null
            val date = runCatching { LocalDate.parse(moment.date) }.getOrNull() ?: return@mapNotNull null
            val time = runCatching { LocalTime.parse(moment.time) }.getOrNull() ?: return@mapNotNull null
            // A time that does not exist on that day (a clock change) moves forward.
            val at = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
            if (at <= nowMillis) null else PlannedReminder(task.id, at, task.title)
        }
            .sortedWith(compareBy<PlannedReminder> { it.atMillis }.thenBy { it.taskId })
            .take(limit)
}
