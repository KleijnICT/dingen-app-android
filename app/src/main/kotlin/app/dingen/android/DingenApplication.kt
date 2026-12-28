package app.dingen.android

import android.app.Application
import app.dingen.android.data.Repository
import app.dingen.android.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

class DingenApplication : Application() {
    /** The one repository of the app: the session, the replica and sync. */
    val repository: Repository by lazy { Repository(this) }

    val reminders: ReminderScheduler by lazy { ReminderScheduler(this) }

    val prefs: app.dingen.android.data.DevicePrefs by lazy { app.dingen.android.data.DevicePrefs(this) }

    private val soundOutput by lazy { app.dingen.android.sound.SoundPoolOutput(this) }

    /** The soft sound when the user checks something off (entities.md 11). */
    val completionSound: app.dingen.android.sound.CompletionSound by lazy {
        app.dingen.android.sound.CompletionSound(
            enabled = { prefs.completionSound },
            device = { app.dingen.android.sound.SoundPoolOutput.deviceSound(this) },
            output = soundOutput,
            now = android.os.SystemClock::elapsedRealtime,
        )
    }

    /** Reads the sound file ahead, so the first check has no delay; nothing while the setting is off. */
    fun prepareCompletionSound() {
        if (prefs.completionSound) soundOutput.prepare()
    }

    val calendars: app.dingen.android.data.Calendars by lazy { app.dingen.android.data.Calendars(this, repository) }

    val agents: app.dingen.android.data.AgentsRepository by lazy { app.dingen.android.data.AgentsRepository(repository) }

    /** A task to open, from a reminder notification; the screen takes it and sets it back to null. */
    val taskToOpen = MutableStateFlow<String?>(null)

    /** Text shared from another app, kept until a profile makes it a task. */
    val shared: app.dingen.android.data.SharedTexts by lazy { app.dingen.android.data.SharedTexts(this) }

    /** Bumped when the reminder switch changes, so the alarms are planned again. */
    val remindersChanged = MutableStateFlow(0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.createChannel(this)
        // Whenever the replica changes (a local edit, a sync, signing in or
        // out), the alarms follow it.
        scope.launch {
            combine(repository.loaded, repository.session, repository.snapshot, remindersChanged) { loaded, session, snapshot, _ ->
                if (!loaded) null else Triple(session != null, snapshot, Unit)
            }
                .debounce(500)
                .collect { state ->
                    if (state == null) return@collect
                    reminders.schedule(if (state.first) state.second.account else null)
                }
        }
    }
}
