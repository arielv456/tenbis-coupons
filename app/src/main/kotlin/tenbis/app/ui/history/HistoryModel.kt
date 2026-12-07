package tenbis.app.ui.history

import tenbis.app.R
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.components.shekel
import tenbis.app.ui.text.Strings
import tenbis.app.ui.voucher.VoucherLine
import tenbis.core.ExpiryFirst
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.VoucherStatus
import tenbis.core.chain
import tenbis.core.status
import tenbis.core.toIsraelDate
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Used, expired and cancelled vouchers by month, newest first. */
data class HistoryUiState(
    val loading: Boolean = true,
    /** This month's numbers, shown on top. Null while there is no history at all. */
    val summary: MonthSummary? = null,
    val months: List<HistoryMonth> = emptyList(),
)

/** "מימשת בנובמבר ₪75 · פגו בלי שימוש ₪0" */
data class MonthSummary(val usedLabel: String, val usedTotal: Int, val expiredTotal: Int)

data class HistoryMonth(
    val key: String,
    /** "נובמבר 2026" */
    val title: String,
    val usedTotal: Int,
    val expiredTotal: Int,
    val rows: List<HistoryRow>,
)

/** "שופרסל ₪15 × 3 · 09.11": vouchers of one kind that left the balance on the same day, the same way. */
data class HistoryRow(
    val key: String,
    val title: String,
    val vendor: Vendor,
    val status: VoucherStatus,
    val total: Int,
    /** Where 10bis says they were used, when it is the same branch for all of them. */
    val place: String?,
    val vouchers: List<VoucherLine>,
)

/** A voucher belongs in the history once it no longer counts in the balance. */
fun VoucherStatus.inHistory(): Boolean = isUsed || this == VoucherStatus.EXPIRED || this == VoucherStatus.CANCELLED

/** The day a voucher left the balance: when it was used, when it expired, or when it was last seen before being cancelled. */
fun historyDay(voucher: Voucher, status: VoucherStatus, nowMillis: Long): LocalDate {
    val known =
        when (status) {
            VoucherStatus.EXPIRED -> voucher.expiryDate
            VoucherStatus.CANCELLED -> (voucher.usedAt ?: voucher.lastSeenAt ?: voucher.purchasedAt ?: voucher.addedAt)?.toIsraelDate()
            else -> (voucher.usedAt ?: voucher.tenbisUsedAt ?: voucher.tenbisUsedSeenAt)?.toIsraelDate()
        }
    return known ?: nowMillis.toIsraelDate()
}

private data class Entry(val voucher: Voucher, val status: VoucherStatus, val day: LocalDate)

private data class RowKey(val day: LocalDate, val chainKey: String, val amount: Int, val status: VoucherStatus)

fun historyState(text: Strings, vouchers: List<Voucher>, nowMillis: Long): HistoryUiState {
    val entries =
        vouchers.mapNotNull { voucher ->
            val status = voucher.status(nowMillis)
            if (status.inHistory()) Entry(voucher, status, historyDay(voucher, status, nowMillis)) else null
        }
    if (entries.isEmpty()) return HistoryUiState(loading = false)
    val months =
        entries.groupBy { YearMonth.from(it.day) }.toSortedMap(compareByDescending { it }).map { (month, inMonth) ->
            historyMonth(text, month, inMonth)
        }
    return HistoryUiState(loading = false, summary = monthSummary(text, months, nowMillis), months = months)
}

/** This month's totals, under the month's name. */
private fun monthSummary(text: Strings, months: List<HistoryMonth>, nowMillis: Long): MonthSummary {
    val thisMonth = YearMonth.from(nowMillis.toIsraelDate())
    val current = months.firstOrNull { it.key == thisMonth.toString() }
    val monthName = thisMonth.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("he"))
    return MonthSummary(text.get(R.string.history_used_in_month, monthName), current?.usedTotal ?: 0, current?.expiredTotal ?: 0)
}

private fun historyMonth(text: Strings, month: YearMonth, inMonth: List<Entry>): HistoryMonth {
    val rows =
        inMonth
            .groupBy { RowKey(it.day, it.voucher.chain.key, it.voucher.amount, it.status) }
            .toSortedMap(compareByDescending<RowKey> { it.day }.thenBy { it.chainKey }.thenBy { it.amount }.thenBy { it.status })
            .map { (key, list) -> historyRow(text, key, list) }
    return HistoryMonth(
        key = month.toString(),
        title = Hebrew.monthTitle(month.atDay(1)),
        usedTotal = inMonth.filter { it.status.isUsed }.sumOf { it.voucher.amount },
        expiredTotal = inMonth.filter { it.status == VoucherStatus.EXPIRED }.sumOf { it.voucher.amount },
        rows = rows,
    )
}

private fun historyRow(text: Strings, key: RowKey, list: List<Entry>): HistoryRow {
    val chain = list.first().voucher.chain
    return HistoryRow(
        key = "${key.day}-${key.chainKey}-${key.amount}-${key.status.name}",
        title = text.get(R.string.history_row_title, chain.name, shekel(key.amount), list.size, Hebrew.dayMonth(key.day)),
        vendor = chain.vendor,
        status = key.status,
        total = key.amount * list.size,
        place = list.map { it.voucher.tenbisUsedBranch?.trim().orEmpty() }.distinct().singleOrNull()?.takeIf { it.isNotEmpty() },
        vouchers = list.map { it.voucher }.sortedWith(ExpiryFirst).map { historyLine(text, it) },
    )
}

private fun historyLine(text: Strings, voucher: Voucher): VoucherLine {
    val bought = voucher.purchasedAt
    return VoucherLine(
        orderId = voucher.orderId,
        title =
            if (bought !=
                null
            ) {
                text.get(R.string.review_bought_on, Hebrew.date(bought))
            } else {
                text.get(R.string.history_voucher_of, shekel(voucher.amount))
            },
        code = voucher.barcode.takeLast(4),
    )
}
