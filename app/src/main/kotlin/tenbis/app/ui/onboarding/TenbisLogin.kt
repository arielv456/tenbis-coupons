package tenbis.app.ui.onboarding

import android.os.SystemClock
import android.util.Patterns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tenbis.app.sync.LoginResult
import tenbis.app.sync.TenbisAccount

internal const val CODE_LENGTH = 5

/** Every request sends a new code and cancels the previous one, so asking again waits this long. */
private const val RESEND_COOLDOWN_MS = 60_000L

/** How long a code lives is not known; after this long the screen says it may have expired. */
private const val CODE_MAY_EXPIRE_MS = 10 * 60_000L

internal enum class LoginStage { EMAIL, CODE }

/** The 10bis login as the screens show it. Lives in memory only: the email and the code are never saved. */
internal data class LoginUiState(
    val stage: LoginStage = LoginStage.EMAIL,
    val email: String = "",
    val code: String = "",
    val busy: Boolean = false,
    val errorMessage: String? = null,
    val errorKind: LoginResult.Kind? = null,
    /** Seconds until another code may be requested; 0 = allowed now. */
    val resendInSeconds: Int = 0,
    /** A second (or later) code was just sent, so the earlier one no longer works. */
    val newCodeSent: Boolean = false,
    val codeMayHaveExpired: Boolean = false,
) {
    val emailLooksValid: Boolean get() = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val codeComplete: Boolean get() = code.length == CODE_LENGTH
    val offline: Boolean get() = errorKind == LoginResult.Kind.OFFLINE
}

/**
 * Email → one-time code → verified. Shared by the onboarding and the re-login screen.
 *
 * @param onLoggedIn called once 10bis accepted the code; the state stays "busy" until the owner moves on
 */
internal class TenbisLogin(private val account: TenbisAccount, private val scope: CoroutineScope, private val onLoggedIn: () -> Unit) {
    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    private var codeSentAt = 0L
    private var codeSentTo: String? = null
    private var ticker: Job? = null

    fun prefillEmail(email: String) = _state.update { if (it.email.isEmpty()) it.copy(email = email) else it }

    fun onEmailChange(value: String) =
        _state.update {
            if (it.busy) it else it.copy(email = value.filterNot(Char::isWhitespace).take(254), errorMessage = null, errorKind = null)
        }

    /** Typing or autofill. A complete code is checked right away, so the SMS suggestion is one tap. */
    fun onCodeChange(value: String) {
        val before = _state.value
        if (before.busy) return
        val digits = value.filter { it in '0'..'9' }.take(CODE_LENGTH)
        if (digits == before.code) return
        _state.update { it.copy(code = digits, errorMessage = null, errorKind = null) }
        if (digits.length == CODE_LENGTH && before.code.length < CODE_LENGTH) verify()
    }

    /** From the email step. Within the cooldown, for the same address, the code already sent is still the one to use. */
    fun sendCode() {
        val current = _state.value
        if (current.busy || !current.emailLooksValid) return
        if (current.resendInSeconds > 0 && current.email.trim() == codeSentTo) {
            _state.update { it.copy(stage = LoginStage.CODE, errorMessage = null, errorKind = null) }
            return
        }
        request(resend = false)
    }

    fun resendCode() {
        if (_state.value.resendInSeconds > 0) return
        request(resend = true)
    }

    private fun request(resend: Boolean) {
        val current = _state.value
        if (current.busy || !current.emailLooksValid) return
        val email = current.email.trim()
        _state.update { it.copy(busy = true, errorMessage = null, errorKind = null, newCodeSent = false) }
        scope.launch {
            when (val result = account.requestCode(email)) {
                is LoginResult.Ok -> codeSent(email, resend)
                is LoginResult.Error -> _state.update { it.copy(busy = false, errorMessage = result.message, errorKind = result.kind) }
            }
        }
    }

    private fun codeSent(email: String, resend: Boolean) {
        codeSentAt = SystemClock.elapsedRealtime()
        codeSentTo = email
        _state.update {
            it.copy(
                stage = LoginStage.CODE,
                busy = false,
                code = "",
                newCodeSent = resend,
                resendInSeconds = (RESEND_COOLDOWN_MS / 1000).toInt(),
                codeMayHaveExpired = false,
            )
        }
        startTicker()
    }

    fun verify() {
        val current = _state.value
        if (current.busy || !current.codeComplete) return
        _state.update { it.copy(busy = true, errorMessage = null, errorKind = null, newCodeSent = false) }
        scope.launch {
            when (val result = account.verifyCode(current.code)) {
                is LoginResult.Ok -> codeAccepted()
                is LoginResult.Error -> codeRefused(result)
            }
        }
    }

    private fun codeAccepted() {
        ticker?.cancel()
        codeSentTo = null
        _state.update { it.copy(code = "", resendInSeconds = 0, codeMayHaveExpired = false) }
        onLoggedIn()
    }

    private fun codeRefused(result: LoginResult.Error) {
        _state.update {
            it.copy(
                busy = false,
                // A rejected code is typed again from scratch; after a network failure the same code can be retried.
                code = if (result.kind == LoginResult.Kind.WRONG_INPUT) "" else it.code,
                errorMessage = result.message,
                errorKind = result.kind,
            )
        }
    }

    fun backToEmail() =
        _state.update {
            if (it.busy) it else it.copy(stage = LoginStage.EMAIL, code = "", errorMessage = null, errorKind = null, newCodeSent = false)
        }

    /** Back to the email step with the address kept: used when a new login is needed later in the flow. */
    fun reset() {
        ticker?.cancel()
        codeSentTo = null
        _state.update { LoginUiState(email = it.email) }
    }

    /** Counts the cooldown down, then waits to flag a code that has been lying around for long. */
    private fun startTicker() {
        ticker?.cancel()
        ticker =
            scope.launch {
                while (true) {
                    val elapsed = SystemClock.elapsedRealtime() - codeSentAt
                    val remaining = ((RESEND_COOLDOWN_MS - elapsed + 999) / 1000).coerceAtLeast(0).toInt()
                    val stale = elapsed >= CODE_MAY_EXPIRE_MS
                    _state.update { it.copy(resendInSeconds = remaining, codeMayHaveExpired = stale) }
                    if (stale) break
                    delay(if (remaining > 0) 1_000 else 15_000)
                }
            }
    }
}
