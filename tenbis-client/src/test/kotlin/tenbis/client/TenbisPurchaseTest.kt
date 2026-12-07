package tenbis.client

import okhttp3.Interceptor
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The purchase steps against a pretend 10bis. This checks our own safety rules (stop at the first
 * bad answer, never submit after a failure, no retry after an unknown result). It cannot check
 * that the real 10bis accepts these bodies — that is still unverified.
 */
class TenbisPurchaseTest {
    private class Pretend10bis(
        private val creditCard: Boolean = true,
        private val failAt: String? = null,
        private val dropAt: String? = null,
        private val errorAt: String? = null,
    ) : Interceptor {
        val calls = mutableListOf<String>()
        val bodies = mutableMapOf<String, String>()

        override fun intercept(chain: Interceptor.Chain): Response {
            val name = chain.request().url.encodedPath.substringAfterLast('/')
            calls += name
            chain.request().body?.let { body -> bodies[name] = Buffer().also(body::writeTo).readUtf8() }
            if (name == dropAt) throw IOException("connection dropped")
            if (name == errorAt) return cannedResponse(chain.request(), 502, "<html>502</html>", "text/html")
            return cannedResponse(chain.request(), 200, answer(name), "application/json")
        }

        private fun answer(name: String): String =
            when (name) {
                failAt -> """{"Success":false,"Errors":[{"ErrorDesc":"אין מספיק יתרה"}]}"""
                "GetUser" -> """{"Success":true,"Errors":[],"Data":$USER,"ShoppingCartGuid":"cart-1"}"""
                "GetUserAddresses" -> """{"Success":true,"Errors":[],"Data":[{"addressId":5,"cityName":"עיר"}]}"""
                "GetPayments" -> """{"Success":true,"Errors":[],"Data":[${paymentMethods().joinToString(",")}]}"""
                else -> """{"Success":true,"Errors":[],"ShoppingCartGuid":"cart-1"}"""
            }

        /** Mine (a 10bis card, and a credit card when [creditCard]), and another user's card. */
        private fun paymentMethods(): List<String> =
            listOfNotNull(
                """{"userId":77,"paymentMethod":"Moneycard","cardId":11,$CARD_HOLDER,"cardLastDigits":"0000"}""",
                """{"userId":77,"paymentMethod":"Creditcard","cardId":22,$CARD_HOLDER,"cardLastDigits":"1111"}""".takeIf { creditCard },
                """{"userId":99,"paymentMethod":"Moneycard","cardId":33}""",
            )
    }

    private fun purchase(server: Pretend10bis) = TenbisPurchase(TenbisClient(interceptor = server))

    private fun TenbisPurchase.prepare15(budget: Double = 14.0) = prepare(26698, 6552646, 278344, 15, minOf(15.0, budget))

    @Test
    fun `preparing builds the cart and splits the payment, without submitting`() {
        val server = Pretend10bis()
        val prepared = assertIs<TenbisPurchase.Outcome.Ok<TenbisPurchase.Prepared>>(purchase(server).prepare15()).value

        assertEquals(14.0, prepared.fromBudget)
        assertEquals(1.0, prepared.fromCreditCard)
        assertEquals(CART_STEPS, server.calls)
        assertBodies(server)
    }

