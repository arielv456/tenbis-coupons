package tenbis.client

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Parses the fixtures in src/test/resources/fixtures (shapes verified live, values fake). */
class FixturesTest {
    @Test
    fun `request code returns the method and a one-time token`() {
        val response = TenbisParser.requestCode(fixture("request-code-v2.json"))

        assertTrue(response.success)
        assertTrue(response.errors.isEmpty())
        assertEquals("Code", response.data?.authenticationMethod)
        assertEquals("00000000-0000-0000-0000-00000000aaaa", response.data?.codeAuthenticationData?.authenticationToken)
    }

    @Test
    fun `voucher list has order id, amount and a two-year expiry`() {
        val vouchers = TenbisParser.vouchers(fixture("get-user-vouchers.json"))

        assertEquals(listOf(900000020L, 900000001L, 900000002L), vouchers.map { it.orderId })
        assertTrue(vouchers.all { it.amount == 15.0 })
        val first = vouchers.first()
        assertEquals(LocalDateTime.of(2025, 11, 10, 13, 5), first.purchasedAt)
        assertEquals(LocalDateTime.of(2027, 11, 10, 13, 5), first.expiresAt)
    }

    @Test
    fun `unused voucher detail is a Shufersal barcode order`() {
        val order = TenbisParser.order(fixture("order-detail-unused.json"))

        assertEquals(900000001L, order.orderId)
        assertTrue(order.isBarcodeOrder)
        assertEquals(TenbisEndpoints.SHUFERSAL, order.restaurant?.restaurantId)
        assertEquals("Voucher", order.restaurant?.businessType)
    }

    @Test
    fun `unused voucher detail has a barcode, an expiry and no used date`() {
        val barcode = assertNotNull(TenbisParser.order(fixture("order-detail-unused.json")).barcode)

        assertEquals(20, barcode.barCodeNumber.length)
        assertTrue(barcode.barCodeNumber.all(Char::isDigit))
        assertEquals("SUPERSAL", barcode.vendor)
        assertEquals(BigDecimal("15.00"), barcode.amountValue)
        assertEquals(LocalDate.of(2028, 11, 1), barcode.expiresOn)
        assertFalse(barcode.used)
        assertNull(barcode.usedAt)
        assertNull(barcode.usedInBranch)
    }

    @Test
    fun `used voucher detail says when and where it was redeemed`() {
        val barcode = assertNotNull(TenbisParser.order(fixture("order-detail-used.json")).barcode)

        assertTrue(barcode.used)
        assertEquals(LocalDateTime.of(2026, 9, 28, 18, 42, 10), barcode.usedAt)
        assertEquals("סניף לדוגמה", barcode.usedInBranch)
        assertEquals(LocalDate.of(2028, 9, 15), barcode.expiresOn)
    }

    @Test
    fun `monthly report gives the budget and marks voucher orders`() {
        val report = TenbisParser.report(fixture("user-transactions-report.json"))
        val data = assertNotNull(report.data)
        val card = data.moneycards.single()

        assertTrue(report.success)
        assertEquals(14.0, card.limitation.daily)
        assertEquals(322.0, card.limitation.monthly)
        assertEquals(14.0, card.balance.daily)
        assertEquals(280.0, card.balance.monthly)
        assertFalse(card.isTenbisCredit)

        val vouchers = data.orderList.filter { it.isBarCodeOrder }
        assertEquals(listOf(900000001L, 900000002L), vouchers.map { it.orderId })
        assertTrue(vouchers.all { it.restaurantId == TenbisEndpoints.SHUFERSAL && it.total == 15.0 })
        assertEquals(listOf("Moneycard" to 14.0, "Creditcard" to 1.0), vouchers.first().payments.map { it.paymentMethod to it.total })
    }

    @Test
    fun `api host error body carries a code`() {
        val error = TenbisParser.apiError(fixture("get-user-vouchers-missing-restaurant-400.json"))

        assertEquals("INVALID_REQUEST", error.code)
        assertEquals("GetVoucherCardsError", error.description)
    }

    @Test
    fun `a missing session on the api host is recognised although it is HTTP 200`() {
        val noSession = RawResponse(200, "application/json; charset=utf-8", emptyMap(), fixture("api-unauthorized.json"))
        val vouchers = RawResponse(200, "application/json; charset=utf-8", emptyMap(), fixture("get-user-vouchers.json"))
        val emptyList = RawResponse(200, "application/json; charset=utf-8", emptyMap(), "[]")

        assertTrue(noSession.isUnauthorized)
        assertFalse(vouchers.isUnauthorized)
        assertFalse(emptyList.isUnauthorized)
        assertTrue(RawResponse(401, null, emptyMap(), "").isUnauthorized)
    }

    @Test
    fun `the never-used date from 10bis is not a date`() {
        assertNull(TenbisDates.dayMonthYearTime("01/01/0001 00:00:00"))
        assertNull(TenbisDates.dayMonthYearTime(""))
        assertNull(TenbisDates.dayMonthYear("not a date"))
    }

    @Test
    fun `a Cloudflare page is told apart from a 10bis answer`() {
        val json = RawResponse(200, "application/json; charset=utf-8", mapOf("server" to "cloudflare"), "{}")
        val blocked = RawResponse(403, "text/html; charset=UTF-8", mapOf("server" to "cloudflare"), "<html>Just a moment...</html>")
        val mitigated = RawResponse(403, "application/json", mapOf("cf-mitigated" to "challenge"), "")
        val homePage = RawResponse(200, "text/html", emptyMap(), "<html><body>10bis</body></html>")

        assertFalse(json.isCloudflareChallenge)
        assertTrue(blocked.isCloudflareChallenge)
        assertTrue(mitigated.isCloudflareChallenge)
        assertFalse(homePage.isCloudflareChallenge)
    }
}
