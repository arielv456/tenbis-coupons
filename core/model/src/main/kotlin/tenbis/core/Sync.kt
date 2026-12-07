package tenbis.core

import kotlinx.serialization.Serializable

/** What 10bis reports about one voucher, already translated out of its JSON. */
data class RemoteVoucher(
    val orderId: String,
    val barcode: String,
    val vendor: Vendor,
    val amount: Int,
    val purchasedAt: Long?,
    val expiresOn: String?,
    val used: Boolean,
    val usedAt: Long? = null,
    val usedBranch: String? = null,
    /** 10bis restaurant id and name of the shop; null when this call did not say. */
    val chainId: Long? = null,
    val chainName: String? = null,
)

object SyncMerge {
    /**
     * Folds what 10bis says into what I hold. **Never overwrites my marks.**
     *
     * A voucher seen for the first time that 10bis already reports as used is history, not a
     * conflict: it is stored as used and confirmed, so a first sync does not flood "for review".
     */
    fun merge(existing: Voucher?, remote: RemoteVoucher, nowMillis: Long): Voucher =
        existing?.updatedFrom(remote, nowMillis) ?: firstSeen(remote, nowMillis)

    private fun firstSeen(remote: RemoteVoucher, nowMillis: Long): Voucher =
        Voucher(
            orderId = remote.orderId,
            barcode = remote.barcode,
            vendor = remote.vendor,
            amount = remote.amount,
            purchasedAt = remote.purchasedAt,
            expiresOn = remote.expiresOn,
            lastSeenAt = nowMillis,
            addedAt = nowMillis,
            chainId = remote.chainId,
            chainName = remote.chainName,
        ).withTenbisUse(remote, nowMillis).withFirstSeenMarks(remote, nowMillis)

    private fun Voucher.updatedFrom(remote: RemoteVoucher, nowMillis: Long): Voucher =
        copy(
            barcode = remote.barcode.ifEmpty { barcode },
            vendor = remote.vendor,
            amount = remote.amount,
            purchasedAt = remote.purchasedAt ?: purchasedAt,
            expiresOn = remote.expiresOn ?: expiresOn,
            cancelled = false,
            lastSeenAt = nowMillis,
            chainId = remote.chainId ?: chainId,
            chainName = remote.chainName ?: chainName,
        ).withTenbisUse(remote, nowMillis)

    /** What 10bis says about the redemption. Keeps what an earlier sync learned when this call is silent. */
    private fun Voucher.withTenbisUse(remote: RemoteVoucher, nowMillis: Long): Voucher =
        copy(
            tenbisUsed = remote.used,
            tenbisUsedSeenAt = if (remote.used) tenbisUsedSeenAt ?: nowMillis else null,
            tenbisUsedAt = if (remote.used) remote.usedAt ?: tenbisUsedAt else null,
            tenbisUsedBranch = if (remote.used) remote.usedBranch ?: tenbisUsedBranch else null,
        )

    /** A voucher already used when first seen is history: marked used and answered, not "for review". */
    private fun Voucher.withFirstSeenMarks(remote: RemoteVoucher, nowMillis: Long): Voucher =
        if (!remote.used) {
            this
        } else {
            copy(manualUsed = true, usedAt = remote.usedAt ?: nowMillis, reviewResolvedAt = nowMillis)
        }

    /** The order no longer exists at 10bis. My marks stay; it leaves the balance and stays in history. */
    fun cancelled(existing: Voucher): Voucher = existing.copy(cancelled = true)
}

@Serializable
data class SyncRun(val id: String, val at: Long, val ok: Boolean, val error: SyncError? = null, val found: Int = 0, val added: Int = 0)

@Serializable
enum class SyncError {
    /** No network, or 10bis did not answer. */
    OFFLINE,

    /** The 10bis session is gone; a new one-time code is needed. */
    SESSION_EXPIRED,

    /** 10bis answered with something we do not understand: the API changed, or Cloudflare blocked us. */
    API_CHANGED,
}

@Serializable
data class BalanceCheck(val at: Long, val daily: Double, val monthly: Double, val dailyLimit: Double)

@Serializable
enum class PurchaseResult { STARTED, SUCCESS, FAILED, UNKNOWN }

/** One purchase attempt made by the app. [id] is the idempotency key: one per calendar day. */
@Serializable
data class PurchaseRecord(
    val id: String,
    val day: String,
    val at: Long,
    val vendor: Vendor,
    val amount: Int,
    val result: PurchaseResult,
    val message: String? = null,
)

/** One purchase a day: a started, successful or unknown attempt on [day] counts, a failed one does not. */
fun List<PurchaseRecord>.boughtOn(day: String): Boolean = any { it.day == day && it.result != PurchaseResult.FAILED }
