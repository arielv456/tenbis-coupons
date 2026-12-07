package tenbis.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.LargePill
import tenbis.app.ui.onboarding.RowTitle
import tenbis.app.ui.onboarding.SmallButton
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

// --- Phone ------------------------------------------------------------------------------------

@Composable
internal fun PhoneCard(batteryExempt: Boolean, canNotify: Boolean, onBattery: () -> Unit, onNotifications: () -> Unit) {
    SettingsCard {
        BatteryBlock(batteryExempt, onBattery)
        RowDivider()
        NotificationsBlock(canNotify, onNotifications)
    }
}

@Composable
private fun BatteryBlock(batteryExempt: Boolean, onBattery: () -> Unit) {
    PhoneBlock(
        StatusText(
            title = stringResource(R.string.settings_battery),
            subtitle = stringResource(if (batteryExempt) R.string.settings_battery_ok else R.string.settings_battery_bad),
            status = stringResource(if (batteryExempt) R.string.settings_ok else R.string.settings_battery_not_exempt),
        ),
        ok = batteryExempt,
        action = stringResource(if (batteryExempt) R.string.settings_battery_open else R.string.settings_battery_exempt),
        onAction = onBattery,
    )
}

@Composable
private fun NotificationsBlock(canNotify: Boolean, onNotifications: () -> Unit) {
    PhoneBlock(
        StatusText(
            title = stringResource(R.string.settings_notifications),
            subtitle = stringResource(if (canNotify) R.string.settings_notifications_ok else R.string.settings_notifications_bad),
            status = stringResource(if (canNotify) R.string.settings_ok else R.string.settings_notifications_blocked),
        ),
        ok = canNotify,
        action = stringResource(R.string.settings_notifications_open),
        onAction = onNotifications,
    )
}

private data class StatusText(val title: String, val subtitle: String, val status: String)

@Composable
private fun PhoneBlock(text: StatusText, ok: Boolean, action: String, onAction: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        StatusRow(text, ok)
        SmallButton(action, onClick = onAction, modifier = Modifier.fillMaxWidth(), filled = !ok)
    }
}

@Composable
private fun StatusRow(text: StatusText, ok: Boolean) {
    Row(
        Modifier.semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusWords(text)
        if (ok) {
            LargePill(text.status, color = AppColors.OnAccent, container = AppColors.Success)
        } else {
            LargePill(text.status, color = AppColors.Warning, container = AppColors.WarningContainer)
        }
    }
}

@Composable
private fun RowScope.StatusWords(text: StatusText) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text.title, style = RowTitle, color = AppColors.TextPrimary)
        Text(text.subtitle, style = AppType.Caption, color = AppColors.TextSecondary)
    }
}

/** Decorative: the state is always written next to it. */
@Composable
internal fun StatusDot(color: Color) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(color).clearAndSetSemantics { })
}
