package tenbis.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tenbis.app.R
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.StubCount
import tenbis.app.ui.components.StubTicket
import tenbis.app.ui.components.TicketLook
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/**
 * First run (spec, "1. הצטרפות"): welcome → 10bis email and one-time code → first sync with the
 * quick check of old vouchers → reminders and permissions → widget offer → [onFinish]. From the first sync on, every screen has a way forward.
 */
@Composable
internal fun OnboardingFlow(onFinish: () -> Unit, modifier: Modifier = Modifier, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val login by viewModel.login.state.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onFinish) { onboardingActions(viewModel, onFinish) }
    Box(modifier.fillMaxSize().background(AppColors.Background)) {
        if (state.ready) StepContent(state, login, viewModel.login, actions)
    }
}

private val StepsWithBack = setOf(OnboardingStep.TENBIS, OnboardingStep.WIDGET)

@Composable
private fun StepContent(state: OnboardingUiState, login: LoginUiState, tenbisLogin: TenbisLogin, actions: OnboardingActions) {
    BackHandler(enabled = state.step in StepsWithBack, onBack = actions.back)
    when (state.step) {
        OnboardingStep.WELCOME -> WelcomeStep(onStart = actions.start)
        OnboardingStep.TENBIS ->
            when (login.stage) {
                LoginStage.EMAIL -> EmailStep(state, login, tenbisLogin, actions.back)
                LoginStage.CODE -> CodeStep(state, login, tenbisLogin, actions.back)
            }
        OnboardingStep.SYNC -> SyncStep(state, actions.sync)
        OnboardingStep.PERMISSIONS -> PermissionsStep(state, actions.permissions)
        OnboardingStep.WIDGET -> WidgetStep(onBack = actions.back, onFinish = actions.finish)
    }
}

@Composable
private fun EmailStep(state: OnboardingUiState, login: LoginUiState, tenbisLogin: TenbisLogin, onBack: () -> Unit) {
    LoginStep(
        StepIntro(
            stepLabel = state.stepLabel(),
            title = stringResource(R.string.onboarding_email_title),
            body = stringResource(R.string.onboarding_email_body),
            onBack = onBack,
        ),
        button = { EmailStageButton(login, tenbisLogin) },
    ) { EmailStage(login, tenbisLogin, autoFocus = login.email.isEmpty()) }
}

@Composable
private fun CodeStep(state: OnboardingUiState, login: LoginUiState, tenbisLogin: TenbisLogin, onBack: () -> Unit) {
    LoginStep(
        StepIntro(
            stepLabel = state.stepLabel(),
            title = stringResource(R.string.onboarding_code_title),
            body = stringResource(R.string.onboarding_code_body, CODE_LENGTH, maskedEmail(login.email)),
            onBack = onBack,
        ),
        button = { CodeStageButtons(login, tenbisLogin) },
    ) { CodeStage(login, tenbisLogin) }
}

@Composable
private fun LoginStep(intro: StepIntro, button: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    StepScaffold(
        intro,
        actions = {
            InfoCard(stringResource(R.string.session_stays_on_phone))
            button()
        },
    ) {
        Gap(32)
        content()
    }
}

@Composable
private fun WelcomeStep(onStart: () -> Unit) {
    PinnedStepScaffold(
        StepIntro(
            stepLabel = stringResource(R.string.app_name),
            title = stringResource(R.string.welcome_title),
            body = stringResource(R.string.welcome_body),
        ),
        actions = { PrimaryButton(stringResource(R.string.welcome_start), onClick = onStart) },
    ) {
        Gap(28)
        WelcomeTicket()
        Gap(20)
        Features()
    }
}

@Composable
private fun Features() {
    Column {
        Feature(stringResource(R.string.welcome_checkout_title), stringResource(R.string.welcome_checkout_text))
        HorizontalDivider(color = AppColors.Divider)
        Feature(stringResource(R.string.welcome_active_title), stringResource(R.string.welcome_active_text))
        HorizontalDivider(color = AppColors.Divider)
        Feature(stringResource(R.string.welcome_reminder_title), stringResource(R.string.welcome_reminder_text))
        Gap(12)
        InfoCard(stringResource(R.string.session_stays_on_phone))
    }
}

/** What the app is for, drawn as what it shows: a yellow tear-off ticket for a ₪180 shop. Illustration only. */
@Composable
private fun WelcomeTicket() {
    StubTicket(
        modifier = Modifier.clearAndSetSemantics { }.heightIn(min = 96.dp),
        look = TicketLook(container = AppColors.Money, perforation = AppColors.OnAccent),
        main = {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("\u200f${shekel(180)}", style = AppType.DisplaySmall.copy(fontSize = 40.sp), color = AppColors.OnAccent, maxLines = 1)
                Text(stringResource(R.string.welcome_ticket_caption), style = AppType.CaptionBold, color = AppColors.OnAccent)
            }
        },
        stub = { StubCount(12, 180, color = AppColors.OnAccent, quiet = AppColors.OnAccent) },
    )
}

/** One line of what the app does: a plain row on the ground, no icon tile, no card. */
@Composable
private fun Feature(title: String, text: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 14.dp).semantics(mergeDescendants = true) { },
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = RowTitle, color = AppColors.TextPrimary)
            Text(text, style = AppType.BodyMedium, color = AppColors.TextTertiary)
        }
    }
}

/** A check mark and a sentence saying what is done. Announced when it appears. */
@Composable
private fun DoneRow(text: String) {
    Row(
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckTile()
        Text(text, style = AppType.BodyMedium, color = AppColors.TextBody, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun WidgetStep(onBack: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    val canPin = remember { SystemSettings.canPinWidget(context) }
    var requested by remember { mutableStateOf<Boolean?>(null) }
    StepScaffold(
        StepIntro(
            title = stringResource(R.string.widget_step_title),
            body = stringResource(R.string.widget_step_body),
            onBack = onBack,
        ),
        actions = {
            WidgetButtons(canPin && requested != true, onAdd = { requested = SystemSettings.requestPinWidget(context) }, onFinish)
        },
    ) { WidgetBody(canPin, requested) }
}

@Composable
private fun ColumnScope.WidgetButtons(offerPin: Boolean, onAdd: () -> Unit, onFinish: () -> Unit) {
    if (offerPin) {
        PrimaryButton(stringResource(R.string.widget_step_add), onClick = onAdd)
        LinkButton(stringResource(R.string.widget_step_not_now), onClick = onFinish)
    } else {
        PrimaryButton(stringResource(R.string.widget_step_home), onClick = onFinish)
    }
}

@Composable
private fun ColumnScope.WidgetBody(canPin: Boolean, requested: Boolean?) {
    Gap(28)
    InfoCard(
        stringResource(if (canPin) R.string.widget_step_confirm_hint else R.string.widget_step_unsupported),
        icon = Icons.Outlined.Widgets,
    )
    WidgetResult(requested)
}

@Composable
private fun ColumnScope.WidgetResult(requested: Boolean?) {
    when (requested) {
        true -> {
            Gap(14)
            DoneRow(stringResource(R.string.widget_step_requested))
        }
        false -> {
            Gap(14)
            WarningNotice(stringResource(R.string.widget_step_refused))
        }
        null -> Unit
    }
}
