package tenbis.client

import okhttp3.Cookie
import okhttp3.HttpUrl

/**
 * The cookie rules both jars share: a new cookie replaces the one with the same name, domain and
 * path; an expired one is dropped. Thread-safe.
 */
class CookieList(initial: List<Cookie> = emptyList()) {
    private val cookies = initial.toMutableList()

    @Synchronized
    fun save(incoming: List<Cookie>, nowMillis: Long = System.currentTimeMillis()) {
        for (cookie in incoming) {
            cookies.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
            if (cookie.expiresAt > nowMillis) cookies += cookie
        }
    }

    @Synchronized
    fun forRequest(url: HttpUrl, nowMillis: Long = System.currentTimeMillis()): List<Cookie> {
        cookies.removeAll { it.expiresAt <= nowMillis }
        return cookies.filter { it.matches(url) }
    }

    @Synchronized
    fun snapshot(): List<Cookie> = cookies.toList()

    @Synchronized
    fun clear() = cookies.clear()
}
