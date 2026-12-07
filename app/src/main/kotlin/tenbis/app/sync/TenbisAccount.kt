package tenbis.app.sync

import kotlinx.coroutines.withContext
import tenbis.app.R
import tenbis.app.data.DeviceStateStore
import tenbis.app.data.SessionStore
import tenbis.app.di.AppDispatchers
import tenbis.app.ui.text.Strings
import tenbis.client.CodeRequest
import tenbis.client.TenbisRemote
import tenbis.client.TenbisResult
import javax.inject.Inject
import javax.inject.Singleton

/** What the login screens need to know about a failed step, already in words. */
sealed interface LoginResult {
    data object Ok : LoginResult

    data class Error(val message: String, val kind: Kind) : LoginResult

    enum class Kind { WRONG_INPUT, OFFLINE, TENBIS_BROKEN }
}

/**
 * The 10bis account on this device: log in with a one-time code, or disconnect.
 * Keeps [DeviceStateStore] truthful about who is signed in.
 */
@Singleton
class TenbisAccount
    @Inject
    constructor(
        private val remote: TenbisRemote,
        private val sessionStore: SessionStore,
        private val device: DeviceStateStore,
        private val text: Strings,
        private val dispatchers: AppDispatchers,
    ) {
        private var pendingCode: Pair<String, CodeRequest>? = null

        /** Step 1 of login: asks 10bis to send the one-time code. */
        suspend fun requestCode(email: String): LoginResult =
            withContext(dispatchers.io) {
                when (val result = remote.requestCode(email.trim())) {
                    is TenbisResult.Ok -> {
                        pendingCode = email.trim() to result.value
                        LoginResult.Ok
                    }
                    else -> result.toLoginError(text.get(R.string.login_unknown_email))
                }
            }

        /** Step 2 of login: the code from the SMS / email. */
        suspend fun verifyCode(code: String): LoginResult =
            withContext(dispatchers.io) {
                val (email, request) =
                    pendingCode
                        ?: return@withContext LoginResult.Error(text.get(R.string.login_request_new_code), LoginResult.Kind.WRONG_INPUT)
                when (val result = remote.verifyCode(email, request, code.trim())) {
                    is TenbisResult.Ok -> {
                        pendingCode = null
                        signedIn(email, result.value.firstName)
                        LoginResult.Ok
                    }
                    else -> result.toLoginError(text.get(R.string.login_wrong_code))
                }
            }

        private suspend fun signedIn(email: String, firstName: String?) {
            device.update { it.copy(tenbisEmail = email, tenbisFirstName = firstName, sessionExpired = false, sessionAlertShown = false) }
        }

        private fun TenbisResult<*>.toLoginError(rejectedFallback: String): LoginResult.Error =
            when (this) {
                is TenbisResult.Rejected -> LoginResult.Error(message ?: rejectedFallback, LoginResult.Kind.WRONG_INPUT)
                is TenbisResult.Unauthorized -> LoginResult.Error(rejectedFallback, LoginResult.Kind.WRONG_INPUT)
                is TenbisResult.Offline -> LoginResult.Error(text.get(R.string.login_offline), LoginResult.Kind.OFFLINE)
                else -> LoginResult.Error(text.get(R.string.login_tenbis_broken), LoginResult.Kind.TENBIS_BROKEN)
            }

        /** Forgets the 10bis session on this device. Vouchers and marks stay. */
        suspend fun disconnect() {
            sessionStore.clear()
            device.update { it.copy(tenbisEmail = null, tenbisFirstName = null, sessionExpired = false, sessionAlertShown = false) }
        }
    }
