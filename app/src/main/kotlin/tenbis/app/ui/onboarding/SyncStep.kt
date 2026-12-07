package tenbis.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.sync.SyncProgress
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.SyncError

/** Step "first sync": running → failed / nothing found / summary with the quick check. */
@Composable
internal fun SyncStep(state: OnboardingUiState, actions: SyncActions) {
    when (val sync = state.sync) {
        is FirstSync.Running -> SyncRunning(state.stepLabel(), sync.progress, onSkip = { actions.onContinue(false) })
        is FirstSync.Failed -> SyncFailed(state.stepLabel(), sync.error, actions)
        is FirstSync.Done ->
            if (sync.voucherCount == 0) SyncEmpty(state.stepLabel(), actions) else SyncSummary(state.stepLabel(), sync, actions)
    }
}

@Composable
private fun SyncRunning(stepLabel: String?, progress: SyncProgress?, onSkip: () -> Unit) {
    StepScaffold(
        StepIntro(
            stepLabel = stepLabel,
            title = stringResource(R.string.first_sync_running_title),
            body = stringResource(R.string.first_sync_running_body),
        ),
        actions = { LinkButton(stringResource(R.string.first_sync_skip), onClick = onSkip) },
    ) {
        Gap(28)
        ProgressCard(progress)
    }
}

@Composable
private fun ProgressCard(progress: SyncProgress?) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(progressText(progress), style = RowTitle, color = AppColors.TextPrimary)
        ProgressBar(progressFraction(progress))
        if (progress != null && progress.found > 0) {
            Text(stringResource(R.string.first_sync_found, progress.found), style = AppType.BodyMedium, color = AppColors.TextTertiary)
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float?) {
    val bar = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
    if (fraction == null) {
        LinearProgressIndicator(modifier = bar, color = AppColors.Live, trackColor = AppColors.Background)
    } else {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = bar,
            color = AppColors.Live,
            trackColor = AppColors.Background,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}

@Composable
@ReadOnlyComposable
private fun progressText(progress: SyncProgress?): String =
    when (progress?.step) {
        null -> stringResource(R.string.first_sync_connecting)
        "months" -> stringResource(R.string.first_sync_months, (progress.done + 1).coerceAtMost(progress.total), progress.total)
        "vouchers" -> stringResource(R.string.first_sync_vouchers, (progress.done + 1).coerceAtMost(progress.total), progress.total)
        else -> stringResource(R.string.first_sync_saving)
    }

/** Months are the quick first third; reading each voucher is the rest. Null = not started yet. */
private fun progressFraction(progress: SyncProgress?): Float? {
    progress ?: return null
    val part = if (progress.total > 0) progress.done.toFloat() / progress.total else 0f
    return when (progress.step) {
        "months" -> 0.3f * part
        "vouchers" -> 0.3f + 0.7f * part
        else -> 1f
    }.coerceIn(0f, 1f)
}

@Composable
private fun SyncFailed(stepLabel: String?, error: SyncError?, actions: SyncActions) {
    StepScaffold(
        StepIntro(stepLabel = stepLabel, title = stringResource(R.string.first_sync_failed_title), body = failedBody(error)),
        actions = { FailedButtons(error, actions) },
    ) { FailedContent(error) }
}

@Composable
@ReadOnlyComposable
private fun failedBody(error: SyncError?): String =
    when (error) {
        SyncError.OFFLINE -> stringResource(R.string.first_sync_failed_offline)
        SyncError.SESSION_EXPIRED -> stringResource(R.string.first_sync_failed_session)
        SyncError.API_CHANGED -> stringResource(R.string.first_sync_failed_api)
        null -> stringResource(R.string.first_sync_failed_unknown)
    }

@Composable
private fun ColumnScope.FailedButtons(error: SyncError?, actions: SyncActions) {
    if (error == SyncError.SESSION_EXPIRED) {
        PrimaryButton(stringResource(R.string.settings_reconnect), onClick = actions.onLoginAgain)
    } else {
        PrimaryButton(stringResource(R.string.login_try_again), onClick = actions.onRetry)
    }
    LinkButton(stringResource(R.string.first_sync_continue_without), onClick = { actions.onContinue(false) })
}

@Composable
private fun ColumnScope.FailedContent(error: SyncError?) {
    Gap(24)
    ErrorNotice(failedShort(error), offline = error == SyncError.OFFLINE)
    Gap(10)
    InfoCard(stringResource(R.string.first_sync_can_continue), icon = Icons.Outlined.Info)
}

@Composable
@ReadOnlyComposable
private fun failedShort(error: SyncError?): String =
    when (error) {
        SyncError.OFFLINE -> stringResource(R.string.first_sync_failed_offline_short)
        SyncError.SESSION_EXPIRED -> stringResource(R.string.settings_sync_failed_session)
        else -> stringResource(R.string.settings_sync_failed)
    }

@Composable
private fun SyncEmpty(stepLabel: String?, actions: SyncActions) {
    StepScaffold(
        StepIntro(
            stepLabel = stepLabel,
            title = stringResource(R.string.first_sync_empty_title),
            body = stringResource(R.string.first_sync_empty_body),
        ),
        actions = {
            PrimaryButton(stringResource(R.string.continue_label), onClick = { actions.onContinue(false) })
            LinkButton(stringResource(R.string.first_sync_again), onClick = actions.onRetry)
        },
    ) { EmptyContent() }
}

@Composable
private fun ColumnScope.EmptyContent() {
    Gap(20)
    ScannedRow()
    Gap(10)
    InfoCard(stringResource(R.string.first_sync_empty_note), icon = Icons.Outlined.Info)
}

@Composable
private fun SyncSummary(stepLabel: String?, sync: FirstSync.Done, actions: SyncActions) {
    StepScaffold(
        StepIntro(
            stepLabel = stepLabel,
            title = pluralStringResource(R.plurals.first_sync_found_count, sync.voucherCount, sync.voucherCount),
            body = summaryBody(sync),
        ),
        actions = { SummaryButtons(sync, actions) },
    ) {
        Gap(20)
        ScannedRow()
        if (sync.checks.isNotEmpty()) QuickCheck(sync.checks, actions)
    }
}

@Composable
private fun ColumnScope.SummaryButtons(sync: FirstSync.Done, actions: SyncActions) {
    PrimaryButton(stringResource(R.string.continue_label), onClick = { actions.onContinue(true) })
    if (sync.checks.isNotEmpty()) {
        LinkButton(stringResource(R.string.first_sync_skip_check), onClick = { actions.onContinue(false) })
    }
}

@Composable
private fun ColumnScope.QuickCheck(checks: List<CheckGroup>, actions: SyncActions) {
    Gap(28)
    QuickCheckIntro()
    Gap(14)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        checks.forEach { group ->
            CheckCard(group, onAnswer = { actions.onAnswer(group.key, it) }, onCount = { actions.onCount(group.key, it) })
        }
    }
    if (checks.any { it.used }) {
        Gap(10)
        Text(stringResource(R.string.first_sync_saved_on_continue), style = AppType.Caption, color = AppColors.TextSecondary)
    }
}

