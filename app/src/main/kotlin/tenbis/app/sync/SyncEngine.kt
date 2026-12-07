package tenbis.app.sync

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import tenbis.app.data.AppStore
import tenbis.client.Moneycard
import tenbis.client.TenbisRemote
import tenbis.client.TenbisResult
import tenbis.client.VoucherSummary
import tenbis.core.BalanceCheck
import tenbis.core.IsraelZone
import tenbis.core.RemoteVoucher
import tenbis.core.SyncError
import tenbis.core.SyncMerge
import tenbis.core.SyncRun
import tenbis.core.Vendor
import tenbis.core.Voucher

data class SyncProgress(val step: String, val done: Int, val total: Int, val found: Int)

data class SyncOutcome(
    val ok: Boolean,
    val error: SyncError? = null,
    /** Vouchers 10bis told us about in this run. */
    val found: Int = 0,
    /** Of those, new to this app. */
    val added: Int = 0,
    val dailyBalance: Double? = null,
    val dailyLimit: Double? = null,
    val monthlyBalance: Double? = null,
)

/**
 * Pulls vouchers from 10bis into the store. Pure logic over [TenbisRemote] and [AppStore], so it is
 * unit-tested without Android or the network.
 *
 * How (docs/10bis-api.md, "Sync"):
 *  1. `GetUserVouchers` per vendor = what 10bis considers unused. New ids get one detail call (barcode).
 *  2. A voucher I hold that 10bis has not reported as used, and that is missing from that list, gets
 *     a detail call: normally it comes back `used`, with date and branch.
 *  3. The last [monthsBack] monthly reports catch vouchers bought and used between two syncs.
 *
 * My marks are never overwritten: every change goes through [SyncMerge].
 */
