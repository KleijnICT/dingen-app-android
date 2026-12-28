package app.dingen.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.dingen.android.R
import app.dingen.android.data.InvitationRequest
import app.dingen.android.data.Repository.ServerOffer
import app.dingen.android.data.SignInDefaults
import app.dingen.android.data.SignInError
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type

@Composable
private fun errorText(error: SignInError): String = stringResource(
    when (error) {
        SignInError.UNREACHABLE -> R.string.error_unreachable
        SignInError.NOT_DINGEN -> R.string.error_not_dingen
        SignInError.SERVER_TOO_OLD -> R.string.error_server_too_old
        SignInError.INVALID_INPUT -> R.string.error_invalid_input
        SignInError.INVALID_CREDENTIALS -> R.string.error_invalid_credentials
        SignInError.ACCOUNT_BLOCKED -> R.string.error_account_blocked
        SignInError.TOO_MANY_ATTEMPTS -> R.string.error_too_many_attempts
        SignInError.INVALID_CODE -> R.string.error_invalid_code
        SignInError.CHALLENGE_EXPIRED -> R.string.error_challenge_expired
        SignInError.UNEXPECTED -> R.string.error_unexpected
    },
)

/**
 * First the server, then email and password (as in Bitwarden):
 * "Self-hosted" with its address is the first choice, Dingen's own server
 * (by invitation) the second. Then,
 * when the account has two-step verification, the code. One filled button,
 * as DESIGN.md asks.
 */
