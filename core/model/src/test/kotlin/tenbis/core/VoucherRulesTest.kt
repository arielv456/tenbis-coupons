package tenbis.core

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoucherRulesTest {
    private fun at(date: String, time: String = "12:00"): Long =
        LocalDateTime.parse("${date}T$time").atZone(IsraelZone).toInstant().toEpochMilli()

    private val now = at("2026-11-11")

    private fun voucher(id: String = "1", amount: Int = 15, expires: String? = "2028-11-01", vendor: Vendor = Vendor.SHUFERSAL) =
        Voucher(orderId = id, barcode = "9999000011112222330$id".take(20), vendor = vendor, amount = amount, expiresOn = expires)

    // --- status ---

    @Test
    fun `a fresh voucher is active`() = assertEquals(VoucherStatus.ACTIVE, voucher().status(now))

    @Test
    fun `my mark makes it used and pending until 10bis agrees`() {
        val marked = voucher().markUsed(now)
        assertEquals(VoucherStatus.USED_PENDING, marked.status(now))
        assertEquals(VoucherStatus.USED_CONFIRMED, marked.copy(tenbisUsed = true).status(now))
    }

    @Test
    fun `marked used but unconfirmed after three weeks goes to review`() {
        val marked = voucher().markUsed(at("2026-10-01"))
        assertEquals(VoucherStatus.REVIEW_UNCONFIRMED, marked.status(now))
        assertEquals(VoucherStatus.USED_PENDING, marked.status(at("2026-10-20")))
    }

    @Test
    fun `answering a review settles it either way`() {
        val overdue = voucher().markUsed(at("2026-10-01"))
        assertEquals(VoucherStatus.USED_PENDING, overdue.resolveReview(asUsed = true, nowMillis = now).status(now))
        assertEquals(VoucherStatus.ACTIVE, overdue.resolveReview(asUsed = false, nowMillis = now).status(now))
    }

    @Test
    fun `10bis says used and I did not mark it - used and confirmed, no question asked`() {
        val reported = voucher().copy(tenbisUsed = true, tenbisUsedAt = at("2026-11-05"))
        assertEquals(VoucherStatus.USED_CONFIRMED, reported.status(now))
        assertFalse(reported.status(now).needsReview)
        assertEquals(0 to 0, listOf(reported).available(now))
    }

    @Test
    fun `expiry counts the last day as still valid`() {
        assertEquals(VoucherStatus.ACTIVE, voucher(expires = "2026-11-11").status(now))
        assertEquals(VoucherStatus.EXPIRED, voucher(expires = "2026-11-10").status(now))
        assertEquals(VoucherStatus.ACTIVE, voucher(expires = null).status(now))
        assertEquals(0L, voucher(expires = "2026-11-11").daysLeft(now))
        assertNull(voucher(expires = null).daysLeft(now))
    }

    @Test
    fun `cancelled wins over everything, and undo restores an active voucher`() {
        assertEquals(VoucherStatus.CANCELLED, voucher().markUsed(now).copy(cancelled = true).status(now))
        val undone = voucher().markUsed(now).markActive()
        assertEquals(VoucherStatus.ACTIVE, undone.status(now))
        assertNull(undone.usedAt)
    }

    @Test
    fun `undo cannot bring back a voucher 10bis calls used`() {
        val restored = voucher().copy(tenbisUsed = true).markUsed(now).markActive()
        assertEquals(VoucherStatus.USED_CONFIRMED, restored.status(now))
    }

    // --- grouping and picking ---

    @Test
    fun `groups are by vendor and value, soonest expiry first`() {
        val list =
            listOf(
                voucher("1", 15, "2028-01-01"),
                voucher("2", 15, "2027-06-01"),
                voucher("3", 50, "2027-01-01"),
                voucher("4", 15, null, Vendor.VICTORY),
            )
        val groups = list.grouped()
        assertEquals(listOf("SHUFERSAL-50", "SHUFERSAL-15", "VICTORY-15"), groups.map { it.key })
        assertEquals(listOf("2", "1"), groups[1].vouchers.map { it.orderId })
        assertEquals(30, groups[1].total)
    }

    @Test
    fun `picker never exceeds the purchase and takes the closest expiry first`() {
        val usable = (1..14).map { voucher("$it", 15, LocalDate.of(2027, 1, 1).plusDays(it.toLong()).toString()) }
        val picked = CheckoutPicker.suggest(usable.shuffled(), 180)
        assertEquals(12, picked.size)
        assertEquals((1..12).map { "$it" }, picked.map { it.orderId })
        assertTrue(picked.sumOf { it.amount } <= 180)
        assertEquals(11, CheckoutPicker.suggest(usable, 179).size)
    }

    @Test
    fun `a voucher bigger than what is left is never offered`() {
        val usable = listOf(voucher("big", 50, "2027-01-01"), voucher("a", 15, "2027-02-01"), voucher("b", 15, "2027-03-01"))
        assertEquals(listOf("a", "b"), CheckoutPicker.suggest(usable, 40).map { it.orderId })
        assertEquals(listOf("big", "a"), CheckoutPicker.suggest(usable, 65).map { it.orderId })
        assertTrue(CheckoutPicker.suggest(usable, 14).isEmpty())
    }

    @Test
    fun `no amount means just the one closest to expiry`() {
        val usable = listOf(voucher("late", 15, "2028-01-01"), voucher("soon", 15, "2027-01-01"), voucher("unknown", 15, null))
        assertEquals(listOf("soon"), CheckoutPicker.suggest(usable, null).map { it.orderId })
        assertEquals(1, CheckoutPicker.maxCount(usable, 15, 29))
        assertEquals(3, CheckoutPicker.maxCount(usable, 15, null))
        assertEquals(listOf("soon", "late"), CheckoutPicker.take(usable, 15, 2).map { it.orderId })
    }

    @Test
    fun `used, expired and 10bis-used vouchers are not usable`() {
        val list =
            listOf(
                voucher("active"),
                voucher("used").markUsed(now),
                voucher("expired", expires = "2026-01-01"),
                voucher("tenbis-used").copy(tenbisUsed = true),
            )
        assertEquals(setOf("active"), list.usable(now).map { it.orderId }.toSet())
    }

    // --- checkout session ---

    @Test
    fun `a checkout session tracks progress and can be resumed for an hour`() {
        var session = CheckoutSession(startedAt = now, voucherIds = listOf("a", "b", "c"))
        assertEquals(0, session.nextIndex)
        session = session.record("a", ScanResult.SCANNED).record("b", ScanResult.NOT_SCANNED)
        assertEquals(2, session.nextIndex)
        assertEquals(listOf("a"), session.scannedIds)
        assertEquals(listOf("b"), session.notScannedIds)
        assertTrue(session.canResume(now + 59 * 60_000))
        assertFalse(session.canResume(now + 61 * 60_000))
        assertTrue(session.record("c", ScanResult.SCANNED).isComplete)
    }

    // --- sync merge ---

    private fun remote(id: String = "1", used: Boolean = false, usedAt: Long? = null) =
        RemoteVoucher(
            id,
            "99990000111122223301",
            Vendor.SHUFERSAL,
            15,
            at("2026-11-01"),
            "2028-11-01",
            used,
            usedAt,
            if (used) "סניף" else null,
        )

    @Test
    fun `sync never overwrites my marks`() {
        val mine = SyncMerge.merge(null, remote(), now).markUsed(now).copy(note = "לא נסרק בקופה")
        val merged = SyncMerge.merge(mine, remote(used = false), now + 1000)
        assertTrue(merged.manualUsed)
        assertEquals(now, merged.usedAt)
        assertEquals("לא נסרק בקופה", merged.note)
        assertEquals(VoucherStatus.USED_PENDING, merged.status(now))
        val confirmed = SyncMerge.merge(merged, remote(used = true, usedAt = now), now + 2000)
        assertEquals(VoucherStatus.USED_CONFIRMED, confirmed.status(now))
        assertEquals(now + 2000, confirmed.tenbisUsedSeenAt)
    }

    @Test
    fun `a voucher first seen as used is history, not a conflict`() {
        val imported = SyncMerge.merge(null, remote(used = true, usedAt = at("2026-10-01")), now)
        assertEquals(VoucherStatus.USED_CONFIRMED, imported.status(now))
        assertEquals(at("2026-10-01"), imported.usedAt)
    }

    @Test
    fun `a voucher I hold as active that 10bis flips to used is used and confirmed`() {
        val held = SyncMerge.merge(null, remote(), now)
        val flipped = SyncMerge.merge(held, remote(used = true, usedAt = now), now + 1000)
        assertEquals(VoucherStatus.USED_CONFIRMED, flipped.status(now + 1000))
        assertFalse(flipped.manualUsed)
        assertEquals(VoucherStatus.CANCELLED, SyncMerge.cancelled(held).status(now))
    }

    // --- reminders ---

    private val wednesday = LocalDate.of(2026, 11, 11)
    private val settings = Settings()

    @Test
    fun `a 14 shekel budget still earns a reminder for a 15 shekel voucher`() {
        assertTrue(ReminderRules.shouldOfferPurchase(DailyBudget(14.0, 14.0), false, wednesday, 12 * 60, settings))
        assertFalse(ReminderRules.shouldOfferPurchase(DailyBudget(6.0, 14.0), false, wednesday, 12 * 60, settings))
        assertFalse(ReminderRules.shouldOfferPurchase(DailyBudget(0.0, 14.0), false, wednesday, 12 * 60, settings))
        assertTrue(ReminderRules.shouldOfferPurchase(DailyBudget(40.0, 40.0), false, wednesday, 12 * 60, settings))
        assertFalse(ReminderRules.shouldOfferPurchase(DailyBudget(14.0, 40.0), false, wednesday, 12 * 60, settings))
        assertEquals(14.0 to 1.0, ReminderRules.split(15, 14.0))
        assertEquals(15.0 to 0.0, ReminderRules.split(15, 40.0))
    }

    @Test
    fun `no reminder after buying, on a snoozed day, on a day without budget or in quiet hours`() {
        assertFalse(ReminderRules.shouldOfferPurchase(DailyBudget(14.0, 14.0), true, wednesday, 12 * 60, settings))
        assertFalse(
            ReminderRules.shouldOfferPurchase(DailyBudget(14.0, 14.0), false, wednesday, 12 * 60, settings.copy(snoozedDay = "2026-11-11")),
        )
        assertTrue(
            ReminderRules.shouldOfferPurchase(DailyBudget(14.0, 14.0), false, wednesday, 12 * 60, settings.copy(snoozedDay = "2026-11-10")),
        )
        assertFalse(ReminderRules.shouldOfferPurchase(DailyBudget(14.0, 14.0), false, LocalDate.of(2026, 11, 13), 12 * 60, settings))
        assertTrue(ReminderRules.shouldOfferPurchase(DailyBudget(14.0, 14.0), false, LocalDate.of(2026, 11, 8), 12 * 60, settings))
        assertFalse(ReminderRules.shouldOfferPurchase(DailyBudget(14.0, 14.0), false, wednesday, 23 * 60, settings))
        assertTrue(ReminderRules.inQuietHours(6 * 60, settings))
        assertFalse(ReminderRules.inQuietHours(7 * 60, settings))
    }

    @Test
    fun `expiry reminders cover the last week and the last day, so a missed day is made up`() {
        val list =
            listOf(
                voucher("7", expires = "2026-11-18"),
                voucher("1", expires = "2026-11-12"),
                voucher("3", expires = "2026-11-14"),
                voucher("9", expires = "2026-11-20"),
            )
        assertEquals(setOf("7", "1", "3"), ReminderRules.expiringNow(list, now).map { it.orderId }.toSet())
        assertEquals(ReminderRules.ExpiryWindow.LAST_DAY, ReminderRules.expiryWindow(list[1], now))
        assertEquals(ReminderRules.ExpiryWindow.WEEK, ReminderRules.expiryWindow(list[2], now))
        assertEquals(listOf("1", "3", "7", "9"), ReminderRules.expiringSoon(list, now).map { it.orderId })
    }

    // --- vouchers that stand apart ---

    private fun boughtOn(id: String, date: String) =
        voucher(id = id, expires = LocalDateTime.parse("${date}T12:00").plusYears(2).toLocalDate().toString()).copy(purchasedAt = at(date))

    @Test
    fun `a voucher bought long before the others is forgotten, the others are not`() {
        val list =
            listOf(boughtOn("1", "2025-11-19"), boughtOn("2", "2026-09-23"), boughtOn("3", "2026-10-05"), boughtOn("4", "2026-11-09"))
        assertEquals(setOf("1"), list.forgotten(now))
    }

    @Test
    fun `steady buying, a small pile or an old majority flags nothing`() {
        assertEquals(
            emptySet(),
            listOf(boughtOn("1", "2026-07-01"), boughtOn("2", "2026-09-01"), boughtOn("3", "2026-11-01")).forgotten(now),
        )
        assertEquals(emptySet(), listOf(boughtOn("1", "2025-11-19"), boughtOn("2", "2026-11-01")).forgotten(now))
        assertEquals(
            emptySet(),
            listOf(boughtOn("1", "2025-11-19"), boughtOn("2", "2025-11-20"), boughtOn("3", "2026-11-01")).forgotten(now),
        )
    }

    @Test
    fun `used, confirmed-mine and hand-typed vouchers are never forgotten`() {
        val rest = listOf(boughtOn("2", "2026-09-23"), boughtOn("3", "2026-10-05"), boughtOn("4", "2026-11-09"))
        val old = boughtOn("1", "2025-11-19")
        assertEquals(emptySet(), (rest + old.markChecked(now)).forgotten(now))
        assertEquals(emptySet(), (rest + old.markUsed(now)).forgotten(now))
        assertEquals(emptySet(), (rest + old.copy(source = VoucherSource.MANUAL)).forgotten(now))
    }

    // --- 10bis "used" is the truth ---

    @Test
    fun `10bis used wins over an earlier answer that I still have it`() {
        val answered = voucher("1").resolveReview(asUsed = false, nowMillis = now - 10 * TEST_DAY)
        val reported = answered.copy(tenbisUsed = true, tenbisUsedSeenAt = now - TEST_DAY)
        assertEquals(VoucherStatus.USED_CONFIRMED, reported.status(now))
        assertEquals(VoucherStatus.USED_CONFIRMED, reported.resolveReview(asUsed = false, nowMillis = now).status(now))
        assertTrue(listOf(reported).usable(now).isEmpty())
        assertEquals(0 to 0, listOf(reported).available(now))
    }

    @Test
    fun `a voucher 10bis says was used is used, not expired, after its expiry date`() {
        val expired = voucher("1", expires = "2026-11-01").copy(tenbisUsed = true, tenbisUsedSeenAt = now - TEST_DAY)
        assertEquals(VoucherStatus.USED_CONFIRMED, expired.status(now))
        assertTrue(listOf(expired).usable(now).isEmpty())
    }

    @Test
    fun `a sync write keeps my marks and takes the 10bis fields`() {
        val mine = voucher("1").markUsed(now).copy(note = "x")
        val synced = voucher("1").copy(tenbisUsed = true, tenbisUsedSeenAt = now, lastSeenAt = now)
        val written = mine.withTenbisFieldsOf(synced)
        assertTrue(written.manualUsed)
        assertEquals("x", written.note)
        assertTrue(written.tenbisUsed)
    }

    // --- chains ---

    private fun other(id: String, chainId: Long?, name: String?, amount: Int = 15, expires: String? = "2028-11-01") =
        voucher(id, amount, expires, Vendor.OTHER).copy(chainId = chainId, chainName = name)

    @Test
    fun `two chains the app does not know are two groups, never one "other"`() {
        val groups =
            listOf(
                other("1", 111, "רמי לוי - כלל ארצי", expires = "2027-01-01"),
                other("2", 222, "יוחננוף", expires = "2027-02-01"),
                other("3", 111, "רמי לוי - כלל ארצי", expires = "2027-03-01"),
                other("4", 111, "רמי לוי - כלל ארצי", amount = 50, expires = "2027-04-01"),
            ).grouped()
        assertEquals(listOf("r111-15", "r222-15", "r111-50"), groups.map { it.key })
        assertEquals(listOf("1", "3"), groups[0].vouchers.map { it.orderId })
        assertEquals("רמי לוי", groups[0].chain.name)
        assertEquals("יוחננוף", groups[1].chain.name)
    }

    @Test
    fun `a known chain is one group whatever 10bis calls it`() {
        val groups = listOf(voucher("1"), voucher("2").copy(chainId = 26698, chainName = "שופרסל - כלל ארצי")).grouped()
        assertEquals(listOf("SHUFERSAL-15"), groups.map { it.key })
        assertEquals("שופרסל", groups.single().chain.name)
    }

    @Test
    fun `a chain's name and key`() {
        assertEquals("רמי לוי", shortChainName("רמי לוי - כלל ארצי"))
        assertEquals("יוחננוף", shortChainName(" יוחננוף "))
        assertEquals(Chain("OTHER", "אחר", Vendor.OTHER), other("1", null, null).chain)
        assertEquals(Chain("n:קרפור", "קרפור", Vendor.OTHER), other("1", null, "קרפור").chain)
        assertEquals(Chain("r5", "אחר", Vendor.OTHER), other("1", 5, null).chain)
    }

    @Test
    fun `old vouchers are flagged within their own chain`() {
        val day = 24 * 60 * 60 * 1000L

        fun bought(v: Voucher, daysAgo: Long) = v.copy(purchasedAt = now - daysAgo * day)
        val ramiLevy = listOf(bought(other("a", 111, "רמי לוי"), 300)) + (1..3).map { bought(other("r$it", 111, "רמי לוי"), 10) }
        // Three new vouchers of another chain do not make the lone old Rami Levy voucher "old".
        val alone = listOf(bought(other("a", 111, "רמי לוי"), 300)) + (1..3).map { bought(other("y$it", 222, "יוחננוף"), 10) }
        assertEquals(setOf("a"), ramiLevy.forgotten(now))
        assertTrue(alone.forgotten(now).isEmpty())
    }

    @Test
    fun `sync stores the chain, and a call that does not say it keeps what is known`() {
        val first = SyncMerge.merge(null, remote().copy(chainId = 111, chainName = "רמי לוי"), now)
        assertEquals(111L, first.chainId)
        val again = SyncMerge.merge(first, remote(), now + 1000)
        assertEquals(111L, again.chainId)
        assertEquals("רמי לוי", again.chainName)
        assertEquals(111L, Voucher("1", "", Vendor.OTHER, 15).withTenbisFieldsOf(again).chainId)
        assertTrue("chainId" in TenbisOwnedFields && "chainName" in TenbisOwnedFields)
    }
}

private const val TEST_DAY = 24 * 60 * 60 * 1000L
