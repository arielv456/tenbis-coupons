package tenbis.app.ui.checkout

import tenbis.app.ui.checkout.CheckoutTestData.fifteens
import tenbis.app.ui.checkout.CheckoutTestData.row
import tenbis.app.ui.checkout.CheckoutTestData.voucher
import tenbis.core.Vendor
import tenbis.core.chain
import tenbis.core.usable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Step 1 of the checkout: what is offered for an amount. */
class AmountPlannerTest {
    @Test
    fun `180 shekels is twelve vouchers of 15, the closest to expiry, in that order`() {
        val usable = fifteens(14)
        val plan = AmountPlanner.plan(usable.shuffled(), 180)
        assertEquals(12, plan.count)
        assertEquals((1..12).map { "$it" }, plan.picked.map { it.orderId })
        assertEquals(180, plan.covered)
        assertEquals(0, plan.byCard)
        assertNull(plan.problem)
        val row = plan.row(15)
        assertTrue(row.primary)
        assertEquals(14, row.have)
        assertEquals(12, row.max)
        assertFalse(row.canAdd)
    }

    @Test
    fun `what is left after the vouchers goes on the card`() {
        val plan = AmountPlanner.plan(fifteens(14), 100)
        assertEquals(6, plan.count)
        assertEquals(90, plan.covered)
        assertEquals(10, plan.byCard)
    }

    @Test
    fun `the suggestion never exceeds the purchase amount, whatever I hold`() {
        val usable =
            fifteens(14) + voucher("f1", 50, "2027-01-03") + voucher("f2", 50, "2027-03-01") + voucher("h", 100, "2027-01-02") +
                fifteens(3, Vendor.VICTORY, "v")
        for (amount in 0..450) {
            for (vendor in listOf(null, Vendor.SHUFERSAL, Vendor.VICTORY)) {
                val plan = AmountPlanner.plan(usable, amount, vendor?.name)
                assertTrue(plan.covered <= amount, "₪$amount at $vendor: suggested ₪${plan.covered}")
                assertEquals(amount - plan.covered, plan.byCard)
                assertTrue(plan.picked.all { it.chain.key == plan.chain?.key })
            }
        }
    }

    @Test
    fun `the stepper cannot push the vouchers past the purchase amount`() {
        val usable = fifteens(14) + voucher("f1", 50, "2027-06-01") + voucher("f2", 50, "2027-06-02") + voucher("h", 100, "2027-07-01")
        for (amount in listOf(0, 14, 15, 49, 50, 64, 65, 99, 100, 180, 215, 400)) {
            var plan = AmountPlanner.plan(usable, amount)
            // Ask for everything of every value, then keep pressing "+".
            for (value in listOf(15, 50, 100, 15, 100, 50)) {
                plan = AmountPlanner.withCount(plan, usable, value, 99)
                assertWithinLimits(plan, amount, value)
            }
        }
    }

    private fun assertWithinLimits(plan: AmountPlan, amount: Int, value: Int) {
        assertTrue(plan.covered <= amount, "₪$amount after asking for all the ₪$value: ₪${plan.covered}")
        plan.rows.forEach { row -> assertTrue(row.count in 0..row.max && row.max <= row.have, "₪$amount: row $row") }
    }

    @Test
    fun `a purchase smaller than every voucher offers nothing - the card pays`() {
        val plan = AmountPlanner.plan(fifteens(14), 14)
        assertEquals(AmountProblem.PURCHASE_TOO_SMALL, plan.problem)
        assertTrue(plan.picked.isEmpty())
        assertEquals(0, plan.covered)
        assertEquals(14, plan.byCard)
        assertEquals(0, plan.row(15).max)
        // "+" does nothing.
        assertTrue(AmountPlanner.withCount(plan, fifteens(14), 15, 1).picked.isEmpty())
        assertEquals(AmountProblem.PURCHASE_TOO_SMALL, AmountPlanner.plan(fifteens(14), 0).problem)
    }

    @Test
    fun `no usable voucher at all is its own state`() {
        val plan = AmountPlanner.plan(emptyList(), 180)
        assertEquals(AmountProblem.NO_VOUCHERS, plan.problem)
        assertTrue(plan.rows.isEmpty())
        assertNull(plan.chain)
    }

    @Test
    fun `plus stops at what fits`() {
        val usable = fifteens(14)
        val suggested = AmountPlanner.plan(usable, 100)
        assertEquals(6, suggested.row(15).count)

        val more = AmountPlanner.withCount(suggested, usable, 15, 7)
        assertEquals(6, more.row(15).count, "a seventh would exceed ₪100")
    }

    @Test
    fun `minus moves one voucher at a time, down to zero`() {
        val usable = fifteens(14)
        val suggested = AmountPlanner.plan(usable, 100)
        val fewer = AmountPlanner.withCount(suggested, usable, 15, 5)
        assertEquals(5, fewer.count)
        assertEquals(25, fewer.byCard)
        assertEquals((1..5).map { "$it" }, fewer.picked.map { it.orderId }, "the ones closest to expiry stay")
        assertTrue(fewer.row(15).canAdd)

        val none = AmountPlanner.withCount(suggested, usable, 15, 0)
        assertEquals(AmountProblem.NOTHING_PICKED, none.problem)
        assertFalse(none.row(15).canRemove)
        assertEquals(0, AmountPlanner.withCount(none, usable, 15, -1).row(15).count)
    }

