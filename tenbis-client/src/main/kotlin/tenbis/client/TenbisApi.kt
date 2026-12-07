package tenbis.client

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import tenbis.client.NextApiJson.text
import java.io.IOException

/** Outcome of one 10bis call, sorted into the cases the app reacts to differently. */
sealed interface TenbisResult<out T> {
    data class Ok<T>(val value: T) : TenbisResult<T>

    /** No valid session: a new one-time code is needed. */
    data object Unauthorized : TenbisResult<Nothing>

    /** Cloudflare answered instead of 10bis. */
    data object Blocked : TenbisResult<Nothing>

    /** No network, timeout, DNS… */
    data class Offline(val cause: IOException) : TenbisResult<Nothing>

    /** 10bis understood and said no (wrong code, unknown email…). [message] is 10bis's own Hebrew text. */
    data class Rejected(val message: String?) : TenbisResult<Nothing>

    /** 10bis says the thing asked for does not exist (HTTP 404), e.g. an order that was cancelled. */
    data object NotFound : TenbisResult<Nothing>

    /** An answer we cannot read: most likely 10bis changed its API. */
    data class Unexpected(val what: String) : TenbisResult<Nothing>
}

inline fun <T, R> TenbisResult<T>.map(transform: (T) -> R): TenbisResult<R> =
    when (this) {
        is TenbisResult.Ok -> TenbisResult.Ok(transform(value))
        is TenbisResult.Unauthorized -> this
        is TenbisResult.Blocked -> this
        is TenbisResult.Offline -> this
        is TenbisResult.Rejected -> this
        is TenbisResult.NotFound -> this
        is TenbisResult.Unexpected -> this
    }

data class CodeRequest(val authenticationToken: String, val shoppingCartGuid: String?, val method: String?)

data class TenbisUser(val userId: Long, val email: String?, val firstName: String?)

/** The 10bis calls the app needs. An interface so sync and login can be tested without the network. */
interface TenbisRemote {
    fun requestCode(email: String): TenbisResult<CodeRequest>

    fun verifyCode(email: String, request: CodeRequest, code: String): TenbisResult<TenbisUser>

    fun currentUser(): TenbisResult<TenbisUser>

    fun unusedVouchers(restaurantId: Long): TenbisResult<List<VoucherSummary>>

    fun order(orderId: Long): TenbisResult<OrderDetail>

    fun month(dateBias: Int): TenbisResult<ReportData>

    fun refresh(): TenbisResult<Unit>
}

/**
 * The 10bis calls the app needs, with every answer checked before it is trusted:
 * Cloudflare page, missing session, `Success: false`, and shape changes each get their own result.
 * Blocking; call from a background thread.
 */
class TenbisApi(private val client: TenbisClient) : TenbisRemote {
    override fun requestCode(email: String): TenbisResult<CodeRequest> =
        call("request code", { client.requestCode(email) }) { raw ->
            val parsed = TenbisParser.requestCode(raw.body)
            val token = parsed.data?.codeAuthenticationData?.authenticationToken
            when {
                !parsed.success -> TenbisResult.Rejected(parsed.errors.firstOrNull()?.description)
                parsed.data?.authenticationMethod == "Password" -> TenbisResult.Rejected("החשבון הזה מתחבר עם סיסמה, לא עם קוד")
                token.isNullOrEmpty() -> TenbisResult.Unexpected("request code: no authenticationToken")
                else -> TenbisResult.Ok(CodeRequest(token, parsed.shoppingCartGuid, parsed.data.authenticationMethod))
            }
        }

    override fun verifyCode(email: String, request: CodeRequest, code: String): TenbisResult<TenbisUser> =
        call("verify code", { client.verifyCode(email, request.authenticationToken, code, request.shoppingCartGuid) }) { raw ->
            userFrom(raw, signedOutIs = { TenbisResult.Rejected(it) })
        }

    /** Who is signed in. [TenbisResult.Unauthorized] when nobody is. */
    override fun currentUser(): TenbisResult<TenbisUser> =
        call("get user", { client.getUser() }) { raw -> userFrom(raw, signedOutIs = { TenbisResult.Unauthorized }) }

