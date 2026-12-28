package app.dingen.android.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dingen.android.BuildConfig
import app.dingen.android.R
import app.dingen.android.data.Repository
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.boolean
import app.dingen.core.string

/** The sections of Settings, in the order of the web app's tabs. */
enum class SettingsSection(val key: String, val title: Int, val icon: ImageVector, val adminOnly: Boolean = false, val needsServer: Boolean = false) {
    GENERAL("general", R.string.settings_general, Icons.Outlined.Settings),
    ACCOUNT("account", R.string.settings_account, Icons.Outlined.PersonOutline, needsServer = true),
    AGENTS("agents", R.string.settings_agents, Icons.Outlined.SmartToy, needsServer = true),
    TAGS("tags", R.string.tags_title, Icons.Outlined.Sell),
    CALENDARS("calendars", R.string.settings_calendars, Icons.Outlined.CalendarMonth, needsServer = true),
    DATA("data", R.string.settings_data, Icons.Outlined.ImportExport),
    ADMIN("admin", R.string.settings_admin, Icons.Outlined.VerifiedUser, adminOnly = true, needsServer = true),
    ABOUT("about", R.string.settings_about, Icons.Outlined.Info),
    ;

    companion object {
        fun of(key: String): SettingsSection? = entries.firstOrNull { it.key == key }

        /** The sections shown: stand-alone, none that needs a server (standalone.md §3). */
        fun shown(isAdmin: Boolean, standalone: Boolean): List<SettingsSection> =
            entries.filter { shows(it.adminOnly, it.needsServer, isAdmin, standalone) }

        /** Whether a section is shown: Administration only to administrators, nothing that needs a server stand-alone. */
        internal fun shows(adminOnly: Boolean, needsServer: Boolean, isAdmin: Boolean, standalone: Boolean): Boolean =
            (!adminOnly || isAdmin) && !(standalone && needsServer)
    }
}

/** Settings: one row per section; Administration only for administrators. */
@Composable
fun SettingsPage(repository: Repository, onOpen: (SettingsSection) -> Unit, onLink: () -> Unit = {}) {
    val user by repository.user.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { repository.refreshUser() }
    val isAdmin = user?.boolean("isAdmin") == true
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.settings_title))
        if (repository.standalone) {
            // In place of the account (standalone.md §2.1, 12.2).
            SectionHeading(stringResource(R.string.standalone_no_server))
            Text(
                stringResource(R.string.standalone_only_here),
                style = Type.sm,
                color = DingenTheme.colors.muted,
                modifier = Modifier.padding(horizontal = Space.rowX).padding(bottom = Space.s2).testTag("only-here"),
            )
            SheetRow(stringResource(R.string.standalone_link), onLink, icon = Icons.Outlined.CloudUpload, modifier = Modifier.testTag("link-server"))
        }
        for (section in SettingsSection.shown(isAdmin, repository.standalone)) {
            SheetRow(
                stringResource(section.title),
                { onOpen(section) },
                icon = section.icon,
                modifier = Modifier.testTag("settings-" + section.key),
            )
        }
    }
}

/** One section of Settings. */
@Composable
fun SettingsSectionPage(section: SettingsSection, repository: Repository, snapshot: Snapshot, editor: Editor, onSignOut: () -> Unit, onOnboarding: () -> Unit = {}) {
    when (section) {
        SettingsSection.GENERAL -> GeneralSettings(onOnboarding)
        SettingsSection.ACCOUNT -> AccountSettings(repository, onSignOut)
        SettingsSection.TAGS -> TagsPage(snapshot, editor)
        SettingsSection.CALENDARS -> CalendarSettings(snapshot)
        SettingsSection.AGENTS -> AgentSettings(snapshot)
        SettingsSection.DATA -> DataSettings(repository)
        SettingsSection.ADMIN -> AdminSettings(repository, snapshot)
        SettingsSection.ABOUT -> AboutSettings(repository)
        else -> Column(Modifier.fillMaxSize()) {
            PageTitle(stringResource(section.title))
            Text(stringResource(R.string.settings_not_yet), style = Type.md, color = DingenTheme.colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
        }
    }
}

/** Language (Android's own per-app setting) and reminders on this device. */
@Composable
private fun GeneralSettings(onOnboarding: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.settings_general))
        SheetRow(
            stringResource(R.string.settings_language),
            {
                val intent = if (Build.VERSION.SDK_INT >= 33) {
                    Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
                } else {
                    Intent(Settings.ACTION_LOCALE_SETTINGS)
                }
                runCatching { context.startActivity(intent) }
            },
            detail = currentLocale().getDisplayLanguage(currentLocale()).replaceFirstChar { it.uppercase() },
            icon = Icons.AutoMirrored.Outlined.ArrowForward,
            modifier = Modifier.testTag("settings-language"),
        )
        CompletionSoundSetting()
        RemindersPage(embedded = true)
        // The introduction with every permission and its state.
        OnboardingLink(onOnboarding)
    }
}

/** The sound when you check something off, on this device, with a button to hear it (entities.md 11). */
@Composable
private fun CompletionSoundSetting() {
    val app = LocalContext.current.applicationContext as app.dingen.android.DingenApplication
    SectionHeading(stringResource(R.string.sound_title))
    SwitchRow(
        stringResource(R.string.sound_device),
        stringResource(R.string.sound_help),
        app.prefs.completionSound,
        onChange = {
            app.prefs.chooseCompletionSound(it)
            app.prepareCompletionSound()
        },
        modifier = Modifier.testTag("sound-switch"),
    )
    TextButton(onClick = { app.completionSound.preview() }, modifier = Modifier.padding(horizontal = Space.s2).testTag("sound-test")) {
        Text(stringResource(R.string.sound_test))
    }
}

@Composable
private fun AboutSettings(repository: Repository) {
    var server by remember { mutableStateOf<app.dingen.core.sync.ServerHealth?>(null) }
    LaunchedEffect(Unit) { server = repository.health() }
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.settings_about))
        SheetRow(stringResource(R.string.settings_version), {}, detail = BuildConfig.VERSION_NAME)
        if (repository.standalone) {
            // About shows the app version and "No server" (standalone.md §3).
            SheetRow(stringResource(R.string.settings_server_version), {}, detail = stringResource(R.string.standalone_no_server))
        } else {
            SheetRow(stringResource(R.string.settings_server_version), {}, detail = server?.version ?: "–")
            SheetRow(stringResource(R.string.settings_build), {}, detail = server?.build ?: "–")
        }
        SheetRow(stringResource(R.string.settings_source), { runCatching { uriHandler.openUri(SOURCE) } }, detail = "github.com/KleijnICT")
    }
}

private const val SOURCE = "https://github.com/KleijnICT/dingen-app-android"
