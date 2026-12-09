package tenbis.core

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Everything in the app thinks in Israel time: expiry days, "today", budget days. */
val IsraelZone: ZoneId = ZoneId.of("Asia/Jerusalem")

fun Long.toIsraelDate(): LocalDate = Instant.ofEpochMilli(this).atZone(IsraelZone).toLocalDate()

@Serializable
enum class Vendor(val hebrewName: String) {
    SHUFERSAL("שופרסל"),
    VICTORY("ויקטורי"),
    OTHER("אחר"),
}

@Serializable
enum class VoucherSource { TENBIS, MANUAL }

/**
 * One voucher. The document id is [orderId] (the 10bis order id), so re-syncs never duplicate.
 *
 * Two groups of fields with different owners:
 *  - 10bis-owned (barcode … tenbisUsedBranch, cancelled, lastSeenAt): rewritten by every sync.
 *  - mine (manualUsed, usedAt, note, reviewResolvedAt = when I said "keep used"): sync never touches them.
 *
 * Times are epoch milliseconds; [expiresOn] is an ISO date (yyyy-MM-dd).
 */
@Serializable
data class Voucher(
    val orderId: String,
    val barcode: String,
    val vendor: Vendor,
    /** Value in ₪. */
    val amount: Int,
    val purchasedAt: Long? = null,
    val expiresOn: String? = null,
    val tenbisUsed: Boolean = false,
    /** When a sync first saw 10bis report it used. */
    val tenbisUsedSeenAt: Long? = null,
    /** When 10bis says it was redeemed, and where. */
    val tenbisUsedAt: Long? = null,
    val tenbisUsedBranch: String? = null,
    val cancelled: Boolean = false,
    val lastSeenAt: Long? = null,
    val source: VoucherSource = VoucherSource.TENBIS,
    /** When this app first stored it. */
    val addedAt: Long? = null,
    val manualUsed: Boolean = false,
    val usedAt: Long? = null,
    val note: String = "",
    val reviewResolvedAt: Long? = null,
    /** When I said "I still have it" about a voucher the app suspected was already used. Mine, like the marks. */
    val checkedAt: Long? = null,
    /** The 10bis restaurant ("chain") id of the voucher shop; null on vouchers stored before chains were kept. */
    val chainId: Long? = null,
    /** The shop's name as 10bis gives it ("רמי לוי - כלל ארצי"), or as I typed it on a manual voucher. */
    val chainName: String? = null,
) {
    val expiryDate: LocalDate? get() = expiresOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}

enum class VoucherStatus {
    ACTIVE,

    /** I marked it used; 10bis has not confirmed yet. Not counted in the balance. */
    USED_PENDING,

    /** 10bis says it was used. 10bis is the truth here, whether or not I marked it. */
    USED_CONFIRMED,
    EXPIRED,

    CANCELLED,
    ;

    /** Can be offered at the checkout. */
    val isUsable: Boolean get() = this == ACTIVE
    val isUsed: Boolean get() = this == USED_PENDING || this == USED_CONFIRMED
}

/** A used mark of mine that 10bis has not confirmed in this many days is taken back: the voucher is active again. */
const val RETURN_AFTER_DAYS = 21L
private const val DAY_MS = 24 * 60 * 60 * 1000L

/**
 * I marked it used more than [RETURN_AFTER_DAYS] days ago, 10bis still shows it unused, and I never
 * said "keep it used": the mark was most likely a mistaken tap, so the voucher counts as active again
 * (changed 09.12.2026; before, it waited in a "for review" list). The mark stays stored, so the voucher
 * screen can say why, and "keep used" ([keepUsed]) can settle it for good.
 */
fun Voucher.returnedToActive(nowMillis: Long): Boolean {
    if (cancelled || tenbisUsed || !manualUsed) return false
    val markedAt = usedAt ?: return false
    val kept = reviewResolvedAt != null && reviewResolvedAt >= markedAt
    return !kept && nowMillis - markedAt > RETURN_AFTER_DAYS * DAY_MS
}