class SyncEngine(
    private val remote: TenbisRemote,
    private val store: AppStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val pauseMs: Long = 150,
) {
    private class Stop(val error: SyncError) : Exception()

    suspend fun sync(monthsBack: Int, onProgress: (SyncProgress) -> Unit = {}): SyncOutcome {
        val outcome =
            try {
                run(monthsBack, onProgress)
            } catch (stop: Stop) {
                SyncOutcome(ok = false, error = stop.error)
            }
        val at = now()
        store.addSyncRun(
            SyncRun(id = at.toString(), at = at, ok = outcome.ok, error = outcome.error, found = outcome.found, added = outcome.added),
        )
        return outcome
    }

    private suspend fun run(monthsBack: Int, onProgress: (SyncProgress) -> Unit): SyncOutcome {
        ensureSession()
        val pass = Pass(store.vouchers.first().associateBy { it.orderId }, now(), onProgress)
        pass.readUnusedLists()
        pass.queueVouchersThatLeftTheList()
        val card = pass.readMonths(monthsBack)
        pass.readDetails()
        return pass.save(card)
    }

    /** Makes sure 10bis still knows us; tries one refresh before giving up on the session. */
    private fun ensureSession() {
        when (val user = remote.currentUser()) {
            is TenbisResult.Ok -> return
            is TenbisResult.Unauthorized, is TenbisResult.Rejected -> Unit
            else -> unwrap(user)
        }
        remote.refresh()
        when (val retry = remote.currentUser()) {
            is TenbisResult.Ok -> return
            is TenbisResult.Unauthorized, is TenbisResult.Rejected -> throw Stop(SyncError.SESSION_EXPIRED)
            else -> unwrap(retry)
        }
    }

    private fun <T> unwrap(result: TenbisResult<T>): T {
        if (result is TenbisResult.Ok) return result.value
        throw Stop(errorOf(result))
    }

    private fun errorOf(result: TenbisResult<*>): SyncError =
        when (result) {
            is TenbisResult.Unauthorized -> SyncError.SESSION_EXPIRED
            is TenbisResult.Offline -> SyncError.OFFLINE
            else -> SyncError.API_CHANGED
        }

    private enum class Detail { READ, MISSING, FAILED }

    /** One sync run: what it has learned so far, step by step. */
    private inner class Pass(val existing: Map<String, Voucher>, val startedAt: Long, val onProgress: (SyncProgress) -> Unit) {
        val changed = LinkedHashMap<String, Voucher>()
        val toFetch = LinkedHashSet<Long>()
        val listed = HashSet<String>()

        /**
         * 1. What 10bis considers unused: the chains the app knows, plus every other chain I hold a
         *    voucher of (its restaurant id came with the order details).
         */
        fun readUnusedLists() {
            for ((restaurantId, vendor) in SyncRules.shopsToList(existing.values, startedAt)) {
                unusedList(restaurantId, vendor).forEach { take(it, restaurantId, vendor) }
            }
        }

        /**
         * A chain the app learned from an order is unverified with this call: if 10bis does not
         * answer for it, its vouchers are checked one by one in step 2 instead of failing the sync.
         */
        private fun unusedList(restaurantId: Long, vendor: Vendor): List<VoucherSummary> {
            val answer = remote.unusedVouchers(restaurantId)
            val unanswered = answer !is TenbisResult.Ok && answer !is TenbisResult.Unauthorized && answer !is TenbisResult.Offline
            return if (vendor == Vendor.OTHER && unanswered) emptyList() else unwrap(answer)
        }

        private fun take(summary: VoucherSummary, restaurantId: Long, vendor: Vendor) {
            val id = summary.orderId.toString()
            listed += id
            val mine = existing[id]
            if (mine == null || mine.barcode.isEmpty()) {
                toFetch += summary.orderId
            } else {
                changed[id] = SyncMerge.merge(mine, seenUnused(mine, summary, restaurantId, vendor), startedAt)
            }
        }

        private fun seenUnused(mine: Voucher, summary: VoucherSummary, restaurantId: Long, vendor: Vendor): RemoteVoucher =
            RemoteVoucher(
                orderId = mine.orderId,
                barcode = mine.barcode,
                vendor = vendor,
                amount = summary.amount.toInt(),
                chainId = mine.chainId ?: restaurantId,
                chainName = mine.chainName,
                purchasedAt = summary.purchasedAt?.atZone(IsraelZone)?.toInstant()?.toEpochMilli() ?: mine.purchasedAt,
                expiresOn = summary.expiresAt?.toLocalDate()?.toString() ?: mine.expiresOn,
                used = false,
            )

        /**
         * 2. Vouchers I hold that left the unused list: ask what happened to each. Long settled ones
         *    (expired a month ago, or marked used three months ago) are no longer asked about, so
         *    syncs do not grow slower with every voucher ever bought. And once: a voucher of an
         *    unknown chain stored before the app kept chains gets its chain's id and name.
         */
        fun queueVouchersThatLeftTheList() {
            existing.values
                .filter { SyncRules.waitingForTenbis(it) && it.orderId !in listed && !SyncRules.settled(it, startedAt) }
                .mapNotNullTo(toFetch) { it.orderId.toLongOrNull() }
            existing.values.filter(SyncRules::needsChain).mapNotNullTo(toFetch) { it.orderId.toLongOrNull() }
        }

        /** 3. Recent months: voucher orders this app has never seen. Returns this month's budget card. */
        suspend fun readMonths(monthsBack: Int): Moneycard? {
            var card: Moneycard? = null
            for (bias in 0 downTo -(monthsBack - 1).coerceAtLeast(0)) {
                onProgress(SyncProgress("months", -bias, monthsBack, SyncRules.foundSoFar(listed, toFetch)))
                val report = unwrap(remote.month(bias))
                if (bias == 0) card = report.moneycards.firstOrNull { !it.isTenbisCredit && !it.cardDeleted }?.also { logBalance(it) }
                report.orderList.filter { it.isBarCodeOrder && it.orderId.toString() !in existing }.mapTo(toFetch) { it.orderId }
                delay(pauseMs)
            }
            return card
        }

        private suspend fun logBalance(card: Moneycard) {
            store.addBalanceCheck(
                BalanceCheck(at = now(), daily = card.balance.daily, monthly = card.balance.monthly, dailyLimit = card.limitation.daily),
            )
        }

        /** Details: barcode, expiry, used flag. An order gone at 10bis is a cancelled voucher. */
        suspend fun readDetails() {
            val missing = LinkedHashSet<String>()
            var failed = 0
            toFetch.forEachIndexed { index, orderId ->
                onProgress(SyncProgress("vouchers", index, toFetch.size, SyncRules.foundSoFar(listed, toFetch)))
                when (readDetail(orderId)) {
                    Detail.READ -> Unit
                    Detail.MISSING -> missing += orderId.toString()
                    Detail.FAILED -> failed++
                }
                delay(pauseMs)
            }
            checkReadable(failed, missing.size)
            // A cancelled voucher that 10bis lists again is un-cancelled by the next merge.
            missing.mapNotNull { existing[it] }.forEach { changed[it.orderId] = SyncMerge.cancelled(it).copy(lastSeenAt = startedAt) }
        }

        private fun readDetail(orderId: Long): Detail =
            when (val result = remote.order(orderId)) {
                is TenbisResult.Ok -> {
                    SyncRules.toRemote(result.value)?.let { changed[it.orderId] = SyncMerge.merge(existing[it.orderId], it, startedAt) }
                    Detail.READ
                }
                // The order is gone at 10bis: a voucher I hold is cancelled (UNVERIFIED: docs/10bis-api.md).
                is TenbisResult.NotFound -> Detail.MISSING
                is TenbisResult.Rejected, is TenbisResult.Unexpected -> Detail.FAILED
                else -> throw Stop(errorOf(result))
            }

        /**
         * One odd order is tolerable; nothing readable at all means the API changed. So does every
         * order being "not found" at once: then the address moved, and nothing is marked cancelled.
         */
        private fun checkReadable(failed: Int, missing: Int) {
            val nothingRead = toFetch.isNotEmpty() && failed == toFetch.size
            val allGone = toFetch.size >= 2 && missing + failed == toFetch.size
            if (nothingRead || allGone) throw Stop(SyncError.API_CHANGED)
        }

        /** Written as 10bis fields only: marks I made while this sync ran stay. */
        suspend fun save(card: Moneycard?): SyncOutcome {
            store.saveSynced(changed.values.filter { it != existing[it.orderId] })
            onProgress(SyncProgress("done", toFetch.size, toFetch.size, changed.size))
            return SyncOutcome(
                ok = true,
                found = changed.size,
                added = changed.keys.count { it !in existing },
                dailyBalance = card?.balance?.daily,
                dailyLimit = card?.limitation?.daily,
                monthlyBalance = card?.balance?.monthly,
            )
        }
    }
}
