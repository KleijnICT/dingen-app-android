package app.dingen.android.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.dingen.android.DingenApplication
import app.dingen.android.data.SignInError
import app.dingen.android.data.SignInResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The sign-in form: which step it is on and what went wrong. */
data class SignInState(
    val step: Step = Step.PASSWORD,
    val busy: Boolean = false,
    val error: SignInError? = null,
    /** An error code of api.md section 7 from registering or "forgot password". */
    val code: String? = null,
    /** "Forgot password" or "Request an invitation" was sent. */
    val sent: Boolean = false,
) {
    enum class Step { PASSWORD, CODE, REGISTER, FORGOT, REQUEST }
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val repository = (application as DingenApplication).repository

    private val _signIn = MutableStateFlow(SignInState())
    val signIn: StateFlow<SignInState> = _signIn.asStateFlow()

    /** Shown once after signing in with a recovery code. */
    private val _recoveryCodesLeft = MutableStateFlow<Int?>(null)
    val recoveryCodesLeft: StateFlow<Int?> = _recoveryCodesLeft.asStateFlow()

    private val _refreshing = MutableStateFlow(false)

    /** True while a sync the user asked for by pulling down is running. */
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** "Use without a server" on the first screen (standalone.md §2.1). */
    fun useWithoutServer() {
        viewModelScope.launch { repository.useWithoutServer() }
    }

    fun submitPassword(selfHosted: Boolean, address: String, email: String, password: String) {
        if (_signIn.value.busy) return
        _signIn.value = _signIn.value.copy(busy = true, error = null)
        viewModelScope.launch { handle(repository.signIn(selfHosted, address, email, password)) }
    }

    fun submitCode(code: String) {
        if (_signIn.value.busy) return
        _signIn.value = _signIn.value.copy(busy = true, error = null)
        viewModelScope.launch { handle(repository.submitCode(code)) }
    }

    private fun handle(result: SignInResult) {
        _signIn.value = when (result) {
            is SignInResult.SignedIn -> {
                _recoveryCodesLeft.value = result.recoveryCodesLeft
                SignInState()
            }
            SignInResult.NeedsCode -> SignInState(step = SignInState.Step.CODE)
            is SignInResult.Failed -> when (result.error) {
                // A wrong code can be tried again; an unreachable server too.
                SignInError.INVALID_CODE -> _signIn.value.copy(busy = false, error = result.error)
                SignInError.UNREACHABLE -> _signIn.value.copy(busy = false, error = result.error)
                // Everything else starts again with the password.
                else -> SignInState(error = result.error)
            }
        }
    }

    fun demoSignIn(selfHosted: Boolean, address: String, email: String) {
        if (_signIn.value.busy) return
        _signIn.value = _signIn.value.copy(busy = true, error = null, code = null)
        viewModelScope.launch { handle(repository.demoSignIn(selfHosted, address, email)) }
    }

    fun startRegister() {
        _signIn.value = SignInState(step = SignInState.Step.REGISTER)
    }

    fun startForgot() {
        _signIn.value = SignInState(step = SignInState.Step.FORGOT)
    }

    fun register(selfHosted: Boolean, address: String, email: String, password: String, invite: String?) {
        if (_signIn.value.busy) return
        _signIn.value = _signIn.value.copy(busy = true, error = null, code = null)
        viewModelScope.launch {
            val (result, code) = repository.register(selfHosted, address, email, password, invite)
            _signIn.value = when (result) {
                is SignInResult.SignedIn -> SignInState()
                else -> _signIn.value.copy(busy = false, error = (result as? SignInResult.Failed)?.error, code = code)
            }
        }
    }

    fun forgot(selfHosted: Boolean, address: String, email: String, language: String) {
        if (_signIn.value.busy) return
        _signIn.value = _signIn.value.copy(busy = true, code = null)
        viewModelScope.launch {
            val code = repository.forgotPassword(selfHosted, address, email, language)
            _signIn.value = _signIn.value.copy(busy = false, code = code, sent = code == null)
        }
    }

    fun startRequest() {
        _signIn.value = SignInState(step = SignInState.Step.REQUEST)
    }

    fun requestInvitation(selfHosted: Boolean, address: String, email: String, name: String, message: String) {
        if (_signIn.value.busy) return
        _signIn.value = _signIn.value.copy(busy = true, code = null)
        viewModelScope.launch {
            val code = repository.requestInvitation(selfHosted, address, email, name, message)
            _signIn.value = _signIn.value.copy(busy = false, code = code, sent = code == null)
        }
    }

    fun backToPassword() {
        repository.cancelCode()
        _signIn.value = SignInState()
    }

    fun recoveryNoticeShown() {
        _recoveryCodesLeft.value = null
    }

    fun refresh() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            try {
                repository.syncNow()
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun signOut() {
        (getApplication<Application>() as DingenApplication).calendars.clear()
        (getApplication<Application>() as DingenApplication).agents.clear()
        viewModelScope.launch { repository.signOut() }
    }
}
