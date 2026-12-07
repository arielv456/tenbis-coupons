package tenbis.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.shekel
import tenbis.app.ui.onboarding.Choice
import tenbis.app.ui.onboarding.RowTitle
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Vendor

// --- Purchase ---------------------------------------------------------------------------------

@Composable
internal fun PurchaseCard(state: SettingsUiState, onVendor: (Vendor) -> Unit, onPurchaseApi: (Boolean) -> Unit) {
    SettingsCard {
        VendorPicker(state.settings.preferredVendor, onVendor)
        RowDivider()
        AmountRow(state.settings.purchaseAmount)
        RowDivider()
        BiometricNote()
        RowDivider()
        PurchaseApiRow(state.purchaseApiEnabled, onPurchaseApi)
    }
}

@Composable
private fun PurchaseApiRow(enabled: Boolean, onChange: (Boolean) -> Unit) {
    SwitchRow(
        title = stringResource(R.string.settings_purchase_api_title),
        subtitle = purchaseApiState(enabled),
        checked = enabled,
        onChange = onChange,
        badge = stringResource(R.string.settings_developers),
    )
}

@Composable
@ReadOnlyComposable
private fun purchaseApiState(enabled: Boolean): String =
    stringResource(if (enabled) R.string.settings_purchase_api_on else R.string.settings_purchase_api_off)

@Composable
private fun VendorPicker(preferred: Vendor, onVendor: (Vendor) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TitleWithHint(stringResource(R.string.settings_vendor), stringResource(R.string.settings_vendor_hint))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Vendor.SHUFERSAL, Vendor.VICTORY).forEach { vendor ->
                val half = Modifier.weight(1f).fillMaxHeight()
                Choice(vendor.hebrewName, selected = preferred == vendor, onClick = { onVendor(vendor) }, modifier = half)
            }
        }
    }
}

@Composable
private fun AmountRow(amount: Int) {
    Row(
        Modifier.fillMaxWidth().rowSize().semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.settings_amount), style = RowTitle, color = AppColors.TextPrimary)
            Text(stringResource(R.string.settings_amount_hint), style = AppType.Caption, color = AppColors.TextSecondary)
        }
        Text(shekel(amount), style = AppType.Section.copy(fontWeight = FontWeight.ExtraBold), color = AppColors.TextPrimary)
    }
}

@Composable
private fun BiometricNote() {
    Row(
        Modifier.fillMaxWidth().rowSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, tint = AppColors.TextSecondary, modifier = Modifier.size(20.dp))
        Text(
            stringResource(R.string.settings_biometric_note),
            style = AppType.BodyMedium,
            color = AppColors.TextTertiary,
            modifier = Modifier.weight(1f),
        )
    }
}
