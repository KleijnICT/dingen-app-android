package app.dingen.android.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dingen.android.R
import app.dingen.android.data.Repository
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.array
import app.dingen.core.asIntOrNull
import app.dingen.core.asStringOrNull
import app.dingen.core.boolean
import app.dingen.core.jsonObjectOf
import app.dingen.core.string
import app.dingen.core.sync.ApiError
import app.dingen.core.sync.ApiResult
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The error code of a failed call, `network` when the server was not reached, null on success. */
fun errorCode(result: ApiResult<JsonObject>?): String? = when (result) {
    null -> "unauthorized"
    is ApiResult.Ok -> null
    is ApiResult.Failed -> when (val e = result.error) {
        is ApiError.Network -> "network"
        is ApiError.Http -> e.code ?: "http_${e.status}"
        is ApiError.Malformed -> "unexpected"
    }
}

/** Words for the error codes of api.md section 7 that the account screens can get. */
@Composable
fun apiErrorText(code: String): String = stringResource(
    when (code) {
        "network" -> R.string.error_unreachable
        "invalid_credentials" -> R.string.password_wrong
        "too_many_attempts" -> R.string.error_too_many_attempts
        "invalid_code" -> R.string.error_invalid_code
        "password_required" -> R.string.password_wrong
        "totp_already_enabled" -> R.string.two_step_already_on
        "totp_not_started" -> R.string.error_unexpected
        "two_step_wrong" -> R.string.two_step_wrong
        "no_authenticator" -> R.string.two_step_no_app
        "invalid_body" -> R.string.error_invalid_input
        else -> R.string.error_unexpected
    },
)

/** Account: who is signed in, the password, two-step verification, and signing out (api.md 3). */
@Composable
fun AccountSettings(repository: Repository, onSignOut: () -> Unit) {
    val user by repository.user.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { repository.refreshUser() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.settings_account))
        val email = user?.string("email") ?: session?.email ?: ""
        val server = session?.serverUrl?.removePrefix("https://")?.removePrefix("http://") ?: ""
        Text(stringResource(R.string.account_signed_in_as, email, server), style = Type.md, color = DingenTheme.colors.fg, modifier = Modifier.padding(horizontal = Space.rowX))
        if (user?.boolean("homeAssistant") == true) {
            Text(stringResource(R.string.account_home_assistant, email), style = Type.sm, color = DingenTheme.colors.muted, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2))
        }
        val hasPassword = user?.boolean("hasPassword") != false
        PasswordForm(repository, hasPassword)
        // Two-step verification guards signing in with a password; without one there is nothing to guard.
        if (hasPassword) TwoStepSection(repository)
        TextButton(onClick = onSignOut, modifier = Modifier.padding(horizontal = Space.s2, vertical = Space.s4).testTag("account-sign-out")) {
            Text(stringResource(R.string.sign_out))
        }
    }
}

