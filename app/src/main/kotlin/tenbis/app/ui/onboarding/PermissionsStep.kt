package tenbis.app.ui.onboarding

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import tenbis.app.R
import tenbis.app.notify.Notifications
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.components.Pill
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/** Last numbered step: notification permission, the daily reminder time, the battery exemption. All optional. */
@Composable
internal fun PermissionsStep(state: OnboardingUiState, actions: PermissionActions) {
    val setup = rememberSetupState()
    var pickingTime by remember { mutableStateOf(false) }
    StepScaffold(
        permissionsIntro(state),
        actions = { PrimaryButton(stringResource(R.string.continue_label), onClick = actions.onContinue) },
    ) {
        Gap(24)
        SetupCards(setup, state.reminderMinutes, onPickTime = { pickingTime = true })
    }
    if (pickingTime) ReminderTimeDialog(state.reminderMinutes, onPick = actions.onReminderTime, onClose = { pickingTime = false })
}

@Composable
private fun permissionsIntro(state: OnboardingUiState): StepIntro =
    StepIntro(
        stepLabel = state.stepLabel(),
        title = stringResource(R.string.permissions_title),
        body = stringResource(R.string.permissions_body),
    )

@Composable
private fun ReminderTimeDialog(minutes: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    val confirm: (Int) -> Unit = { picked ->
        onPick(picked)
        onClose()
    }
    TimePickerDialog(stringResource(R.string.settings_reminder_time), minutes, confirm, onDismiss = onClose)
}

/** What the system says right now. Both can change while I am in the system dialogs or settings. */
@Stable
private class SetupState(private val context: Context) {
    var canNotify by mutableStateOf(Notifications.canNotify(context))
    var batteryExempt by mutableStateOf(SystemSettings.isBatteryExempt(context))

    /** After one refusal Android may not show its dialog again; the button then leads to the system setting. */
    var refused by mutableStateOf(false)

    fun refresh() {
        canNotify = Notifications.canNotify(context)
        batteryExempt = SystemSettings.isBatteryExempt(context)
    }
}

@Composable
private fun rememberSetupState(): SetupState {
    val context = LocalContext.current
    val setup = remember { SetupState(context) }
    LifecycleResumeEffect(Unit) {
        setup.refresh()
        onPauseOrDispose { }
    }
    return setup
}

@Composable
private fun SetupCards(setup: SetupState, reminderMinutes: Int, onPickTime: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NotificationsCard(setup)
        ReminderCard(reminderMinutes, onPickTime)
        BatteryCard(setup.batteryExempt)
    }
}

@Composable
private fun ReminderCard(reminderMinutes: Int, onPickTime: () -> Unit) {
    SetupCard(
        SetupInfo(
            title = stringResource(R.string.permissions_daily_reminder),
            status = Hebrew.clock(reminderMinutes),
            ok = null,
            text = stringResource(R.string.permissions_reminder_text),
        ),
        action = stringResource(R.string.permissions_change_time),
        onAction = onPickTime,
    )
}

private fun canAskNotifications(refused: Boolean) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !refused

@Composable
private fun NotificationsCard(setup: SetupState) {
    val askOrOpen = rememberAskNotifications(setup)
    SetupCard(
        notificationsInfo(setup.canNotify),
        action = notificationsAction(setup.canNotify, canAskNotifications(setup.refused)),
        onAction = askOrOpen,
    )
}

/** Asks for the permission while Android still shows its dialog, and opens the system setting after that. */
@Composable
private fun rememberAskNotifications(setup: SetupState): () -> Unit {
    val context = LocalContext.current
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            setup.canNotify = Notifications.canNotify(context)
            setup.refused = !granted
        }
    return {
        when {
            canAskNotifications(setup.refused) -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> SystemSettings.openNotificationSettings(context)
        }
    }
}

@Composable
@ReadOnlyComposable
private fun notificationsInfo(canNotify: Boolean) =
    SetupInfo(
        title = stringResource(R.string.settings_notifications),
        status = stringResource(if (canNotify) R.string.permissions_allowed else R.string.permissions_not_allowed),
        ok = canNotify,
        text = stringResource(R.string.permissions_notifications_text),
    )

@Composable
@ReadOnlyComposable
private fun notificationsAction(canNotify: Boolean, canAsk: Boolean): String? =
    when {
        canNotify -> null
        canAsk -> stringResource(R.string.permissions_allow_notifications)
        else -> stringResource(R.string.settings_notifications_open)
    }

@Composable
private fun BatteryCard(batteryExempt: Boolean) {
    val context = LocalContext.current
    SetupCard(
        SetupInfo(
            title = stringResource(R.string.settings_battery),
            status = stringResource(if (batteryExempt) R.string.permissions_exempt else R.string.settings_battery_not_exempt),
            ok = batteryExempt,
            text = stringResource(R.string.permissions_battery_text),
        ),
        action = if (batteryExempt) null else stringResource(R.string.settings_battery_exempt),
        onAction = { SystemSettings.requestBatteryExemption(context) },
    )
}

/** @param ok true = done (green stamp), false = still missing (dashed stamp), null = just a value */
private data class SetupInfo(val title: String, val status: String, val ok: Boolean?, val text: String)

/** @param action label of the button, or null when there is nothing left to do */
@Composable
private fun SetupCard(info: SetupInfo, action: String?, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SetupHeader(info)
        Text(info.text, style = AppType.BodyMedium, color = AppColors.TextTertiary)
        if (action != null) SmallButton(action, onClick = onAction, modifier = Modifier.fillMaxWidth(), filled = info.ok == false)
    }
}

@Composable
private fun SetupHeader(info: SetupInfo) {
    Row(
        Modifier.semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(info.title, style = RowTitle, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
        when (info.ok) {
            true -> Pill(info.status, color = AppColors.Live)
            false -> Pill(info.status, color = AppColors.TextPrimary, dashed = true)
            null -> Pill(info.status, color = AppColors.TextPrimary)
        }
    }
}
