package app.dingen.android.ui

import androidx.compose.foundation.layout.Column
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
 * Email and password, for the hosted server by default; a quiet
 * "Self-hosted" button shows the server address (as in Bitwarden). Then,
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
) {
    var selfHosted by rememberSaveable { mutableStateOf(defaults.selfHosted) }
    var server by rememberSaveable { mutableStateOf(defaults.address) }
    var email by rememberSaveable { mutableStateOf(defaults.email) }
    // Never saved: the password and the code do not outlive the screen.
    var password by androidx.compose.runtime.remember { mutableStateOf("") }
    var code by androidx.compose.runtime.remember(state.step) { mutableStateOf("") }
    val colors = DingenTheme.colors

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
            Text(stringResource(R.string.app_name), style = Type.xl, color = colors.fg)
            Spacer(Modifier.height(Space.s1))
            if (state.step == SignInState.Step.PASSWORD) {
                Text(
                    stringResource(if (sessionEnded) R.string.sign_in_again else R.string.sign_in_intro),
                    style = Type.sm,
                    color = colors.muted,
                )
                Spacer(Modifier.height(Space.s5))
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
                val canSubmit = !state.busy && (!selfHosted || server.isNotBlank()) && email.isNotBlank() && password.isNotEmpty()
                val submit = { onSubmitPassword(selfHosted, server, email, password) }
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
                Spacer(Modifier.height(Space.s2))
                // Quiet: most people use the hosted service and never see the address.
                TextButton(
                    onClick = { selfHosted = !selfHosted },
                    enabled = !state.busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally).testTag("self-hosted"),
                ) {
                    Text(
                        stringResource(if (selfHosted) R.string.sign_in_hosted else R.string.sign_in_self_hosted),
                        style = Type.sm,
                        color = colors.muted,
                    )
                }
                if (selfHosted) {
                    Spacer(Modifier.height(Space.s1))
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
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { if (canSubmit) submit() }),
                        modifier = Modifier.fillMaxWidth().testTag("server"),
                    )
                    if (server.trim().startsWith("http://", ignoreCase = true)) {
                        Spacer(Modifier.height(Space.s1))
                        Text(stringResource(R.string.sign_in_not_encrypted), style = Type.xs, color = colors.muted)
                    }
                }
                ErrorLine(state.error)
                Spacer(Modifier.height(Space.s5))
                Button(
                    onClick = submit,
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth().testTag("submit"),
                ) {
                    Text(stringResource(R.string.sign_in_button))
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