@Composable
private fun ColumnScope.QuickCheckIntro() {
    Text(
        stringResource(R.string.first_sync_quick_check),
        style = AppType.TitleSmall.copy(fontSize = 20.sp, lineHeight = 26.sp),
        color = AppColors.TextPrimary,
        modifier = Modifier.semantics { heading() },
    )
    Gap(6)
    Text(stringResource(R.string.first_sync_check_question), style = AppType.BodyMedium, color = AppColors.TextTertiary)
}

/**
 * "₪285 פעילים ב-19 שוברים. 37 נוספים כבר מומשו או פגו, והם בהיסטוריה." The active ones are
 * everything 10bis still lists as unused, however old; only the used ones are limited to the
 * scanned months.
 */
@Composable
@ReadOnlyComposable
private fun summaryBody(sync: FirstSync.Done): String {
    if (sync.activeCount == 0) return stringResource(R.string.first_sync_none_active)
    val active = activeText(sync)
    val rest = sync.voucherCount - sync.activeCount
    return when {
        rest <= 0 -> active
        rest == 1 -> stringResource(R.string.first_sync_rest_one, active)
        else -> stringResource(R.string.first_sync_rest_many, active, rest)
    }
}

@Composable
@ReadOnlyComposable
private fun activeText(sync: FirstSync.Done): String =
    if (sync.activeCount == 1) {
        stringResource(R.string.first_sync_active_one, shekel(sync.activeTotal))
    } else {
        stringResource(R.string.first_sync_active_many, shekel(sync.activeTotal), sync.activeCount)
    }
