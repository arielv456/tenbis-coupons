package tenbis.app.ui.home

import tenbis.app.R
import tenbis.app.data.DeviceState
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.components.ago
import tenbis.app.ui.components.expiry
import tenbis.app.ui.components.shekel
import tenbis.app.ui.components.vouchers
import tenbis.app.ui.text.Strings
import tenbis.app.ui.voucher.LineSection
import tenbis.app.ui.voucher.LineTag
import tenbis.app.ui.voucher.TagTone
import tenbis.app.ui.voucher.VoucherLine
import tenbis.app.work.Scheduler
import tenbis.core.IsraelZone
import tenbis.core.ReminderRules
import tenbis.core.Settings
import tenbis.core.SyncError
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.VoucherGroup
import tenbis.core.VoucherSource
import tenbis.core.VoucherStatus
import tenbis.core.available
import tenbis.core.daysLeft
import tenbis.core.forgotten
import tenbis.core.grouped
import tenbis.core.status
import tenbis.core.usable
import java.time.Instant
import java.time.YearMonth

/** Everything the home screen shows. Built by [homeState]; the screen only draws it. */
data class HomeUiState(
    val loading: Boolean = true,
    val banner: HomeBanner? = null,
    val sessionExpired: Boolean = false,
    /** The last sync could not reach 10bis. A quiet line, not a banner. */
    val offline: Boolean = false,
    /** Nothing was ever synced to this phone. */
    val firstSyncPending: Boolean = false,
    val syncing: Boolean = false,
    val availableTotal: Int = 0,
    val availableCount: Int = 0,
    /** ₪ I marked used that 10bis has not confirmed yet. */
    val pendingTotal: Int = 0,
    val reviewCount: Int = 0,
    val reminderMissed: Boolean = false,
    val expiring: List<GroupRow> = emptyList(),
    val groups: List<GroupRow> = emptyList(),
    val syncLine: String = "",
)

/** Shown only when the data is at risk. */
sealed interface HomeBanner {
    data object SessionExpired : HomeBanner

    /** @param since the day of the last sync that worked, already formatted; null if there never was one */
    data class SyncBroken(val since: String?) : HomeBanner
}

/** "שופרסל · ₪15 × 10": the vouchers of one vendor and one value. */
data class GroupRow(
    val key: String,
    val vendor: Vendor,
    val title: String,
    val expiryLine: String,
    val total: Int,
    /** Markers of a group of one, which has no rows of its own to carry them. */
    val tags: List<LineTag>,
    /** The one closest to expiry: where a checkout started from this row begins. */
    val firstVoucherId: String,
    val count: Int,
    /** The vouchers, by the month they were bought in. */
    val sections: List<LineSection>,
)

private const val DAY_MS = 24 * 60 * 60 * 1000L

/** What the home screen is built from. */
data class HomeInputs(val vouchers: List<Voucher>, val settings: Settings, val device: DeviceState, val syncing: Boolean)

fun homeState(text: Strings, inputs: HomeInputs, nowMillis: Long): HomeUiState {
    val device = inputs.device
    val now = Instant.ofEpochMilli(nowMillis).atZone(IsraelZone)
    return HomeUiState(
        loading = false,
        banner = homeBanner(device),
        sessionExpired = device.sessionExpired,
        offline = device.lastSyncError == SyncError.OFFLINE,
        firstSyncPending = !device.firstSyncDone && inputs.vouchers.isEmpty(),
        syncing = inputs.syncing,
        reminderMissed = Scheduler.reminderMissedToday(device.reminderRanDay, inputs.settings, now),
        syncLine = syncLine(text, device.lastSyncOkAt, inputs.syncing, nowMillis),
    ).withVouchers(text, inputs.vouchers, nowMillis)
}

/** The totals and the lists. */
private fun HomeUiState.withVouchers(text: Strings, vouchers: List<Voucher>, nowMillis: Long): HomeUiState {
    val usable = vouchers.usable(nowMillis)
    val marks = RowMarks(next = firstAtCheckout(usable), forgotten = vouchers.forgotten(nowMillis))
    val statuses = vouchers.map { it.status(nowMillis) }
    val available = vouchers.available(nowMillis)
    return copy(
        availableTotal = available.first,
        availableCount = available.second,
        pendingTotal = vouchers.filterIndexed { index, _ -> statuses[index] == VoucherStatus.USED_PENDING }.sumOf { it.amount },
        reviewCount = statuses.count { it.needsReview },
        expiring = ReminderRules.expiringSoon(vouchers, nowMillis).grouped().map { groupRow(text, it, nowMillis) },
        groups = usable.grouped().map { groupRow(text, it, nowMillis, marks) },
    )
}

/** A banner only when the data is at risk; a lost session matters more than a broken sync. */
fun homeBanner(device: DeviceState): HomeBanner? =
    when {
        device.sessionExpired -> HomeBanner.SessionExpired
        device.syncBroken -> HomeBanner.SyncBroken(device.lastSyncOkAt?.let { Hebrew.date(it) })
        else -> null
    }

fun syncLine(text: Strings, lastSyncOkAt: Long?, syncing: Boolean, nowMillis: Long): String =
    when {
        syncing -> text.get(R.string.sync_running)
        lastSyncOkAt == null -> text.get(R.string.sync_never)
        else -> text.get(R.string.sync_done_ago, text.ago(lastSyncOkAt, nowMillis))
    }

/** Which rows get "ראשון בקופה" and "ישן · כדאי לבדוק". */
data class RowMarks(val next: Set<String> = emptySet(), val forgotten: Set<String> = emptySet())

