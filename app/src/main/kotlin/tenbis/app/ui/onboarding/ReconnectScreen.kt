package tenbis.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tenbis.app.R
import tenbis.app.ui.nav.AppNavigator
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/**
 * The 10bis session expired (spec, "5. התאוששות"): one screen, the stored email (editable) → code →
 * back to where I was, with a sync running behind. Vouchers and the checkout work the whole time.
 */
@Composable
internal fun ReconnectScreen(nav: AppNavigator, modifier: Modifier = Modifier, viewModel: ReconnectViewModel = hiltViewModel()) {
    val login by viewModel.login.state.collectAsStateWithLifecycle()
    val done by viewModel.done.collectAsStateWithLifecycle()
    SideEffect(done) { if (done) nav.back() }
    val onBack: () -> Unit = { goBack(login, viewModel.login, nav) }
    BackHandler(enabled = login.busy || login.stage == LoginStage.CODE, onBack = onBack)
    StepScaffold(
        StepIntro(title = stringResource(R.string.reconnect_title), body = stringResource(R.string.reconnect_body), onBack = onBack),
        modifier = modifier,
        actions = { ReconnectButtons(login, viewModel.login) },
    ) { ReconnectContent(login, viewModel.login) }
}

private fun goBack(login: LoginUiState, tenbisLogin: TenbisLogin, nav: AppNavigator) {
    when {
        login.busy -> Unit
        login.stage == LoginStage.CODE -> tenbisLogin.backToEmail()
        else -> nav.back()
    }
}

@Composable
private fun ColumnScope.ReconnectButtons(login: LoginUiState, tenbisLogin: TenbisLogin) {
    InfoCard(stringResource(R.string.session_stays_on_phone))
    when (login.stage) {
        LoginStage.EMAIL -> EmailStageButton(login, tenbisLogin)
        LoginStage.CODE -> CodeStageButtons(login, tenbisLogin)
    }
}

@Composable
private fun ColumnScope.ReconnectContent(login: LoginUiState, tenbisLogin: TenbisLogin) {
    Gap(28)
    when (login.stage) {
        LoginStage.EMAIL -> EmailStage(login, tenbisLogin, autoFocus = false)
        LoginStage.CODE -> {
            CodeSentTo(login, tenbisLogin)
            Gap(24)
            CodeStage(login, tenbisLogin)
        }
    }
}

@Composable
private fun CodeSentTo(login: LoginUiState, tenbisLogin: TenbisLogin) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.reconnect_code_by_sms), style = AppType.BodyMedium, color = AppColors.TextTertiary)
            Text(ltr(login.email), style = RowTitle, color = AppColors.TextPrimary)
        }
        SmallButton(stringResource(R.string.reconnect_change_email), onClick = tenbisLogin::backToEmail, enabled = !login.busy)
    }
}
