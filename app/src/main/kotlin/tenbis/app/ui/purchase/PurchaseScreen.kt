package tenbis.app.ui.purchase

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tenbis.app.R
import tenbis.app.purchase.PurchaseOffer
import tenbis.app.purchase.TenbisLauncher
import tenbis.app.ui.components.NoticeRow
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.PrimaryButtonFrame
import tenbis.app.ui.components.PrimaryLabel
import tenbis.app.ui.components.SecondaryButton
import tenbis.app.ui.components.shekel
import tenbis.app.ui.nav.AppNavigator
import tenbis.app.ui.text.Strings
import tenbis.app.ui.text.rememberStrings
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Vendor

/** What the sheet's buttons do, apart from the confirmation. */
private data class SheetActions(
    val close: () -> Unit,
    val openTenbis: () -> Unit,
    val retry: () -> Unit,
    val changeVendor: (Vendor) -> Unit,
    val toHome: () -> Unit,
    val toReconnect: () -> Unit,
)

/** The confirm button: the system prompt it opens, and what a tap on it does. */
private class ReadyActions(val confirm: BiometricConfirm, val onConfirm: () -> Unit)

/**
 * The purchase confirm sheet: what is bought, for how much, how it
 * is paid, the balance after, and a biometric confirmation. Nothing is bought without that
 * confirmation, and a purchase cannot be cancelled afterwards, which the sheet says.
 */
@Composable
fun PurchaseScreen(nav: AppNavigator, modifier: Modifier = Modifier, viewModel: PurchaseViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val text = rememberStrings()
    val confirm = rememberBiometricConfirm(onSuccess = viewModel::confirmSucceeded, onAbort = viewModel::confirmAborted)
    // While the purchase is on its way the sheet stays: leaving would hide the result.
    val buying = state is PurchaseUiState.Buying
    BackHandler(enabled = buying) { }
    val actions = sheetActions(viewModel, nav, buying, LocalContext.current)
    val ready = ReadyActions(confirm, onConfirm = { startConfirm(confirm, viewModel, text) })
    Sheet(onScrimClick = if (buying) null else actions.close, modifier) {
        SheetContent(state, actions, ready)
    }
}

private fun sheetActions(viewModel: PurchaseViewModel, nav: AppNavigator, buying: Boolean, context: Context) =
    SheetActions(
        close = { if (!buying) nav.back() },
        openTenbis = { TenbisLauncher.open(context) },
        retry = viewModel::retry,
        changeVendor = viewModel::changeVendor,
        toHome = nav::toHome,
        toReconnect = nav::toReconnect,
    )

/**
 * The first tap on the confirm button. Without a screen lock nothing can be bought; otherwise the
 * offer on screen is named in the system prompt, whose success alone buys it.
 */
private fun startConfirm(confirm: BiometricConfirm, viewModel: PurchaseViewModel, text: Strings) {
    if (confirm.method() == ConfirmMethod.NONE) {
        viewModel.showNotice(text.get(BiometricConfirm.NO_LOCK_MESSAGE))
        return
    }
    val offer = viewModel.beginConfirm() ?: return
    val opened =
        confirm.ask(
            title = text.get(R.string.confirm_title, offer.vendor.hebrewName, shekel(offer.amount)),
            subtitle = text.get(R.string.confirm_subtitle, paymentLine(text, offer)),
            description = text.get(R.string.confirm_no_undo),
        )
    if (!opened) viewModel.confirmAborted(text.get(BiometricConfirm.NOT_OPENED_MESSAGE))
}

@Composable
private fun ColumnScope.SheetContent(state: PurchaseUiState, actions: SheetActions, ready: ReadyActions) {
    when (state) {
        PurchaseUiState.Loading -> LoadingContent(onCancel = actions.close)
        is PurchaseUiState.Ready -> ReadyContent(state, ready, actions)
        is PurchaseUiState.Buying -> BuyingContent(state.offer)
        is PurchaseUiState.Success -> SuccessContent(state.offer, actions)
        is PurchaseUiState.Failed -> FailedContent(state.reason, actions)
        is PurchaseUiState.Unknown -> UnknownContent(state, actions)
        PurchaseUiState.NotEnabled -> NotEnabledContent(actions)
        is PurchaseUiState.Unavailable -> UnavailableContent(state, actions)
    }
}

@Composable
private fun ColumnScope.LoadingContent(onCancel: () -> Unit) {
    SheetTitle(stringResource(R.string.purchase_checking), live = true)
    Progress(stringResource(R.string.purchase_checking_body))
    LinkButton(stringResource(R.string.cancel), onClick = onCancel)
}

@Composable
private fun ColumnScope.ReadyContent(state: PurchaseUiState.Ready, ready: ReadyActions, actions: SheetActions) {
    SheetTitle(stringResource(if (state.inAppBuying) R.string.purchase_confirm_question else R.string.purchase_for_today))
    SummaryCard(state, actions.changeVendor)
    if (state.notice != null) WarningText(state.notice, live = true)
    if (!state.inAppBuying) {
        BuyOutsideApp(actions)
        return
    }
    ConfirmButton(state, ready)
    LinkButton(stringResource(R.string.cancel), onClick = actions.close)
    Footer(stringResource(R.string.purchase_footer))
}

