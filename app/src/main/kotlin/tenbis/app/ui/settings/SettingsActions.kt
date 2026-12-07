package tenbis.app.ui.settings

import tenbis.app.ui.nav.AppNavigator
import tenbis.core.Vendor

/** Everything the settings cards can ask for. The cards get these, never the ViewModel. */
internal data class SettingsActions(
    val sync: () -> Unit,
    val reconnect: () -> Unit,
    val disconnect: () -> Unit,
    val reminders: ReminderActions,
    val vendor: (Vendor) -> Unit,
    val purchaseApi: (Boolean) -> Unit,
    val manualAdd: () -> Unit,
)

internal data class ReminderActions(
    val reminderEnabled: (Boolean) -> Unit,
    val reminderTime: (minutes: Int) -> Unit,
    val budgetDay: (isoDay: Int, on: Boolean) -> Unit,
    val lastCallEnabled: (Boolean) -> Unit,
    val lastCallTime: (minutes: Int) -> Unit,
    val expiryReminders: (Boolean) -> Unit,
    val quietStart: (minutes: Int) -> Unit,
    val quietEnd: (minutes: Int) -> Unit,
)

private fun reminderActions(model: SettingsViewModel) =
    ReminderActions(
        reminderEnabled = model::setReminderEnabled,
        reminderTime = model::setReminderTime,
        budgetDay = model::setBudgetDay,
        lastCallEnabled = model::setLastCallEnabled,
        lastCallTime = model::setLastCallTime,
        expiryReminders = model::setExpiryReminders,
        quietStart = model::setQuietStart,
        quietEnd = model::setQuietEnd,
    )

internal fun settingsActions(model: SettingsViewModel, nav: AppNavigator) =
    SettingsActions(
        sync = model::syncNow,
        reconnect = nav::toReconnect,
        disconnect = model::disconnect,
        reminders = reminderActions(model),
        vendor = model::setPreferredVendor,
        purchaseApi = model::setPurchaseApiEnabled,
        manualAdd = nav::toManualAdd,
    )
