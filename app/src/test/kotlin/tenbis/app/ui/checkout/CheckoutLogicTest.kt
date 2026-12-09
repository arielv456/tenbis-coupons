package tenbis.app.ui.checkout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import tenbis.app.data.LocalStore
import tenbis.app.ui.checkout.CheckoutTestData.MINUTE
import tenbis.app.ui.checkout.CheckoutTestData.fifteens
import tenbis.app.ui.checkout.CheckoutTestData.now
import tenbis.app.ui.checkout.CheckoutTestData.statuses
import tenbis.app.ui.checkout.CheckoutTestData.store
import tenbis.app.ui.checkout.CheckoutTestData.voucher
import tenbis.core.CheckoutSession
import tenbis.core.ScanResult
import tenbis.core.Vendor
import tenbis.core.VoucherStatus
import tenbis.core.markUsed
import tenbis.core.usable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where the checkout starts, and what it marks in steps 2 and 3. */
class CheckoutLogicTest {
    // --- where the flow starts ---

    @Test
    fun `with nothing saved the flow starts at the amount, or at the voucher it was opened from`() {
        val usable = fifteens(3)
        assertEquals(CheckoutEntry.Amount, CheckoutRules.entry(null, null, usable, now))
        val fromVoucher = assertIs<CheckoutEntry.Sequence>(CheckoutRules.entry(null, "2", usable, now))
        assertEquals(listOf("2"), fromVoucher.session.voucherIds)
        assertNull(fromVoucher.session.purchaseAmount)
        assertEquals(CheckoutEntry.Amount, CheckoutRules.entry(null, "gone", usable, now), "a voucher that can not be scanned")
    }

    @Test
    fun `a sequence left in the middle is offered again for an hour, then forgotten`() {
        val usable = fifteens(12)
        val left = CheckoutRules.newSession(usable, 180, now).record("1", ScanResult.SCANNED).record("2", ScanResult.NOT_SCANNED)
        assertEquals(CheckoutEntry.Resume(left), CheckoutRules.entry(left, null, usable, now + 59 * MINUTE))
        assertEquals(CheckoutEntry.Resume(left), CheckoutRules.entry(left, "5", usable, now + 59 * MINUTE), "asked before it is dropped")
        assertEquals(CheckoutEntry.Amount, CheckoutRules.entry(left, null, usable, now + 61 * MINUTE))
        assertIs<CheckoutEntry.Sequence>(CheckoutRules.entry(left, "5", usable, now + 61 * MINUTE))
        // "להתחיל מחדש"
        assertEquals(CheckoutEntry.Amount, CheckoutRules.fresh(null, usable, now))
    }

    @Test
    fun `a sequence that was answered to the end but never reached the summary is finished on return`() {
        val usable = fifteens(2)
        val done = CheckoutRules.newSession(usable, null, now).record("1", ScanResult.SCANNED).record("2", ScanResult.NOT_SCANNED)
        assertEquals(CheckoutEntry.Finish(done), CheckoutRules.entry(done, null, usable, now + 5 * 60 * MINUTE))
        assertEquals(CheckoutEntry.Amount, CheckoutRules.entry(done.copy(finishedAt = now), null, usable, now))
        val nothingScanned =
            CheckoutRules
                .newSession(
                    usable,
                    null,
                    now,
                ).record("1", ScanResult.NOT_SCANNED)
                .record("2", ScanResult.NOT_SCANNED)
        assertEquals(CheckoutEntry.Amount, CheckoutRules.entry(nothingScanned, null, usable, now))
    }

    // --- steps 2 and 3: what gets marked ---

    @Test
    fun `leaving in the middle marks nothing`() =
        runTest {
            val store = store()
            store.upsert(fifteens(14))
            val plan = AmountPlanner.plan(store.vouchers.first().usable(now), 180)
            var session = CheckoutRules.newSession(plan.picked, plan.purchaseAmount, now)
            (1..5).forEach { session = session.record("$it", ScanResult.SCANNED) }

            assertEquals(5, session.nextIndex)
            assertTrue(CheckoutRules.marksOnFinish(session, store.vouchers.first(), now).isEmpty())
            assertTrue(CheckoutRules.usedOnFinish(session).isEmpty())
            store.apply(CheckoutRules.marksOnFinish(session, store.vouchers.first(), now), now)

            assertTrue(store.statuses().values.all { it == VoucherStatus.ACTIVE })
            assertEquals(14, store.vouchers.first().usable(now).size)
            assertIs<CheckoutEntry.Resume>(CheckoutRules.entry(session, null, store.vouchers.first().usable(now), now + 10 * MINUTE))
        }

