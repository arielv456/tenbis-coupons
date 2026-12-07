package tenbis.app.ui.checkout

import tenbis.app.ui.components.ago
import tenbis.app.ui.components.expiry
import tenbis.app.ui.text.Strings
import tenbis.core.CheckoutSession
import tenbis.core.Voucher
import tenbis.core.daysLeft
import tenbis.core.usable

internal enum class CheckoutStep { LOADING, RESUME, AMOUNT, BARCODES, SUMMARY }

/** Where the checkout is, and every choice made on the way. */
internal data class CheckoutProgress(
    val step: CheckoutStep = CheckoutStep.LOADING,
    val startVoucherId: String? = null,
    val amountText: String = "",
    /** [tenbis.core.Chain.key] of the chain I picked; null = the one expiring first. */
    val chainKey: String? = null,
    /** Stepper choices; null = follow the app's suggestion. */
    val counts: Map<Int, Int>? = null,
    val session: CheckoutSession? = null,
    /** 10bis-says-used vouchers I chose to scan anyway. */
    val warningAnswered: Set<String> = emptySet(),
    /** Summary: the vouchers currently marked used. */
    val used: Set<String> = emptySet(),
    /** Summary: the sequence's vouchers as they were before the checkout marked them, for an exact undo. */
    val original: Map<String, Voucher> = emptyMap(),
    val expanded: Set<String> = emptySet(),
)

/** Turns the checkout's progress into what the screen shows. */
internal class CheckoutRender(private val text: Strings) {
    fun render(progress: CheckoutProgress, all: List<Voucher>, now: Long): CheckoutUiState {
        val session = progress.session
        return when (progress.step) {
            CheckoutStep.LOADING -> CheckoutUiState.Loading
            CheckoutStep.AMOUNT -> CheckoutUiState.Amount(progress.amountText, plan(progress, all, now))
            CheckoutStep.RESUME -> session?.let { resume(it, now) } ?: CheckoutUiState.Loading
            CheckoutStep.BARCODES -> session?.let { barcode(it, progress, all, now) } ?: CheckoutUiState.Loading
            CheckoutStep.SUMMARY ->
                session?.let { CheckoutUiState.Summary(CheckoutRules.summary(it, progress.used, all), progress.expanded) }
                    ?: CheckoutUiState.Loading
        }
    }

    private fun resume(session: CheckoutSession, now: Long) =
        CheckoutUiState.Resume(
            answered = session.results.size,
            scanned = session.scannedIds.size,
            total = session.voucherIds.size,
            startedAgo = text.ago(session.startedAt, now),
        )

    private fun barcode(session: CheckoutSession, progress: CheckoutProgress, all: List<Voucher>, now: Long): CheckoutUiState {
        val id = session.voucherIds.getOrNull(session.nextIndex) ?: return CheckoutUiState.Loading
        val voucher = all.firstOrNull { it.orderId == id }
        val days = voucher?.daysLeft(now)
        return CheckoutUiState.Barcode(
            voucherId = id,
            voucher = voucher,
            position = session.nextIndex + 1,
            total = session.voucherIds.size,
            expiry = voucher?.let { text.expiry(it, now) },
            expiringSoon = days != null && days <= SOON_DAYS,
            tenbisUsed = voucher?.tenbisUsed == true,
            warningPending = voucher?.tenbisUsed == true && id !in progress.warningAnswered,
        )
    }

    companion object {
        private const val SOON_DAYS = 30L

        fun plan(progress: CheckoutProgress, all: List<Voucher>, now: Long): AmountPlan =
            AmountPlanner.plan(all.usable(now), AmountPlanner.parseAmount(progress.amountText), progress.chainKey, progress.counts)
    }
}