    @Test
    fun `without an amount it is the one closest to expiry, and the stepper goes up to all I have`() {
        val usable = fifteens(14)
        val plan = AmountPlanner.plan(usable.shuffled(), purchaseAmount = null)
        assertEquals(listOf("1"), plan.picked.map { it.orderId })
        assertNull(plan.byCard)
        assertNull(plan.problem)
        assertEquals(14, plan.row(15).max)
        assertEquals(14, AmountPlanner.withCount(plan, usable, 15, 99).count)
    }

    private val withFifty = fifteens(14) + voucher("fifty", 50, "2028-01-01")

    @Test
    fun `a single voucher of a larger value is a switch that makes room for itself`() {
        val suggested = AmountPlanner.plan(withFifty, 180)
        assertEquals(12, suggested.row(15).count)
        val fifty = suggested.row(50)
        assertTrue(fifty.isToggle)
        assertEquals(0, fifty.count)
        assertTrue(fifty.canAdd)

        val on = AmountPlanner.withCount(suggested, withFifty, 50, 1)
        assertEquals(1, on.row(50).count)
        assertEquals(8, on.row(15).count)
        assertEquals(170, on.covered)
        assertEquals(10, on.byCard)
        assertFalse(on.row(15).canAdd, "a ninth ₪15 would exceed ₪180 next to the ₪50")
    }

    @Test
    fun `switching the larger voucher off leaves the smaller ones as they were`() {
        val usable = withFifty
        val on = AmountPlanner.withCount(AmountPlanner.plan(usable, 180), usable, 50, 1)
        val off = AmountPlanner.withCount(on, usable, 50, 0)
        assertEquals(0, off.row(50).count)
        assertEquals(8, off.row(15).count)
        assertEquals(12, off.row(15).max)
    }

    @Test
    fun `a voucher larger than the purchase can not be switched on`() {
        val usable = fifteens(14) + voucher("fifty", 50, "2026-12-01")
        val plan = AmountPlanner.plan(usable, 40)
        assertEquals(listOf("1", "2"), plan.picked.map { it.orderId })
        assertEquals(0, plan.row(50).max)
        assertFalse(plan.row(50).canAdd)
        assertEquals(0, AmountPlanner.withCount(plan, usable, 50, 1).row(50).count)
    }

    @Test
    fun `a larger voucher that expires first is suggested first when it fits`() {
        val usable = fifteens(3) + voucher("fifty", 50, "2026-12-01")
        val plan = AmountPlanner.plan(usable, 65)
        assertEquals(listOf("fifty", "1"), plan.picked.map { it.orderId })
        assertEquals(65, plan.covered)
    }

    @Test
    fun `one checkout scans one chain - by default the one whose voucher expires first`() {
        val usable = fifteens(3) + voucher("v1", 15, "2026-12-01", Vendor.VICTORY) + voucher("v2", 15, "2026-12-02", Vendor.VICTORY)
        val byDefault = AmountPlanner.plan(usable, 180)
        assertEquals(Vendor.VICTORY, byDefault.chain?.vendor)
        assertEquals(listOf(Vendor.VICTORY, Vendor.SHUFERSAL), byDefault.chains.map { it.vendor })
        assertEquals(listOf("v1", "v2"), byDefault.picked.map { it.orderId })
        assertEquals(150, byDefault.byCard)

        val shufersal = AmountPlanner.plan(usable, 180, Vendor.SHUFERSAL.name)
        assertEquals(listOf("1", "2", "3"), shufersal.picked.map { it.orderId })
        assertEquals(3, shufersal.row(15).have)
    }

    @Test
    fun `two chains the app learned from 10bis are never mixed in one checkout`() {
        fun other(id: String, chainId: Long, name: String, expires: String) =
            voucher(id, 15, expires, Vendor.OTHER).copy(chainId = chainId, chainName = name)
        val usable =
            fifteens(2) +
                other("r1", 111, "רמי לוי - כלל ארצי", "2026-12-01") + other("r2", 111, "רמי לוי - כלל ארצי", "2026-12-05") +
                other("y1", 222, "יוחננוף", "2026-12-03") + other("y2", 222, "יוחננוף", "2026-12-04")

        val byDefault = AmountPlanner.plan(usable, 180)
        assertEquals("רמי לוי", byDefault.chain?.name)
        assertEquals(listOf("r111", "r222", "SHUFERSAL"), byDefault.chains.map { it.key })
        assertEquals(listOf("r1", "r2"), byDefault.picked.map { it.orderId })

        val yochananof = AmountPlanner.plan(usable, 180, "r222")
        assertEquals(listOf("y1", "y2"), yochananof.picked.map { it.orderId })
        assertEquals(2, yochananof.row(15).have)

        // A chain I no longer hold falls back to the one expiring first.
        assertEquals("r111", AmountPlanner.plan(usable, 180, "r999").chain?.key)
    }

    @Test
    fun `the typed amount is whole shekels, blank means no amount`() {
        assertNull(AmountPlanner.parseAmount(""))
        assertEquals(180, AmountPlanner.parseAmount("180"))
        assertEquals(0, AmountPlanner.parseAmount("0"))
        assertEquals(12345, AmountPlanner.parseAmount("1234567"))
        assertEquals(18, AmountPlanner.parseAmount("1x8"))
    }
}
