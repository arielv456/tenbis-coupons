package tenbis.app.ui.checkout

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceStateStore
import tenbis.app.di.AppDispatchers
import tenbis.app.runSuspendCatching
import tenbis.app.ui.text.Strings
import tenbis.core.Chain
import tenbis.core.CheckoutSession
import tenbis.core.ScanResult
import tenbis.core.Voucher
import tenbis.core.usable
import javax.inject.Inject

/** What the checkout shows. Exactly one of these at a time. */
sealed interface CheckoutUiState {
    data object Loading : CheckoutUiState

    /** "להמשיך מאיפה שעצרת?" */
    data class Resume(val answered: Int, val scanned: Int, val total: Int, val startedAgo: String) : CheckoutUiState

    /** Step 1. [amountText] is what was typed, digits only. */
    data class Amount(val amountText: String, val plan: AmountPlan) : CheckoutUiState

    /** Step 2: one barcode. */
    data class Barcode(
        val voucherId: String,
        /** Null only if the voucher disappeared from the store in the middle. */
        val voucher: Voucher?,
        /** 1-based. */
        val position: Int,
        val total: Int,
        val expiry: String?,
        val expiringSoon: Boolean,
        /** 10bis already reports this voucher as used. */
        val tenbisUsed: Boolean,
        /** The warning about it has not been answered yet: the barcode stays hidden until it is. */
        val warningPending: Boolean,
    ) : CheckoutUiState {
        val isLast: Boolean get() = position == total
    }

    /** Step 3. [expanded] holds the keys of the groups whose vouchers are listed one by one. */
    data class Summary(val summary: CheckoutSummary, val expanded: Set<String>) : CheckoutUiState
}

/**
 * The checkout flow: amount → barcodes → summary.
 *
 * Nothing is marked used before the summary. Progress is saved to the device after every tap, so
 * leaving in the middle loses nothing and can be continued for an hour. All of it works offline:
 * the store queues the marks itself.
 */
