package tenbis.app.ui.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import tenbis.app.R
import tenbis.app.notify.Notifications
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.nav.AppNavigator
import tenbis.app.ui.onboarding.SystemSettings
import tenbis.app.ui.onboarding.TimePickerDialog
import tenbis.app.ui.onboarding.WarningNotice
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Settings

internal enum class Dialog { DISCONNECT, PURCHASE_API, REMINDER_TIME, LAST_CALL_TIME, QUIET_START, QUIET_END }

/**
 * Settings tab (spec, screen table "הגדרות"): 10bis connection, reminders, purchase, phone (battery,
 * notifications) and adding a voucher by hand. The bottom bar comes from the nav graph.
 */
@Composable
internal fun SettingsScreen(nav: AppNavigator, modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val phone = rememberPhoneState(state.lastSyncOkAt)
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    val actions = remember(viewModel, nav) { settingsActions(viewModel, nav) }
    Column(modifier.fillMaxSize().background(AppColors.Background).verticalScroll(rememberScrollState())) {
        SettingsTitle()
        if (state.loaded) SettingsBody(state, phone, actions, onDialog = { dialog = it })
    }
    SettingsDialog(dialog, state.settings, actions, onClose = { dialog = null })
}

/** What Android says right now, and the clock for "לפני 5 דקות". All can change while I am in Android's settings. */
@Stable
internal class PhoneState(private val context: Context) {
    var now by mutableLongStateOf(System.currentTimeMillis())
    var batteryExempt by mutableStateOf(SystemSettings.isBatteryExempt(context))
    var canNotify by mutableStateOf(Notifications.canNotify(context))

    fun refresh() {
        now = System.currentTimeMillis()
        batteryExempt = SystemSettings.isBatteryExempt(context)
        canNotify = Notifications.canNotify(context)
    }
}