    private fun assertBodies(server: Pretend10bis) {
        val payments = server.bodies.getValue("SetPaymentsInOrder")
        assertTrue(""""paymentMethod":"Moneycard"""" in payments && """"sum":14.0""" in payments)
        assertTrue(""""paymentMethod":"Creditcard"""" in payments && """"sum":1.0""" in payments)
        assertFalse(""""cardId":33""" in payments, "another user's card must never be charged")
        assertTrue(""""dishId":6552646""" in server.bodies.getValue("SetDishListInShoppingCart"))
        assertTrue(""""restaurantId":"26698"""" in server.bodies.getValue("SetRestaurantInOrder"))
    }

    @Test
    fun `a budget that covers the voucher is paid from the budget alone`() {
        val server = Pretend10bis(creditCard = false)
        val prepared = assertIs<TenbisPurchase.Outcome.Ok<TenbisPurchase.Prepared>>(purchase(server).prepare15(budget = 40.0)).value
        assertEquals(15.0, prepared.fromBudget)
        assertEquals(0.0, prepared.fromCreditCard)
        assertFalse("Creditcard" in server.bodies.getValue("SetPaymentsInOrder"))
    }

    @Test
    fun `a refusal stops everything at once, with the 10bis message`() {
        val server = Pretend10bis(failAt = "SetRestaurantInOrder")
        val failed = assertIs<TenbisPurchase.Outcome.Failed>(purchase(server).prepare15())
        assertEquals("אין מספיק יתרה", failed.message)
        assertEquals("SetRestaurantInOrder", server.calls.last())
        assertFalse("SetPaymentsInOrder" in server.calls || "SubmitOrder" in server.calls)
    }

    @Test
    fun `no credit card for the missing shekel means no purchase`() {
        val server = Pretend10bis(creditCard = false)
        assertIs<TenbisPurchase.Outcome.Failed>(purchase(server).prepare15())
        assertFalse("SetPaymentsInOrder" in server.calls)
    }

    @Test
    fun `submit sends the order once`() {
        val server = Pretend10bis()
        val purchase = purchase(server)
        val prepared = assertIs<TenbisPurchase.Outcome.Ok<TenbisPurchase.Prepared>>(purchase.prepare15()).value
        assertIs<TenbisPurchase.Outcome.Ok<Unit>>(purchase.submit(prepared))
        assertEquals(1, server.calls.count { it == "SubmitOrder" })
        assertTrue(""""shoppingCartGuid":"cart-1"""" in server.bodies.getValue("SubmitOrder"))
    }

    @Test
    fun `a connection that drops during submit is Unknown, not Failed, and is not retried`() {
        val server = Pretend10bis(dropAt = "SubmitOrder")
        val purchase = purchase(server)
        val prepared = assertIs<TenbisPurchase.Outcome.Ok<TenbisPurchase.Prepared>>(purchase.prepare15()).value
        assertIs<TenbisPurchase.Outcome.Unknown>(purchase.submit(prepared))
        assertEquals(1, server.calls.count { it == "SubmitOrder" })
    }

    @Test
    fun `a connection that drops before submit is a plain failure`() {
        val server = Pretend10bis(dropAt = "SetDishListInShoppingCart")
        assertIs<TenbisPurchase.Outcome.Failed>(purchase(server).prepare15())
        assertFalse("SubmitOrder" in server.calls)
    }

    @Test
    fun `a refused submit is Failed`() {
        val server = Pretend10bis(failAt = "SubmitOrder")
        val purchase = purchase(server)
        val prepared = assertIs<TenbisPurchase.Outcome.Ok<TenbisPurchase.Prepared>>(purchase.prepare15()).value
        assertIs<TenbisPurchase.Outcome.Failed>(purchase.submit(prepared))
    }

    @Test
    fun `an error page in answer to submit is Unknown, because the order may have gone through`() {
        val server = Pretend10bis(errorAt = "SubmitOrder")
        val purchase = purchase(server)
        val prepared = assertIs<TenbisPurchase.Outcome.Ok<TenbisPurchase.Prepared>>(purchase.prepare15()).value
        assertIs<TenbisPurchase.Outcome.Unknown>(purchase.submit(prepared))
    }

    @Test
    fun `an error page before submit is a plain failure`() {
        val server = Pretend10bis(errorAt = "SetPaymentsInOrder")
        assertIs<TenbisPurchase.Outcome.Failed>(purchase(server).prepare15())
        assertFalse("SubmitOrder" in server.calls)
    }

    private companion object {
        const val USER = """{"userId":77,"email":"someone@example.com"}"""
        const val CARD_HOLDER = """"userName":"ישראל""""
        val CART_STEPS =
            listOf(
                "GetUser",
                "GetUserAddresses",
                "SetAddressInOrder",
                "SetDeliveryMethodInOrder",
                "SetRestaurantInOrder",
                "SetDishListInShoppingCart",
                "GetPayments",
                "SetPaymentsInOrder",
            )
    }
}
