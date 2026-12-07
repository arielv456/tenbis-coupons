package tenbis.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Settings

/** Sunday first, as the week is written in Hebrew; the numbers are ISO (Monday = 1 … Sunday = 7). */
private val WeekDays =
    listOf(
        Triple(7, R.string.day_short_sun, R.string.day_sun),
        Triple(1, R.string.day_short_mon, R.string.day_mon),
        Triple(2, R.string.day_short_tue, R.string.day_tue),
        Triple(3, R.string.day_short_wed, R.string.day_wed),
        Triple(4, R.string.day_short_thu, R.string.day_thu),
        Triple(5, R.string.day_short_fri, R.string.day_fri),
        Triple(6, R.string.day_short_sat, R.string.day_sat),
    )

@Composable
internal fun RemindersCard(settings: Settings, actions: ReminderActions, onPick: (Dialog) -> Unit) {
    SettingsCard {
        DailyReminderRows(settings, actions, onPick)
        RowDivider()
        OnOffRow(R.string.settings_expiry_title, R.string.settings_expiry_on, settings.expiryReminders, actions.expiryReminders)
        RowDivider()
        TimeRow(R.string.settings_quiet_start, settings.quietStartMinutes) { onPick(Dialog.QUIET_START) }
        RowDivider()
        TimeRow(R.string.settings_quiet_end, settings.quietEndMinutes) { onPick(Dialog.QUIET_END) }
    }
}

@Composable
private fun ColumnScope.DailyReminderRows(settings: Settings, actions: ReminderActions, onPick: (Dialog) -> Unit) {
    OnOffRow(R.string.settings_reminder_title, R.string.settings_reminder_on, settings.reminderEnabled, actions.reminderEnabled)
    RowDivider()
    TimeRow(R.string.settings_reminder_time, settings.reminderMinutes) { onPick(Dialog.REMINDER_TIME) }
    RowDivider()
    BudgetDays(settings.budgetDays, actions.budgetDay)
    RowDivider()
    OnOffRow(R.string.settings_last_call_title, R.string.settings_last_call_on, settings.lastCallEnabled, actions.lastCallEnabled)
    RowDivider()
    TimeRow(R.string.settings_last_call_time, settings.lastCallMinutes) { onPick(Dialog.LAST_CALL_TIME) }
}

/** A switch whose subtitle says "on" in its own words, or "כבויה". */
@Composable
private fun OnOffRow(
    @StringRes title: Int,
    @StringRes onText: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SwitchRow(
        title = stringResource(title),
        subtitle = stringResource(if (checked) onText else R.string.settings_off_feminine),
        checked = checked,
        onChange = onChange,
    )
}

@Composable
private fun TimeRow(
    @StringRes title: Int,
    minutes: Int,
    onClick: () -> Unit,
) {
    LinkRow(stringResource(title), Hebrew.clock(minutes), actionLabel = stringResource(R.string.settings_change_time), onClick = onClick)
}

@Composable
private fun BudgetDays(days: Set<Int>, onDay: (isoDay: Int, on: Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TitleWithHint(stringResource(R.string.settings_budget_days), stringResource(R.string.settings_budget_days_hint))
        DayChips(days, onDay)
        if (days.isEmpty()) {
            Text(stringResource(R.string.settings_no_budget_days), style = AppType.Caption, color = AppColors.Warning)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayChips(days: Set<Int>, onDay: (isoDay: Int, on: Boolean) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WeekDays.forEach { (iso, letter, name) ->
            DayChip(stringResource(letter), stringResource(name), selected = iso in days, onChange = { on -> onDay(iso, on) })
        }
    }
}