@Composable
private fun PasswordForm(repository: Repository, hasPassword: Boolean) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<Int?>(null) }
    var signOutOthers by remember { mutableStateOf(true) }
    val colors = DingenTheme.colors
    SectionHeading(stringResource(if (hasPassword) R.string.password_change else R.string.password_set))
    if (hasPassword) {
        OutlinedTextField(
            value = current,
            onValueChange = { current = it },
            label = { Text(stringResource(R.string.password_current)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.rowX).testTag("password-current"),
        )
    }
    OutlinedTextField(
        value = next,
        onValueChange = {
            next = it
            saved = null
        },
        label = { Text(stringResource(R.string.password_new)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.rowX, vertical = Space.s2).testTag("password-new"),
    )
    error?.let { Text(if (it == "too_short") stringResource(R.string.password_too_short) else apiErrorText(it), style = Type.sm, color = colors.red, modifier = Modifier.padding(horizontal = Space.rowX)) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .toggleable(value = signOutOthers, role = Role.Checkbox, onValueChange = { signOutOthers = it })
            .padding(horizontal = Space.s2)
            .testTag("password-sign-out-others"),
    ) {
        Checkbox(checked = signOutOthers, onCheckedChange = null, modifier = Modifier.padding(Space.s2))
        Text(stringResource(R.string.password_sign_out_others), style = Type.md, color = colors.fg)
    }
    Text(stringResource(R.string.password_sign_out_others_help), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
    saved?.let { count ->
        val text = if (count == 0) stringResource(R.string.password_saved) else pluralStringResource(R.plurals.password_saved_signed_out, count, count)
        Text(text, style = Type.sm, color = colors.ok, modifier = Modifier.padding(horizontal = Space.rowX).testTag("password-saved"))
    }
    Button(
        enabled = !busy && next.isNotEmpty() && (!hasPassword || current.isNotEmpty()),
        onClick = {
            if (next.length < 8) {
                error = "too_short"
                return@Button
            }
            busy = true
            error = null
            scope.launch {
                val fields = buildList {
                    if (hasPassword) add("currentPassword" to JsonPrimitive(current))
                    add("password" to JsonPrimitive(next))
                    add("signOutOthers" to JsonPrimitive(signOutOthers))
                }
                val result = repository.call("POST", "/api/auth/password", jsonObjectOf(*fields.toTypedArray()))
                val code = errorCode(result)
                if (code == null) {
                    saved = (result as? ApiResult.Ok)?.value?.get("signedOut").asIntOrNull() ?: 0
                    current = ""
                    next = ""
                    repository.refreshUser()
                } else {
                    error = code
                }
                busy = false
            }
        },
        modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2).testTag("password-save"),
    ) { Text(stringResource(R.string.password_save)) }
}

/** Where turning two-step verification on or off is. */
private sealed interface TwoStep {
    data object Idle : TwoStep
    data class Setup(val secret: String, val uri: String) : TwoStep
    data class Codes(val codes: List<String>) : TwoStep
    data object TurningOff : TwoStep
}

@Composable
private fun TwoStepSection(repository: Repository) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    var enabled by remember { mutableStateOf<Boolean?>(null) }
    var left by remember { mutableStateOf(0) }
    var step by remember { mutableStateOf<TwoStep>(TwoStep.Idle) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    val colors = DingenTheme.colors

    suspend fun load() {
        val result = repository.call("GET", "/api/auth/two-step")
        if (result is ApiResult.Ok) {
            enabled = result.value.boolean("enabled") == true
            left = result.value["recoveryCodesLeft"].asIntOrNull() ?: 0
        } else {
            error = errorCode(result)
        }
    }
    LaunchedEffect(Unit) { load() }

    SectionHeading(stringResource(R.string.two_step_settings_title))
    Text(stringResource(R.string.two_step_settings_intro), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
    error?.let { Text(apiErrorText(it), style = Type.sm, color = colors.red, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s1)) }
    when (val s = step) {
        TwoStep.Idle -> when (enabled) {
            false -> Button(enabled = !busy, onClick = {
                busy = true
                error = null
                scope.launch {
                    val result = repository.call("POST", "/api/auth/two-step/setup")
                    if (result is ApiResult.Ok) {
                        step = TwoStep.Setup(result.value.string("secret") ?: "", result.value.string("uri") ?: "")
                        input = ""
                    } else {
                        error = errorCode(result)
                    }
                    busy = false
                }
            }, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2).testTag("two-step-on")) { Text(stringResource(R.string.two_step_turn_on)) }
            true -> {
                Text(pluralStringResource(R.plurals.two_step_status, left, left), style = Type.md, color = colors.fg, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2))
                TextButton(onClick = {
                    step = TwoStep.TurningOff
                    input = ""
                    error = null
                }, modifier = Modifier.padding(horizontal = Space.s2).testTag("two-step-off")) { Text(stringResource(R.string.two_step_turn_off)) }
            }
            null -> Unit
        }
        is TwoStep.Setup -> {
            // On a phone the QR code would be on the same screen as the
            // scanner, so the app offers the authenticator link and the key.
            Text(stringResource(R.string.two_step_add_key), style = Type.sm, color = colors.fg, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2))
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.uri))) }
                    .onFailure { error = "no_authenticator" }
            }, modifier = Modifier.padding(horizontal = Space.s2)) { Text(stringResource(R.string.two_step_open_app)) }
            Text(stringResource(R.string.two_step_key), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
            SelectionContainer {
                Text(s.secret.chunked(4).joinToString(" "), style = Type.md.copy(fontFamily = FontFamily.Monospace), color = colors.fg, modifier = Modifier.padding(horizontal = Space.rowX).testTag("two-step-secret"))
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(64) },
                label = { Text(stringResource(R.string.two_step_confirm_code)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.rowX, vertical = Space.s2).testTag("two-step-code"),
            )
            Row(Modifier.padding(horizontal = Space.s2)) {
                TextButton(onClick = { step = TwoStep.Idle }) { Text(stringResource(R.string.cancel)) }
                Button(enabled = !busy && input.isNotBlank(), onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        val result = repository.call("POST", "/api/auth/two-step/enable", jsonObjectOf("code" to JsonPrimitive(input.trim())))
                        if (result is ApiResult.Ok) {
                            step = TwoStep.Codes(result.value.array("recoveryCodes")?.mapNotNull { it.asStringOrNull() } ?: emptyList())
                            load()
                        } else {
                            error = errorCode(result)
                        }
                        busy = false
                    }
                }, modifier = Modifier.testTag("two-step-confirm")) { Text(stringResource(R.string.two_step_confirm)) }
            }
        }
        is TwoStep.Codes -> {
            Text(stringResource(R.string.two_step_codes_intro), style = Type.sm, color = colors.fg, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2))
            SelectionContainer {
                Text(s.codes.joinToString("\n"), style = Type.md.copy(fontFamily = FontFamily.Monospace), color = colors.fg, modifier = Modifier.padding(horizontal = Space.rowX).testTag("two-step-codes"))
            }
            Row(Modifier.padding(horizontal = Space.s2)) {
                TextButton(onClick = {
                    scope.launch { clipboard.setClipEntry(ClipData.newPlainText("Dingen", s.codes.joinToString("\n")).toClipEntry()) }
                    copied = true
                }) { Text(stringResource(if (copied) R.string.two_step_copied else R.string.two_step_copy)) }
                Button(onClick = {
                    step = TwoStep.Idle
                    copied = false
                }) { Text(stringResource(R.string.done)) }
            }
        }
        TwoStep.TurningOff -> {
            Text(stringResource(R.string.two_step_turn_off_prompt), style = Type.sm, color = colors.fg, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.two_step_password_or_code)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.rowX).testTag("two-step-proof"),
            )
            Row(Modifier.padding(horizontal = Space.s2, vertical = Space.s2)) {
                TextButton(onClick = { step = TwoStep.Idle }) { Text(stringResource(R.string.cancel)) }
                Button(enabled = !busy && input.isNotBlank(), onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        // Six digits are a code from the app; anything else is the password (as the web app does).
                        val value = input.trim()
                        val body = if (Regex("^\\d{3} ?\\d{3}$").matches(value)) jsonObjectOf("code" to JsonPrimitive(value)) else jsonObjectOf("password" to JsonPrimitive(input))
                        val code = errorCode(repository.call("POST", "/api/auth/two-step/disable", body))
                        if (code == null) {
                            step = TwoStep.Idle
                            load()
                        } else {
                            error = if (code == "invalid_credentials" || code == "invalid_code") "two_step_wrong" else code
                        }
                        busy = false
                    }
                }, modifier = Modifier.testTag("two-step-disable")) { Text(stringResource(R.string.two_step_turn_off)) }
            }
        }
    }
}
