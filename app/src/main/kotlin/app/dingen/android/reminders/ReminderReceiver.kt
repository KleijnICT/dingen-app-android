package app.dingen.android.reminders

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.dingen.android.DingenApplication
import app.dingen.android.MainActivity
import app.dingen.android.R
import app.dingen.core.Status
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shows a reminder when its alarm fires, and handles "Done" on the
 * notification. The task is read from the replica at that moment, so a
 * reminder of a task that was completed or changed since does not show.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: intent.data?.lastPathSegment ?: return
        val app = context.applicationContext as DingenApplication
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val repository = app.repository
                withTimeoutOrNull(8_000) { repository.loaded.first { it } }
                val task = repository.snapshot.value.account.tasksById[taskId]
                when (intent.action) {
                    ACTION_FIRE -> if (task != null && !task.deleted && task.status == Status.OPEN) show(context, taskId, task.title)
                    ACTION_DONE -> {
                        context.getSystemService(NotificationManager::class.java).cancel(taskId.hashCode())
                        if (task != null && task.status == Status.OPEN) repository.edit { it.actions.toggleTask(taskId) }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun show(context: Context, taskId: String, title: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) {
            return
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).setData(ReminderScheduler.uri(taskId)).putExtra(MainActivity.EXTRA_TASK_ID, taskId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_DONE).setData(ReminderScheduler.uri(taskId)).putExtra(EXTRA_TASK_ID, taskId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title.ifBlank { context.getString(R.string.untitled) })
            .setContentText(context.getString(R.string.reminders_text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.task_mark_done), done)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(taskId.hashCode(), notification)
    }

    companion object {
        const val ACTION_FIRE = "app.dingen.android.REMINDER"
        const val ACTION_DONE = "app.dingen.android.REMINDER_DONE"
        const val EXTRA_TASK_ID = "taskId"
    }
}

/** After a reboot, an app update or a clock change: plan the alarms again from the replica. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val app = context.applicationContext as DingenApplication
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val repository = app.repository
                withTimeoutOrNull(8_000) { repository.loaded.first { it } }
                app.reminders.schedule(repository.snapshot.value.account.takeIf { repository.session.value != null })
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
