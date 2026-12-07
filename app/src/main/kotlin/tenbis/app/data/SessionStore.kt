package tenbis.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import tenbis.client.CookieList
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The 10bis session: cookies that are full access to the account.
 *
 * Kept only on this device, in a DataStore file encrypted with an Android Keystore key
 * (AES-256-GCM), inside `noBackupFilesDir` so no backup or device transfer ever carries it.
 * Never written to the voucher store, logs or crash reports. A new device needs a new one-time code.
 */
class SessionStore(context: Context, private val scope: CoroutineScope) : CookieJar {
    private val store: DataStore<List<StoredCookie>> =
        DataStoreFactory.create(
            serializer = EncryptedCookies,
            produceFile = { File(context.noBackupFilesDir, "tenbis_session.bin") },
        )

    private val cookies: CookieList by lazy {
        CookieList(runBlocking { store.data.first() }.mapNotNull { it.toCookie() })
    }

    /** Writes one after the other, each saving the cookies as they are when it runs. */
    private val writes = Mutex()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        this.cookies.save(cookies)
        persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = cookies.forRequest(url)

    fun clear() {
        cookies.clear()
        persist()
    }

    /**
     * Saves the current cookies. The snapshot is taken inside the write, not when it was asked
     * for, so the last write always holds the latest state: an older save can never land after
     * a [clear] and bring a disconnected session back.
     */
    private fun persist() {
        scope.launch {
            writes.withLock {
                val snapshot = cookies.snapshot()
                store.updateData { snapshot.map(StoredCookie::from) }
            }
        }
    }
}

@Serializable
data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String,
    val expiresAt: Long,
    val secure: Boolean,
    val httpOnly: Boolean,
    val hostOnly: Boolean,
) {
    fun toCookie(): Cookie? =
        runCatching {
            Cookie
                .Builder()
                .name(name)
                .value(value)
                .path(path)
                .expiresAt(expiresAt)
                .apply { if (hostOnly) hostOnlyDomain(domain) else domain(domain) }
                .apply { if (secure) secure() }
                .apply { if (httpOnly) httpOnly() }
                .build()
        }.getOrNull()

    companion object {
        fun from(cookie: Cookie) =
            StoredCookie(
                cookie.name,
                cookie.value,
                cookie.domain,
                cookie.path,
                cookie.expiresAt,
                cookie.secure,
                cookie.httpOnly,
                cookie.hostOnly,
            )
    }
}

/** DataStore serializer: JSON, encrypted as IV (12 bytes) + AES-GCM ciphertext. Unreadable file = no session. */
private object EncryptedCookies : Serializer<List<StoredCookie>> {
    private const val KEY_ALIAS = "tenbis_session_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private val listSerializer = ListSerializer(StoredCookie.serializer())

    override val defaultValue: List<StoredCookie> = emptyList()

    override suspend fun readFrom(input: InputStream): List<StoredCookie> =
        runCatching {
            val bytes = input.readBytes()
            if (bytes.size <= 12) return emptyList()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
            Json.decodeFromString(listSerializer, String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8))
        }.getOrDefault(emptyList())

    override suspend fun writeTo(t: List<StoredCookie>, output: OutputStream) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        output.write(cipher.iv)
        output.write(cipher.doFinal(Json.encodeToString(listSerializer, t).toByteArray(Charsets.UTF_8)))
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec
                .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