fun Voucher.status(nowMillis: Long): VoucherStatus {
    if (cancelled) return VoucherStatus.CANCELLED
    // 10bis "used" is the truth: it beats my marks, my "keep used" answers and the expiry date.
    if (tenbisUsed) return VoucherStatus.USED_CONFIRMED
    if (manualUsed && !returnedToActive(nowMillis)) return VoucherStatus.USED_PENDING
    // Expired first: an expired voucher is never offered, whatever 10bis says about it.
    val expiry = expiryDate
    if (expiry != null && expiry.isBefore(nowMillis.toIsraelDate())) return VoucherStatus.EXPIRED
    return VoucherStatus.ACTIVE
}

/** Days until expiry; 0 = expires today, null = unknown expiry. */
fun Voucher.daysLeft(nowMillis: Long): Long? = expiryDate?.let { java.time.temporal.ChronoUnit.DAYS.between(nowMillis.toIsraelDate(), it) }

// --- My actions. Each returns the changed voucher; none touches 10bis-owned fields. -----------

fun Voucher.markUsed(nowMillis: Long): Voucher = copy(manualUsed = true, usedAt = nowMillis)

/** Undo of [markUsed]. Has no effect on the status once 10bis says "used": 10bis wins. */
fun Voucher.markActive(): Voucher = copy(manualUsed = false, usedAt = null, reviewResolvedAt = null)

/** "Keep used" on a voucher that [returnedToActive]: it really was scanned. It stays used and never returns again. */
fun Voucher.keepUsed(nowMillis: Long): Voucher =
    copy(manualUsed = true, usedAt = usedAt ?: tenbisUsedAt ?: nowMillis, reviewResolvedAt = nowMillis)

/** My fields of [mine] (marks, note, "keep used" answers) on this voucher. Undo uses it to put a voucher back. */
fun Voucher.withMarksOf(mine: Voucher): Voucher =
    copy(manualUsed = mine.manualUsed, usedAt = mine.usedAt, reviewResolvedAt = mine.reviewResolvedAt, checkedAt = mine.checkedAt)

/**
 * The 10bis-owned fields of [synced] on this voucher; my fields stay as they are now. A sync writes
 * through this, so a mark made while the sync was running is never lost.
 */
fun Voucher.withTenbisFieldsOf(synced: Voucher): Voucher =
    copy(
        barcode = synced.barcode,
        vendor = synced.vendor,
        amount = synced.amount,
        purchasedAt = synced.purchasedAt,
        expiresOn = synced.expiresOn,
        tenbisUsed = synced.tenbisUsed,
        tenbisUsedSeenAt = synced.tenbisUsedSeenAt,
        tenbisUsedAt = synced.tenbisUsedAt,
        tenbisUsedBranch = synced.tenbisUsedBranch,
        cancelled = synced.cancelled,
        lastSeenAt = synced.lastSeenAt,
        chainId = synced.chainId,
        chainName = synced.chainName,
    )

/** The field names [withTenbisFieldsOf] copies, for stores that write single fields. */
val TenbisOwnedFields: List<String> =
    listOf(
        "barcode",
        "vendor",
        "amount",
        "purchasedAt",
        "expiresOn",
        "tenbisUsed",
        "tenbisUsedSeenAt",
        "tenbisUsedAt",
        "tenbisUsedBranch",
        "cancelled",
        "lastSeenAt",
        "chainId",
        "chainName",
    )

/** What the vouchers I can use right now add up to: total ₪ and how many. */
fun List<Voucher>.available(nowMillis: Long): Pair<Int, Int> {
    val usable = filter { it.status(nowMillis).isUsable }
    return usable.sumOf { it.amount } to usable.size
}

// --- Lists ------------------------------------------------------------------------------------

/** Closest to expiry first; unknown expiry after known; then oldest purchase. */
val ExpiryFirst: Comparator<Voucher> =
    compareBy<Voucher>({ it.expiryDate == null }, { it.expiryDate }, { it.purchasedAt ?: Long.MAX_VALUE }, { it.orderId })

