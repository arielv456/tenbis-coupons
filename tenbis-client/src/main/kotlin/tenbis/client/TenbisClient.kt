package tenbis.client

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** What came back from 10bis, before any parsing. */
class RawResponse(val status: Int, val contentType: String?, private val headers: Map<String, String>, val body: String) {
    fun header(name: String): String? = headers[name.lowercase()]

    val isJson: Boolean get() = contentType?.contains("json", ignoreCase = true) == true

    /** The body as a JSON object, or null when it is not one. */
    fun jsonObjectOrNull(): kotlinx.serialization.json.JsonObject? =
        runCatching { kotlinx.serialization.json.Json.parseToJsonElement(body) as? kotlinx.serialization.json.JsonObject }.getOrNull()

    /**
     * True when 10bis says there is no valid session. The api host does not use the HTTP status
     * for this: it answers HTTP 200 with the body `{"unauthorized":401}`. Check this before
     * parsing, or an expired session reads as "no vouchers".
     */
    val isUnauthorized: Boolean
        get() = status == 401 || (status == 403 && !isCloudflareChallenge) || UNAUTHORIZED_BODY.matches(body.trim())

    /**
     * True when Cloudflare answered instead of 10bis: a bot challenge or a block page.
     * A plain HTTP client cannot get past it, so callers must treat it as "10bis is unreachable".
     */
    val isCloudflareChallenge: Boolean
        get() {
            if (header("cf-mitigated") != null) return true
            val html = contentType?.contains("html", ignoreCase = true) == true
            if (!html) return false
            if (status == 403 || status == 429 || status == 503) return true
            return body.contains("challenge-platform") || body.contains("Just a moment")
        }

    private companion object {
        val UNAUTHORIZED_BODY = Regex("""\{\s*"unauthorized"\s*:\s*401\s*\}""")
    }
}

/**
 * Thin, blocking HTTP layer over the private 10bis API. It only sends and returns raw text;
 * [TenbisParser] turns the text into models. The session lives in [cookieJar] and nowhere else.
 */
class TenbisClient(
    val endpoints: TenbisEndpoints = TenbisEndpoints(),
    cookieJar: CookieJar = MemoryCookieJar(),
    /** null sends OkHttp's own User-Agent. */
    private val userAgent: String? = BROWSER_USER_AGENT,
    /** For tests: answers requests without the network. */
    interceptor: okhttp3.Interceptor? = null,
) {
    private val http: OkHttpClient =
        OkHttpClient
            .Builder()
            .cookieJar(cookieJar)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .apply { if (interceptor != null) addInterceptor(interceptor) }
            .build()

    /** Plain page load, the way a browser starts. Lets Cloudflare set its cookies first. */
    fun home(): RawResponse = execute(request(endpoints.homeUrl).header("Accept", "text/html,*/*").get())

    /** A NextApi call that needs no login. */
    fun cuisineTypes(): RawResponse = execute(request(endpoints.cuisineTypesUrl).get())

    /** Asks 10bis to send a one-time code. Every call sends a new code and returns a new token. */
    fun requestCode(email: String): RawResponse = postNextApi(endpoints.requestCodeUrl) { put("email", email) }

    fun verifyCode(email: String, authenticationToken: String, code: String, shoppingCartGuid: String?): RawResponse =
        postNextApi(endpoints.verifyCodeUrl) {
            put("shoppingCartGuid", shoppingCartGuid ?: EMPTY_GUID)
            put("email", email)
            put("authenticationToken", authenticationToken)
            put("authenticationCode", code)
        }

    /** "Who am I". Cheap way to see whether the session is alive. */
    fun getUser(): RawResponse = postNextApi(endpoints.getUserUrl) {}

    /** Orders and budget of one month. 0 = this month, -1 = the previous one. */
    fun transactionsReport(dateBias: Int = 0): RawResponse = postNextApi(endpoints.transactionsReportUrl) { put("dateBias", dateBias) }

    /** Vouchers of one vendor that 10bis still considers unused. */
    fun userVouchers(restaurantId: Long): RawResponse = execute(request(endpoints.userVouchersUrl(restaurantId)).get())

    /** One order; for a voucher order this holds the barcode, expiry and used flag. */
    fun order(orderId: Long): RawResponse = execute(request(endpoints.orderUrl(orderId)).get())

    /** Renews the session cookies. */
    fun refresh(): RawResponse = execute(request(endpoints.refreshUrl).post("{}".toRequestBody(JSON)))

    /** Any other NextApi POST (the cart calls of a purchase). [fields] are added to culture/uiCulture. */
    fun nextApiPost(path: String, fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): RawResponse =
        postNextApi(endpoints.webBase + path, fields)

    fun nextApiGet(pathAndQuery: String): RawResponse = execute(request(endpoints.webBase + pathAndQuery).get())

    private fun postNextApi(url: String, fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): RawResponse {
        val body: JsonObject =
            buildJsonObject {
                put("culture", TenbisEndpoints.CULTURE)
                put("uiCulture", TenbisEndpoints.UI_CULTURE)
                fields()
            }
        return execute(request(url).post(body.toString().toRequestBody(JSON)))
    }

    private fun request(url: String): Request.Builder {
        val builder =
            Request
                .Builder()
                .url(url)
                .header("Accept", "application/json, text/plain, */*")
                .header("X-App-Type", "web")
        if (userAgent != null) builder.header("User-Agent", userAgent)
        if (endpoints.isApiHost(url)) {
            builder.header("Language", TenbisEndpoints.UI_CULTURE)
            builder.header("Origin", endpoints.webBase)
            builder.header("Referer", endpoints.homeUrl)
        }
        return builder
    }

    private fun execute(builder: Request.Builder): RawResponse =
        http.newCall(builder.build()).execute().use { response ->
            RawResponse(
                status = response.code,
                contentType = response.header("Content-Type"),
                headers = response.headers.names().associate { it.lowercase() to (response.header(it).orEmpty()) },
                body = response.body.string(),
            )
        }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private const val EMPTY_GUID = "00000000-0000-0000-0000-000000000000"

        const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}
