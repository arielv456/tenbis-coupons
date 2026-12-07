package tenbis.app.ui.purchase

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tenbis.app.data.AppStore
import tenbis.app.runSuspendCatching
import tenbis.app.data.DeviceState
import tenbis.app.data.DeviceStateStore
import tenbis.app.notify.Notifications
import tenbis.app.purchase.BuyResult
import tenbis.app.purchase.OfferResult
import tenbis.app.purchase.PurchaseManager
import tenbis.app.purchase.VoucherDishes
import tenbis.app.purchase.PurchaseOffer
import tenbis.core.IsraelZone
import tenbis.core.Vendor
import java.time.LocalDate
import javax.inject.Inject
import tenbis.app.R

/** What the purchase confirm sheet shows. Every state is written out in words on the sheet. */
sealed interface PurchaseUiState {
    /** The balance is being re-checked at 10bis. */
    data object Loading : PurchaseUiState

    /**
     * Nothing can be bought right now.
     * @param needsLogin the 10bis session is gone, so "reconnect" is offered
     * @param otherVendors vendors that can be bought when the chosen one cannot
     */
    data class Unavailable(
        val reason: String,
        val needsLogin: Boolean = false,
        val otherVendors: List<Vendor> = emptyList(),
    ) : PurchaseUiState

    /**
     * The offer, waiting for my confirmation.
     * @param vendors the vendors the app knows how to buy at this amount
     * @param inAppBuying false while buying inside the app is still switched off
     * @param confirming true from the first tap on the confirm button until the biometric prompt answers
     * @param notice why the last confirmation did not go through, or that the offer was refreshed
     */
    data class Ready(
        val offer: PurchaseOffer,
        val vendors: List<Vendor>,
        val inAppBuying: Boolean,
        val confirming: Boolean = false,
        val notice: String? = null,
    ) : PurchaseUiState

    data class Buying(val offer: PurchaseOffer) : PurchaseUiState
    data class Success(val offer: PurchaseOffer) : PurchaseUiState
    data class Failed(val reason: String) : PurchaseUiState

    /** The purchase may have gone through. Never retried from here. [checked]: a sync afterwards could look. */
    data class Unknown(val boughtAccordingToSync: Boolean, val checked: Boolean) : PurchaseUiState

    /** Buying inside the app is switched off; nothing was sent to 10bis. */
    data object NotEnabled : PurchaseUiState
}

/**
 * The purchase confirm sheet (spec, "קנייה יומית" step 4 and the "אישור קנייה" row).
 *
 * Safety rules kept here:
 *  - [PurchaseManager.buy] is called from one place only, [confirmSucceeded], which the screen calls
 *    from the biometric prompt's success callback and which does nothing unless [beginConfirm] ran first.
 *  - what is bought is the offer that was on screen when I confirmed, never a newer one.
 *  - no automatic purchase and no retry: after "unknown" the sheet can only be closed.
 */