@Composable
fun SignInScreen(
    state: SignInState,
    defaults: SignInDefaults,
    /** True when a session ended: the replica is kept and waits for the same user. */
    sessionEnded: Boolean,
    onSubmitPassword: (selfHosted: Boolean, address: String, email: String, password: String) -> Unit,
    onSubmitCode: (String) -> Unit,
    onBackToPassword: () -> Unit,
    onStartRegister: () -> Unit = {},
    onStartForgot: () -> Unit = {},
    onRegister: (selfHosted: Boolean, address: String, email: String, password: String, invite: String) -> Unit = { _, _, _, _, _ -> },
    onForgot: (selfHosted: Boolean, address: String, email: String) -> Unit = { _, _, _ -> },
    loadOffer: suspend (selfHosted: Boolean, address: String) -> ServerOffer = { _, _ -> ServerOffer() },
    onStartRequest: () -> Unit = {},
    onRequest: (selfHosted: Boolean, address: String, email: String, name: String, message: String) -> Unit = { _, _, _, _, _ -> },
    onDemo: (selfHosted: Boolean, address: String, email: String) -> Unit = { _, _, _ -> },
    /** "Use without a server" (standalone.md §2.1); null hides it. */
    onUseWithoutServer: (() -> Unit)? = null,
) {
    var selfHosted by rememberSaveable { mutableStateOf(defaults.selfHosted) }
    var server by rememberSaveable { mutableStateOf(defaults.address) }
    var email by rememberSaveable { mutableStateOf(defaults.email) }
    var invite by rememberSaveable { mutableStateOf("") }
    // Never saved: the password and the code do not outlive the screen.
    var password by androidx.compose.runtime.remember { mutableStateOf("") }
    var code by androidx.compose.runtime.remember(state.step) { mutableStateOf("") }
    // "Request an invitation": who asks, and a few words for the administrator.
    var name by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    val colors = DingenTheme.colors

    // What the chosen server offers: demo accounts (api.md 5.3), "Forgot
    // password?" (api.md 5.2) and asking for an invitation (api.md 5.5). A self-hosted server is asked only once its
    // address is there, and a little after the last keystroke. It is asked
    // again on every step, so coming back from a refused request shows what
    // the server offers now.
    var offer by androidx.compose.runtime.remember { mutableStateOf(ServerOffer()) }
    androidx.compose.runtime.LaunchedEffect(selfHosted, server, state.step) {
        offer = ServerOffer()
        if (selfHosted && server.isBlank()) return@LaunchedEffect
        if (selfHosted) kotlinx.coroutines.delay(600)
        offer = loadOffer(selfHosted, server)
    }
    val demo = offer.demo

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.s5, vertical = Space.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppMark(32.dp, Modifier.padding(end = Space.s3))
                Text(stringResource(R.string.app_name), style = Type.xl, color = colors.fg)
            }
            Spacer(Modifier.height(Space.s1))
            val step = state.step
            if (step == SignInState.Step.REQUEST) {
                RequestInvitation(
                    state = state,
                    email = email,
                    onEmail = { email = it.take(InvitationRequest.EMAIL_MAX) },
                    name = name,
                    onName = { name = InvitationRequest.nameInput(it) },
                    message = message,
                    onMessage = { message = it.take(InvitationRequest.MESSAGE_MAX) },
                    onSend = { onRequest(selfHosted, server, email, name, message) },
                    onBack = {
                        name = ""
                        message = ""
                        onBackToPassword()
                    },
                )
            } else if (step == SignInState.Step.PASSWORD || step == SignInState.Step.REGISTER || step == SignInState.Step.FORGOT) {
                Text(
                    stringResource(if (sessionEnded) R.string.sign_in_again else R.string.sign_in_intro),
                    style = Type.sm,
                    color = colors.muted,
                )
                Spacer(Modifier.height(Space.s4))
                // The server first: Dingen needs one that somebody runs, so
                // "Self-hosted" with its address is the first choice; Dingen's
                // own server, by invitation, is the second.
                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                for ((own, label, tag) in listOf(
                    Triple(false, R.string.sign_in_self_hosted, "self-hosted"),
                    Triple(true, R.string.sign_in_own_server, "own-server"),
                )) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = selfHosted != own, enabled = !state.busy, role = Role.RadioButton) { selfHosted = !own }
                            .heightIn(min = 44.dp)
                            .testTag(tag),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selfHosted != own, onClick = null, enabled = !state.busy)
                        Spacer(Modifier.width(Space.s2))
                        Text(stringResource(label), style = Type.md, color = colors.fg)
                    }
                }
                if (selfHosted) {
                    Spacer(Modifier.height(Space.s1))
                    Text(stringResource(R.string.sign_in_needs_server), style = Type.sm, color = colors.muted)
                    Text(
                        stringResource(R.string.sign_in_how_to_run),
                        style = Type.sm,
                        color = colors.accent,
                        modifier = Modifier
                            .clickable(role = Role.Button) { runCatching { uriHandler.openUri(app.dingen.android.data.ServerChoice.DOCS) } }
                            .padding(vertical = Space.s2)
                            .testTag("server-docs"),
                    )
                    OutlinedTextField(
                        value = server,
                        onValueChange = { server = it },
                        label = { Text(stringResource(R.string.sign_in_server)) },
                        placeholder = { Text(stringResource(R.string.sign_in_server_hint)) },
                        singleLine = true,
                        enabled = !state.busy,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("server"),
                    )
                    if (server.trim().startsWith("http://", ignoreCase = true)) {
                        Spacer(Modifier.height(Space.s1))
                        Text(stringResource(R.string.sign_in_not_encrypted), style = Type.xs, color = colors.muted)
                    }
                }
                Spacer(Modifier.height(Space.s3))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.sign_in_email)) },
                    singleLine = true,
                    enabled = !state.busy,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("email"),
                )
                Spacer(Modifier.height(Space.s3))
                val canSubmit = !state.busy && (!selfHosted || server.isNotBlank()) && email.isNotBlank() &&
                    (step == SignInState.Step.FORGOT || password.isNotEmpty())
                val submit = {
                    when (step) {
                        SignInState.Step.REGISTER -> onRegister(selfHosted, server, email, password, invite)
                        SignInState.Step.FORGOT -> onForgot(selfHosted, server, email)
                        else -> onSubmitPassword(selfHosted, server, email, password)
                    }
                }
                if (step != SignInState.Step.FORGOT) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.sign_in_password)) },
                    singleLine = true,
                    enabled = !state.busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canSubmit) submit() }),
                    modifier = Modifier.fillMaxWidth().testTag("password"),
                )
                }
                if (step == SignInState.Step.REGISTER) {
                    Spacer(Modifier.height(Space.s3))
                    OutlinedTextField(
                        value = invite,
                        onValueChange = { invite = it },
                        label = { Text(stringResource(R.string.register_invite)) },
                        singleLine = true,
                        enabled = !state.busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth().testTag("invite"),
                    )
                }
                if (state.code != null) {
                    Spacer(Modifier.height(Space.s3))
                    Text(authErrorText(state.code), style = Type.sm, color = colors.red, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                } else {
                    ErrorLine(state.error)
                }
                if (state.sent) {
                    Spacer(Modifier.height(Space.s3))
                    Text(stringResource(R.string.forgot_sent, email.trim()), style = Type.sm, color = colors.fg)
                }
                Spacer(Modifier.height(Space.s5))
                Button(
                    onClick = submit,
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth().testTag("submit"),
                ) {
                    Text(
                        stringResource(
                            when (step) {
                                SignInState.Step.REGISTER -> R.string.register_button
                                SignInState.Step.FORGOT -> R.string.forgot_send
                                else -> R.string.sign_in_button
                            },
                        ),
                    )
                }
                Spacer(Modifier.height(Space.s2))
                // A demo server offers its accounts (api.md 5.3).
                if (step == SignInState.Step.PASSWORD && demo.isNotEmpty()) {
                    Text(stringResource(R.string.demo_title), style = Type.section, color = colors.fg)
                    Text(stringResource(R.string.demo_resets), style = Type.xs, color = colors.muted)
                    for (account in demo) {
                        TextButton(onClick = { onDemo(selfHosted, server, account.email) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().testTag("demo-" + account.email)) {
                            Text(stringResource(R.string.demo_sign_in_as, account.name.ifBlank { account.email }) + (if (account.description.isNotBlank()) " · " + account.description else ""))
                        }
                    }
                }
                if (step == SignInState.Step.PASSWORD) {
                    // Only when the chosen server can mail a reset link (api.md 5.2).
                    if (offer.passwordReset) {
                        TextButton(onClick = onStartForgot, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("to-forgot")) {
                            Text(stringResource(R.string.forgot_link), style = Type.sm, color = colors.muted)
                        }
                    }
                    // Only when the chosen server says it takes requests (api.md 5.5).
                    if (offer.invitationRequest) {
                        TextButton(onClick = onStartRequest, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("to-request")) {
                            Text(stringResource(R.string.request_link), style = Type.sm, color = colors.muted)
                        }
                    }
                    // Not on a server whose registration is closed (api.md 5.1).
                    if (offer.register) {
                        TextButton(onClick = onStartRegister, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("to-register")) {
                            Text(stringResource(R.string.register_link), style = Type.sm, color = colors.muted)
                        }
                    }
                    // A server is needed only to sync (standalone.md §2.1).
                    if (onUseWithoutServer != null) {
                        // Once, when choosing it (Martien, 28 December 2026): there is no
                        // back-up off the device; exporting by hand is in Settings > Data.
                        var notice by rememberSaveable { mutableStateOf(false) }
                        if (notice) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { notice = false },
                                title = { Text(stringResource(R.string.standalone_use)) },
                                text = { Text(stringResource(R.string.standalone_no_backup)) },
                                confirmButton = {
                                    TextButton(onClick = { notice = false; onUseWithoutServer() }, modifier = Modifier.testTag("use-without-server-ok")) {
                                        Text(stringResource(R.string.ok))
                                    }
                                },
                                dismissButton = { TextButton(onClick = { notice = false }) { Text(stringResource(R.string.cancel)) } },
                            )
                        }
                        Spacer(Modifier.height(Space.s4))
                        OutlinedButton(onClick = { notice = true }, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("use-without-server")) {
                            Text(stringResource(R.string.standalone_use))
                        }
                    }
                } else {
                    if (step == SignInState.Step.FORGOT) {
                        Text(stringResource(R.string.forgot_intro), style = Type.sm, color = colors.muted)
                    }
                    TextButton(onClick = onBackToPassword, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("to-sign-in")) {
                        Text(stringResource(R.string.two_step_back))
                    }
                }
            } else {
                Text(stringResource(R.string.two_step_title), style = Type.lg, color = colors.fg)
                Spacer(Modifier.height(Space.s1))
                Text(stringResource(R.string.two_step_intro), style = Type.sm, color = colors.muted)
                Spacer(Modifier.height(Space.s5))
                val canSubmit = !state.busy && code.isNotBlank()
                OutlinedTextField(
                    value = code,
                    // 1 to 64 characters: a 6-digit code or a recovery code.
                    onValueChange = { code = it.take(64) },
                    label = { Text(stringResource(R.string.two_step_code)) },
                    singleLine = true,
                    enabled = !state.busy,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (canSubmit) onSubmitCode(code) }),
                    modifier = Modifier.fillMaxWidth().testTag("code"),
                )
                ErrorLine(state.error)
                Spacer(Modifier.height(Space.s5))
                Button(onClick = { onSubmitCode(code) }, enabled = canSubmit, modifier = Modifier.fillMaxWidth().testTag("submit")) {
                    Text(stringResource(R.string.two_step_button))
                }
                Spacer(Modifier.height(Space.s2))
                TextButton(onClick = onBackToPassword, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.two_step_back))
                }
            }
        }
    }
}

