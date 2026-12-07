package tenbis.app.ui.checkout

import tenbis.app.ui.nav.AppNavigator
import tenbis.core.Chain
import tenbis.core.ScanResult

/** Everything the checkout's steps can ask for. */
internal data class CheckoutActions(
    val resume: () -> Unit,
    val startOver: () -> Unit,
    val amount: AmountActions,
    val answer: (voucherId: String, result: ScanResult) -> Unit,
    val scanAnyway: (voucherId: String) -> Unit,
    val setUsed: (orderIds: List<String>, used: Boolean) -> Unit,
    val toggleDetails: (groupKey: String) -> Unit,
    val close: () -> Unit,
    val done: () -> Unit,
)

internal fun checkoutActions(model: CheckoutViewModel, nav: AppNavigator) =
    CheckoutActions(
        resume = model::resume,
        startOver = model::startOver,
        amount = AmountActions(model::setAmount, model::setChain, model::changeCount, model::showBarcodes, model::skipAmount, nav::back),
        answer = model::answer,
        scanAnyway = model::scanAnyway,
        setUsed = model::setUsed,
        toggleDetails = model::toggleDetails,
        close = nav::back,
        done = nav::toHome,
    )

/** What the amount step can ask for. */
internal data class AmountActions(
    val onAmount: (String) -> Unit,
    val onChain: (Chain) -> Unit,
    val onChangeCount: (value: Int, delta: Int) -> Unit,
    val onShowBarcodes: () -> Unit,
    val onSkipAmount: () -> Unit,
    val onClose: () -> Unit,
)