    /** Fourteen ₪15 vouchers, twelve of them sent to a ₪180 purchase; the 7th was not scanned. */
    private suspend fun finishedTwelve(store: LocalStore): CheckoutSession {
        store.upsert(fifteens(14))
        val plan = AmountPlanner.plan(store.vouchers.first().usable(now), 180)
        var session = CheckoutRules.newSession(plan.picked, plan.purchaseAmount, now)
        (1..12).forEach { session = session.record("$it", if (it == 7) ScanResult.NOT_SCANNED else ScanResult.SCANNED) }
        assertTrue(session.isComplete)
        store.apply(CheckoutRules.marksOnFinish(session, store.vouchers.first(), now), now)
        return session
    }

    @Test
    fun `the summary marks what was scanned as used and pending, and leaves the rest active`() =
        runTest {
            val store = store()
            finishedTwelve(store)

            val statuses = store.statuses()
            assertEquals(11, statuses.count { it.value == VoucherStatus.USED_PENDING })
            assertEquals(setOf("7", "13", "14"), statuses.filterValues { it == VoucherStatus.ACTIVE }.keys)
        }

    @Test
    fun `the summary counts what was used and what is left`() =
        runTest {
            val store = store()
            val session = finishedTwelve(store)
            val summary = CheckoutRules.summary(session, CheckoutRules.usedOnFinish(session), store.vouchers.first())

            assertEquals(11, summary.usedCount)
            assertEquals(165, summary.usedTotal)
            assertEquals(15, summary.byCard)
            assertEquals(180, summary.purchaseAmount)
            val leftGroup = summary.left.single()
            assertEquals(listOf("7"), leftGroup.ids)
            assertFalse(leftGroup.used)
            assertEquals(7, summary.positions["7"])
        }

    @Test
    fun `the summary has one group for the used vouchers of one chain and value`() =
        runTest {
            val store = store()
            val session = finishedTwelve(store)
            val usedGroup = CheckoutRules.summary(session, CheckoutRules.usedOnFinish(session), store.vouchers.first()).used.single()

            assertEquals(Vendor.SHUFERSAL, usedGroup.vendor)
            assertEquals(15, usedGroup.amount)
            assertEquals(11, usedGroup.count)
            assertFalse(usedGroup.confirmed)
        }

    /** A ₪50 and three ₪15 sent to a ₪95 purchase, all scanned and marked by the summary. */
    private suspend fun finishedNinetyFive(store: LocalStore): CheckoutSession {
        val vouchers = fifteens(3) + voucher("fifty", 50, "2026-12-01")
        store.upsert(vouchers)
        var session = CheckoutRules.newSession(AmountPlanner.plan(vouchers, 95).picked, 95, now)
        session.voucherIds.forEach { session = session.record(it, ScanResult.SCANNED) }
        store.apply(CheckoutRules.marksOnFinish(session, store.vouchers.first(), now), now)
        return session
    }

    /** Applies the change from [used] to [next] as the summary does, and returns [next]. */
    private suspend fun LocalStore.change(used: Set<String>, next: Set<String>, at: Long = now): Set<String> {
        apply(CheckoutRules.marksForChange(used, next), at)
        return next
    }

    @Test
    fun `a purchase of two values marks every voucher in it, in two groups`() =
        runTest {
            val store = store()
            val session = finishedNinetyFive(store)
            assertEquals(listOf("fifty", "1", "2", "3"), session.voucherIds)
            assertEquals(2, CheckoutRules.summary(session, CheckoutRules.usedOnFinish(session), store.vouchers.first()).used.size)
        }

    @Test
    fun `undo for one voucher puts it back to active`() =
        runTest {
            val store = store()
            val session = finishedNinetyFive(store)
            val used = CheckoutRules.usedOnFinish(session)
            assertEquals(listOf(Mark("2", used = false)), CheckoutRules.marksForChange(used, used - "2"))

            val after = store.change(used, used - "2")
            assertEquals(VoucherStatus.ACTIVE, store.statuses()["2"])
            val summary = CheckoutRules.summary(session, after, store.vouchers.first())
            assertEquals(3, summary.usedCount)
            assertEquals(80, summary.usedTotal)
            assertEquals(15, summary.byCard)
            assertEquals(listOf("2"), summary.left.single().ids)
        }

    @Test
    fun `undo for a group puts its vouchers back to active`() =
        runTest {
            val store = store()
            val session = finishedNinetyFive(store)
            val used = CheckoutRules.usedOnFinish(session)
            val fifteenGroup = CheckoutRules.summary(session, used, store.vouchers.first()).used.first { it.amount == 15 }

            store.change(used, used - fifteenGroup.ids.toSet())
            assertEquals(setOf("fifty"), store.statuses().filterValues { it == VoucherStatus.USED_PENDING }.keys)
        }

