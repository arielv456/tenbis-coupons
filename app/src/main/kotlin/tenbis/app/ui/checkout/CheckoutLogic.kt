package tenbis.app.ui.checkout

import tenbis.app.data.AppStore
import tenbis.core.Chain
import tenbis.core.CheckoutPicker
import tenbis.core.CheckoutSession
import tenbis.core.ExpiryFirst
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.chain
import tenbis.core.grouped
import tenbis.core.markActive
import tenbis.core.markUsed
import tenbis.core.returnedToActive
import tenbis.core.withMarksOf

// The decisions of the checkout flow, with no Android in them, so they can be tested on the JVM:
// what is offered for an amount, how far the stepper goes, where the flow starts, and what the
// summary marks. The view model only moves between these and stores the result.

// --- Step 1: how much -------------------------------------------------------------------------

/** All my usable vouchers of one value (at one chain), and how many of them will be scanned. */
data class ValueRow(
    val value: Int,
    /** How many I have. */
    val have: Int,
    /** How many will be scanned. */
    val count: Int,
    /** The most that fit: never more than I have, never past the purchase amount. */
    val max: Int,
    /** The value I have most of. It gets the − / + stepper and fills what the others leave. */
    val primary: Boolean,
) {
    val canAdd: Boolean get() = count < max
    val canRemove: Boolean get() = count > 0

    /** A single voucher of another value is a yes / no choice (the "₪50" switch in the design). */
    val isToggle: Boolean get() = !primary && have == 1
}

enum class AmountProblem {
    /** No usable voucher at all. */
    NO_VOUCHERS,

    /** The purchase is smaller than every voucher: nothing may be offered, the card pays. */
    PURCHASE_TOO_SMALL,

    /** Vouchers would fit, but the count was stepped down to zero. */
    NOTHING_PICKED,
}

/** Everything the amount step shows. [picked] is what "show barcodes" would scan, in scan order. */
data class AmountPlan(
    /** A voucher only works at its own chain, so one checkout scans one chain. */
    val chain: Chain?,
    /** Chains I have usable vouchers for, the one with the soonest expiry first. */
    val chains: List<Chain>,
    /** The bill in ₪, or null when nothing was typed. */
    val purchaseAmount: Int?,
    val rows: List<ValueRow>,
    val picked: List<Voucher>,
) {
    val counts: Map<Int, Int> get() = rows.associate { it.value to it.count }
    val count: Int get() = picked.size

    /** Paid with vouchers. Never more than [purchaseAmount]. */
    val covered: Int get() = picked.sumOf { it.amount }

    /** Left to pay by card; null when no amount was typed. */
    val byCard: Int? get() = purchaseAmount?.let { (it - covered).coerceAtLeast(0) }

    val problem: AmountProblem?
        get() =
            when {
                rows.isEmpty() -> AmountProblem.NO_VOUCHERS
                purchaseAmount != null && rows.none { it.value <= purchaseAmount } -> AmountProblem.PURCHASE_TOO_SMALL
                picked.isEmpty() -> AmountProblem.NOTHING_PICKED
                else -> null
            }
}

object AmountPlanner {
    const val MAX_AMOUNT_DIGITS = 5

    /** The typed amount in whole ₪. Blank means "no amount". */
    fun parseAmount(text: String): Int? = text.filter(Char::isDigit).take(MAX_AMOUNT_DIGITS).toIntOrNull()

