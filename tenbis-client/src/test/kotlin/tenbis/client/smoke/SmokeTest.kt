package tenbis.client.smoke

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.Cookie
import tenbis.client.MemoryCookieJar
import tenbis.client.RawResponse
import tenbis.client.TenbisClient
import tenbis.client.TenbisEndpoints
import tenbis.client.TenbisParser
import tenbis.client.VoucherSummary
import kotlin.system.exitProcess

/**
 * Live check against the real 10bis site, run by hand (see the `smokeTest` task).
 *
 *  - `probe`: a handful of calls that need no login, to see whether a non-browser client
 *    gets past Cloudflare.
 *  - `login`: asks for the email and the one-time code on the keyboard, then makes the read
 *    calls the app needs.
 *
 * It prints status codes, key names and counts. It never prints a token, a cookie value,
 * a barcode number or the email, and it saves nothing to disk.
 */
fun main(args: Array<String>) {
    val mode = args.firstOrNull() ?: "probe"
    val withRefresh = args.any { it == "refresh=true" }
    when (mode) {
        "probe" -> exitProcess(if (probe()) 0 else 2)
        "login" -> exitProcess(login(withRefresh))
        else -> {
            println("Unknown mode '$mode'. Use probe or login.")
            exitProcess(64)
        }
    }
}

// --- probe -----------------------------------------------------------------

private fun probe(): Boolean {
    println("Cloudflare probe: calls that need no login, from a plain JVM HTTP client (OkHttp).")
    val browserLikePasses = probeWith("browser-like User-Agent", TenbisClient.BROWSER_USER_AGENT)
    probeWith("OkHttp's own User-Agent", null)
    println()
    println(
        if (browserLikePasses) {
            "Result: no Cloudflare challenge with a browser-like User-Agent."
        } else {
            "Result: BLOCKED. Cloudflare challenged a browser-like User-Agent."
        },
    )
    return browserLikePasses
}

/** Makes every anonymous call with one User-Agent; false if any failed or was challenged. */
private fun probeWith(label: String, userAgent: String?): Boolean {
    println()
    println("With $label:")
    val client = TenbisClient(userAgent = userAgent)
    return anonymousCalls(client).map { (name, call) -> probeCall(name, call) }.all { it }
}

private fun anonymousCalls(client: TenbisClient): List<Pair<String, () -> RawResponse>> =
    listOf(
        "home page" to client::home,
        "www NextApi, public call" to client::cuisineTypes,
        "www NextApi GetUser, anonymous" to client::getUser,
        "api host, voucher list without a session" to { client.userVouchers(TenbisEndpoints.SHUFERSAL) },
    )

private fun probeCall(name: String, call: () -> RawResponse): Boolean {
    val response =
        runCatching(call).getOrElse {
            println("  %-42s FAILED: %s".format(name, it.javaClass.simpleName + ": " + it.message))
            return false
        }
    println("  %-42s %s".format(name, describe(response)))
    return !response.isCloudflareChallenge
}

// --- login -----------------------------------------------------------------

private fun login(withRefresh: Boolean): Int {
    println("10bis login check. Nothing is saved to disk, and no token, cookie value or barcode is printed.")
    val jar = MemoryCookieJar()
    return try {
        LoginCheck(TenbisClient(cookieJar = jar), jar).run(withRefresh)
        0
    } catch (stop: Stop) {
        stop.code
    }
}

/** Ends the login check early with an exit code, after saying why. */
private class Stop(val code: Int) : Exception()

private fun stop(code: Int, message: String): Nothing {
    println(message)
    throw Stop(code)
}

private fun stopBlocked(): Nothing = stop(2, "BLOCKED by Cloudflare. Stopping before anything else is sent.")

private fun stopNoInput(): Nothing = stop(1, "No input; stopping.")