    @Test
    fun `undo for everything puts every voucher back to active`() =
        runTest {
            val store = store()
            val session = finishedNinetyFive(store)
            val used = CheckoutRules.usedOnFinish(session)
            val everything = CheckoutRules.summary(session, used, store.vouchers.first()).usedIds.toSet()

            val after = store.change(used, used - everything)
            assertTrue(store.statuses().values.all { it == VoucherStatus.ACTIVE })
            assertTrue(store.vouchers.first().none { it.manualUsed || it.usedAt != null })
            val summary = CheckoutRules.summary(session, after, store.vouchers.first())
            assertEquals(0, summary.usedCount)
            assertEquals(95, summary.byCard)
            assertEquals(4, summary.leftCount)
        }

    @Test
    fun `an undo can be reversed`() =
        runTest {
            val store = store()
            val session = finishedNinetyFive(store)
            val none = store.change(CheckoutRules.usedOnFinish(session), emptySet())

            // "בעצם נסרק".
            assertEquals(listOf(Mark("1", used = true)), CheckoutRules.marksForChange(none, setOf("1")))
            val after = store.change(none, setOf("1"), now + MINUTE)
            assertEquals(VoucherStatus.USED_PENDING, store.statuses()["1"])
            assertEquals(now + MINUTE, store.vouchers.first().first { it.orderId == "1" }.usedAt)
            assertTrue(CheckoutRules.marksForChange(after, after).isEmpty())
        }

    @Test
    fun `a voucher whose old mark returned to active is marked again when scanned`() {
        val returned = voucher("1").markUsed(now - 30 * 24 * 60 * MINUTE)
        val session = CheckoutSession(startedAt = now, voucherIds = listOf("1")).record("1", ScanResult.SCANNED)
        assertEquals(listOf(Mark("1", used = true)), CheckoutRules.marksOnFinish(session, listOf(returned), now))
    }

    @Test
    fun `a not scanned voucher can be marked after all, and a voucher I already marked is not marked twice`() {
        val earlier = now - 30 * MINUTE
        val vouchers = listOf(voucher("1").markUsed(earlier), voucher("2"), voucher("3"))
        val session =
            CheckoutSession(startedAt = now, voucherIds = listOf("1", "2", "3"))
                .record("1", ScanResult.SCANNED)
                .record("2", ScanResult.SCANNED)
                .record("3", ScanResult.NOT_SCANNED)
        assertEquals(listOf(Mark("2", used = true)), CheckoutRules.marksOnFinish(session, vouchers, now))
        assertEquals(setOf("1", "2"), CheckoutRules.usedOnFinish(session))
        assertEquals(listOf(Mark("3", used = true)), CheckoutRules.marksForChange(setOf("1", "2"), setOf("1", "2", "3")))
    }

    /** Two chains and two values, "d" already used according to 10bis; all scanned but "b". */
    private fun mixedSummary(): CheckoutSummary {
        val vouchers =
            listOf(
                voucher("a", 15, "2027-01-01"),
                voucher("b", 15, "2027-01-02"),
                voucher("c", 50, "2027-01-03"),
                voucher("d", 15, "2027-01-04", Vendor.VICTORY).copy(tenbisUsed = true),
            )
        var session = CheckoutSession(startedAt = now, voucherIds = vouchers.map { it.orderId })
        session.voucherIds.forEach { session = session.record(it, if (it == "b") ScanResult.NOT_SCANNED else ScanResult.SCANNED) }
        return CheckoutRules.summary(session, CheckoutRules.usedOnFinish(session), vouchers)
    }

    @Test
    fun `the summary groups by chain and value and tells a 10bis-confirmed group apart`() {
        val summary = mixedSummary()

        assertEquals(
            listOf("SHUFERSAL 15 x1", "SHUFERSAL 50 x1", "VICTORY 15 x1"),
            summary.used.map { "${it.vendor} ${it.amount} x${it.count}" },
        )
        assertEquals(listOf("SHUFERSAL 15 x1"), summary.left.map { "${it.vendor} ${it.amount} x${it.count}" })
        assertEquals(80, summary.usedTotal)
        assertNull(summary.byCard, "no purchase amount was typed")
        assertTrue(summary.used.first { it.vendor == Vendor.VICTORY }.confirmed)
        assertEquals(summary.groups.size, summary.groups.map { it.key }.toSet().size, "keys are unique")
    }
}
