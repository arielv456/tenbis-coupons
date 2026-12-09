package tenbis.app.sync

import tenbis.client.OrderDetail
import tenbis.client.TenbisEndpoints
import tenbis.client.VoucherBarcode
import tenbis.core.IsraelZone
import tenbis.core.RemoteVoucher
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.VoucherSource
import tenbis.core.daysLeft
import tenbis.core.returnedToActive

/** The pure rules of a sync: which shops to ask, which vouchers are settled, how 10bis data maps to a voucher. */
internal object SyncRules {
    /** Distinct vouchers seen so far: on the unused list, waiting for their details, or both. */
    fun foundSoFar(listed: Set<String>, toFetch: Set<Long>): Int = listed.size + toFetch.count { it.toString() !in listed }

    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val SETTLED_EXPIRED_DAYS = 30L
    private const val SETTLED_USED_DAYS = 90L

    /**
     * A voucher whose story is over: expired a month ago, or marked used three months ago. A mark that
     * returned to active is not over: the voucher counts as mine again and 10bis must keep being asked.
     */
    fun settled(voucher: Voucher, nowMillis: Long): Boolean {
        val daysLeft = voucher.daysLeft(nowMillis)
        if (daysLeft != null && daysLeft < -SETTLED_EXPIRED_DAYS) return true
        val usedAt = voucher.usedAt
        return voucher.manualUsed && usedAt != null && nowMillis - usedAt > SETTLED_USED_DAYS * DAY_MS &&
            !voucher.returnedToActive(nowMillis)
    }

    /** A 10bis voucher that 10bis has not reported as used or cancelled yet. */
    fun waitingForTenbis(voucher: Voucher): Boolean = voucher.source == VoucherSource.TENBIS && !voucher.cancelled && !voucher.tenbisUsed

    /** A voucher of an unknown chain stored before the app kept chains: its details say which chain. */
    fun needsChain(voucher: Voucher): Boolean =
        voucher.source == VoucherSource.TENBIS && voucher.vendor == Vendor.OTHER && voucher.chainId == null && !voucher.cancelled

    val VENDORS: List<Pair<Long, Vendor>> =
        listOf(
            TenbisEndpoints.SHUFERSAL to Vendor.SHUFERSAL,
            TenbisEndpoints.VICTORY to Vendor.VICTORY,
        )

    /**
     * The voucher shops whose unused list a sync asks for: [VENDORS], plus the chain of every
     * voucher I hold from another chain, so its vouchers do not each need a detail call on every
     * sync. Chains of long-settled vouchers only are left out. UNVERIFIED that `GetUserVouchers`
     * answers for chains other than Shufersal (docs/10bis-api.md).
     */
    fun shopsToList(vouchers: Collection<Voucher>, nowMillis: Long): List<Pair<Long, Vendor>> {
        val known = VENDORS.map { it.first }.toSet()
        val others =
            vouchers
                .filter { it.source == VoucherSource.TENBIS && it.vendor == Vendor.OTHER && !settled(it, nowMillis) }
                .mapNotNull { it.chainId }
                .filter { it > 0 && it !in known }
                .distinct()
                .sorted()
                .map { it to Vendor.OTHER }
        return VENDORS + others
    }

    fun vendorOf(restaurantId: Long?, vendorCode: String?): Vendor =
        when {
            restaurantId == TenbisEndpoints.SHUFERSAL || vendorCode.equals("SUPERSAL", ignoreCase = true) -> Vendor.SHUFERSAL
            restaurantId == TenbisEndpoints.VICTORY || vendorCode?.contains("VICTORY", ignoreCase = true) == true -> Vendor.VICTORY
            else -> Vendor.OTHER
        }

    /** An order detail as a [RemoteVoucher]; null when the order carries no voucher. */
    fun toRemote(order: OrderDetail): RemoteVoucher? =
        order.barcode?.takeIf { it.barCodeNumber.isNotBlank() }?.let { remoteVoucher(order, it) }

    private fun remoteVoucher(order: OrderDetail, barcode: VoucherBarcode): RemoteVoucher =
        RemoteVoucher(
            orderId = order.orderId.toString(),
            barcode = barcode.barCodeNumber,
            vendor = vendorOf(order.restaurant?.restaurantId, barcode.vendor),
            amount = barcode.amountValue?.toInt() ?: 0,
            purchasedAt = order.orderPlacementDateTime?.let { it * 1000 },
            expiresOn = barcode.expiresOn?.toString(),
            used = barcode.used,
            usedAt = barcode.usedAt?.atZone(IsraelZone)?.toInstant()?.toEpochMilli(),
            usedBranch = barcode.usedInBranch,
            chainId = order.restaurant?.restaurantId?.takeIf { it > 0 },
            chainName = order.restaurant?.restaurantName?.trim()?.takeIf { it.isNotEmpty() },
        )
}
