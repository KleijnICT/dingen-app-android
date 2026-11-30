package app.dingen.android.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.dingen.android.DingenApplication
import app.dingen.android.R
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type

/**
 * What Dingen asks of Android so reminders arrive on time with the app
 * closed: notifications, exact alarms, and leaving it out of battery
 * optimisation (which also lets it work in the background).
 */
object Permissions {
    /** The steps that apply on this Android version. */
    fun steps(sdk: Int): List<Step> = buildList {
        if (sdk >= 33) add(Step.NOTIFICATIONS)
        if (sdk >= 31) add(Step.EXACT_ALARMS)
        add(Step.BATTERY)
    }

    enum class Step { NOTIFICATIONS, EXACT_ALARMS, BATTERY }

    fun granted(context: Context, step: Step): Boolean = when (step) {
        Step.NOTIFICATIONS -> notificationsAllowed(context)
        Step.EXACT_ALARMS -> Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        Step.BATTERY -> context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }

    /** The system screen where the user grants [step] (notifications are asked in a dialog instead). */
    @SuppressLint("BatteryLife")
    fun settingsIntent(context: Context, step: Step): Intent {
        val pkg = Uri.parse("package:" + context.packageName)
        return when (step) {
            Step.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            Step.EXACT_ALARMS -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)
            // A reminder app may ask this directly; it shows one system dialog.
            Step.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)
        }
    }
}

/**
 * The first screen after the first sign-in on this device: why Dingen needs
 * each permission, whether it has it, and a button to grant it. "Done" or
 * "Later" closes it for good; Settings → General opens it again.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh++
        // Asked once and refused: Android shows no dialog any more, so open the settings instead.
        if (!it) runCatching { context.startActivity(Permissions.settingsIntent(context, Permissions.Step.NOTIFICATIONS)) }
    }
    val steps = Permissions.steps(Build.VERSION.SDK_INT)
    val granted = remember(refresh) { steps.associateWith { Permissions.granted(context, it) } }
    val colors = DingenTheme.colors

    Column(
        modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.s5, vertical = Space.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            Text(stringResource(R.string.onboarding_title), style = Type.xl, color = colors.fg)
            Spacer(Modifier.height(Space.s2))
            Text(stringResource(R.string.onboarding_intro), style = Type.md, color = colors.muted)
            Spacer(Modifier.height(Space.s5))
            for (step in steps) {
                val ok = granted[step] == true
                StepRow(
                    icon = when (step) {
                        Permissions.Step.NOTIFICATIONS -> Icons.Outlined.NotificationsNone
                        Permissions.Step.EXACT_ALARMS -> Icons.Outlined.AlarmOn
                        Permissions.Step.BATTERY -> Icons.Outlined.BatteryChargingFull
                    },
                    title = stringResource(
                        when (step) {
                            Permissions.Step.NOTIFICATIONS -> R.string.onboarding_notifications
                            Permissions.Step.EXACT_ALARMS -> R.string.onboarding_alarms
                            Permissions.Step.BATTERY -> R.string.onboarding_battery
                        },
                    ),
                    text = stringResource(
                        when (step) {
                            Permissions.Step.NOTIFICATIONS -> R.string.onboarding_notifications_text
                            Permissions.Step.EXACT_ALARMS -> R.string.onboarding_alarms_text
                            Permissions.Step.BATTERY -> R.string.onboarding_battery_text
                        },
                    ),
                    granted = ok,
                    tag = "onboarding-" + step.name.lowercase(),
                    onGrant = {
                        if (step == Permissions.Step.NOTIFICATIONS && Build.VERSION.SDK_INT >= 33) {
                            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            runCatching { context.startActivity(Permissions.settingsIntent(context, step)) }
                        }
                    },
                )
            }
            Spacer(Modifier.height(Space.s5))
            val all = granted.values.all { it }
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().testTag("onboarding-done")) {
                Text(stringResource(if (all) R.string.onboarding_done else R.string.onboarding_continue))
            }
            if (!all) {
                Text(stringResource(R.string.onboarding_later_hint), style = Type.xs, color = colors.muted, modifier = Modifier.padding(top = Space.s2))
            }
        }
    }
}

@Composable
private fun StepRow(icon: ImageVector, title: String, text: String, granted: Boolean, tag: String, onGrant: () -> Unit) {
    val colors = DingenTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = Space.s3).testTag(tag), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.padding(top = 2.dp).size(24.dp))
        Spacer(Modifier.width(Space.rowGap))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s1)) {
            Text(title, style = Type.lg, color = colors.fg)
            Text(text, style = Type.sm, color = colors.muted)
            if (granted) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = colors.ok, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.s1))
                    Text(stringResource(R.string.onboarding_granted), style = Type.sm, color = colors.ok)
                }
            } else {
                OutlinedButton(onClick = onGrant, modifier = Modifier.testTag("$tag-grant")) { Text(stringResource(R.string.onboarding_grant)) }
            }
        }
    }
}

/** Whether this device has been through the introduction (once per install). */
fun onboardingDone(context: Context): Boolean =
    context.getSharedPreferences("device", Context.MODE_PRIVATE).getBoolean("onboardingDone", false)

fun markOnboardingDone(context: Context) {
    context.getSharedPreferences("device", Context.MODE_PRIVATE).edit().putBoolean("onboardingDone", true).apply()
    // The alarms may be exact now; plan them again.
    (context.applicationContext as DingenApplication).remindersChanged.value++
}

/** A link in Settings → General back to the introduction. */
@Composable
fun OnboardingLink(onOpen: () -> Unit) {
    TextButton(onClick = onOpen, modifier = Modifier.padding(horizontal = Space.s2).testTag("open-onboarding")) {
        Text(stringResource(R.string.onboarding_open))
    }
}