/**
 * The voucher the checkout shows first, per chain: the one closest to expiry. Marked only where
 * there is a choice, i.e. the chain has more than one voucher.
 */
fun firstAtCheckout(usable: List<Voucher>): Set<String> =
    usable.groupBy { it.vendor }.values.filter { it.size > 1 }.map { it.first().orderId }.toSet()

fun groupRow(text: Strings, group: VoucherGroup, nowMillis: Long, marks: RowMarks = RowMarks()): GroupRow {
    val single = group.count == 1
    return GroupRow(
        key = group.key,
        vendor = group.vendor,
        title = text.get(R.string.group_title, group.chain.name, shekel(group.amount)),
        expiryLine = if (single) singleLine(text, group.vouchers.first(), nowMillis) else groupExpiryLine(text, group, nowMillis),
        total = group.total,
        tags = if (single) lineTags(text, group.vouchers.first(), nowMillis, marks, withExpiry = false) else emptyList(),
        firstVoucherId = group.vouchers.first().orderId,
        count = group.count,
        sections = sections(text, group.vouchers, nowMillis, marks),
    )
}

/** "נקנה ב-19.11.2025 · בתוקף עד 19.11.2027": a group of one says both dates in its header. */
private fun singleLine(text: Strings, voucher: Voucher, nowMillis: Long): String {
    val expiry = text.expiry(voucher, nowMillis)
    val bought = voucher.purchasedAt ?: return expiry
    return text.get(R.string.single_bought_and_expiry, Hebrew.date(bought), expiry)
}

/**
 * The vouchers of a group under the month they were bought in, in the order the checkout uses
 * them. The month is the sub-header, so each row only needs its date.
 */
fun sections(text: Strings, vouchers: List<Voucher>, nowMillis: Long, marks: RowMarks): List<LineSection> =
    vouchers
        .groupBy { it.purchasedAt?.let { bought -> YearMonth.from(Instant.ofEpochMilli(bought).atZone(IsraelZone)) } }
        .map { (month, list) ->
            LineSection(
                title = sectionTitle(text, month),
                summary = text.get(R.string.section_summary, text.vouchers(list.size), shekel(list.sumOf { it.amount })),
                lines = list.map { voucherLine(text, it, nowMillis, marks) },
            )
        }

private fun sectionTitle(text: Strings, month: YearMonth?): String =
    if (month ==
        null
    ) {
        text.get(R.string.section_bought_unknown)
    } else {
        text.get(R.string.section_bought_in, Hebrew.monthTitle(month.atDay(1)))
    }

/**
 * One row: the day it was bought, and the barcode ending. The expiry date is left out while it is
 * far away — it is always two years after the purchase — and becomes a marker once it is close.
 */
fun voucherLine(text: Strings, voucher: Voucher, nowMillis: Long, marks: RowMarks): VoucherLine {
    val bought = voucher.purchasedAt
    return VoucherLine(
        orderId = voucher.orderId,
        title = if (bought != null) Hebrew.date(bought) else text.expiry(voucher, nowMillis),
        code = voucher.barcode.takeLast(4),
        tags = lineTags(text, voucher, nowMillis, marks, withExpiry = bought != null),
    )
}

private const val EXPIRY_MARK_DAYS = 30

fun lineTags(text: Strings, voucher: Voucher, nowMillis: Long, marks: RowMarks, withExpiry: Boolean): List<LineTag> =
    buildList {
        if (voucher.orderId in marks.next) add(LineTag(text.get(R.string.tag_next), TagTone.NEXT))
        if (voucher.isNew(nowMillis)) add(LineTag(text.get(R.string.tag_new), TagTone.NEW))
        val days = voucher.daysLeft(nowMillis)
        if (withExpiry && days != null && days <= EXPIRY_MARK_DAYS) add(LineTag(text.expiry(voucher, nowMillis), TagTone.EXPIRY))
        if (voucher.orderId in marks.forgotten) add(LineTag(text.get(R.string.tag_forgotten), TagTone.WARNING))
    }

/**
 * The expiry line of a group. One date for everybody is said plainly ("פגים בעוד 6 ימים");
 * mixed dates name only the closest one ("הקרוב פג בעוד 6 ימים").
 */
fun groupExpiryLine(text: Strings, group: VoucherGroup, nowMillis: Long): String {
    val first = group.vouchers.first()
    if (group.count == 1) return text.expiry(first, nowMillis)
    if (group.vouchers.map { it.expiryDate }.distinct().size == 1) return text.expiry(first, nowMillis, plural = true)
    val days = first.daysLeft(nowMillis) ?: return text.expiry(first, nowMillis)
    return if (days <= 30) {
        text.get(R.string.group_closest, text.expiry(first, nowMillis))
    } else {
        text.get(R.string.group_closest_on, Hebrew.date(checkNotNull(first.expiryDate)))
    }
}

/**
 * Reached this app in the last 24 hours, and — for a voucher that came from 10bis — was also
 * bought in the last few days. Without the second half a first sync, or a sync after a long
 * break, would mark every old voucher it imports as "חדש".
 */
fun Voucher.isNew(nowMillis: Long): Boolean {
    val added = addedAt ?: return false
    if (nowMillis - added !in 0 until DAY_MS) return false
    if (source != VoucherSource.TENBIS) return true
    val bought = purchasedAt ?: return false
    return nowMillis - bought < NEW_IF_BOUGHT_WITHIN_DAYS * DAY_MS
}

private const val NEW_IF_BOUGHT_WITHIN_DAYS = 3
