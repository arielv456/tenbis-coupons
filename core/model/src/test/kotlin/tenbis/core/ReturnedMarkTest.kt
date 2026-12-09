package tenbis.core

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A used mark that 10bis does not confirm in three weeks returns to active (changed 09.12.2026). */
class ReturnedMarkTest {
    private fun at(date: String): Long = LocalDateTime.parse("${date}T12:00").atZone(IsraelZone).toInstant().toEpochMilli()

    private val now = at("2026-11-11")

    private fun voucher(expires: String? = "2028-11-01") =
        Voucher(orderId = "1", barcode = "99990000111122223301", vendor = Vendor.SHUFERSAL, amount = 15, expiresOn = expires)

    @Test
    fun `marked used but unconfirmed after three weeks returns to active by itself`() {
        val marked = voucher().markUsed(at("2026-10-01"))
        assertEquals(VoucherStatus.USED_PENDING, marked.status(at("2026-10-20")))
        assertFalse(marked.returnedToActive(at("2026-10-20")))
        assertEquals(VoucherStatus.ACTIVE, marked.status(now))
        assertTrue(marked.returnedToActive(now))
        assertEquals(listOf(marked), listOf(marked).usable(now))
        assertEquals(15 to 1, listOf(marked).available(now))
    }

    @Test
    fun `a returned voucher still expires`() {
        val marked = voucher(expires = "2026-11-01").markUsed(at("2026-10-01"))
        assertEquals(VoucherStatus.EXPIRED, marked.status(now))
    }

    @Test
    fun `keep used settles a returned voucher for good`() {
        val kept = voucher().markUsed(at("2026-10-01")).keepUsed(now)
        assertEquals(at("2026-10-01"), kept.usedAt)
        assertEquals(VoucherStatus.USED_PENDING, kept.status(now))
        assertEquals(VoucherStatus.USED_PENDING, kept.status(now + 100 * DAY))
        assertFalse(kept.returnedToActive(now + 100 * DAY))
    }

    @Test
    fun `marking a returned voucher used again starts a new three weeks`() {
        val kept = voucher().markUsed(at("2026-09-01")).keepUsed(at("2026-09-25"))
        val usedAgain = kept.markActive().markUsed(at("2026-10-01"))
        assertEquals(VoucherStatus.USED_PENDING, usedAgain.status(at("2026-10-20")))
        assertEquals(VoucherStatus.ACTIVE, usedAgain.status(now))
        val returned = voucher().markUsed(at("2026-09-01"))
        val scannedAgain = returned.markUsed(at("2026-11-05"))
        assertEquals(VoucherStatus.USED_PENDING, scannedAgain.status(now))
    }

    @Test
    fun `10bis used after the return makes it used and confirmed`() {
        val returned = voucher().markUsed(at("2026-10-01"))
        val reported = returned.copy(tenbisUsed = true, tenbisUsedSeenAt = now)
        assertEquals(VoucherStatus.USED_CONFIRMED, reported.status(now))
        assertFalse(reported.returnedToActive(now))
    }

    @Test
    fun `an undo puts a returned voucher back as returned`() {
        val returned = voucher().markUsed(at("2026-10-01"))
        val restored = returned.markUsed(now).withMarksOf(returned)
        assertEquals(VoucherStatus.ACTIVE, restored.status(now))
        assertTrue(restored.returnedToActive(now))
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