    /**
     * @param usable vouchers that may be offered, any order
     * @param purchaseAmount the bill, or null for "no amount" (then the suggestion is the one closest to expiry)
     * @param chainKey the [Chain.key] of the chain I am at; null or one I have nothing for = the chain whose voucher expires first
     * @param counts how many of each value I asked for with the stepper; null = the app's suggestion.
     *   Whatever is asked, the result never exceeds what I have or the purchase amount.
     */
    fun plan(usable: List<Voucher>, purchaseAmount: Int?, chainKey: String? = null, counts: Map<Int, Int>? = null): AmountPlan {
        val offered = usable.filter { it.amount > 0 }.sortedWith(ExpiryFirst)
        val chains = offered.map { it.chain }.distinctBy { it.key }
        val chosen = chains.firstOrNull { it.key == chainKey } ?: chains.firstOrNull()
        val mine = offered.filter { it.chain.key == chosen?.key }
        val have = mine.groupingBy { it.amount }.eachCount()
        val primary =
            have.entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).firstOrNull()?.key
                ?: return AmountPlan(chosen, chains, purchaseAmount, emptyList(), emptyList())
        val wanted = counts ?: CheckoutPicker.suggest(mine, purchaseAmount).groupingBy { it.amount }.eachCount()
        val rows = PlanRows(mine, have, wanted, purchaseAmount).rows(primary)
        val picked = rows.flatMap { CheckoutPicker.take(mine, it.value, it.count) }.sortedWith(ExpiryFirst)
        return AmountPlan(chosen, chains, purchaseAmount, rows, picked)
    }

    /** The stepper rows of one chain: how many of each value, within what I have and the purchase amount. */
    private class PlanRows(
        private val mine: List<Voucher>,
        private val have: Map<Int, Int>,
        private val wanted: Map<Int, Int>,
        private val purchaseAmount: Int?,
    ) {
        /** The other values are settled first, smallest first; the [primary] value fills what is left. */
        fun rows(primary: Int): List<ValueRow> {
            val others = have.keys.filter { it != primary }.sorted()
            val settled = settle(others)
            val othersTotal = settled.entries.sumOf { it.key * it.value }
            val primaryMax = CheckoutPicker.maxCount(mine, primary, purchaseAmount?.minus(othersTotal))
            val primaryRow =
                ValueRow(primary, have.getValue(primary), (wanted[primary] ?: 0).coerceIn(0, primaryMax), primaryMax, primary = true)
            return listOf(primaryRow) + others.map { otherRow(it, settled.getValue(it), othersTotal) }
        }

        private fun settle(others: List<Int>): Map<Int, Int> {
            val settled = LinkedHashMap<Int, Int>()
            var room = purchaseAmount
            for (value in others) {
                val count = (wanted[value] ?: 0).coerceIn(0, CheckoutPicker.maxCount(mine, value, room))
                settled[value] = count
                room = room?.minus(count * value)
            }
            return settled
        }

        /** A secondary value may take room from the primary one, but not from the other secondary values. */
        private fun otherRow(value: Int, count: Int, othersTotal: Int): ValueRow {
            val roomForIt = purchaseAmount?.minus(othersTotal - count * value)
            return ValueRow(value, have.getValue(value), count, CheckoutPicker.maxCount(mine, value, roomForIt), primary = false)
        }
    }

    /** One step of the stepper, or the switch: [count] vouchers of [value], within the limits. */
    fun withCount(plan: AmountPlan, usable: List<Voucher>, value: Int, count: Int): AmountPlan =
        plan(usable, plan.purchaseAmount, plan.chain?.key, plan.counts + (value to count))
}

// --- Where the flow starts --------------------------------------------------------------------

sealed interface CheckoutEntry {
    /** A sequence was left in the middle less than an hour ago: ask "להמשיך מאיפה שעצרת?". */
    data class Resume(val session: CheckoutSession) : CheckoutEntry

    /** Every barcode was answered but the app closed before the summary: finish the job now. */
    data class Finish(val session: CheckoutSession) : CheckoutEntry

    /** Straight to the barcodes (came from a specific voucher). */
    data class Sequence(val session: CheckoutSession) : CheckoutEntry

    /** The amount step. */
    data object Amount : CheckoutEntry
}

/**
 * Marking a voucher: used ("נסרק" confirmed in the summary) or back (undo). An undo with [restore]
 * puts my fields back exactly as they were before the checkout, so a voucher that had returned to
 * active returns again; without it the voucher is simply made active.
 */
data class Mark(val orderId: String, val used: Boolean, val restore: Voucher? = null) {
    fun applyTo(voucher: Voucher, nowMillis: Long): Voucher =
        when {
            used -> voucher.markUsed(nowMillis)
            restore != null -> voucher.withMarksOf(restore)
            else -> voucher.markActive()
        }
}

suspend fun AppStore.apply(marks: List<Mark>, nowMillis: Long) {
    marks.forEach { mark -> update(mark.orderId) { mark.applyTo(it, nowMillis) } }
}

object CheckoutRules {
    /**
     * @param saved what [tenbis.app.data.DeviceState.checkout] holds
     * @param startVoucherId the voucher the flow was opened from, if any
     * @param usable vouchers that may be scanned now
     */
    fun entry(saved: CheckoutSession?, startVoucherId: String?, usable: List<Voucher>, nowMillis: Long): CheckoutEntry =
        when {
            saved != null && saved.finishedAt == null && saved.isComplete && saved.scannedIds.isNotEmpty() -> CheckoutEntry.Finish(saved)
            // An unfinished sequence comes first even when a specific voucher was asked for: it holds
            // scans that are not marked yet, and must not be dropped without asking.
            saved != null && saved.canResume(nowMillis) -> CheckoutEntry.Resume(saved)
            else -> fresh(startVoucherId, usable, nowMillis)
        }