    override fun unusedVouchers(restaurantId: Long): TenbisResult<List<VoucherSummary>> =
        call("voucher list", { client.userVouchers(restaurantId) }) { raw -> TenbisResult.Ok(TenbisParser.vouchers(raw.body)) }

    override fun order(orderId: Long): TenbisResult<OrderDetail> =
        call("order $orderId", { client.order(orderId) }) { raw -> TenbisResult.Ok(TenbisParser.order(raw.body)) }

    override fun month(dateBias: Int): TenbisResult<ReportData> =
        call("report $dateBias", { client.transactionsReport(dateBias) }) { raw ->
            val parsed = TenbisParser.report(raw.body)
            val data = parsed.data
            when {
                !parsed.success && looksLikeLoginError(parsed.errors) -> TenbisResult.Unauthorized
                !parsed.success -> TenbisResult.Rejected(parsed.errors.firstOrNull()?.description)
                data == null -> TenbisResult.Unexpected("report: no Data")
                else -> TenbisResult.Ok(data)
            }
        }

    /** Renews the session cookies (they land in the client's cookie jar). */
    override fun refresh(): TenbisResult<Unit> =
        call("refresh", { client.refresh() }) { raw ->
            if (raw.status in 200..299) TenbisResult.Ok(Unit) else TenbisResult.Unexpected("refresh: HTTP ${raw.status}")
        }

    private fun userFrom(raw: RawResponse, signedOutIs: (String?) -> TenbisResult<TenbisUser>): TenbisResult<TenbisUser> {
        val json = Json.parseToJsonElement(raw.body).jsonObject
        val data = json["Data"] as? JsonObject
        val userId = (data?.get("userId") as? JsonPrimitive)?.longOrNull ?: 0L
        val email = data?.text("email")
        if (!NextApiJson.success(json) || userId == 0L || email.isNullOrEmpty()) return signedOutIs(NextApiJson.firstError(json))
        return TenbisResult.Ok(TenbisUser(userId, email, data.text("firstName")))
    }

    private fun looksLikeLoginError(errors: List<NextApiError>): Boolean =
        errors.any { it.description?.contains(Regex("login|auth|התחבר", RegexOption.IGNORE_CASE)) == true }

    private inline fun <T> call(what: String, send: () -> RawResponse, read: (RawResponse) -> TenbisResult<T>): TenbisResult<T> {
        val raw = runCatching(send).getOrElse { return sendFailure(what, it) }
        return httpProblem(what, raw) ?: readSafely(what, raw, read)
    }

    /** Nothing usable came back. A malformed URL (a bad endpoint value) means nothing was sent. */
    private fun sendFailure(what: String, error: Throwable): TenbisResult<Nothing> =
        when (error) {
            is IOException -> TenbisResult.Offline(error)
            is IllegalArgumentException, is IllegalStateException -> TenbisResult.Unexpected("$what: ${error.javaClass.simpleName}")
            else -> throw error
        }

    private fun httpProblem(what: String, raw: RawResponse): TenbisResult<Nothing>? =
        when {
            raw.isCloudflareChallenge -> TenbisResult.Blocked
            raw.isUnauthorized -> TenbisResult.Unauthorized
            raw.status == 404 -> TenbisResult.NotFound
            raw.status !in 200..299 -> TenbisResult.Unexpected("$what: HTTP ${raw.status}")
            else -> null
        }

    // Any parsing failure, whatever its type, means the answer changed shape: it must become
    // Unexpected, never crash a screen (AGENTS.md §7).
    @Suppress("TooGenericExceptionCaught")
    private inline fun <T> readSafely(what: String, raw: RawResponse, read: (RawResponse) -> TenbisResult<T>): TenbisResult<T> =
        try {
            read(raw)
        } catch (e: Exception) {
            // Never echo the body, it may hold personal data.
            TenbisResult.Unexpected("$what: ${e.javaClass.simpleName}")
        }
}
