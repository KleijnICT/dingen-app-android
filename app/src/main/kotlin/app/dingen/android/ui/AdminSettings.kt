package app.dingen.android.ui

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dingen.android.data.InvitationRequest
import app.dingen.android.data.Invites
import app.dingen.android.data.Repository
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.array
import app.dingen.core.asObjectOrNull
import app.dingen.core.boolean
import app.dingen.core.jsonObjectOf
import app.dingen.core.string
import app.dingen.core.sync.ApiResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Words for the administration's error codes (api.md 5). */
@Composable
fun adminErrorText(code: String): String = when (code) {
    "self" -> stringResource(R.string.admin_error_self)
    "last_admin" -> stringResource(R.string.admin_error_last_admin)
    "not_blocked" -> stringResource(R.string.admin_error_not_blocked)
    "confirm_mismatch" -> stringResource(R.string.admin_error_confirm)
    "shared_space" -> stringResource(R.string.admin_error_shared_space)
    "already_used" -> stringResource(R.string.admin_error_already_used)
    "mail_not_configured" -> stringResource(R.string.admin_mail_none)
    "mail_failed" -> stringResource(R.string.admin_error_mail_failed)
    "invalid_backup" -> stringResource(R.string.admin_error_invalid_backup)
    "account_blocked" -> stringResource(R.string.error_account_blocked)
    "not_found" -> stringResource(R.string.admin_error_not_found)
    else -> apiErrorText(code)
}

