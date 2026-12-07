package tenbis.app.purchase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import tenbis.app.R
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceStateStore
import tenbis.app.sync.TenbisSession
import tenbis.app.ui.text.Strings
import tenbis.client.TenbisPurchase
import tenbis.core.IsraelZone
import tenbis.core.PurchaseRecord
import tenbis.core.PurchaseResult
import tenbis.core.ReminderRules
import tenbis.core.SyncError
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.boughtOn
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** What the confirm sheet shows before I approve (spec, "אישור קנייה"). */
data class PurchaseOffer(
    val vendor: Vendor,
    val amount: Int,
    val dailyBalance: Double,
    val fromBudget: Double,
    val fromCreditCard: Double,
    val balanceAfter: Double,
)

sealed interface OfferResult {
    data class Ready(val offer: PurchaseOffer) : OfferResult

    data class Unavailable(val reason: String) : OfferResult
}

sealed interface BuyResult {
    data object Success : BuyResult

    data class Failed(val reason: String) : BuyResult

    /**
     * The purchase may or may not have gone through. Not retried. [checked]: a sync afterwards
     * succeeded, so [boughtAccordingToSync] means something; false = nothing could be checked.
     */
    data class Unknown(val boughtAccordingToSync: Boolean, val checked: Boolean = true) : BuyResult

    /** In-app buying is still switched off; open 10bis instead. */
    data object NotEnabled : BuyResult
}

/**
 * Buying one voucher, with the safety rules of the spec: only after my biometric confirmation
 * (the UI's job, before calling [buy]), at most one purchase a day, one idempotency key per day
 * checked against the purchase log, no retry after an unknown result, and a stop at the first
 * unexpected answer from 10bis.
 */
@Singleton
class PurchaseManager
    @Inject
    constructor(
        private val calls: PurchaseCalls,
        private val session: TenbisSession,
        private val store: AppStore,
        private val device: DeviceStateStore,
        private val text: Strings,
    ) {
        private val lock = Mutex()

        /** Re-checks the balance right now (it may have changed since the notification) and builds the offer. */
        suspend fun offer(vendor: Vendor? = null): OfferResult {
            val settings = store.settings.first()
            if (alreadyBought(LocalDate.now(IsraelZone))) return OfferResult.Unavailable(text.get(R.string.purchase_already_today))
            val outcome = session.sync(monthsBack = 1)
            outcome.error?.let { return OfferResult.Unavailable(syncProblem(it)) }
            val balance = outcome.dailyBalance ?: return OfferResult.Unavailable(text.get(R.string.purchase_no_balance_read))
            if (balance <= 0) return OfferResult.Unavailable(text.get(R.string.purchase_no_balance))
            return offerFor(vendor ?: settings.preferredVendor, settings.purchaseAmount, balance)
        }

        private fun syncProblem(error: SyncError): String =
            when (error) {
                SyncError.OFFLINE -> text.get(R.string.purchase_offline)
                SyncError.SESSION_EXPIRED -> text.get(R.string.purchase_session)
                SyncError.API_CHANGED -> text.get(R.string.purchase_api)
            }

        private fun offerFor(vendor: Vendor, amount: Int, balance: Double): OfferResult {
            if (VoucherDishes.dish(vendor, amount) ==
                null
            ) {
                return OfferResult.Unavailable(text.get(R.string.purchase_no_dish, vendor.hebrewName, amount))
            }
            val (fromBudget, fromCard) = ReminderRules.split(amount, balance)
            return OfferResult.Ready(PurchaseOffer(vendor, amount, balance, fromBudget, fromCard, balance - fromBudget))
        }

        /** Call only after the biometric prompt succeeded. */
        suspend fun buy(offer: PurchaseOffer): BuyResult {
            if (!lock.tryLock()) return BuyResult.Failed(text.get(R.string.purchase_in_progress))
            return try {
                buyOnce(offer)
            } finally {
                lock.unlock()
            }
        }

        private suspend fun buyOnce(offer: PurchaseOffer): BuyResult {
            if (!device.now().purchaseApiEnabled) return BuyResult.NotEnabled
            val today = LocalDate.now(IsraelZone)
            if (alreadyBought(today)) return BuyResult.Failed(text.get(R.string.purchase_already_today_short))
            val dish = VoucherDishes.dish(offer.vendor, offer.amount) ?: return BuyResult.Failed(text.get(R.string.purchase_no_dish_short))
            val record = startedRecord(offer, today)
            store.savePurchase(record)
            val before = store.vouchers.first().mapTo(HashSet()) { it.orderId }
            // The split the confirm screen showed is the split that is charged.
            return settle(record, before, calls.buy(dish, offer.amount, offer.fromBudget))
        }

        /** The day's idempotency key: one record per day, written before anything is sent. */
        private fun startedRecord(offer: PurchaseOffer, today: LocalDate): PurchaseRecord =
            PurchaseRecord(
                id = "day-$today",
                day = today.toString(),
                at = System.currentTimeMillis(),
                vendor = offer.vendor,
                amount = offer.amount,
                result = PurchaseResult.STARTED,
            )

        private suspend fun settle(record: PurchaseRecord, before: Set<String>, result: TenbisPurchase.Outcome<Unit>): BuyResult =
            when (result) {
                is TenbisPurchase.Outcome.Ok -> succeeded(record)
                is TenbisPurchase.Outcome.Failed -> {
                    store.savePurchase(record.copy(result = PurchaseResult.FAILED, message = result.message))
                    BuyResult.Failed(result.message)
                }
                is TenbisPurchase.Outcome.Unknown -> unknown(record, before, result.message)
            }

        private suspend fun succeeded(record: PurchaseRecord): BuyResult {
            store.savePurchase(record.copy(result = PurchaseResult.SUCCESS))
            session.sync(monthsBack = 1)
            return BuyResult.Success
        }

        /** Not retried: a sync decides whether the voucher arrived; without one, nothing could be checked. */
        private suspend fun unknown(record: PurchaseRecord, before: Set<String>, message: String): BuyResult {
            store.savePurchase(record.copy(result = PurchaseResult.UNKNOWN, message = message))
            val synced = session.sync(monthsBack = 1).ok
            val bought = synced && boughtSince(record, before)
            if (bought) store.savePurchase(record.copy(result = PurchaseResult.SUCCESS))
            return BuyResult.Unknown(bought, checked = synced)
        }

        /** One purchase a day: a started, successful or unknown attempt in the log blocks another. */
        private suspend fun alreadyBought(today: LocalDate): Boolean = store.purchases.first().boughtOn(today.toString())

        /**
         * After an unknown result: is there a voucher of this purchase that was not there before it?
         * Same chain and value, bought from a few minutes before the attempt (phone and 10bis clocks differ).
         */
        private suspend fun boughtSince(record: PurchaseRecord, before: Set<String>): Boolean =
            store.vouchers.first().any { it.orderId !in before && it.isOf(record) && (it.purchasedAt ?: 0L) >= record.at - CLOCK_SLACK_MS }

        private fun Voucher.isOf(record: PurchaseRecord): Boolean = vendor == record.vendor && amount == record.amount

        private companion object {
            const val CLOCK_SLACK_MS = 10 * 60 * 1000L
        }
    }