@Composable
private fun WarningText(text: String, live: Boolean = false) {
    NoticeRow(container = AppColors.WarningContainer, border = AppColors.Warning) {
        Text(
            text,
            style = AppType.BodyMedium,
            color = AppColors.TextPrimary,
            modifier = Modifier.weight(1f).semantics { if (live) liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Buying inside the app is switched off: the way to buy is the 10bis app. */
@Composable
private fun ColumnScope.BuyOutsideApp(actions: SheetActions) {
    WarningText(stringResource(R.string.purchase_off_ready))
    PrimaryButton(stringResource(R.string.purchase_open_tenbis), onClick = actions.openTenbis, height = 62.dp)
    LinkButton(stringResource(R.string.purchase_close), onClick = actions.close)
    Footer(stringResource(R.string.purchase_off_footer))
}

@Composable
private fun ConfirmButton(state: PurchaseUiState.Ready, ready: ReadyActions) {
    val method = remember(ready.confirm) { ready.confirm.method() }
    // Disabled from the first tap until the prompt answers: a double tap cannot buy twice.
    PrimaryButtonFrame(onClick = ready.onConfirm, enabled = !state.confirming, height = 62.dp) {
        Icon(
            if (method == ConfirmMethod.BIOMETRIC) Icons.Outlined.Fingerprint else Icons.Outlined.Lock,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(10.dp))
        PrimaryLabel(confirmLabel(state, method))
    }
}

@Composable
@ReadOnlyComposable
private fun confirmLabel(state: PurchaseUiState.Ready, method: ConfirmMethod): String =
    when {
        state.confirming -> stringResource(R.string.purchase_waiting_confirm)
        method == ConfirmMethod.BIOMETRIC -> stringResource(R.string.purchase_confirm_biometric, shekel(state.offer.amount))
        else -> stringResource(R.string.purchase_confirm_lock, shekel(state.offer.amount))
    }

@Composable
private fun ColumnScope.BuyingContent(offer: PurchaseOffer) {
    SheetTitle(stringResource(R.string.purchase_in_progress_title), live = true)
    Progress(stringResource(R.string.purchase_buying, offer.vendor.hebrewName, shekel(offer.amount)))
}

@Composable
private fun ColumnScope.SuccessContent(offer: PurchaseOffer, actions: SheetActions) {
    SheetTitle(stringResource(R.string.notify_bought), icon = Icons.Filled.CheckCircle, tint = AppColors.Success, live = true)
    BodyText(stringResource(R.string.purchase_added, offer.vendor.hebrewName, shekel(offer.amount)))
    PrimaryButton(stringResource(R.string.purchase_to_vouchers), onClick = actions.toHome)
}

@Composable
private fun ColumnScope.FailedContent(reason: String, actions: SheetActions) {
    SheetTitle(stringResource(R.string.notify_purchase_failed), icon = Icons.Outlined.ErrorOutline, tint = AppColors.Critical, live = true)
    BodyText(reason)
    BodyText(stringResource(R.string.purchase_retry_note), quiet = true)
    PrimaryButton(stringResource(R.string.login_try_again), onClick = actions.retry)
    SecondaryButton(stringResource(R.string.purchase_open_tenbis), onClick = actions.openTenbis)
    LinkButton(stringResource(R.string.purchase_close), onClick = actions.close)
}

@Composable
private fun ColumnScope.UnknownContent(state: PurchaseUiState.Unknown, actions: SheetActions) {
    SheetTitle(
        stringResource(R.string.notify_purchase_unclear),
        icon = Icons.AutoMirrored.Outlined.HelpOutline,
        tint = AppColors.Warning,
        live = true,
    )
    BodyText(stringResource(R.string.purchase_unknown_body))
    if (state.boughtAccordingToSync) UnknownFound(actions) else UnknownNotFound(state.checked, actions)
}

@Composable
private fun ColumnScope.UnknownFound(actions: SheetActions) {
    BodyText(stringResource(R.string.purchase_unknown_found_body))
    PrimaryButton(stringResource(R.string.purchase_to_vouchers), onClick = actions.toHome)
    SecondaryButton(stringResource(R.string.purchase_open_tenbis), onClick = actions.openTenbis)
}

/** Never "try again" here: the first order may have gone through. */
@Composable
private fun ColumnScope.UnknownNotFound(checked: Boolean, actions: SheetActions) {
    BodyText(stringResource(if (checked) R.string.purchase_unknown_not_found_body else R.string.purchase_unknown_unchecked_body))
    BodyText(stringResource(R.string.purchase_no_retry), quiet = true)
    PrimaryButton(stringResource(R.string.purchase_open_tenbis), onClick = actions.openTenbis)
    LinkButton(stringResource(R.string.purchase_close), onClick = actions.close)
}

@Composable
private fun ColumnScope.NotEnabledContent(actions: SheetActions) {
    SheetTitle(stringResource(R.string.purchase_off_title), live = true)
    BodyText(stringResource(R.string.purchase_off_body))
    BodyText(stringResource(R.string.purchase_off_alternative), quiet = true)
    PrimaryButton(stringResource(R.string.purchase_open_tenbis), onClick = actions.openTenbis)
    LinkButton(stringResource(R.string.purchase_close), onClick = actions.close)
}

@Composable
private fun ColumnScope.UnavailableContent(state: PurchaseUiState.Unavailable, actions: SheetActions) {
    SheetTitle(stringResource(R.string.purchase_unavailable_title), live = true)
    BodyText(state.reason)
    if (state.needsLogin) {
        PrimaryButton(stringResource(R.string.reconnect_title), onClick = actions.toReconnect)
    } else {
        PrimaryButton(stringResource(R.string.purchase_close), onClick = actions.close)
    }
    state.otherVendors.forEach { vendor ->
        SecondaryButton(stringResource(R.string.purchase_try_vendor, vendor.hebrewName), onClick = { actions.changeVendor(vendor) })
    }
    SecondaryButton(stringResource(R.string.purchase_open_tenbis), onClick = actions.openTenbis)
    LinkButton(stringResource(R.string.purchase_check_again), onClick = actions.retry)
    if (state.needsLogin) LinkButton(stringResource(R.string.purchase_close), onClick = actions.close)
}
