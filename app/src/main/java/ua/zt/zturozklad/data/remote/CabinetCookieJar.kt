package ua.zt.zturozklad.data.remote

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import ua.zt.zturozklad.data.security.SecureCredentialStore
import ua.zt.zturozklad.data.security.StoredCookie

/**
 * Єдиний потокобезпечний CookieJar для всіх піддоменів ztu.edu.ua (cabinet.ztu.edu.ua та rozklad.ztu.edu.ua).
 * Дозволяє очищати cookies окремо для конкретного хоста, не скидаючи сесію іншого піддомену.
 */
class CabinetCookieJar(
    private val store: SecureCredentialStore
) : CookieJar {

    private val lock = Any()
    private var loaded: Boolean = false
    private var memoryCookies: MutableList<Cookie> = mutableListOf()

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val now = System.currentTimeMillis()
        memoryCookies = store.getCookies()
            .filter { it.expiresAt == 0L || it.expiresAt > now }
            .mapNotNull { sc ->
                runCatching {
                    val builder = Cookie.Builder()
                        .name(sc.name)
                        .value(sc.value)
                        .path(sc.path)
                    if (sc.hostOnly) builder.hostOnlyDomain(sc.domain) else builder.domain(sc.domain)
                    if (sc.expiresAt > 0L) builder.expiresAt(sc.expiresAt)
                    if (sc.secure) builder.secure()
                    if (sc.httpOnly) builder.httpOnly()
                    builder.build()
                }.getOrNull()
            }
            .toMutableList()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            ensureLoadedLocked()
            val now = System.currentTimeMillis()
            var changed = false
            for (cookie in cookies) {
                val existedSame = memoryCookies.any {
                    it.name == cookie.name &&
                        it.domain == cookie.domain &&
                        it.path == cookie.path &&
                        it.value == cookie.value &&
                        it.expiresAt == cookie.expiresAt
                }
                if (existedSame && cookie.expiresAt > now) continue

                memoryCookies.removeAll {
                    it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path
                }
                if (cookie.expiresAt > now) {
                    memoryCookies.add(cookie)
                }
                changed = true
            }
            if (changed) persistLocked()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        synchronized(lock) {
            ensureLoadedLocked()
            val now = System.currentTimeMillis()
            val removed = memoryCookies.removeAll { it.expiresAt <= now }
            if (removed) persistLocked()
            return memoryCookies.filter { it.matches(url) }
        }
    }

    fun clearForHost(host: String) {
        synchronized(lock) {
            ensureLoadedLocked()
            val removed = memoryCookies.removeAll { it.domain.equals(host, ignoreCase = true) }
            if (removed) persistLocked()
        }
    }

    fun clear() {
        synchronized(lock) {
            loaded = true
            memoryCookies.clear()
            store.clearCookies()
        }
    }

    private fun persistLocked() {
        val serialized = memoryCookies.map { c ->
            StoredCookie(
                name = c.name,
                value = c.value,
                domain = c.domain,
                path = c.path,
                expiresAt = c.expiresAt,
                secure = c.secure,
                httpOnly = c.httpOnly,
                hostOnly = c.hostOnly
            )
        }
        store.saveCookies(serialized)
    }
}