@Composable
private fun rememberPhoneState(lastSyncOkAt: Long?): PhoneState {
    val context = LocalContext.current
    val phone = remember { PhoneState(context) }
    LifecycleResumeEffect(Unit) {
        phone.refresh()
        onPauseOrDispose { }
    }
    // Keeps "לפני 5 דקות" honest while the screen stays open.
    LaunchedEffect(lastSyncOkAt) {
        while (true) {
            phone.now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    return phone
}

@Composable
private fun SettingsTitle() {
    Text(
        stringResource(R.string.settings_title),
        style = AppType.Headline.copy(letterSpacing = (-0.5).sp),
        color = AppColors.TextPrimary,
        modifier =
            Modifier
                .padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 28.dp, bottom = 14.dp)
                .semantics { heading() },
    )
}

@Composable
private fun SettingsBody(state: SettingsUiState, phone: PhoneState, actions: SettingsActions, onDialog: (Dialog) -> Unit) {
    Column(
        Modifier.padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionHeader(stringResource(R.string.settings_section_connection), first = true)
        ConnectionCard(state, phone.now, actions, onDisconnect = { onDialog(Dialog.DISCONNECT) })
        ReminderSection(state.settings, phone.canNotify, actions.reminders, onDialog)
        PurchaseSection(state, actions, onDialog)
        PhoneSection(phone)
        VoucherSection(actions.manualAdd)
    }
}

@Composable
private fun PurchaseSection(state: SettingsUiState, actions: SettingsActions, onDialog: (Dialog) -> Unit) {
    SectionHeader(stringResource(R.string.settings_section_purchase))
    PurchaseCard(
        state,
        onVendor = actions.vendor,
        onPurchaseApi = { on -> if (on) onDialog(Dialog.PURCHASE_API) else actions.purchaseApi(false) },
    )
}

@Composable
private fun Note(text: String) {
    Text(text, style = AppType.Caption, color = AppColors.TextSecondary, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun ColumnScope.ReminderSection(settings: Settings, canNotify: Boolean, actions: ReminderActions, onDialog: (Dialog) -> Unit) {
    SectionHeader(stringResource(R.string.settings_section_reminders))
    if (!canNotify) WarningNotice(stringResource(R.string.settings_notifications_blocked_warning))
    RemindersCard(settings, actions, onPick = onDialog)
    Note(stringResource(R.string.settings_quiet_note))
}

@Composable
private fun ColumnScope.PhoneSection(phone: PhoneState) {
    val context = LocalContext.current
    SectionHeader(stringResource(R.string.settings_section_phone))
    PhoneCard(
        batteryExempt = phone.batteryExempt,
        canNotify = phone.canNotify,
        onBattery = {
            if (phone.batteryExempt) SystemSettings.openBatterySettings(context) else SystemSettings.requestBatteryExemption(context)
        },
        onNotifications = { SystemSettings.openNotificationSettings(context) },
    )
}

@Composable
private fun ColumnScope.VoucherSection(onManualAdd: () -> Unit) {
    SectionHeader(stringResource(R.string.settings_section_vouchers))
    SettingsCard {
        LinkRow(stringResource(R.string.settings_manual_add), stringResource(R.string.settings_manual_add_hint), onClick = onManualAdd)
    }
}

@Composable
private fun SettingsDialog(dialog: Dialog?, settings: Settings, actions: SettingsActions, onClose: () -> Unit) {
    when (dialog) {
        Dialog.DISCONNECT, Dialog.PURCHASE_API -> ConfirmFor(dialog, actions, onClose)
        Dialog.REMINDER_TIME, Dialog.LAST_CALL_TIME, Dialog.QUIET_START, Dialog.QUIET_END -> {
            val time = timeDialog(dialog, settings, actions.reminders)
            val pick: (Int) -> Unit = { minutes ->
                time.set(minutes)
                onClose()
            }
            TimePickerDialog(stringResource(time.title), time.minutes, pick) { onClose() }
        }
        null -> Unit
    }
}

@Composable
private fun ConfirmFor(dialog: Dialog, actions: SettingsActions, onClose: () -> Unit) {
    when (dialog) {
        Dialog.DISCONNECT -> ConfirmDialog(disconnectText(), onConfirm = actions.disconnect, onDismiss = onClose)
        else -> PurchaseApiDialog(actions.purchaseApi, onClose)
    }
}

@Composable
@ReadOnlyComposable
private fun disconnectText(): ConfirmText =
    confirmText(R.string.settings_disconnect_title, R.string.settings_disconnect_text, R.string.settings_disconnect)

@Composable
private fun PurchaseApiDialog(onPurchaseApi: (Boolean) -> Unit, onClose: () -> Unit) {
    ConfirmDialog(
        confirmText(R.string.settings_purchase_api_dialog_title, R.string.settings_purchase_api_dialog_text, R.string.settings_enable),
        destructive = false,
        onConfirm = { onPurchaseApi(true) },
        onDismiss = onClose,
    )
}

@Composable
@ReadOnlyComposable
private fun confirmText(
    @StringRes title: Int,
    @StringRes text: Int,
    @StringRes confirm: Int,
) = ConfirmText(stringResource(title), stringResource(text), stringResource(confirm))

private class TimeDialog(
    @StringRes val title: Int,
    val minutes: Int,
    val set: (Int) -> Unit,
)

private fun timeDialog(dialog: Dialog, settings: Settings, actions: ReminderActions): TimeDialog =
    when (dialog) {
        Dialog.REMINDER_TIME -> TimeDialog(R.string.settings_reminder_time, settings.reminderMinutes, actions.reminderTime)
        Dialog.LAST_CALL_TIME -> TimeDialog(R.string.settings_last_call_time, settings.lastCallMinutes, actions.lastCallTime)
        Dialog.QUIET_START -> TimeDialog(R.string.settings_quiet_start, settings.quietStartMinutes, actions.quietStart)
        else -> TimeDialog(R.string.settings_quiet_end, settings.quietEndMinutes, actions.quietEnd)
    }
