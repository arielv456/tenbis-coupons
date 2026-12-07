package tenbis.app.ui.purchase

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.purchase.PurchaseOffer
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.shekel
import tenbis.app.ui.text.Strings
import tenbis.app.ui.text.rememberStrings
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Vendor

/** Exactly what will be bought: one voucher, where, how much, how it is paid, what is left after. */
@Composable
internal fun SummaryCard(state: PurchaseUiState.Ready, onChangeVendor: (Vendor) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(AppColors.Background).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val choose: (Vendor) -> Unit = { vendor ->
            choosing = false
            onChangeVendor(vendor)
        }
        OfferPart(state, choosing, onToggleChoosing = { choosing = !choosing }, onChoose = choose)
        HorizontalDivider(color = AppColors.Divider)
        PaymentRows(state.offer)
    }
}

@Composable
private fun ColumnScope.OfferPart(
    state: PurchaseUiState.Ready,
    choosing: Boolean,
    onToggleChoosing: () -> Unit,
    onChoose: (Vendor) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OfferWhat(state, choosing, onToggleChoosing)
        // Yellow: the voucher being bought is money to spend.
        Text(
            shekel(state.offer.amount),
            style = AppType.Headline.copy(fontSize = 34.sp, fontWeight = FontWeight.Black),
            color = AppColors.Money,
        )
    }
    if (choosing && state.vendors.size > 1) {
        VendorChoice(state.vendors, selected = state.offer.vendor, enabled = !state.confirming, onChoose = onChoose)
    }
}

@Composable
private fun RowScope.OfferWhat(state: PurchaseUiState.Ready, choosing: Boolean, onToggleChoosing: () -> Unit) {
    val vendor = state.offer.vendor
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.purchase_one_voucher_of, vendor.hebrewName), style = AppType.BodyLarge, color = AppColors.TextPrimary)
        if (state.vendors.size > 1) {
            ChangeVendorButton(choosing, enabled = !state.confirming, onClick = onToggleChoosing)
        } else {
            Text(stringResource(R.string.purchase_only_vendor, vendor.hebrewName), style = AppType.Caption, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun ChangeVendorButton(choosing: Boolean, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = Dimens.MinTouch),
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(
            stringResource(if (choosing) R.string.purchase_close_vendor_choice else R.string.purchase_change_vendor),
            style = AppType.BodyMedium.copy(fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline),
            color = AppColors.TextPrimary,
        )
    }
}

@Composable
private fun ColumnScope.PaymentRows(offer: PurchaseOffer) {
    if (offer.fromCreditCard > 0) {
        // The daily budget is smaller than the voucher: say exactly where each shekel comes from.
        StackedRow(stringResource(R.string.purchase_how_paid), paymentLine(rememberStrings(), offer))
        SummaryRow(stringResource(R.string.purchase_budget_today), shekel(offer.dailyBalance))
    } else {
        SummaryRow(
            stringResource(R.string.purchase_from_budget),
            stringResource(R.string.purchase_of_total, shekel(offer.fromBudget), shekel(offer.dailyBalance)),
        )
    }
    SummaryRow(stringResource(R.string.purchase_balance_after), shekel(offer.balanceAfter))
}

private val SummaryValue = AppType.BodyMedium.copy(fontWeight = FontWeight.SemiBold)

@Composable
private fun StackedRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = AppType.BodyMedium, color = AppColors.TextSecondary)
        Text(value, style = SummaryValue, color = AppColors.TextPrimary)
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, style = AppType.BodyMedium, color = AppColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = SummaryValue, color = AppColors.TextPrimary, textAlign = TextAlign.End)
    }
}

/** The vendors the app knows how to buy. The chosen one is marked with a tick and the word "נבחר". */
@Composable
private fun VendorChoice(vendors: List<Vendor>, selected: Vendor, enabled: Boolean, onChoose: (Vendor) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        vendors.forEach { vendor ->
            val isSelected = vendor == selected
            VendorOption(vendor, isSelected, enabled, onClick = { if (!isSelected) onChoose(vendor) })
        }
    }
}

@Composable
private fun VendorOption(vendor: Vendor, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.vendorOption(selected, enabled, onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(vendor.hebrewName, style = AppType.BodyLarge, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
        if (selected) {
            Text(stringResource(R.string.purchase_selected), style = AppType.CaptionBold, color = AppColors.Accent)
            Icon(Icons.Filled.Check, contentDescription = null, tint = AppColors.Accent, modifier = Modifier.size(20.dp))
        }
    }
}

private fun Modifier.vendorOption(selected: Boolean, enabled: Boolean, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(Dimens.SmallRadius)
    return fillMaxWidth()
        .heightIn(min = Dimens.MinTouch)
        .clip(shape)
        .background(AppColors.Surface)
        .border(1.5.dp, if (selected) AppColors.Accent else AppColors.OutlineStrong, shape)
        .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 10.dp)
}

/** "₪14 מתקציב תן ביס + ₪1 מכרטיס האשראי", or only the budget part when the budget covers it all. */
internal fun paymentLine(text: Strings, offer: PurchaseOffer): String =
    if (offer.fromCreditCard > 0) {
        text.get(R.string.payment_budget_and_card, shekel(offer.fromBudget), shekel(offer.fromCreditCard))
    } else {
        text.get(R.string.payment_budget, shekel(offer.fromBudget))
    }
