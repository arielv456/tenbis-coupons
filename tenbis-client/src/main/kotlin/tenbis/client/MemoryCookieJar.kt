package tenbis.client

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * Keeps the 10bis session cookies in memory only.
 *
 * The session is full access to the account, so nothing here touches the disk. The Android app
 * supplies its own jar backed by DataStore + Keystore.
 */
class MemoryCookieJar(initial: List<Cookie> = emptyList()) : CookieJar {
    private val cookies = CookieList(initial)

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = this.cookies.save(cookies)

    override fun loadForRequest(url: HttpUrl): List<Cookie> = cookies.forRequest(url)

    fun snapshot(): List<Cookie> = cookies.snapshot()
}
