package ua.zt.zturozklad.data.security

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

object SecurityValidators {

    val ALLOWED_HOSTS = setOf(
        "cabinet.ztu.edu.ua",
        "rozklad.ztu.edu.ua"
    )

    const val MAX_DOWNLOAD_BYTES: Long = 25L * 1024L * 1024L // 25 МБ
    const val MAX_PDF_UPLOAD_BYTES: Long = 15L * 1024L * 1024L // 15 МБ
    const val MAX_TEXT_RESPONSE_BYTES: Long = 5L * 1024L * 1024L // 5 МБ для HTML/JSON

    /**
     * Перевіряє, що URL для авторизованого запиту належить дозволеному університетському хосту й використовує HTTPS.
     */
    fun isAllowedInternalUrl(url: String, requiredHost: String? = null): Boolean {
        val parsed = url.trim().toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        val host = parsed.host.lowercase()
        if (requiredHost != null) {
            return host == requiredHost.lowercase()
        }
        return host in ALLOWED_HOSTS
    }

    /**
     * Валідація зовнішніх посилань (відеоконференції, Moodle, Telegram) перед Intent(ACTION_VIEW).
     * Блокує intent://, file://, content://, javascript:, tel:, sms: тощо.
     */
    fun isSafeExternalWebUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > 2048) return false
        if (trimmed.any { it.isISOControl() || it.isWhitespace() }) return false
        val parsed = trimmed.toHttpUrlOrNull() ?: return false
        val scheme = parsed.scheme.lowercase()
        if (scheme != "https" && scheme != "http") return false
        return parsed.host.isNotBlank() && parsed.host.contains('.')
    }

    /**
     * Перевіряє заголовок PDF (%PDF-) перед завантаженням у Резерв+.
     */
    fun isValidPdfBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 5 || bytes.size > MAX_PDF_UPLOAD_BYTES) return false
        return bytes[0] == '%'.code.toByte() &&
            bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[4] == '-'.code.toByte()
    }

    /**
     * Очищає ім'я PDF-файлу для безпечного заголовка multipart Content-Disposition (без лапок, CRLF і шляхів).
     */
    fun sanitizeUploadFileName(rawName: String?): String {
        val base = rawName.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("""[^\p{L}\p{N}._-]"""), "_")
            .trimStart('.')
            .take(64)
            .ifBlank { "reserve-plus.pdf" }
        return if (base.endsWith(".pdf", ignoreCase = true)) base else "$base.pdf"
    }

    /**
     * Читає текстову HTTP-відповідь (HTML/JSON) з жорстким лімітом пам'яті для захисту від OOM.
     */
    fun readBoundedText(body: ResponseBody?, maxBytes: Long = MAX_TEXT_RESPONSE_BYTES): String {
        if (body == null) return ""
        val declared = body.contentLength()
        if (declared > maxBytes) {
            throw IOException("Відповідь сервера перевищує дозволений ліміт")
        }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        body.byteStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IOException("Відповідь сервера перевищує дозволений ліміт")
                }
                out.write(buf, 0, read)
            }
        }
        val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
        return out.toString(charset.name())
    }

    /**
     * Стабільний короткий SHA-256 хеш для ключів кешу без ризику колізій 32-бітного hashCode().
     */
    fun stableCacheKeyHash(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    /**
     * Захист від Path Traversal при збереженні завантажених документів.
     */
    fun resolveSafeChildFile(destDir: File, rawFileName: String): File {
        val cleaned = rawFileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("""[^\p{L}\p{N}._-]"""), "_")
            .trimStart('.')
            .take(80)
            .ifBlank { "document.bin" }
        val target = File(destDir, cleaned)
        val canonicalDir = destDir.canonicalPath
        val canonicalTarget = target.canonicalPath
        if (!canonicalTarget.startsWith(canonicalDir + File.separator)) {
            throw SecurityException("Небезпечний шлях файлу")
        }
        return target
    }
}

/**
 * Мережевий Interceptor на рівні OkHttp:
 * гарантує, що жоден запит або 302-редирект фізично не зможе піти поза cabinet.ztu.edu.ua / rozklad.ztu.edu.ua
 * або по незахищеному HTTP.
 */
class HostAllowlistInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (!url.isHttps || url.host.lowercase() !in SecurityValidators.ALLOWED_HOSTS) {
            throw IOException("Заблоковано запит на недозволений хост: ${url.host}")
        }
        return chain.proceed(request)
    }
}