/** The login and the read calls the app needs, one numbered step at a time. */
private class LoginCheck(private val client: TenbisClient, private val jar: MemoryCookieJar) {
    fun run(withRefresh: Boolean) {
        checkHome()
        val email = ask("10bis email: ") ?: stopNoInput()
        val (token, cartGuid) = requestCode(email)
        verify(email, token, cartGuid)
        checkSignedIn()
        listVouchers().firstOrNull()?.let { showDetail(it) }
        showReport()
        if (withRefresh) refreshCheck(client, jar)
        println()
        println("Done. The session from this run was only in memory and is now gone from this machine.")
    }

    private fun checkHome() {
        val home = client.home()
        println("[0] home page:        ${describe(home)}")
        if (home.isCloudflareChallenge) stopBlocked()
    }

    /** The one-time token and the cart id, or a stop when there is no token. */
    private fun requestCode(email: String): Pair<String, String?> {
        val requested = client.requestCode(email)
        println("[1] request code:     ${describe(requested)}")
        if (requested.isCloudflareChallenge) stopBlocked()
        val parsed = runCatching { TenbisParser.requestCode(requested.body) }.getOrNull()
        val token = parsed?.data?.codeAuthenticationData?.authenticationToken
        val tokenState = if (token.isNullOrEmpty()) "MISSING" else "present"
        println("    Success=${parsed?.success}, method=${parsed?.data?.authenticationMethod}, token=$tokenState")
        parsed?.errors?.forEach { println("    10bis says: ${it.description}") }
        if (token.isNullOrEmpty()) stop(1, "    Top-level keys: ${keysOf(parse(requested.body))}")
        return token to parsed.shoppingCartGuid
    }

    private fun verify(email: String, token: String, cartGuid: String?) {
        val code = ask("Code 10bis sent you: ") ?: stopNoInput()
        val verified = client.verifyCode(email, token, code, cartGuid)
        println("[2] verify code:      ${describe(verified)}")
        if (verified.isCloudflareChallenge) stopBlocked()
        val json = parse(verified.body)
        println("    Success=${json?.get("Success")}")
        printErrors(json)
        println("    Data keys: ${keysOf(json?.get("Data"))}")
        println("    Cookies held now:")
        jar.snapshot().forEach { println("      ${describe(it)}") }
    }

    private fun checkSignedIn() {
        val user = client.getUser()
        println("[3] GetUser:          ${describe(user)}")
        val data = parse(user.body)?.get("Data") as? JsonObject
        val signedIn = signedIn(user)
        println("    signed in=$signedIn, userToken=${kind(data?.get("userToken"))}, sessionToken=${kind(data?.get("sessionToken"))}")
        if (!signedIn) stop(1, "    Not signed in after verify; stopping.")
    }

    private fun listVouchers(): List<VoucherSummary> {
        val listed = client.userVouchers(TenbisEndpoints.SHUFERSAL)
        println("[4] voucher list:     ${describe(listed)}")
        if (listed.isUnauthorized) stop(1, "    The api host does not accept the session from the login; stopping.")
        val vouchers = parseVouchers(listed)
        val total = vouchers.sumOf { it.amount }.toInt()
        val soonest = vouchers.mapNotNull { it.expiresAt }.minOrNull()?.toLocalDate()
        println("    ${vouchers.size} unused Shufersal vouchers, total ₪$total, soonest expiry $soonest")
        return vouchers
    }

    private fun parseVouchers(listed: RawResponse): List<VoucherSummary> =
        runCatching { TenbisParser.vouchers(listed.body) }.getOrElse {
            println("    could not parse the voucher list (${it.javaClass.simpleName})")
            emptyList()
        }

    private fun showDetail(voucher: VoucherSummary) {
        val detail = client.order(voucher.orderId)
        println("[5] voucher detail:   ${describe(detail)}")
        val barcode = runCatching { TenbisParser.order(detail.body).barcode }.getOrNull()
        val what = "vendor=${barcode?.vendor}, amount=${barcode?.amount}, used=${barcode?.used}"
        println("    barcode=${barcode?.barCodeNumber?.length ?: 0} digits, $what, valid until ${barcode?.expiresOn}")
    }