/**
 * "Request an invitation" (api.md 5.5): the address, a name and a few words
 * for the administrator. Once the server took it, only one confirmation that
 * promises nothing is left, and the way back to signing in.
 */
@Composable
private fun RequestInvitation(
    state: SignInState,
    email: String,
    onEmail: (String) -> Unit,
    name: String,
    onName: (String) -> Unit,
    message: String,
    onMessage: (String) -> Unit,
    onSend: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = DingenTheme.colors
    Column(Modifier.fillMaxWidth()) {
        if (state.sent) {
            Text(
                stringResource(R.string.request_sent, email.trim()),
                style = Type.sm,
                color = colors.fg,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("request-sent"),
            )
        } else {
            Text(stringResource(R.string.request_intro), style = Type.sm, color = colors.muted)
            Spacer(Modifier.height(Space.s4))
            OutlinedTextField(
                value = email,
                onValueChange = onEmail,
                label = { Text(stringResource(R.string.request_email)) },
                singleLine = true,
                enabled = !state.busy,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth().testTag("email"),
            )
            Spacer(Modifier.height(Space.s3))
            OutlinedTextField(
                value = name,
                onValueChange = onName,
                label = { Text(stringResource(R.string.request_name)) },
                singleLine = true,
                enabled = !state.busy,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().testTag("request-name"),
            )
            Spacer(Modifier.height(Space.s3))
            OutlinedTextField(
                value = message,
                onValueChange = onMessage,
                label = { Text(stringResource(R.string.request_message)) },
                minLines = 4,
                enabled = !state.busy,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().testTag("request-message"),
            )
            if (state.code != null) {
                Spacer(Modifier.height(Space.s3))
                Text(authErrorText(state.code), style = Type.sm, color = colors.red, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("request-error"))
            }
            Spacer(Modifier.height(Space.s5))
            Button(onClick = onSend, enabled = !state.busy && email.isNotBlank(), modifier = Modifier.fillMaxWidth().testTag("submit")) {
                Text(stringResource(R.string.request_send))
            }
        }
        Spacer(Modifier.height(Space.s2))
        TextButton(onClick = onBack, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("to-sign-in")) {
            Text(stringResource(R.string.two_step_back))
        }
    }
}

