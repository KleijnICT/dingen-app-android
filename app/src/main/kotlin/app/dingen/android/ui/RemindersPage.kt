package app.dingen.android.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.dingen.android.DingenApplication
import app.dingen.android.R
import app.dingen.android.reminders.ReminderScheduler
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type

/** True when the app may show notifications (always before Android 13). */
fun notificationsAllowed(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/**
 * Reminders on this device: on or off, the permissions they need, and a
 * test notification. Replaces the web app's push settings; nothing goes to
 * the server.
 */
@Composable
fun RemindersPage(embedded: Boolean = false) {
    val context = LocalContext.current
    val app = context.applicationContext as DingenApplication
    val scheduler = app.reminders
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    var enabled by remember { mutableStateOf(scheduler.enabled) }
    val allowed = remember(refresh) { notificationsAllowed(context) }
    val exact = remember(refresh) { scheduler.canScheduleExact() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val colors = DingenTheme.colors

    Column(if (embedded) Modifier else Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (embedded) SectionHeading(stringResource(R.string.reminders_title)) else PageTitle(stringResource(R.string.reminders_title))
        SwitchRow(stringResource(R.string.reminders_device), stringResource(R.string.reminders_help), enabled, onChange = {
            enabled = it
            scheduler.enabled = it
            app.remindersChanged.value++
            if (it && !notificationsAllowed(context) && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }, modifier = Modifier.testTag("reminders-switch"))
        if (enabled && !allowed) {
            Text(stringResource(R.string.reminders_denied), style = Type.sm, color = colors.red, modifier = Modifier.padding(horizontal = Space.rowX))
            TextButton(onClick = {
                if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }, modifier = Modifier.padding(horizontal = Space.s2)) { Text(stringResource(R.string.reminders_allow)) }
        }
        if (enabled && !exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Text(stringResource(R.string.reminders_inexact), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
            }, modifier = Modifier.padding(horizontal = Space.s2)) { Text(stringResource(R.string.reminders_allow_exact)) }
        }
        val testTitle = stringResource(R.string.app_name)
        val testBody = stringResource(R.string.reminders_test_body)
        TextButton(enabled = allowed, onClick = {
            val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(testTitle)
                .setContentText(testBody)
                .setAutoCancel(true)
                .build()
            context.getSystemService(android.app.NotificationManager::class.java).notify(1, notification)
        }, modifier = Modifier.padding(horizontal = Space.s2).testTag("reminders-test")) { Text(stringResource(R.string.reminders_test)) }
    }
}
