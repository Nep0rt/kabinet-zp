package ua.zt.zturozklad.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class StoredCredentials(
    val username: String,
    val password: String
)

@Serializable
data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String,
    val expiresAt: Long,
    val secure: Boolean,
    val httpOnly: Boolean,
    val hostOnly: Boolean
)

/**
 * Локальне апаратне шифроване сховище на базі AndroidKeyStore (AES-256-GCM + AAD).
 * Захищає облікові дані, сесійні cookies та чутливий офлайн-кеш кабінету (Резерв+, Оплата, Договір, Сесія).
 */
class SecureCredentialStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedKey: SecretKey? = null
    @Volatile
    private var hasCredsCache: Boolean? = null

    @Synchronized
    fun saveCredentials(username: String, password: String) {
        val payload = json.encodeToString(StoredCredentials(username.trim(), password))
        prefs.edit()
            .putString(KEY_CREDENTIALS, encrypt(payload, AAD_CREDENTIALS))
            .putBoolean(KEY_AUTH_INVALID, false)
            .apply()
        hasCredsCache = true
    }

    @Synchronized
    fun getCredentials(): StoredCredentials? {
        val encrypted = prefs.getString(KEY_CREDENTIALS, null) ?: run {
            hasCredsCache = false
            return null
        }
        val decrypted = decryptWithFallback(encrypted, AAD_CREDENTIALS) ?: run {
            hasCredsCache = false
            return null
        }
        val decoded = runCatching { json.decodeFromString<StoredCredentials>(decrypted) }.getOrNull()
        hasCredsCache = decoded != null
        return decoded
    }

    @Synchronized
    fun hasCredentials(): Boolean {
        hasCredsCache?.let { return it }
        if (!prefs.contains(KEY_CREDENTIALS)) {
            hasCredsCache = false
            return false
        }
        return getCredentials() != null
    }

    @Synchronized
    fun isAuthMarkedInvalid(): Boolean = prefs.getBoolean(KEY_AUTH_INVALID, false)

    @Synchronized
    fun markAuthInvalid(invalid: Boolean) {
        prefs.edit().putBoolean(KEY_AUTH_INVALID, invalid).apply()
    }

    @Synchronized
    fun saveCookies(cookies: List<StoredCookie>) {
        val payload = json.encodeToString(cookies)
        prefs.edit().putString(KEY_COOKIES, encrypt(payload, AAD_COOKIES)).apply()
    }

    @Synchronized
    fun getCookies(): List<StoredCookie> {
        val encrypted = prefs.getString(KEY_COOKIES, null) ?: return emptyList()
        val decrypted = decryptWithFallback(encrypted, AAD_COOKIES) ?: return emptyList()
        return runCatching { json.decodeFromString<List<StoredCookie>>(decrypted) }
            .getOrDefault(emptyList())
    }

    @Synchronized
    fun clearCookies() {
        prefs.edit().remove(KEY_COOKIES).apply()
    }

    @Synchronized
    fun clearAll() {
        hasCredsCache = false
        prefs.edit().clear().apply()
    }

    /**
     * Шифрує чутливий JSON перед записом у Room (Розклад, Резерв+, Оплата, Договір, Сесія, План).
     */
    @Synchronized
    fun encryptSectionPayload(sectionKey: String, plainJson: String): String {
        return ENC_PREFIX + encrypt(plainJson, "section:$sectionKey")
    }

    /**
     * Розшифровує payload із Room (підтримує зворотну сумісність зі старим кешем v2.0–2.3).
     */
    @Synchronized
    fun decryptSectionPayload(sectionKey: String, stored: String): String? {
        if (!stored.startsWith(ENC_PREFIX)) {
            return stored
        }
        val b64 = stored.removePrefix(ENC_PREFIX)
        return decrypt(b64, "section:$sectionKey")
    }

    private fun getOrCreateKey(forceRecreate: Boolean = false): SecretKey {
        if (!forceRecreate) {
            cachedKey?.let { return it }
        }
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (forceRecreate) {
            runCatching { keyStore.deleteEntry(KEY_ALIAS) }
            cachedKey = null
        } else {
            val existing = runCatching { keyStore.getKey(KEY_ALIAS, null) as? SecretKey }.getOrNull()
            if (existing != null) {
                cachedKey = existing
                return existing
            }
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey().also { cachedKey = it }
    }

    private fun encrypt(plainText: String, aad: String): String {
        return try {
            encryptWithKey(getOrCreateKey(), plainText, aad)
        } catch (_: Exception) {
            // Якщо ключ AndroidKeyStore було інвалідовано ОС — перегенеруємо його і шифруємо повторно
            encryptWithKey(getOrCreateKey(forceRecreate = true), plainText, aad)
        }
    }

    private fun encryptWithKey(key: SecretKey, plainText: String, aad: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptWithFallback(encoded: String, aad: String): String? {
        // Спочатку пробуємо з AAD (новий формат v2.4+), потім без AAD (міграція зі старого кешу v1–v2.3)
        return decrypt(encoded, aad) ?: decrypt(encoded, null)
    }

    private fun decrypt(encoded: String, aad: String?): String? {
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return null
            val ivSize = combined[0].toInt() and 0xFF
            if (ivSize < 12 || combined.size <= 1 + ivSize) return null
            val iv = combined.copyOfRange(1, 1 + ivSize)
            val cipherBytes = combined.copyOfRange(1 + ivSize, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            if (aad != null) {
                cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
            }
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "ztu_rozklad_aes_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "ztu_secure_vault"
        private const val KEY_CREDENTIALS = "enc_creds"
        private const val KEY_COOKIES = "enc_cookies"
        private const val KEY_AUTH_INVALID = "auth_invalid"
        private const val AAD_CREDENTIALS = "ztu:credentials:v1"
        private const val AAD_COOKIES = "ztu:cookies:v1"
        private const val ENC_PREFIX = "enc:v1:"
    }
}
