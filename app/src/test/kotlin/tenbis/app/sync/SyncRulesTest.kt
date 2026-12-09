package tenbis.app.sync

import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.keepUsed
import tenbis.core.markUsed
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncRulesTest {
    private val now = 1_794_400_000_000L
    private val day = 24 * 60 * 60 * 1000L
    private val voucher = Voucher(orderId = "1", barcode = "9".repeat(20), vendor = Vendor.SHUFERSAL, amount = 15, expiresOn = "2028-11-01")

    @Test
    fun `a mark kept used three months ago is settled`() {
        val kept = voucher.markUsed(now - 100 * day).keepUsed(now - 70 * day)
        assertTrue(SyncRules.settled(kept, now))
    }

    @Test
    fun `a mark that returned to active is never settled, so 10bis keeps being asked`() {
        val returned = voucher.markUsed(now - 100 * day)
        assertFalse(SyncRules.settled(returned, now))
    }
}