    /** A new checkout: the asked voucher if it can be scanned, the amount step otherwise. */
    fun fresh(startVoucherId: String?, usable: List<Voucher>, nowMillis: Long): CheckoutEntry {
        val asked = usable.firstOrNull { it.orderId == startVoucherId } ?: return CheckoutEntry.Amount
        return CheckoutEntry.Sequence(newSession(listOf(asked), purchaseAmount = null, nowMillis = nowMillis))
    }

    fun newSession(picked: List<Voucher>, purchaseAmount: Int?, nowMillis: Long): CheckoutSession =
        CheckoutSession(startedAt = nowMillis, voucherIds = picked.map { it.orderId }, purchaseAmount = purchaseAmount)

    /**
     * What reaching the summary marks as used: the scanned vouchers, and nothing before the last
     * barcode was answered. Leaving in the middle therefore marks nothing. A voucher whose old mark
     * returned to active gets a new mark, so its three weeks start again.
     */
    fun marksOnFinish(session: CheckoutSession, vouchers: List<Voucher>, nowMillis: Long): List<Mark> {
        if (!session.isComplete) return emptyList()
        val alreadyUsed = vouchers.filter { it.manualUsed && !it.returnedToActive(nowMillis) }.mapTo(HashSet()) { it.orderId }
        return session.scannedIds.filter { it !in alreadyUsed }.map { Mark(it, used = true) }
    }

    /** The vouchers the summary starts with as "used". */
    fun usedOnFinish(session: CheckoutSession): Set<String> = if (session.isComplete) session.scannedIds.toSet() else emptySet()

    /**
     * Undo ("ביטול") and its reverse ("בעצם נסרק") in the summary: the marks that turn [before] into [after].
     * [original] holds the vouchers as they were before the checkout marked them; an undo restores those.
     */
    fun marksForChange(before: Set<String>, after: Set<String>, original: Map<String, Voucher> = emptyMap()): List<Mark> =
        (after - before).map { Mark(it, used = true) } + (before - after).map { Mark(it, used = false, restore = original[it]) }

    fun summary(session: CheckoutSession, used: Set<String>, vouchers: List<Voucher>): CheckoutSummary {
        val byId = vouchers.associateBy { it.orderId }
        val (usedNow, left) = session.voucherIds.distinct().mapNotNull(byId::get).partition { it.orderId in used }
        return CheckoutSummary(
            used = usedNow.grouped().map { SummaryGroup(it.chain, it.amount, it.vouchers, used = true) },
            left = left.grouped().map { SummaryGroup(it.chain, it.amount, it.vouchers, used = false) },
            purchaseAmount = session.purchaseAmount,
            positions = session.voucherIds.withIndex().associate { it.value to it.index + 1 },
        )
    }
}

// --- Step 3: summary --------------------------------------------------------------------------

/** "שופרסל · ₪15 × 11": the vouchers of one chain and value that ended the same way. */
data class SummaryGroup(val chain: Chain, val amount: Int, val vouchers: List<Voucher>, val used: Boolean) {
    val vendor: Vendor get() = chain.vendor
    val count: Int get() = vouchers.size
    val total: Int get() = amount * count
    val ids: List<String> get() = vouchers.map { it.orderId }

    /** 10bis already agrees for all of them. */
    val confirmed: Boolean get() = used && vouchers.all { it.tenbisUsed }
    val key: String get() = "${if (used) "used" else "left"}-${chain.key}-$amount"
}

data class CheckoutSummary(
    /** Marked used. */
    val used: List<SummaryGroup>,
    /** Not scanned, or undone: they stay active. */
    val left: List<SummaryGroup>,
    val purchaseAmount: Int?,
    /** Order id → its place in the sequence (1-based), to tell vouchers of one group apart. */
    val positions: Map<String, Int> = emptyMap(),
) {
    val groups: List<SummaryGroup> get() = used + left
    val usedCount: Int get() = used.sumOf { it.count }
    val usedTotal: Int get() = used.sumOf { it.total }
    val leftCount: Int get() = left.sumOf { it.count }
    val usedIds: List<String> get() = used.flatMap { it.ids }

    /** Left for the card, when the purchase amount is known. */
    val byCard: Int? get() = purchaseAmount?.let { (it - usedTotal).coerceAtLeast(0) }
}