/** Something to show once and copy (an invitation link, a reset link). */
@Composable
private fun SecretDialog(title: String, value: String, onDismiss: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { SelectionContainer { Text(value, style = Type.sm, modifier = Modifier.testTag("secret-value")) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
        dismissButton = {
            TextButton(onClick = {
                scope.launch { clipboard.setClipEntry(ClipData.newPlainText("Dingen", value).toClipEntry()) }
                copied = true
            }) { Text(stringResource(if (copied) R.string.two_step_copied else R.string.admin_copy)) }
        },
    )
}

/**
 * Administration (api.md 5, administrators only): the accounts, who may
 * register, invitations, back-ups and mail.
 */
@Composable
fun AdminSettings(repository: Repository, snapshot: Snapshot) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val me by repository.user.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    var users by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var mode by remember { mutableStateOf<String?>(null) }
    var invitations by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var backups by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var backupsAvailable by remember { mutableStateOf(true) }
    var canRestore by remember { mutableStateOf(false) }
    var mail by remember { mutableStateOf<JsonObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var secret by remember { mutableStateOf<Pair<String, String>?>(null) }
    var userMenu by remember { mutableStateOf<JsonObject?>(null) }
    var confirmDelete by remember { mutableStateOf<JsonObject?>(null) }
    var confirmRestore by remember { mutableStateOf<String?>(null) }
    var restoring by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf<String?>(null) }
    val colors = DingenTheme.colors

    fun list(json: JsonObject, key: String) = json.array(key)?.mapNotNull { it.asObjectOrNull() } ?: emptyList()

    suspend fun load() {
        (repository.call("GET", "/api/admin/users") as? ApiResult.Ok)?.let { users = list(it.value, "users") }
        (repository.call("GET", "/api/admin/registration") as? ApiResult.Ok)?.let { mode = it.value.string("mode") }
        (repository.call("GET", "/api/invitations") as? ApiResult.Ok)?.let { invitations = list(it.value, "invitations") }
        when (val b = repository.call("GET", "/api/admin/backups")) {
            is ApiResult.Ok -> {
                backups = list(b.value, "backups")
                canRestore = b.value.boolean("canRestore") == true
                backupsAvailable = true
            }
            else -> backupsAvailable = false
        }
        (repository.call("GET", "/api/admin/mail") as? ApiResult.Ok)?.let { mail = it.value }
    }
    LaunchedEffect(Unit) { load() }

    fun run(block: suspend () -> ApiResult<JsonObject>?, after: (JsonObject) -> Unit = {}) {
        error = null
        notice = null
        scope.launch {
            val result = block()
            if (result is ApiResult.Ok) after(result.value) else error = errorCode(result)
            load()
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.sqlite3")) { uri ->
        val name = downloading
        downloading = null
        if (uri != null && name != null) {
            scope.launch {
                val stream = context.contentResolver.openOutputStream(uri)
                val code = stream?.use { repository.download("/api/admin/backups/$name", it) } ?: "unexpected"
                if (code != null) error = code
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.settings_admin))
        error?.let { Text(adminErrorText(it), style = Type.sm, color = colors.red, modifier = Modifier.padding(horizontal = Space.rowX)) }
        notice?.let { Text(it, style = Type.sm, color = colors.fg, modifier = Modifier.padding(horizontal = Space.rowX)) }

        // --- Users ---
        SectionHeading(stringResource(R.string.admin_users))
        for (user in users) {
            val blocked = user.string("blockedAt") != null
            val parts = buildList {
                if (user.boolean("isAdmin") == true) add(stringResource(R.string.admin_role_admin))
                if (blocked) add(stringResource(R.string.admin_blocked))
                if (user.boolean("totpEnabled") == true) add(stringResource(R.string.two_step_settings_title))
                user.string("lastActiveAt")?.let { localDateOf(it) }?.let { add(stringResource(R.string.admin_last_active, formatDate(it, snapshot.today))) }
            }
            Column(Modifier.fillMaxWidth().clickable { userMenu = user }.heightIn(min = 52.dp).padding(horizontal = Space.rowX, vertical = Space.s2).testTag("admin-user")) {
                Text(user.string("email") ?: "", style = Type.md, color = if (blocked) colors.muted else colors.fg)
                if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = Type.xs, color = colors.muted)
            }
        }

        // --- Registration ---
        SectionHeading(stringResource(R.string.admin_registration))
        Row(Modifier.padding(horizontal = Space.rowX), horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            for ((m, label) in listOf("closed" to R.string.admin_reg_closed, "invite" to R.string.admin_reg_invite, "open" to R.string.admin_reg_open)) {
                FilterChip(selected = mode == m, onClick = {
                    run({ repository.call("PUT", "/api/admin/registration", jsonObjectOf("mode" to JsonPrimitive(m))) })
                }, label = { Text(stringResource(label)) }, modifier = Modifier.testTag("reg-$m"))
            }
        }

        // --- Invitations ---
        SectionHeading(stringResource(R.string.admin_invitations))
        for (inv in invitations) {
            val status = inv.string("status") ?: ""
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.rowX).heightIn(min = 44.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(invitationStatus(status), style = Type.md, color = colors.fg)
                    val detail = listOfNotNull(inv.string("usedBy"), inv.string("expiresAt")?.let { localDateOf(it) }?.let { stringResource(R.string.admin_invite_until, formatDate(it, snapshot.today)) }.takeIf { status == "open" })
                    if (detail.isNotEmpty()) Text(detail.joinToString(" · "), style = Type.xs, color = colors.muted)
                }
                if (status == "open") {
                    TextButton(onClick = { run({ repository.call("DELETE", "/api/invitations/${inv.string("id")}") }) }) {
                        Text(stringResource(R.string.admin_invite_revoke), color = colors.red)
                    }
                }
            }
        }
        val inviteTitle = stringResource(R.string.admin_invite_link)
        TextButton(onClick = {
            run({ repository.call("POST", "/api/invitations") }) { answer ->
                val token = answer.string("token") ?: return@run
                secret = inviteTitle to Invites.linkFor(session?.serverUrl ?: "", token)
            }
        }, modifier = Modifier.padding(horizontal = Space.s2).testTag("invite-new")) { Text(stringResource(R.string.admin_invite_new)) }
        // Where requests for an invitation go (api.md 5.5); only with invitations.
        if (mode == "invite") InvitationRequests(repository, mailConfigured = mail?.boolean("configured"))

        // --- Back-ups ---
        SectionHeading(stringResource(R.string.admin_backups))
        if (!backupsAvailable) {
            Text(stringResource(R.string.admin_backups_none), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
        } else {
            for (backup in backups) {
                val name = backup.string("name") ?: continue
                Row(Modifier.fillMaxWidth().padding(horizontal = Space.rowX).heightIn(min = 44.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(backupKind(backup.string("kind") ?: ""), style = Type.md, color = colors.fg)
                        Text(listOfNotNull(backup.string("at")?.replace('T', ' ')?.take(16), (backup["size"] as? JsonPrimitive)?.content?.toLongOrNull()?.let { "${it / 1024} kB" }).joinToString(" · "), style = Type.xs, color = colors.muted)
                    }
                    TextButton(onClick = {
                        downloading = name
                        save.launch(name)
                    }) { Text(stringResource(R.string.admin_backup_download)) }
                    if (canRestore) TextButton(onClick = { confirmRestore = name }) { Text(stringResource(R.string.admin_backup_restore)) }
                }
            }
            TextButton(onClick = { run({ repository.call("POST", "/api/admin/backups") }) }, modifier = Modifier.padding(horizontal = Space.s2).testTag("backup-new")) {
                Text(stringResource(R.string.admin_backup_new))
            }
        }

        // --- Mail ---
        SectionHeading(stringResource(R.string.admin_mail))
        val configured = mail?.boolean("configured") == true
        Text(
            if (configured) stringResource(R.string.admin_mail_from, mail?.string("from") ?: "") else stringResource(R.string.admin_mail_none),
            style = Type.sm,
            color = colors.muted,
            modifier = Modifier.padding(horizontal = Space.rowX),
        )
        if (configured) {
            val sentTo = stringResource(R.string.admin_mail_sent)
            val language = currentLocale().language
            TextButton(onClick = {
                run({ repository.call("POST", "/api/admin/mail/test", jsonObjectOf("language" to JsonPrimitive(language))) }) {
                    notice = sentTo.format(it.string("to") ?: "")
                }
            }, modifier = Modifier.padding(horizontal = Space.s2)) { Text(stringResource(R.string.admin_mail_test)) }
        }
        if (restoring) Text(stringResource(R.string.admin_restoring), style = Type.sm, color = colors.fg, modifier = Modifier.padding(Space.rowX))
    }

    userMenu?.let { user ->
        val id = user.string("id") ?: return@let
        val email = user.string("email") ?: ""
        val isMe = id == me?.string("id")
        val blocked = user.string("blockedAt") != null
        val isAdmin = user.boolean("isAdmin") == true
        val resetTitle = stringResource(R.string.admin_reset_link)
        Sheet(email, onDismiss = { userMenu = null }) {
            if (!isMe) {
                SheetRow(stringResource(if (isAdmin) R.string.admin_unmake_admin else R.string.admin_make_admin), {
                    userMenu = null
                    run({ repository.call("PATCH", "/api/admin/users/$id", jsonObjectOf("isAdmin" to JsonPrimitive(!isAdmin))) })
                })
                SheetRow(stringResource(if (blocked) R.string.admin_unblock else R.string.admin_block), {
                    userMenu = null
                    run({ repository.call("PATCH", "/api/admin/users/$id", jsonObjectOf("blocked" to JsonPrimitive(!blocked))) })
                })
            }
            if (!blocked) {
                SheetRow(resetTitle, {
                    userMenu = null
                    run({ repository.call("POST", "/api/admin/users/$id/reset-link") }) { secret = resetTitle to (it.string("url") ?: "") }
                })
            }
            if (user.boolean("totpEnabled") == true) {
                SheetRow(stringResource(R.string.admin_totp_off), {
                    userMenu = null
                    run({ repository.call("POST", "/api/admin/users/$id/totp/disable") })
                })
            }
            if (!isMe && blocked) {
                SheetRow(stringResource(R.string.admin_delete_user), {
                    userMenu = null
                    confirmDelete = user
                }, destructive = true)
            }
        }
    }
    confirmDelete?.let { user ->
        var typed by remember { mutableStateOf("") }
        val email = user.string("email") ?: ""
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.admin_delete_title, email)) },
            text = {
                Column {
                    Text(stringResource(R.string.admin_delete_text, email))
                    OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true, label = { Text(stringResource(R.string.sign_in_email)) }, modifier = Modifier.testTag("delete-confirm"))
                }
            },
            confirmButton = {
                TextButton(enabled = typed.trim().equals(email, ignoreCase = true), onClick = {
                    confirmDelete = null
                    run({ repository.call("DELETE", "/api/admin/users/${user.string("id")}", jsonObjectOf("confirm" to JsonPrimitive(typed.trim()))) })
                }) { Text(stringResource(R.string.delete), color = colors.red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    confirmRestore?.let { name ->
        // As in the web app: type the word to confirm, since everything after the back-up is lost.
        var typed by remember { mutableStateOf("") }
        val word = stringResource(R.string.admin_restore_word)
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text(stringResource(R.string.admin_restore_question)) },
            text = {
                Column {
                    Text(stringResource(R.string.admin_restore_text, name))
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.admin_restore_type, word)) },
                        modifier = Modifier.testTag("restore-confirm"),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = typed.trim().equals(word, ignoreCase = true), onClick = {
                    confirmRestore = null
            restoring = true
            scope.launch {
                val result = repository.call("POST", "/api/admin/backups/$name/restore")
                if (result !is ApiResult.Ok) {
                    error = errorCode(result)
                } else {
                    // The server restarts; it answers 503 until it is back.
                    for (attempt in 1..60) {
                        delay(2000)
                        if (repository.health() != null) break
                    }
                    repository.syncNow()
                    load()
                }
                restoring = false
            }
        }) { Text(stringResource(R.string.admin_backup_restore), color = colors.red) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    secret?.let { (title, value) -> SecretDialog(title, value) { secret = null } }
}

/**
 * The address requests for an invitation are mailed to (the sign-in screen's
 * "Request an invitation"). Empty is off. [mailConfigured] null: not known yet.
 * Nothing is shown on a server that does not have this yet.
 */
@Composable
private fun InvitationRequests(repository: Repository, mailConfigured: Boolean?) {
    val scope = rememberCoroutineScope()
    val colors = DingenTheme.colors
    val language = currentLocale().language
    var loaded by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<String?>(null) }
    var address by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val result = repository.call("GET", "/api/admin/invitation-request")
        if (result is ApiResult.Ok) {
            saved = result.value.string("address")
            address = saved ?: ""
            loaded = true
        }
    }
    if (!loaded) return

    val on = stringResource(R.string.admin_requests_on)
    val off = stringResource(R.string.admin_requests_off)
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.rowX, vertical = Space.s2)) {
        OutlinedTextField(
            value = address,
            onValueChange = { address = it.take(InvitationRequest.EMAIL_MAX) },
            label = { Text(stringResource(R.string.admin_requests_label)) },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                autoCorrectEnabled = false,
            ),
            modifier = Modifier.fillMaxWidth().testTag("requests-address"),
        )
        Text(stringResource(R.string.admin_requests_help), style = Type.xs, color = colors.muted, modifier = Modifier.padding(top = Space.s1))
        if (mailConfigured == false) {
            Text(stringResource(R.string.admin_requests_no_mail), style = Type.xs, color = colors.muted, modifier = Modifier.padding(top = Space.s1))
        }
        TextButton(
            enabled = !busy && address.trim() != (saved ?: ""),
            onClick = {
                busy = true
                error = null
                notice = null
                scope.launch {
                    val result = repository.call("PUT", "/api/admin/invitation-request", InvitationRequest.adminBody(address, language))
                    if (result is ApiResult.Ok) {
                        saved = result.value.string("address")
                        address = saved ?: ""
                        notice = saved?.let { on.format(it) } ?: off
                    } else {
                        error = errorCode(result)
                    }
                    busy = false
                }
            },
            modifier = Modifier.testTag("requests-save"),
        ) { Text(stringResource(R.string.admin_requests_save)) }
        error?.let {
            Text(
                if (it == "invalid_body") stringResource(R.string.admin_requests_invalid) else adminErrorText(it),
                style = Type.sm,
                color = colors.red,
                modifier = Modifier.testTag("requests-error"),
            )
        }
        notice?.let { Text(it, style = Type.sm, color = colors.muted, modifier = Modifier.testTag("requests-notice")) }
    }
}

@Composable
private fun invitationStatus(status: String) = stringResource(
    when (status) {
        "used" -> R.string.admin_invite_used
        "revoked" -> R.string.admin_invite_revoked
        "expired" -> R.string.admin_invite_expired
        else -> R.string.admin_invite_open
    },
)

@Composable
private fun backupKind(kind: String) = stringResource(
    when (kind) {
        "daily" -> R.string.admin_backup_daily
        "pre-update" -> R.string.admin_backup_pre_update
        "pre-restore" -> R.string.admin_backup_pre_restore
        "pre-delete" -> R.string.admin_backup_pre_delete
        else -> R.string.admin_backup_manual
    },
)