/** Words for the codes of registering, "forgot password" and "request an invitation" (api.md 5.1, 5.2, 5.5). */
@Composable
private fun authErrorText(code: String): String = stringResource(
    when (code) {
        "email_taken" -> R.string.register_email_taken
        "registration_closed" -> R.string.register_closed
        "invite_required" -> R.string.register_invite_required
        "invite_invalid" -> R.string.register_invite_invalid
        "invite_expired" -> R.string.register_invite_expired
        "invite_used" -> R.string.register_invite_used
        "invite_revoked" -> R.string.register_invite_revoked
        "invalid_body" -> R.string.error_invalid_input
        "mail_not_configured", "public_url_not_set" -> R.string.forgot_unavailable
        InvitationRequest.LIMITED -> R.string.request_limited
        InvitationRequest.UNAVAILABLE -> R.string.request_unavailable
        InvitationRequest.FAILED -> R.string.request_failed
        InvitationRequest.INVALID -> R.string.request_invalid
        "too_many_attempts" -> R.string.error_too_many_attempts
        "network" -> R.string.error_unreachable
        else -> R.string.error_unexpected
    },
)

@Composable
private fun ErrorLine(error: SignInError?) {
    if (error == null) return
    Spacer(Modifier.height(Space.s3))
    Text(
        errorText(error),
        style = Type.sm,
        color = DingenTheme.colors.red,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
