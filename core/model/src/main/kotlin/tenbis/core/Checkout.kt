package tenbis.core

import kotlinx.serialization.Serializable

/**
 * Chooses which vouchers to scan.
 *
 * Rules from the spec: closest to expiry first, and **never more than the purchase amount** —
 * a voucher larger than what is left to pay is never offered; the rest is paid by card.
 */
object CheckoutPicker {
    /**
     * @param usable vouchers that may be offered, in any order
     * @param purchaseAmount the bill in ₪, or null for "no amount": then just the one closest to expiry
     */
    fun suggest(usable: List<Voucher>, purchaseAmount: Int?): List<Voucher> {
        val sorted = usable.sortedWith(ExpiryFirst)
        if (purchaseAmount == null) return sorted.take(1)
        val picked = mutableListOf<Voucher>()
        var left = purchaseAmount
        for (voucher in sorted) {
            if (voucher.amount <= left) {
                picked += voucher
                left -= voucher.amount
            }
        }
        return picked
    }

    /** The [count] vouchers of value [amount] closest to expiry (the − / + stepper). */
    fun take(usable: List<Voucher>, amount: Int, count: Int): List<Voucher> =
        usable.filter { it.amount == amount }.sortedWith(ExpiryFirst).take(count.coerceAtLeast(0))

    /** How many vouchers of [amount] fit into [purchaseAmount] without exceeding it, capped by what I have. */
    fun maxCount(usable: List<Voucher>, amount: Int, purchaseAmount: Int?): Int {
        val have = usable.count { it.amount == amount }
        return if (purchaseAmount == null || amount <= 0) have else minOf(have, purchaseAmount / amount)
    }
}

@Serializable
enum class ScanResult { SCANNED, NOT_SCANNED }

/**
 * A checkout in progress. Kept on the device so that leaving in the middle marks nothing,
 * and coming back within [RESUME_WINDOW_MS] offers to continue.
 */
@Serializable
data class CheckoutSession(
    val startedAt: Long,
    /** Order ids, in scan order. */
    val voucherIds: List<String>,
    val results: Map<String, ScanResult> = emptyMap(),
    val purchaseAmount: Int? = null,
    val finishedAt: Long? = null,
) {
    val nextIndex: Int get() = voucherIds.indexOfFirst { it !in results }.let { if (it == -1) voucherIds.size else it }
    val isComplete: Boolean get() = nextIndex >= voucherIds.size
    val scannedIds: List<String> get() = voucherIds.filter { results[it] == ScanResult.SCANNED }
    val notScannedIds: List<String> get() = voucherIds.filter { results[it] == ScanResult.NOT_SCANNED }

    fun record(orderId: String, result: ScanResult): CheckoutSession = copy(results = results + (orderId to result))

    fun canResume(nowMillis: Long): Boolean = finishedAt == null && !isComplete && nowMillis - startedAt <= RESUME_WINDOW_MS

    companion object {
        const val RESUME_WINDOW_MS = 60 * 60 * 1000L
    }
}
