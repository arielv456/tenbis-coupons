package tenbis.app.ui.home

import tenbis.app.ui.components.ago
import tenbis.app.ui.text.XmlStrings
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.VoucherSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeModelTest {
    private val now = 1_794_400_000_000L
    private val hour = 60 * 60 * 1000L
    private val day = 24 * hour

    private fun voucher(boughtAgo: Long?, addedAgo: Long?, source: VoucherSource = VoucherSource.TENBIS) =
        Voucher(
            orderId = "1",
            barcode = "9".repeat(20),
            vendor = Vendor.SHUFERSAL,
            amount = 15,
            purchasedAt = boughtAgo?.let { now - it },
            addedAt = addedAgo?.let { now - it },
            source = source,
        )

    @Test
    fun `a voucher bought today and just synced is new`() {
        assertTrue(voucher(boughtAgo = 5 * hour, addedAgo = hour).isNew(now))
    }

    @Test
    fun `a first sync does not mark old vouchers as new`() {
        // Seen on the first real sync: all 19 vouchers, some a year old, carried the "חדש" tag.
        assertFalse(voucher(boughtAgo = 360 * day, addedAgo = 60_000).isNew(now))
        assertFalse(voucher(boughtAgo = 4 * day, addedAgo = 60_000).isNew(now))
        assertFalse(voucher(boughtAgo = null, addedAgo = 60_000).isNew(now))
    }

    @Test
    fun `new wears off a day after the voucher reached the app`() {
        assertFalse(voucher(boughtAgo = 2 * day, addedAgo = 25 * hour).isNew(now))
        assertFalse(voucher(boughtAgo = hour, addedAgo = null).isNew(now))
    }

    @Test
    fun `a voucher I typed in myself is new for a day whatever its purchase date`() {
        assertTrue(voucher(boughtAgo = 90 * day, addedAgo = hour, source = VoucherSource.MANUAL).isNew(now))
        assertTrue(voucher(boughtAgo = null, addedAgo = hour, source = VoucherSource.MANUAL).isNew(now))
    }

    private fun day(date: String) = java.time.LocalDate.parse(date).atTime(13, 0).atZone(tenbis.core.IsraelZone).toInstant().toEpochMilli()

    private fun bought(id: String, date: String, expires: String) =
        Voucher(
            orderId = id,
            barcode = "9999000000000000" + id.padStart(4, '0'),
            vendor = Vendor.SHUFERSAL,
            amount = 15,
            purchasedAt = day(date),
            expiresOn = expires,
            addedAt = day(date),
        )

    private fun inputs(vouchers: List<Voucher>) =
        HomeInputs(vouchers, tenbis.core.Settings(), tenbis.app.data.DeviceState(), syncing = false)

    private fun String.plain() = filter { it != '\u2066' && it != '\u2069' }

    /** Two vouchers bought in September and one in October, all far from expiry. */
    private fun threeMonthsRow(): GroupRow {
        val vouchers =
            listOf(
                bought("1", "2026-09-23", "2028-09-23"),
                bought("2", "2026-09-28", "2028-09-28"),
                bought("3", "2026-10-05", "2028-10-05"),
            )
        return homeState(XmlStrings, inputs(vouchers), day("2026-11-12")).groups.single()
    }

    @Test
    fun `rows are under the month they were bought in`() {
        val row = threeMonthsRow()
        assertEquals(listOf("נקנו בספטמבר 2026", "נקנו באוקטובר 2026"), row.sections.map { it.title })
        assertEquals("2 שוברים, ₪30", checkNotNull(row.sections.first().summary).plain())
    }

    @Test
    fun `a row is the purchase date and the barcode ending`() {
        val row = threeMonthsRow()
        val first = row.sections.first().lines.first()
        assertEquals("23.9.2026", first.title.plain())
        assertEquals("0001", first.code)
        // Far from expiry: no expiry marker. First to expire: the checkout starts with it.
        assertEquals(listOf("ראשון בקופה"), first.tags.map { it.text })
        assertTrue(row.sections.flatMap { it.lines }.drop(1).all { it.tags.isEmpty() })
    }

    @Test
    fun `expiry shows on a row only when it is close`() {
        val today = day("2026-11-12")
        val vouchers = listOf(bought("1", "2024-11-18", "2026-11-18"), bought("2", "2026-11-01", "2028-11-01"))
        val lines =
            homeState(XmlStrings, inputs(vouchers), today).groups.single().sections.flatMap { it.lines }
        assertTrue("פג בעוד 6 ימים" in lines.first().tags.map { it.text })
        assertTrue(lines.last().tags.none { it.text.startsWith("פג") })
    }

    @Test
    fun `a lone voucher bought long before the rest is flagged until I say it is mine`() {
        val today = day("2026-11-12")
        val vouchers =
            listOf(
                bought("1", "2025-11-19", "2027-11-19"),
                bought("2", "2026-09-23", "2028-09-23"),
                bought("3", "2026-10-05", "2028-10-05"),
                bought("4", "2026-11-09", "2028-11-09"),
            )

        fun flagged(list: List<Voucher>) =
            homeState(XmlStrings, inputs(list), today)
                .groups
                .single()
                .sections
                .flatMap { it.lines }
                .filter { line ->
                    line.tags.any { it.text == "ישן, כדאי לבדוק" }
                }.map { it.orderId }

        assertEquals(listOf("1"), flagged(vouchers))
        assertEquals(emptyList(), flagged(vouchers.map { if (it.orderId == "1") it.copy(checkedAt = today) else it }))
    }

    @Test
    fun `time since the last sync is said in proper Hebrew`() {
        val minute = 60_000L
        assertEquals("עכשיו", XmlStrings.ago(now - 20_000, now))
        assertEquals("לפני דקה", XmlStrings.ago(now - minute, now))
        assertEquals("לפני שתי דקות", XmlStrings.ago(now - 2 * minute, now))
        assertEquals("לפני 13 דקות", XmlStrings.ago(now - 13 * minute, now))
        assertEquals("לפני שעה", XmlStrings.ago(now - 75 * minute, now))
        assertEquals("לפני שעתיים", XmlStrings.ago(now - 150 * minute, now))
        assertEquals("לפני 5 שעות", XmlStrings.ago(now - 5 * hour, now))
        assertEquals("אתמול", XmlStrings.ago(now - 30 * hour, now))
    }
}