    private fun showReport() {
        val report = client.transactionsReport(0)
        println("[6] monthly report:   ${describe(report)}")
        val card = runCatching { TenbisParser.report(report.body).data?.moneycards?.firstOrNull() }.getOrNull()
        println(
            "    daily budget ₪${card?.limitation?.daily}, left today ₪${card?.balance?.daily}, left this month ₪${card?.balance?.monthly}",
        )
    }
}

private fun refreshCheck(client: TenbisClient, jar: MemoryCookieJar) {
    val before = jar.snapshot()
    println("[7] refresh:          ${describe(client.refresh())}")
    jar.snapshot().forEach { cookie -> println("      ${cookie.name}: ${cookieChange(before, cookie)}") }
    println("    new cookies work: ${signedIn(client.getUser())}")
    val oldClient = TenbisClient(cookieJar = MemoryCookieJar(before))
    println("    old cookies still accepted: ${signedIn(oldClient.getUser())}")
}

private fun cookieChange(before: List<Cookie>, cookie: Cookie): String {
    val old = before.firstOrNull { it.name == cookie.name && it.domain == cookie.domain }
    return when {
        old == null -> "new"
        old.value != cookie.value -> "value changed"
        else -> "unchanged"
    }
}

private fun signedIn(response: RawResponse): Boolean {
    val data = parse(response.body)?.get("Data") as? JsonObject
    return !(data?.get("email") as? JsonPrimitive)?.contentOrNull.isNullOrEmpty()
}

// --- printing helpers: shapes only, never values ---------------------------

private fun describe(response: RawResponse): String {
    val type =
        when {
            response.isJson -> "json"
            response.contentType?.contains("html", ignoreCase = true) == true -> "html"
            response.contentType == null -> "no content type"
            else -> response.contentType.substringBefore(';')
        }
    val parts = mutableListOf("HTTP ${response.status}", type, "${response.body.length} chars")
    response.header("server")?.let { parts += "server=$it" }
    response.header("cf-mitigated")?.let { parts += "cf-mitigated=$it" }
    if (response.isCloudflareChallenge) parts += "CLOUDFLARE CHALLENGE"
    if (response.isUnauthorized) parts += "no session"
    return parts.joinToString(", ")
}

private fun describe(cookie: Cookie): String {
    val left = cookie.expiresAt - System.currentTimeMillis()
    val expiry =
        when {
            !cookie.persistent -> "session cookie"
            left > 2 * DAY -> "expires in ${left / DAY} days"
            left > 2 * HOUR -> "expires in ${left / HOUR} hours"
            else -> "expires in ${left / 60_000} minutes"
        }
    val flags = listOfNotNull("HttpOnly".takeIf { cookie.httpOnly }, "Secure".takeIf { cookie.secure }).joinToString(" ")
    return "${cookie.name} (${cookie.domain}, $expiry, ${cookie.value.length} chars${if (flags.isEmpty()) "" else ", $flags"})"
}

private fun parse(body: String): JsonObject? = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()

private fun keysOf(element: JsonElement?): String =
    (element as? JsonObject)?.entries?.joinToString(", ") { "${it.key}: ${kind(it.value)}" } ?: kind(element)

private fun kind(element: JsonElement?): String =
    when (element) {
        null -> "missing"
        is JsonNull -> "null"
        is JsonObject -> "object(${element.size} keys)"
        is JsonArray -> "array(${element.size})"
        is JsonPrimitive -> primitiveKind(element)
    }

private fun primitiveKind(element: JsonPrimitive): String =
    when {
        element.isString -> if (element.content.isEmpty()) "string(empty)" else "string(${element.content.length} chars)"
        element.booleanOrNull != null -> "boolean"
        else -> "number"
    }

private fun printErrors(json: JsonObject?) {
    (json?.get("Errors") as? JsonArray)?.forEach { error ->
        val text = ((error as? JsonObject)?.get("ErrorDesc") as? JsonPrimitive)?.contentOrNull
        println("    10bis says: ${text ?: kind(error)}")
    }
}

private fun ask(prompt: String): String? {
    print(prompt)
    System.out.flush()
    return readlnOrNull()?.trim()?.takeIf { it.isNotEmpty() }
}

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