/**
 * The shop a voucher is paid at. Vouchers of different chains never mix: not in a group, not at the checkout.
 *
 * [key] is the identity: the vendor for the chains the app knows by name (whatever restaurant id 10bis
 * gives them), the 10bis restaurant id for any other chain, or the typed name for a manual one.
 */
data class Chain(val key: String, val name: String, val vendor: Vendor)

val Voucher.chain: Chain
    get() {
        if (vendor != Vendor.OTHER) return Chain(vendor.name, vendor.hebrewName, vendor)
        val name = chainName?.let(::shortChainName)?.takeIf { it.isNotEmpty() } ?: Vendor.OTHER.hebrewName
        val key =
            when {
                chainId != null -> "r$chainId"
                !chainName.isNullOrBlank() -> "n:$name"
                else -> Vendor.OTHER.name
            }
        return Chain(key, name, vendor)
    }

/** "רמי לוי - כלל ארצי" → "רמי לוי". UNVERIFIED for chains other than Shufersal: docs/10bis-api.md. */
fun shortChainName(name: String): String = name.substringBefore(" - ").trim()

/** "שופרסל ₪15 × 14": vouchers of one chain and one value. */
data class VoucherGroup(val chain: Chain, val amount: Int, val vouchers: List<Voucher>) {
    val vendor: Vendor get() = chain.vendor
    val count: Int get() = vouchers.size
    val total: Int get() = amount * count
    val soonestExpiry: LocalDate? get() = vouchers.mapNotNull { it.expiryDate }.minOrNull()
    val key: String get() = "${chain.key}-$amount"
}

fun List<Voucher>.grouped(): List<VoucherGroup> =
    groupBy { it.chain.key to it.amount }
        .map { (key, list) -> list.sortedWith(ExpiryFirst).let { VoucherGroup(it.first().chain, key.second, it) } }
        .sortedWith(
            compareBy<VoucherGroup>({ it.soonestExpiry == null }, { it.soonestExpiry }, { it.vendor }, { it.chain.name }, { it.amount }),
        )

fun List<Voucher>.usable(nowMillis: Long): List<Voucher> = filter { it.status(nowMillis).isUsable }.sortedWith(ExpiryFirst)

/** "I looked, it is still mine": stops the app from asking about an old voucher again. */
fun Voucher.markChecked(nowMillis: Long): Voucher = copy(checkedAt = nowMillis)

/** A break in purchase dates longer than this sets the older vouchers apart from the rest. */
const val FORGOTTEN_GAP_DAYS = 90L

/**
 * Usable 10bis vouchers that were bought long before the rest of the same chain and value and
 * are still unused. I use the oldest first, so a lone old voucher that outlived newer ones was most likely
 * used without 10bis reporting it — worth one look. Only a minority can stand out this way, and a
 * voucher I already confirmed ([Voucher.checkedAt]) is not flagged again.
 */
fun List<Voucher>.forgotten(nowMillis: Long): Set<String> =
    usable(nowMillis)
        .filter { it.source == VoucherSource.TENBIS && it.purchasedAt != null && !it.tenbisUsed }
        .groupBy { it.chain.key to it.amount }
        .values
        .flatMap { forgottenOfKind(it) }
        .toSet()

/** Within one chain and value: the vouchers before the last long break in purchase dates, when they are a minority. */
private fun forgottenOfKind(ofKind: List<Voucher>): List<String> {
    if (ofKind.size < 3) return emptyList()
    val byAge = ofKind.mapNotNull { voucher -> voucher.purchasedAt?.let { voucher to it } }.sortedBy { it.second }
    val gap = FORGOTTEN_GAP_DAYS * 24 * 60 * 60 * 1000
    val cut = (0 until byAge.size - 1).lastOrNull { byAge[it + 1].second - byAge[it].second > gap } ?: return emptyList()
    val old = byAge.take(cut + 1).map { it.first }
    return if (old.size * 2 < byAge.size) old.filter { it.checkedAt == null }.map { it.orderId } else emptyList()
}