@HiltViewModel
class CheckoutViewModel
    @Inject
    constructor(
        private val store: AppStore,
        private val device: DeviceStateStore,
        appScope: CoroutineScope,
        text: Strings,
        dispatchers: AppDispatchers,
    ) : ViewModel() {
        private val renderer = CheckoutRender(text)

        private val progress = MutableStateFlow(CheckoutProgress())
        private val vouchers: StateFlow<List<Voucher>?> = store.vouchers.stateIn(viewModelScope, SharingStarted.Eagerly, null)
        private var started = false
        private var lastAnswerAt = 0L

        /**
         * Saves run one after the other, in the order of the taps, on the app's scope: a mark must be
         * written even if the screen is already gone.
         */
        private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

        init {
            appScope.launch { for (write in writes) runSuspendCatching { write() } }
        }

        val state: StateFlow<CheckoutUiState> =
            combine(progress, vouchers.filterNotNull()) { progress, all -> renderer.render(progress, all, now()) }
                // Off the main thread: planning and sorting never hold up the tap that asked for the next barcode.
                .flowOn(dispatchers.default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CheckoutUiState.Loading)

        private fun now(): Long = System.currentTimeMillis()

        private fun plan(progress: CheckoutProgress, all: List<Voucher>, now: Long): AmountPlan = CheckoutRender.plan(progress, all, now)

        /** Called once when the flow opens. [startVoucherId] = the voucher it was opened from, if any. */
        fun start(startVoucherId: String?) {
            if (started) return
            started = true
            progress.update { it.copy(startVoucherId = startVoucherId) }
            viewModelScope.launch {
                val all = vouchers.filterNotNull().first()
                val now = now()
                enter(CheckoutRules.entry(device.now().checkout, startVoucherId, all.usable(now), now), all)
            }
        }

        private fun enter(entry: CheckoutEntry, all: List<Voucher>) =
            when (entry) {
                is CheckoutEntry.Resume -> progress.update { it.copy(step = CheckoutStep.RESUME, session = entry.session) }
                is CheckoutEntry.Finish -> finish(entry.session, all)
                is CheckoutEntry.Sequence -> begin(entry.session)
                CheckoutEntry.Amount -> progress.update { it.copy(step = CheckoutStep.AMOUNT, session = null) }
            }

        private fun begin(session: CheckoutSession) {
            guardAgainstDoubleTap()
            progress.update { it.copy(step = CheckoutStep.BARCODES, session = session, warningAnswered = emptySet()) }
            save(session)
        }

        private fun save(session: CheckoutSession?) {
            writes.trySend { device.update { it.copy(checkout = session) } }
        }

        // --- "להמשיך מאיפה שעצרת?" ---

        fun resume() {
            if (progress.value.step != CheckoutStep.RESUME) return
            guardAgainstDoubleTap()
            progress.update { it.copy(step = CheckoutStep.BARCODES) }
        }

        /** Drops the unfinished sequence. Nothing in it was marked, so every voucher in it stays active. */
        fun startOver() {
            val current = progress.value
            if (current.step != CheckoutStep.RESUME) return
            val all = vouchers.value ?: return
            val now = now()
            save(null)
            enter(CheckoutRules.fresh(current.startVoucherId, all.usable(now), now), all)
        }

        // --- Step 1 ---

        fun setAmount(text: String) {
            val digits = text.filter(Char::isDigit).take(AmountPlanner.MAX_AMOUNT_DIGITS)
            progress.update { if (digits == it.amountText) it else it.copy(amountText = digits, counts = null) }
        }

        fun setChain(chain: Chain) = progress.update { it.copy(chainKey = chain.key, counts = null) }

        /** The stepper (− / +) and the switch: [delta] more vouchers of [value]. Limits are enforced by [AmountPlanner]. */
        fun changeCount(value: Int, delta: Int) {
            val current = progress.value
            if (current.step != CheckoutStep.AMOUNT) return
            val all = vouchers.value ?: return
            val now = now()
            val plan = plan(current, all, now)
            val row = plan.rows.firstOrNull { it.value == value } ?: return
            progress.update { it.copy(counts = AmountPlanner.withCount(plan, all.usable(now), value, row.count + delta).counts) }
        }

        /** "להציג N ברקודים". */
        fun showBarcodes() {
            val current = progress.value
            if (current.step != CheckoutStep.AMOUNT) return
            val now = now()
            val plan = plan(current, vouchers.value ?: return, now)
            if (plan.picked.isNotEmpty()) begin(CheckoutRules.newSession(plan.picked, plan.purchaseAmount, now))
        }

        /** "בלי סכום": just the voucher closest to expiry. */
        fun skipAmount() {
            val current = progress.value
            if (current.step != CheckoutStep.AMOUNT) return
            val usable = (vouchers.value ?: return).usable(now())
            val plan = AmountPlanner.plan(usable, purchaseAmount = null, chainKey = current.chainKey)
            if (plan.picked.isNotEmpty()) begin(CheckoutRules.newSession(plan.picked, purchaseAmount = null, nowMillis = now()))
        }

        // --- Step 2 ---

        /** "לנסות לסרוק בכל זאת" on the 10bis-says-used warning. */
        fun scanAnyway(voucherId: String) = progress.update { it.copy(warningAnswered = it.warningAnswered + voucherId) }

        /**
         * A barcode has just come on screen. The buttons under it sit where the previous screen's
         * button was, so the second half of a double tap must not count as an answer for it.
         */
        private fun guardAgainstDoubleTap() {
            lastAnswerAt = SystemClock.elapsedRealtime()
        }

        /**
         * "נסרק" / "לא נסרק" for the barcode on screen. One tap moves on. A tap that belongs to a barcode
         * that is no longer shown, or that lands right after the previous one (a double tap), is ignored,
         * so a voucher can never be answered without having been on screen.
         */
        fun answer(voucherId: String, result: ScanResult) {
            val current = progress.value
            val session = current.session ?: return
            if (current.step != CheckoutStep.BARCODES || session.voucherIds.getOrNull(session.nextIndex) != voucherId) return
            val tappedAt = SystemClock.elapsedRealtime()
            if (tappedAt - lastAnswerAt < DOUBLE_TAP_MS) return
            lastAnswerAt = tappedAt
            val next = session.record(voucherId, result)
            if (next.isComplete) {
                finish(next, vouchers.value.orEmpty())
            } else {
                progress.update { it.copy(session = next) }
                save(next)
            }
        }

        /** The summary is reached: only now are the scanned vouchers marked used. */
        private fun finish(session: CheckoutSession, all: List<Voucher>) {
            val now = now()
            val marks = CheckoutRules.marksOnFinish(session, all, now)
            showSummary(session, all)
            writes.trySend { store.apply(marks, now) }
            // Marked: nothing is left to resume.
            save(null)
        }

        private fun showSummary(session: CheckoutSession, all: List<Voucher>) {
            val ids = session.voucherIds.toSet()
            val original = all.filter { it.orderId in ids }.associateBy { it.orderId }
            progress.update {
                it.copy(
                    step = CheckoutStep.SUMMARY,
                    session = session,
                    used = CheckoutRules.usedOnFinish(session),
                    original = original,
                    expanded = emptySet(),
                )
            }
        }

        // --- Step 3 ---

        /** "ביטול" ([used] = false) or "בעצם נסרק" ([used] = true) for some vouchers of the summary. */
        fun setUsed(orderIds: List<String>, used: Boolean) {
            val current = progress.value
            if (current.step != CheckoutStep.SUMMARY) return
            val after = if (used) current.used + orderIds else current.used - orderIds.toSet()
            val marks = CheckoutRules.marksForChange(current.used, after, current.original)
            if (marks.isEmpty()) return
            val now = now()
            progress.update { it.copy(used = after) }
            writes.trySend { store.apply(marks, now) }
        }

        fun toggleDetails(groupKey: String) =
            progress.update { it.copy(expanded = if (groupKey in it.expanded) it.expanded - groupKey else it.expanded + groupKey) }

        override fun onCleared() {
            // Closing lets the saves that are already queued finish, then ends the loop.
            writes.close()
        }

        private companion object {
            const val DOUBLE_TAP_MS = 400L
        }
    }
