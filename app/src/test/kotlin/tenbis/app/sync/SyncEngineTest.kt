package tenbis.app.sync

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import tenbis.app.data.LocalStore
import tenbis.client.BudgetPeriods
import tenbis.client.CodeRequest
import tenbis.client.Moneycard
import tenbis.client.OrderDetail
import tenbis.client.OrderRestaurant
import tenbis.client.ReportData
import tenbis.client.ReportOrder
import tenbis.client.TenbisRemote
import tenbis.client.TenbisResult
import tenbis.client.TenbisUser
import tenbis.client.VoucherBarcode
import tenbis.client.VoucherSummary
import tenbis.core.SyncError
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.VoucherStatus
import tenbis.core.available
import tenbis.core.chain
import tenbis.core.markUsed
import tenbis.core.status
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncEngineTest {
    private val now = 1_794_400_000_000L

    /** A pretend 10bis: a set of voucher orders, each used or not. */
    private class FakeTenbis : TenbisRemote {
        val orders = LinkedHashMap<Long, Boolean>()
        var signedIn = true
        var refreshRevives = false
        var offline = false
        var orderCalls = 0
        var brokenDetails = false

        /** Order id → its shop (restaurant id, name). Orders not here are Shufersal's. */
        val chains = HashMap<Long, Pair<Long, String>>()

        /** Restaurant ids whose unused list was asked for, in order. */
        val listedFor = mutableListOf<Long>()

        /** Restaurant ids whose unused list 10bis refuses. */
        val refusedLists = HashSet<Long>()
        val detailCalls = mutableListOf<Long>()

        private fun chainOf(orderId: Long): Pair<Long, String> = chains[orderId] ?: (26698L to "שופרסל - כלל ארצי")

        /** Runs inside each detail call: something I do on the phone while the sync is under way. */
        var duringOrder: (Long) -> Unit = {}

        override fun requestCode(email: String) = TenbisResult.Ok(CodeRequest("t", null, "Code"))

        override fun verifyCode(email: String, request: CodeRequest, code: String) = currentUser()

        override fun currentUser(): TenbisResult<TenbisUser> =
            when {
                offline -> TenbisResult.Offline(IOException("down"))
                signedIn -> TenbisResult.Ok(TenbisUser(1, "someone@example.com", "ישראל"))
                else -> TenbisResult.Unauthorized
            }

        override fun refresh(): TenbisResult<Unit> {
            if (refreshRevives) signedIn = true
            return TenbisResult.Ok(Unit)
        }

        override fun unusedVouchers(restaurantId: Long): TenbisResult<List<VoucherSummary>> {
            listedFor += restaurantId
            if (restaurantId in refusedLists) return TenbisResult.Rejected("bad restaurant")
            return TenbisResult.Ok(
                orders
                    .filter { (id, used) -> !used && chainOf(id).first == restaurantId }
                    .keys
                    .map { VoucherSummary(it, "2026-11-01T13:00:00", 15.0, "2028-11-01T13:00:00") },
            )
        }

        override fun order(orderId: Long): TenbisResult<OrderDetail> {
            orderCalls++
            detailCalls += orderId
            duringOrder(orderId)
            if (brokenDetails) return TenbisResult.Unexpected("order: SerializationException")
            val used = orders[orderId] ?: return TenbisResult.NotFound
            return TenbisResult.Ok(detail(orderId, used))
        }

        private fun detail(orderId: Long, used: Boolean): OrderDetail {
            val (restaurantId, restaurantName) = chainOf(orderId)
            return OrderDetail(
                orderId = orderId,
                isBarcodeOrder = true,
                orderPlacementDateTime = 1_793_530_800,
                restaurant = OrderRestaurant(restaurantId, restaurantName, "Voucher"),
                barcode = barcode(orderId, if (restaurantId == 26698L) "SUPERSAL" else "OTHERCHAIN", used),
            )
        }

        private fun barcode(orderId: Long, vendor: String, used: Boolean) =
            VoucherBarcode(
                barCodeNumber = orderId.toString().padStart(20, '9'),
                vendor = vendor,
                amount = "15.00",
                used = used,
                validDate = "01/11/2028",
                dateUsed = if (used) "05/11/2026 18:00:00" else "01/01/0001 00:00:00",
                usedInBranchName = if (used) "סניף לדוגמה" else "",
            )

        override fun month(dateBias: Int): TenbisResult<ReportData> {
            val orderList = if (dateBias == 0) orders.keys.map(::reportOrder) else emptyList()
            return TenbisResult.Ok(ReportData(dateBias = dateBias, moneycards = listOf(card), orderList = orderList))
        }

        private fun reportOrder(orderId: Long) =
            ReportOrder(orderId = orderId, isBarCodeOrder = true, restaurantId = chainOf(orderId).first, total = 15.0)

        private val card =
            Moneycard(
                limitation = BudgetPeriods(daily = 14.0, monthly = 322.0),
                balance = BudgetPeriods(daily = 14.0, monthly = 210.0),
            )
    }

    private fun tenbisWith(vararg held: Pair<Long, Boolean>) = FakeTenbis().apply { held.forEach { (id, used) -> orders[id] = used } }

    private fun store() =
        LocalStore(
            File.createTempFile("store", ".json").apply {
                delete()
                deleteOnExit()
            },
        )

    private fun engine(tenbis: FakeTenbis, store: LocalStore, clock: () -> Long = { now }) = SyncEngine(tenbis, store, clock, pauseMs = 0)

    @Test
    fun `first sync imports unused vouchers as active and used ones as history`() =
        runTest {
            val tenbis = tenbisWith(1L to false, 2L to false, 3L to true)
            val store = store()

            assertTrue(engine(tenbis, store).sync(monthsBack = 6).ok)

            val byId = store.vouchers.first().associateBy { it.orderId }
            assertEquals(VoucherStatus.ACTIVE, byId.getValue("1").status(now))
            assertEquals(VoucherStatus.USED_CONFIRMED, byId.getValue("3").status(now))
            assertEquals("2028-11-01", byId.getValue("1").expiresOn)
            assertEquals(20, byId.getValue("1").barcode.length)
            assertEquals(30 to 2, store.vouchers.first().available(now))
        }

    @Test
    fun `first sync counts what it added, reads the budget and logs the run`() =
        runTest {
            val tenbis = tenbisWith(1L to false, 2L to false, 3L to true)
            val store = store()

            val outcome = engine(tenbis, store).sync(monthsBack = 6)

            assertTrue(outcome.ok)
            assertEquals(3, outcome.added)
            assertEquals(14.0, outcome.dailyBalance)
            assertTrue(store.syncRuns.first().first().ok)
            assertEquals(1, store.balanceChecks.first().size)
        }

    @Test
    fun `progress never counts a voucher twice`() =
        runTest {
            // Seen on the first real sync: 19 unused + 56 to read was shown as "75 found" out of 56.
            val tenbis = tenbisWith(1L to false, 2L to false, 3L to true)
            val seen = mutableListOf<SyncProgress>()

            engine(tenbis, store()).sync(monthsBack = 6) { seen += it }

            assertTrue(seen.isNotEmpty())
            assertEquals(3, seen.maxOf { it.found })
            assertTrue(seen.filter { it.step == "vouchers" }.all { it.found == it.total })
        }

    @Test
    fun `a second sync asks for details only when something changed`() =
        runTest {
            val tenbis = tenbisWith(1L to false, 2L to false)
            val store = store()
            engine(tenbis, store).sync(2)
            tenbis.orderCalls = 0

            engine(tenbis, store).sync(2)
            assertEquals(0, tenbis.orderCalls)

            tenbis.orders[2] = true
            tenbis.orders[4] = false
            val outcome = engine(tenbis, store).sync(2)
            assertEquals(2, tenbis.orderCalls)
            assertEquals(1, outcome.added)
        }

    /** One voucher synced, then marked used by me with a note. */
    private suspend fun markedAfterSync(tenbis: FakeTenbis, store: LocalStore) {
        engine(tenbis, store).sync(2)
        store.update("1") { it.markUsed(now).copy(note = "קופה 3") }
    }

    @Test
    fun `my mark survives sync`() =
        runTest {
            val tenbis = FakeTenbis().apply { orders[1] = false }
            val store = store()
            markedAfterSync(tenbis, store)

            engine(tenbis, store).sync(2)
            val pending = store.vouchers.first().single()
            assertEquals(VoucherStatus.USED_PENDING, pending.status(now))
            assertEquals("קופה 3", pending.note)
        }

    @Test
    fun `my mark is confirmed when 10bis catches up`() =
        runTest {
            val tenbis = FakeTenbis().apply { orders[1] = false }
            val store = store()
            markedAfterSync(tenbis, store)
            engine(tenbis, store).sync(2)

            tenbis.orders[1] = true
            engine(tenbis, store).sync(2)
            val confirmed = store.vouchers.first().single()
            assertEquals(VoucherStatus.USED_CONFIRMED, confirmed.status(now))
            assertEquals(now, confirmed.usedAt)
            assertEquals("סניף לדוגמה", confirmed.tenbisUsedBranch)
        }

    @Test
    fun `used at 10bis without my mark is used and confirmed`() =
        runTest {
            val tenbis = FakeTenbis().apply { orders[1] = false }
            val store = store()
            engine(tenbis, store).sync(2)

            tenbis.orders[1] = true
            engine(tenbis, store).sync(2)

            assertEquals(VoucherStatus.USED_CONFIRMED, store.vouchers.first().single().status(now))
        }

    @Test
    fun `an expired session stops the sync and keeps what is stored`() =
        runTest {
            val tenbis = FakeTenbis().apply { orders[1] = false }
            val store = store()
            engine(tenbis, store).sync(2)

            tenbis.signedIn = false
            val outcome = engine(tenbis, store).sync(2)

            assertFalse(outcome.ok)
            assertEquals(SyncError.SESSION_EXPIRED, outcome.error)
            assertEquals(1, store.vouchers.first().size)
            assertEquals(SyncError.SESSION_EXPIRED, store.syncRuns.first().first().error)
        }

    @Test
    fun `a refresh that revives the session lets the sync go on`() =
        runTest {
            val tenbis =
                tenbisWith(1L to false).apply {
                    signedIn = false
                    refreshRevives = true
                }
            assertTrue(engine(tenbis, store()).sync(2).ok)
        }

    @Test
    fun `offline and unreadable answers are told apart`() =
        runTest {
            val offline = FakeTenbis().apply { offline = true }
            assertEquals(SyncError.OFFLINE, engine(offline, store()).sync(2).error)

            val changed = tenbisWith(1L to false).apply { brokenDetails = true }
            assertEquals(SyncError.API_CHANGED, engine(changed, store()).sync(2).error)
        }

    @Test
    fun `a mark made while the sync runs is kept`() =
        runTest {
            val tenbis = FakeTenbis().apply { orders[1] = false }
            val store = store()
            engine(tenbis, store).sync(2)

            tenbis.orders[1] = true
            tenbis.duringOrder = { runBlocking { store.update("1") { it.markUsed(now).copy(note = "קופה 3") } } }
            assertTrue(engine(tenbis, store).sync(2).ok)

            val voucher = store.vouchers.first().single()
            assertEquals(VoucherStatus.USED_CONFIRMED, voucher.status(now))
            assertEquals("קופה 3", voucher.note)
            assertEquals("סניף לדוגמה", voucher.tenbisUsedBranch)
        }

    @Test
    fun `an order gone at 10bis is cancelled`() =
        runTest {
            val tenbis = tenbisWith(1L to false, 2L to false)
            val store = store()
            engine(tenbis, store).sync(2)

            tenbis.orders.remove(1L)
            tenbis.orders[2] = true
            assertTrue(engine(tenbis, store).sync(1).ok)
            val byId = store.vouchers.first().associateBy { it.orderId }
            assertEquals(VoucherStatus.CANCELLED, byId.getValue("1").status(now))
            assertEquals(VoucherStatus.USED_CONFIRMED, byId.getValue("2").status(now))
        }

    @Test
    fun `nothing is cancelled when every order is gone at once`() =
        runTest {
            val other = tenbisWith(3L to false, 4L to false)
            val otherStore = store()
            engine(other, otherStore).sync(2)
            other.orders.clear()
            assertEquals(SyncError.API_CHANGED, engine(other, otherStore).sync(1).error)
            assertTrue(otherStore.vouchers.first().none { it.status(now) == VoucherStatus.CANCELLED })
        }

    // --- chains other than Shufersal ---

    private fun ramiLevy() = tenbisWith(1L to false, 7L to false).apply { chains[7] = 555L to "רמי לוי - כלל ארצי" }

    @Test
    fun `a voucher of a chain the app does not know keeps its chain`() =
        runTest {
            val store = store()

            assertTrue(engine(ramiLevy(), store).sync(monthsBack = 1).ok)
            val ramiLevy = store.vouchers.first().single { it.orderId == "7" }
            assertEquals(Vendor.OTHER, ramiLevy.vendor)
            assertEquals(555L, ramiLevy.chainId)
            assertEquals("רמי לוי", ramiLevy.chain.name)
            assertEquals("r555", ramiLevy.chain.key)
        }

    @Test
    fun `the unused list of a chain the app learned is asked for next time`() =
        runTest {
            val tenbis = ramiLevy()
            val store = store()
            assertTrue(engine(tenbis, store).sync(monthsBack = 1).ok)

            tenbis.listedFor.clear()
            tenbis.detailCalls.clear()
            assertTrue(engine(tenbis, store).sync(monthsBack = 1).ok)
            assertTrue(555L in tenbis.listedFor, "asked for ${tenbis.listedFor}")
            // On the unused list, so no detail call is needed for it.
            assertFalse(7L in tenbis.detailCalls)
            assertEquals("r555", store.vouchers.first().single { it.orderId == "7" }.chain.key)
        }

    @Test
    fun `10bis refusing the unused list of a learned chain does not fail the sync`() =
        runTest {
            val tenbis = tenbisWith(7L to false).apply { chains[7] = 555L to "רמי לוי" }
            val store = store()
            engine(tenbis, store).sync(monthsBack = 1)

            tenbis.refusedLists += 555L
            tenbis.detailCalls.clear()
            val outcome = engine(tenbis, store).sync(monthsBack = 1)
            assertTrue(outcome.ok)
            // Checked one by one instead.
            assertTrue(7L in tenbis.detailCalls)
        }

    /** Long used, of a chain the app did not keep yet. */
    private fun storedWithoutChain() =
        Voucher(
            orderId = "7",
            barcode = "9".repeat(20),
            vendor = Vendor.OTHER,
            amount = 15,
            expiresOn = "2028-11-01",
            tenbisUsed = true,
            tenbisUsedSeenAt = now,
            manualUsed = true,
            usedAt = now - 200L * 24 * 60 * 60 * 1000,
        )

    @Test
    fun `a voucher of another chain stored before chains were kept gets its chain once`() =
        runTest {
            val tenbis = tenbisWith(7L to true).apply { chains[7] = 555L to "יוחננוף" }
            val store = store()
            store.upsert(listOf(storedWithoutChain()))

            assertTrue(engine(tenbis, store).sync(monthsBack = 1).ok)
            assertTrue(7L in tenbis.detailCalls)
            val fixed = store.vouchers.first().single()
            assertEquals("יוחננוף", fixed.chain.name)
            assertTrue(fixed.manualUsed)

            tenbis.detailCalls.clear()
            engine(tenbis, store).sync(monthsBack = 1)
            assertFalse(7L in tenbis.detailCalls)
        }
}