@HiltViewModel
class PurchaseViewModel @Inject constructor(
    private val purchaseManager: PurchaseManager,
    private val store: AppStore,
    private val device: DeviceStateStore,
    /** Outlives the screen: a purchase that started must finish and be recorded even if I leave. */
    private val appScope: CoroutineScope,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow<PurchaseUiState>(PurchaseUiState.Loading)
    val state: StateFlow<PurchaseUiState> = _state.asStateFlow()

    private var offerJob: Job? = null
    private var offerAt = 0L

    @Volatile private var cleared = false

    init {
        // Opening this sheet counts as touching today's reminder: no "last call" later today.
        Notifications.cancelBalance(context)
        viewModelScope.launch {
            runSuspendCatching { device.update { it.copy(reminderTouchedDay = LocalDate.now(IsraelZone).toString()) } }
        }
        load()
    }

    /** "נסה שוב" / "בדוק שוב": checks the balance again and builds a fresh offer. Buys nothing. */
    fun retry() {
        val current = _state.value
        if (current is PurchaseUiState.Loading || current is PurchaseUiState.Buying) return
        if (current is PurchaseUiState.Unknown || current is PurchaseUiState.Success) return
        load()
    }

    fun changeVendor(vendor: Vendor) {
        val current = _state.value
        val allowed = when (current) {
            is PurchaseUiState.Ready -> !current.confirming && vendor in current.vendors && vendor != current.offer.vendor
            is PurchaseUiState.Unavailable -> vendor in current.otherVendors
            else -> false
        }
        if (allowed) load(vendor)
    }

    /**
     * The first tap on the confirm button. Returns the offer to name in the biometric prompt, or null
     * when no prompt should open: a tap is already being handled, or the offer was too old and is
     * being checked again.
     */
    fun beginConfirm(): PurchaseOffer? {
        val current = _state.value as? PurchaseUiState.Ready ?: return null
        if (current.confirming || !current.inAppBuying) return null
        if (System.currentTimeMillis() - offerAt > OFFER_MAX_AGE_MS) {
            load(current.offer.vendor, notice = context.getString(R.string.purchase_rechecked))
            return null
        }
        return if (_state.compareAndSet(current, current.copy(confirming = true, notice = null))) current.offer else null
    }

    /** The biometric prompt was cancelled, failed, or could not open. Nothing was bought. */
    fun confirmAborted(message: String) {
        _state.update { if (it is PurchaseUiState.Ready) it.copy(confirming = false, notice = message) else it }
    }

    /** A message on the offer when no prompt was opened at all (no screen lock on the phone). */
    fun showNotice(message: String) = confirmAborted(message)

    /** Call only from the biometric prompt's success callback. */
    fun confirmSucceeded() {
        val current = _state.value as? PurchaseUiState.Ready ?: return
        if (!current.confirming) return
        val offer = current.offer
        if (!_state.compareAndSet(current, PurchaseUiState.Buying(offer))) return
        appScope.launch {
            // Something broke in the app, maybe after the order was sent, and nothing was checked:
            // unknown, never retried.
            val result = runSuspendCatching { purchaseManager.buy(offer) }.getOrElse { UNCHECKED }
            _state.value = afterBuying(offer, result)
            if (!onScreen()) announce(offer, result)
        }
    }

    private fun afterBuying(offer: PurchaseOffer, result: BuyResult): PurchaseUiState =
        when (result) {
            BuyResult.Success -> PurchaseUiState.Success(offer)
            is BuyResult.Failed -> PurchaseUiState.Failed(result.reason)
            is BuyResult.Unknown -> PurchaseUiState.Unknown(result.boughtAccordingToSync, result.checked)
            BuyResult.NotEnabled -> PurchaseUiState.NotEnabled
        }

    override fun onCleared() {
        cleared = true
    }

    private fun load(vendor: Vendor? = null, notice: String? = null) {
        offerJob?.cancel()
        _state.value = PurchaseUiState.Loading
        offerJob = viewModelScope.launch {
            val result = runSuspendCatching { purchaseManager.offer(vendor) }
                .getOrElse { OfferResult.Unavailable(context.getString(R.string.purchase_check_failed)) }
            val deviceState = runSuspendCatching { device.now() }.getOrNull()
            _state.value = when (result) {
                is OfferResult.Ready -> ready(result.offer, deviceState, notice)
                is OfferResult.Unavailable -> unavailable(result.reason, vendor, deviceState)
            }
        }
    }

    private fun ready(offer: PurchaseOffer, deviceState: DeviceState?, notice: String?): PurchaseUiState {
        offerAt = System.currentTimeMillis()
        return PurchaseUiState.Ready(
            offer = offer,
            vendors = supportedVendors(offer.amount),
            inAppBuying = deviceState?.purchaseApiEnabled == true,
            notice = notice,
        )
    }

    private suspend fun unavailable(reason: String, vendor: Vendor?, deviceState: DeviceState?): PurchaseUiState {
        val settings = runSuspendCatching { store.settings.first() }.getOrNull()
        return PurchaseUiState.Unavailable(
            reason = reason,
            needsLogin = deviceState != null && !deviceState.connected,
            otherVendors = otherVendors(vendor ?: settings?.preferredVendor, settings?.purchaseAmount),
        )
    }

    /** Only when the vendor itself is the problem is another vendor a way out. */
    private fun otherVendors(tried: Vendor?, amount: Int?): List<Vendor> =
        if (tried != null && amount != null && VoucherDishes.dish(tried, amount) == null) supportedVendors(amount) - tried else emptyList()

    private fun supportedVendors(amount: Int): List<Vendor> = Vendor.entries.filter { VoucherDishes.dish(it, amount) != null }

    /** Am I looking at the sheet? If not, the result goes out as a notification (spec, "נקנה / נכשל"). */
    private fun onScreen(): Boolean =
        !cleared && ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun announce(offer: PurchaseOffer, result: BuyResult) {
        when (result) {
            BuyResult.Success -> {
                val message = context.getString(R.string.purchase_done_waiting, offer.vendor.hebrewName, offer.amount)
                Notifications.showPurchaseResult(context, true, message)
            }
            is BuyResult.Failed -> Notifications.showPurchaseResult(context, false, result.reason)
            is BuyResult.Unknown -> announceUnknown(result)
            BuyResult.NotEnabled -> Unit
        }
    }

    private fun announceUnknown(result: BuyResult.Unknown) {
        when {
            result.boughtAccordingToSync ->
                Notifications.showPurchaseResult(context, true, context.getString(R.string.purchase_unknown_found))
            !result.checked ->
                Notifications.showPurchaseResult(context, false, context.getString(R.string.purchase_unknown_unchecked), unknown = true)
            else -> Notifications.showPurchaseResult(context, false, context.getString(R.string.purchase_unknown_not_found), unknown = true)
        }
    }

    private companion object {
        /** The purchase may have gone through, and nothing was checked. */
        val UNCHECKED = BuyResult.Unknown(boughtAccordingToSync = false, checked = false)

        /** An offer older than this is checked again before I am asked to confirm it. */
        const val OFFER_MAX_AGE_MS = 5 * 60 * 1000L
    }
}
