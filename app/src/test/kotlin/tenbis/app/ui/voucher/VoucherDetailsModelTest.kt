package tenbis.app.ui.voucher

import tenbis.app.ui.text.XmlStrings
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.VoucherStatus
import tenbis.core.markUsed
import tenbis.core.status
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoucherDetailsModelTest {
    private val now = 1_794_400_000_000L
    private val day = 24 * 60 * 60 * 1000L
    private val voucher = Voucher(orderId = "1", barcode = "9".repeat(20), vendor = Vendor.SHUFERSAL, amount = 15, expiresOn = "2028-11-01")

    private fun state(voucher: Voucher, forgotten: Boolean = false) =
        voucherDetailsState(XmlStrings, voucher, now, DetailsDraft(), forgotten)

    @Test
    fun `a returned mark says why and offers keep used or still mine`() {
        val returned = voucher.markUsed(now - 30 * day)
        val state = state(returned, forgotten = true)
        assertEquals(VoucherStatus.ACTIVE, state.status)
        val question = assertNotNull(state.question)
        assertEquals("חזר לפעיל", question.headline)
        assertEquals(listOf(VoucherChange.KEEP_USED, VoucherChange.MARK_ACTIVE), state.actions.map { it.change })
        assertTrue(state.actions.first().primary)
        assertNull(notUsableWords(XmlStrings, state.status))
        // One question at a time: the returned note, not also "old, worth a look".
        assertFalse(state.forgotten)
        assertTrue(state.timeline.any { it.title == "חזר לפעיל" })
        assertFalse(state.timeline.any { it.detail.startsWith("ממתין") })
    }

    @Test
    fun `keep used takes it out of the balance, still mine clears the old mark`() {
        val returned = voucher.markUsed(now - 30 * day)
        assertEquals(VoucherStatus.USED_PENDING, returned.changed(VoucherChange.KEEP_USED, now).status(now))
        val mine = returned.changed(VoucherChange.MARK_ACTIVE, now)
        assertFalse(mine.manualUsed)
        assertNull(state(mine).question)
    }

    @Test
    fun `a fresh mark is still waiting for 10bis, with no question`() {
        val state = state(voucher.markUsed(now - 2 * day))
        assertEquals(VoucherStatus.USED_PENDING, state.status)
        assertNull(state.question)
        assertEquals(listOf(VoucherChange.MARK_ACTIVE), state.actions.map { it.change })
    }
}
