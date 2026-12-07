package tenbis.app.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.sync.LoginResult
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

// The two halves of the 10bis login, shared by the onboarding (two screens) and the re-login (one screen).

/**
 * Email field with its states: not a full address yet, unknown to 10bis, offline, 10bis not answering.
 * The fields stay enabled while a request runs ([TenbisLogin] ignores the typing): disabling them would
 * drop the focus and close the keyboard just before a rejected code has to be typed again.
 */
@Composable
internal fun ColumnScope.EmailStage(state: LoginUiState, login: TenbisLogin, autoFocus: Boolean) {
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    EmailField(
        email = state.email,
        onEmailChange = login::onEmailChange,
        onSubmit = login::sendCode,
        isError = state.errorKind == LoginResult.Kind.WRONG_INPUT,
        focusRequester = focus,
    )
    EmailNote(state)
}

@Composable
private fun ColumnScope.EmailNote(state: LoginUiState) {
    val message = state.errorMessage
    if (message != null) {
        LoginError(state, message, R.string.login_check_email)
    } else if (state.email.isNotEmpty() && !state.emailLooksValid) {
        Gap(10)
        Text(
            stringResource(R.string.login_email_example, ltr("name@example.com")),
            style = AppType.BodyMedium,
            color = AppColors.TextSecondary,
        )
    }
}

@Composable
private fun ColumnScope.LoginError(
    state: LoginUiState,
    message: String,
    @StringRes wrongInputHint: Int,
) {
    Gap(14)
    ErrorNotice(
        message,
        hint = if (state.errorKind == LoginResult.Kind.WRONG_INPUT) stringResource(wrongInputHint) else null,
        offline = state.offline,
    )
}

@Composable
internal fun EmailStageButton(state: LoginUiState, login: TenbisLogin) {
    PrimaryButton(
        text =
            when {
                state.busy -> stringResource(R.string.login_sending_code)
                state.offline -> stringResource(R.string.login_try_again)
                else -> stringResource(R.string.login_send_code)
            },
        onClick = login::sendCode,
        enabled = !state.busy && state.emailLooksValid,
    )
}

/** Code field with its states: wrong code, code that may have expired, new code sent, offline. */
@Composable
internal fun ColumnScope.CodeStage(state: LoginUiState, login: TenbisLogin) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    CodeField(
        code = state.code,
        onCodeChange = login::onCodeChange,
        onSubmit = login::verify,
        isError = state.errorKind == LoginResult.Kind.WRONG_INPUT,
        focusRequester = focus,
    )
    Gap(14)
    CodeHint(state)
    CodeNote(state)
}

@Composable
private fun CodeHint(state: LoginUiState) {
    Text(
        if (state.busy && state.codeComplete) stringResource(R.string.login_checking_code) else stringResource(R.string.login_code_hint),
        style = AppType.BodyMedium,
        color = AppColors.TextSecondary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun ColumnScope.CodeNote(state: LoginUiState) {
    val message = state.errorMessage
    when {
        message != null -> LoginError(state, message, R.string.login_retype_code)
        state.newCodeSent -> {
            Gap(14)
            NewCodeSent()
        }
        state.codeMayHaveExpired -> {
            Gap(14)
            WarningNotice(stringResource(R.string.login_code_old))
        }
    }
}

@Composable
private fun NewCodeSent() {
    Row(
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Check, contentDescription = null, tint = AppColors.Success, modifier = Modifier.size(20.dp))
        Text(
            stringResource(R.string.login_new_code_sent),
            style = AppType.BodyMedium,
            color = AppColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun ColumnScope.CodeStageButtons(state: LoginUiState, login: TenbisLogin) {
    PrimaryButton(text = verifyLabel(state), onClick = login::verify, enabled = !state.busy && state.codeComplete)
    if (state.resendInSeconds > 0) {
        LinkButton(stringResource(R.string.login_resend_in, countdown(state.resendInSeconds)), onClick = {}, enabled = false)
    } else {
        LinkButton(stringResource(R.string.login_resend), onClick = login::resendCode, enabled = !state.busy)
    }
}

@Composable
@ReadOnlyComposable
private fun verifyLabel(state: LoginUiState): String =
    when {
        state.busy && state.codeComplete -> stringResource(R.string.login_verifying)
        state.busy -> stringResource(R.string.login_sending_new_code)
        state.offline && state.codeComplete -> stringResource(R.string.login_try_again)
        else -> stringResource(R.string.login_verify)
    }

/** "ariel@…": enough to recognise the account without spelling the address out. */
internal fun maskedEmail(email: String): String = ltr(email.substringBefore('@').take(24) + "@…")
