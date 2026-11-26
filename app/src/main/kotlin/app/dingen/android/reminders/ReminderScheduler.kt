package app.dingen.android.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import app.dingen.android.R
import app.dingen.core.Account
import java.time.ZoneId

/**
 * Schedules the reminders of the replica as alarms on this device, so they
 * fire with the app closed. Called whenever the replica changes (a local
 * edit, a sync), at start and after a reboot; it cancels what is no longer
 * planned. Exact alarms when the user allows them, otherwise Android's
 * inexact ones (a few minutes late at most while the device sleeps).
 */
class ReminderScheduler(private val context: Context) {
    private val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    /** The user's switch for reminders on this device (on by default). */
    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    @Synchronized
    fun schedule(account: Account?) {
        val planned = if (account == null || !enabled) emptyList() else ReminderPlan.plan(account, System.currentTimeMillis(), ZoneId.systemDefault())
        val before = prefs.getStringSet(KEY_SCHEDULED, emptySet()) ?: emptySet()
        // Every planned alarm is set again: setting one replaces the old one,
        // and after a reboot none are left.
        for (id in before - planned.map { it.taskId }.toSet()) cancel(id)
        for (reminder in planned) {
            val intent = alarmIntent(reminder.taskId)
            if (canScheduleExact()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.atMillis, intent)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.atMillis, intent)
            }
        }
        prefs.edit()
            .putStringSet(KEY_SCHEDULED, planned.map { it.taskId }.toSet())
            .apply()
    }

    private fun cancel(taskId: String) {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_FIRE).setData(uri(taskId))
        PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            alarms.cancel(it)
            it.cancel()
        }
    }

    private fun alarmIntent(taskId: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .setData(uri(taskId))
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val CHANNEL = "reminders"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_SCHEDULED = "scheduled"

        /** One URI per task keeps the alarms of different tasks apart. */
        fun uri(taskId: String): Uri = Uri.parse("dingen://reminder/$taskId")

        fun createChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL, context.getString(R.string.reminders_channel), NotificationManager.IMPORTANCE_HIGH)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
