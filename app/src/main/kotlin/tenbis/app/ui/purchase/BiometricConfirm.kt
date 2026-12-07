package tenbis.app.ui.purchase

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import tenbis.app.R

/** How this phone can confirm a purchase. */
internal enum class ConfirmMethod {
    /** Fingerprint / face (class 3), with the screen lock as the fallback inside the prompt. */
    BIOMETRIC,

    /** Only PIN / pattern / password. */
    SCREEN_LOCK,

    /** No screen lock at all: nothing can be bought from the app. */
    NONE,
}

/**
 * The system confirmation in front of every purchase: a strong biometric, or the screen lock when
 * there is none. Without a successful prompt the purchase callback is never called.
 */
internal class BiometricConfirm(private val activity: FragmentActivity?, private val prompt: BiometricPrompt?) {
    fun method(): ConfirmMethod {
        val context = activity ?: return ConfirmMethod.NONE
        val manager = BiometricManager.from(context)
        if (manager.canAuthenticate(authenticators()) != BiometricManager.BIOMETRIC_SUCCESS) return ConfirmMethod.NONE
        val strong = manager.canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
        return if (strong) ConfirmMethod.BIOMETRIC else ConfirmMethod.SCREEN_LOCK
    }

    /** Opens the prompt. Returns false when it could not be opened; nothing is bought then. */
    fun ask(title: String, subtitle: String, description: String): Boolean {
        val target = prompt ?: return false
        return runCatching {
            val info =
                BiometricPrompt.PromptInfo
                    .Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setDescription(description)
                    .setAllowedAuthenticators(authenticators())
                    .setConfirmationRequired(true)
                    .build()
            target.authenticate(info)
        }.isSuccess
    }

    fun cancel() {
        runCatching { prompt?.cancelAuthentication() }
    }

    companion object {
        /** Said when no prompt can be shown: no fingerprint and no screen lock. */
        val NO_LOCK_MESSAGE = R.string.biometric_no_lock
        val NOT_OPENED_MESSAGE = R.string.biometric_not_opened

        /** Strong biometric or screen lock. API 28–29 do not support that pair, so they get weak-or-lock. */
        fun authenticators(): Int =
            when (Build.VERSION.SDK_INT) {
                Build.VERSION_CODES.P, Build.VERSION_CODES.Q -> BIOMETRIC_WEAK or DEVICE_CREDENTIAL
                else -> BIOMETRIC_STRONG or DEVICE_CREDENTIAL
            }

        fun abortMessage(context: Context, errorCode: Int, errorText: CharSequence): String =
            when (errorCode) {
                BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_CANCELED ->
                    context.getString(R.string.biometric_cancelled)
                BiometricPrompt.ERROR_NO_BIOMETRICS, BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                BiometricPrompt.ERROR_HW_NOT_PRESENT, BiometricPrompt.ERROR_HW_UNAVAILABLE,
                -> context.getString(NO_LOCK_MESSAGE)
                else -> context.getString(R.string.biometric_failed, errorText)
            }
    }
}

/**
 * Binds a [BiometricPrompt] to the activity for as long as the purchase sheet is on screen.
 * Leaving the sheet cancels an open prompt, so a confirmation can never land on another screen.
 */
@Composable
internal fun rememberBiometricConfirm(onSuccess: () -> Unit, onAbort: (String) -> Unit): BiometricConfirm {
    val activity = LocalContext.current.findFragmentActivity()
    val success by rememberUpdatedState(onSuccess)
    val abort by rememberUpdatedState(onAbort)
    val confirm =
        remember(activity) {
            val prompt = activity?.let { purchasePrompt(it, onSuccess = { success() }, onAbort = { message -> abort(message) }) }
            BiometricConfirm(activity, prompt)
        }
    DisposableEffect(confirm) { onDispose { confirm.cancel() } }
    return confirm
}

private fun purchasePrompt(activity: FragmentActivity, onSuccess: () -> Unit, onAbort: (String) -> Unit): BiometricPrompt =
    BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) =
                onAbort(BiometricConfirm.abortMessage(activity, errorCode, errString))
            // onAuthenticationFailed (a finger that did not match) keeps the prompt open: nothing to do.
        },
    )

private fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return null
}
