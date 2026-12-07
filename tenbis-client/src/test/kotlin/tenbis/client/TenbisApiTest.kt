package tenbis.client

import okhttp3.Interceptor
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Drives [TenbisApi] with canned answers instead of the network. */
class TenbisApiTest {
    private class Canned(val status: Int, val body: String, val contentType: String = "application/json; charset=utf-8")

    private fun api(answer: (String) -> Canned?): TenbisApi {
        val interceptor =
            Interceptor { chain ->
                val canned = answer(chain.request().url.encodedPath) ?: throw IOException("no network in tests")
                cannedResponse(chain.request(), canned.status, canned.body, canned.contentType)
            }
        return TenbisApi(TenbisClient(interceptor = interceptor))
    }

    @Test
    fun `voucher list is parsed`() {
        val result = api { Canned(200, fixture("get-user-vouchers.json")) }.unusedVouchers(TenbisEndpoints.SHUFERSAL)
        assertEquals(3, assertIs<TenbisResult.Ok<List<VoucherSummary>>>(result).value.size)
    }

    @Test
    fun `a missing session is Unauthorized, not an empty list`() {
        val result = api { Canned(200, fixture("api-unauthorized.json")) }.unusedVouchers(TenbisEndpoints.SHUFERSAL)
        assertIs<TenbisResult.Unauthorized>(result)
    }

    @Test
    fun `a Cloudflare page is Blocked`() {
        val result = api { Canned(403, "<html>Just a moment...</html>", "text/html; charset=UTF-8") }.order(1)
        assertIs<TenbisResult.Blocked>(result)
    }

    @Test
    fun `no network is Offline`() {
        assertIs<TenbisResult.Offline>(api { null }.month(0))
    }

    @Test
    fun `a changed shape is Unexpected and does not leak the body`() {
        val result = api { Canned(200, """{"secret":"value","now":"an object"}""") }.unusedVouchers(TenbisEndpoints.SHUFERSAL)
        val unexpected = assertIs<TenbisResult.Unexpected>(result)
        assertTrue("secret" !in unexpected.what && "value" !in unexpected.what)
    }

    @Test
    fun `request code returns the token`() {
        val result = api { Canned(200, fixture("request-code-v2.json")) }.requestCode("someone@example.com")
        assertEquals("Code", assertIs<TenbisResult.Ok<CodeRequest>>(result).value.method)
    }

    @Test
    fun `a wrong code is Rejected with the 10bis message`() {
        val body = """{"Errors":[{"ErrorDesc":"קוד שגוי"}],"Success":false,"Data":{"userId":0,"email":null},"ShoppingCartGuid":"x"}"""
        val api = api { Canned(200, body) }
        val rejected = assertIs<TenbisResult.Rejected>(api.verifyCode("someone@example.com", CodeRequest("t", null, "Code"), "00000"))
        assertEquals("קוד שגוי", rejected.message)
        assertIs<TenbisResult.Unauthorized>(api.currentUser())
    }

    @Test
    fun `a signed-in user is recognised`() {
        val body = """{"Errors":[],"Success":true,"Data":{"userId":123,"email":"someone@example.com","firstName":"ישראל"}}"""
        val user = assertIs<TenbisResult.Ok<TenbisUser>>(api { Canned(200, body) }.currentUser()).value
        assertEquals(123L, user.userId)
    }

    @Test
    fun `monthly report gives the budget`() {
        val data = assertIs<TenbisResult.Ok<ReportData>>(api { Canned(200, fixture("user-transactions-report.json")) }.month(0)).value
        assertEquals(14.0, data.moneycards.first().limitation.daily)
    }
}
