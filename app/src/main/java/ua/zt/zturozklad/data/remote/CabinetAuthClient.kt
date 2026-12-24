package ua.zt.zturozklad.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import ua.zt.zturozklad.data.security.SecureCredentialStore
import ua.zt.zturozklad.data.security.SecurityValidators
import ua.zt.zturozklad.domain.model.ContractSnapshot
import ua.zt.zturozklad.domain.model.FeeSnapshot
import ua.zt.zturozklad.domain.model.IndividualPlanSnapshot
import ua.zt.zturozklad.domain.model.ReservePlusSnapshot
import ua.zt.zturozklad.domain.model.ScheduleSnapshot
import ua.zt.zturozklad.domain.model.SessionScheduleSnapshot
import ua.zt.zturozklad.domain.model.SessionSnapshot
import ua.zt.zturozklad.domain.model.StudentProfile
import java.io.File
import java.io.IOException

class CabinetAuthClient(
    private val credentialStore: SecureCredentialStore,
    private val cookieJar: CabinetCookieJar,
    private val client: OkHttpClient,
    private val parser: CabinetScheduleParser = CabinetScheduleParser()
) : ScheduleDataSource {

    private val json = Json { ignoreUnknownKeys = true }
    private val reloginMutex = Mutex()
    @Volatile
    private var lastReloginMillis: Long = 0L

    override suspend fun loginAndFetch(username: String, password: String): ScheduleSnapshot =
        withContext(Dispatchers.IO) {
            reloginMutex.withLock {
                cookieJar.clearForHost(HOST)
                performLogin(username.trim(), password)
                lastReloginMillis = System.currentTimeMillis()
                credentialStore.saveCredentials(username.trim(), password)
            }
            fetchScheduleWithActiveSession(cachedProfile = null)
        }

    override suspend fun fetchLatest(): ScheduleSnapshot = fetchLatest(cachedProfile = null)

    suspend fun fetchLatest(cachedProfile: StudentProfile?): ScheduleSnapshot =
        withContext(Dispatchers.IO) {
            val html = authenticatedGet(SCHEDULE_LIST_URL, isAjax = false)
            // Економимо 1 зайвий мережевий запит у фоні, якщо профіль уже відомий
            val profile = if (cachedProfile != null &&
                cachedProfile.groupName.isNotBlank() &&
                cachedProfile.fullName.isNotBlank()
            ) {
                cachedProfile
            } else {
                fetchStudentProfileSafe() ?: cachedProfile
            }
            parser.parse(html, profile)
        }

    suspend fun fetchSession(): SessionSnapshot = withContext(Dispatchers.IO) {
        val rawJson = authenticatedGet(SESSION_GET_POINTS_URL, isAjax = true)
        CabinetParsers.parseSessionJson(rawJson)
    }

    suspend fun agreeSessionPoint(pointId: Long, choiceType: Int): SessionSnapshot =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("point_id", pointId)
                put("choice_type", choiceType)
            }.toString()
            authenticatedPostJson(SESSION_AGREE_URL, payload)
            val rawJson = authenticatedGet(SESSION_GET_POINTS_URL, isAjax = true)
            CabinetParsers.parseSessionJson(rawJson)
        }

    suspend fun removeSessionAgreement(agreementId: Long): SessionSnapshot =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("id", agreementId)
            }.toString()
            authenticatedPostJson(SESSION_REMOVE_AGREE_URL, payload)
            val rawJson = authenticatedGet(SESSION_GET_POINTS_URL, isAjax = true)
            CabinetParsers.parseSessionJson(rawJson)
        }

    suspend fun fetchSessionSchedule(): SessionScheduleSnapshot = withContext(Dispatchers.IO) {
        val html = authenticatedGet(SESSION_SCHEDULE_URL, isAjax = false)
        CabinetParsers.parseSessionScheduleHtml(html)
    }

    suspend fun fetchFee(): FeeSnapshot = withContext(Dispatchers.IO) {
        val html = authenticatedGet(FEE_URL, isAjax = false)
        CabinetParsers.parseFeeHtml(html)
    }

    suspend fun fetchIndividualPlan(): IndividualPlanSnapshot = withContext(Dispatchers.IO) {
        val html = authenticatedGet(INDIVIDUAL_PLAN_URL, isAjax = false)
        CabinetParsers.parseIndividualPlanHtml(html)
    }

    suspend fun fetchContracts(): ContractSnapshot = withContext(Dispatchers.IO) {
        val html = authenticatedGet(CONTRACT_URL, isAjax = false)
        CabinetParsers.parseContractsHtml(html)
    }

    suspend fun fetchReservePlus(): ReservePlusSnapshot = withContext(Dispatchers.IO) {
        val html = authenticatedGet(RESERVE_PLUS_URL, isAjax = false)
        CabinetParsers.parseReservePlusHtml(html)
    }

    suspend fun uploadReservePlusPdf(fileName: String, pdfBytes: ByteArray): ReservePlusSnapshot =
        withContext(Dispatchers.IO) {
            ensureAuthenticatedCredentials()
            if (!SecurityValidators.isValidPdfBytes(pdfBytes)) {
                throw IOException("Файл має бути коректним PDF розміром до 15 МБ")
            }
            val safeFileName = SecurityValidators.sanitizeUploadFileName(fileName)

            fun sendUpload(csrf: String): Pair<Boolean, Int> {
                val body = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("_csrf-frontend", csrf)
                    .addFormDataPart(
                        "pdf",
                        safeFileName,
                        pdfBytes.toRequestBody("application/pdf".toMediaType())
                    )
                    .build()

                val req = baseRequestBuilder(RESERVE_PLUS_UPLOAD_URL)
                    .header("Origin", BASE_URL)
                    .header("Referer", RESERVE_PLUS_URL)
                    .header("X-CSRF-Token", csrf)
                    .post(body)
                    .build()

                return client.newCall(req).execute().use { resp ->
                    val respBody = SecurityValidators.readBoundedText(resp.body)
                    val isLogin = resp.request.url.encodedPath.contains("/login", ignoreCase = true) ||
                        isLoginPageHtml(respBody)
                    isLogin to resp.code
                }
            }

            val attemptTime = System.currentTimeMillis()
            val pageHtml = authenticatedGet(RESERVE_PLUS_URL, isAjax = false)
            var csrf = CabinetParsers.extractReserveUploadCsrf(pageHtml) ?: fetchFreshCsrfToken()
            var (isLogin, code) = sendUpload(csrf)

            if (isLogin || code == 400 || code == 403) {
                if (isLogin) reloginSafely(attemptTime)
                val freshPage = authenticatedGet(RESERVE_PLUS_URL, isAjax = false)
                csrf = CabinetParsers.extractReserveUploadCsrf(freshPage) ?: fetchFreshCsrfToken()
                val retry = sendUpload(csrf)
                isLogin = retry.first
                code = retry.second
            }

            if (isLogin) {
                throw InvalidCredentialsException("Сесія кабінету завершилась. Спробуйте ще раз")
            }
            if (code !in 200..299) {
                throw IOException("Не вдалося завантажити PDF (HTTP $code)")
            }
            val updatedHtml = authenticatedGet(RESERVE_PLUS_URL, isAjax = false)
            CabinetParsers.parseReservePlusHtml(updatedHtml)
        }

    suspend fun downloadFile(url: String, fileName: String, destDir: File): File =
        withContext(Dispatchers.IO) {
            ensureAuthenticatedCredentials()
            val trimmed = url.trim()
            val fullUrl = if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "$BASE_URL${if (trimmed.startsWith("/")) trimmed else "/$trimmed"}"
            }
            if (!SecurityValidators.isAllowedInternalUrl(fullUrl, HOST)) {
                throw SecurityException("Заборонено завантаження файлу зі стороннього джерела")
            }

            val attemptTime = System.currentTimeMillis()
            var result = executeDownload(fullUrl, fileName, destDir)
            if (result == null) {
                reloginSafely(attemptTime)
                result = executeDownload(fullUrl, fileName, destDir)
                    ?: throw IOException("Не вдалося завантажити файл")
            }
            result
        }

    suspend fun logoutLocal() = withContext(Dispatchers.IO) {
        runCatching {
            val req = baseRequestBuilder("$BASE_URL/site/logout").get().build()
            client.newCall(req).execute().close()
        }
        lastReloginMillis = 0L
        cookieJar.clear()
        credentialStore.clearAll()
    }

    private fun executeDownload(fullUrl: String, fileName: String, destDir: File): File? {
        val req = baseRequestBuilder(fullUrl)
            .header("Referer", BASE_URL)
            .get()
            .build()

        return client.newCall(req).execute().use { resp ->
            val finalPath = resp.request.url.encodedPath
            if (finalPath.contains("/login", ignoreCase = true)) {
                return@use null
            }
            if (!resp.isSuccessful) {
                throw IOException("Помилка завантаження файлу (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IOException("Порожня відповідь сервера")
            val contentLength = body.contentLength()
            if (contentLength > SecurityValidators.MAX_DOWNLOAD_BYTES) {
                throw IOException("Файл перевищує дозволений ліміт 25 МБ")
            }
            val contentType = resp.header("Content-Type").orEmpty()
            if (contentType.contains("text/html", ignoreCase = true)) {
                val snippet = SecurityValidators.readBoundedText(body)
                if (isLoginPageHtml(snippet)) return@use null
                throw IOException("Сервер повернув сторінку замість документа")
            }
            if (!destDir.exists()) destDir.mkdirs()
            val target = SecurityValidators.resolveSafeChildFile(destDir, fileName)
            var totalRead = 0L
            val buffer = ByteArray(8192)
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        totalRead += read
                        if (totalRead > SecurityValidators.MAX_DOWNLOAD_BYTES) {
                            output.close()
                            target.delete()
                            throw IOException("Файл перевищує дозволений ліміт 25 МБ")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            target
        }
    }

    private suspend fun authenticatedGet(url: String, isAjax: Boolean): String {
        ensureAuthenticatedCredentials()

        val attemptTime = System.currentTimeMillis()
        val first = executeGet(url, isAjax)
        if (!first.isLoginRedirect) return first.body

        reloginSafely(attemptTime)
        val second = executeGet(url, isAjax)
        if (second.isLoginRedirect) {
            throw InvalidCredentialsException("Не вдалося підтвердити сесію в кабінеті")
        }
        return second.body
    }

    private suspend fun authenticatedPostJson(url: String, jsonBody: String) {
        ensureAuthenticatedCredentials()

        fun sendOnce(csrfToken: String): Pair<Int, String> {
            val req = baseRequestBuilder(url)
                .header("Origin", BASE_URL)
                .header("Referer", SESSION_URL)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .header("X-CSRF-Token", csrfToken)
                .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            return client.newCall(req).execute().use { resp ->
                val text = SecurityValidators.readBoundedText(resp.body)
                val isLogin = resp.request.url.encodedPath.contains("/login", ignoreCase = true) || isLoginPageHtml(text)
                if (isLogin) 401 to text else resp.code to text
            }
        }

        val attemptTime = System.currentTimeMillis()
        var token = fetchFreshCsrfToken()
        var (code, respBody) = sendOnce(token)

        if (code == 401 || code == 403 || code == 400) {
            if (code == 401) reloginSafely(attemptTime)
            token = fetchFreshCsrfToken()
            val retry = sendOnce(token)
            code = retry.first
            respBody = retry.second
        }

        if (code !in 200..299) {
            throw IOException("Помилка збереження вибору (HTTP $code)")
        }

        val parsed = runCatching { json.parseToJsonElement(respBody).jsonObject }.getOrNull()
        val status = parsed?.get("status")?.jsonPrimitive?.content
        if (status != null && !status.equals("success", ignoreCase = true)) {
            val msg = parsed["message"]?.jsonPrimitive?.content
            throw IOException(msg ?: "Не вдалося виконати дію")
        }
    }

    private suspend fun fetchFreshCsrfToken(): String {
        val raw = executeGet(CSRF_TOKEN_URL, isAjax = true)
        if (!raw.isLoginRedirect) {
            val parsed = runCatching {
                json.parseToJsonElement(raw.body).jsonObject["token"]?.jsonPrimitive?.content
            }.getOrNull()
            if (!parsed.isNullOrBlank()) return parsed
        }
        val sessionPage = authenticatedGet(SESSION_URL, isAjax = false)
        return Jsoup.parse(sessionPage)
            .selectFirst("meta[name=csrf-token]")?.attr("content")
            ?.takeIf { it.isNotBlank() }
            ?: throw IOException("Не вдалося отримати CSRF-токен")
    }

    private fun ensureAuthenticatedCredentials() {
        if (credentialStore.isAuthMarkedInvalid()) {
            throw InvalidCredentialsException("Сесія недійсна. Потрібно увійти заново")
        }
        if (!credentialStore.hasCredentials()) {
            throw NotAuthenticatedException()
        }
    }

    /**
     * Захищений Mutex перелогін: якщо кілька корутин одночасно зловили 302 на /login,
     * вхід виконується лише 1 раз, а інші потоки одразу користуються свіжою сесією.
     */
    private suspend fun reloginSafely(failedAttemptTimestamp: Long) {
        reloginMutex.withLock {
            if (lastReloginMillis > failedAttemptTimestamp) {
                return
            }
            val creds = credentialStore.getCredentials() ?: throw NotAuthenticatedException()
            try {
                cookieJar.clearForHost(HOST)
                performLogin(creds.username, creds.password)
                lastReloginMillis = System.currentTimeMillis()
            } catch (e: InvalidCredentialsException) {
                credentialStore.markAuthInvalid(true)
                throw e
            }
        }
    }

    private fun fetchScheduleWithActiveSession(cachedProfile: StudentProfile?): ScheduleSnapshot {
        val page = executeGet(SCHEDULE_LIST_URL, isAjax = false)
        if (page.isLoginRedirect) {
            throw InvalidCredentialsException("Не вдалося підтвердити сесію в кабінеті")
        }
        val profile = fetchStudentProfileSafe() ?: cachedProfile
        return parser.parse(page.body, profile)
    }

    private fun performLogin(username: String, password: String) {
        val getReq = baseRequestBuilder(LOGIN_URL).get().build()
        val loginPageHtml = client.newCall(getReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Кабінет недоступний (HTTP ${resp.code})")
            }
            SecurityValidators.readBoundedText(resp.body)
        }

        val doc = Jsoup.parse(loginPageHtml, BASE_URL)
        val csrfToken = doc.selectFirst("input[name=_csrf-frontend]")?.attr("value")
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=csrf-token]")?.attr("content")
                ?.takeIf { it.isNotBlank() }
            ?: throw IOException("Не вдалося отримати токен безпеки зі сторінки входу")

        val formBody = FormBody.Builder()
            .add("_csrf-frontend", csrfToken)
            .add("StudentLoginForm[username]", username)
            .add("StudentLoginForm[password]", password)
            .add("login-button", "")
            .build()

        val postReq = baseRequestBuilder(LOGIN_URL)
            .header("Origin", BASE_URL)
            .header("Referer", LOGIN_URL)
            .post(formBody)
            .build()

        client.newCall(postReq).execute().use { resp ->
            val body = SecurityValidators.readBoundedText(resp.body)
            val finalPath = resp.request.url.encodedPath
            if (finalPath.contains("/login", ignoreCase = true) || isLoginPageHtml(body)) {
                val errorMsg = extractLoginError(body)
                    ?: "Невірний логін або пароль"
                throw InvalidCredentialsException(errorMsg)
            }
            if (!resp.isSuccessful) {
                throw IOException("Помилка входу (HTTP ${resp.code})")
            }
        }
    }

    private data class PageResult(
        val body: String,
        val isLoginRedirect: Boolean
    )

    private fun executeGet(url: String, isAjax: Boolean): PageResult {
        val builder = baseRequestBuilder(url).header("Referer", BASE_URL)
        if (isAjax) {
            builder.header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
        }
        val req = builder.get().build()

        return client.newCall(req).execute().use { resp ->
            val body = SecurityValidators.readBoundedText(resp.body)
            val finalPath = resp.request.url.encodedPath
            val redirectedToLogin = finalPath.contains("/login", ignoreCase = true) || isLoginPageHtml(body)
            if (!redirectedToLogin && !resp.isSuccessful) {
                throw IOException("Помилка завантаження даних (HTTP ${resp.code})")
            }
            PageResult(body = body, isLoginRedirect = redirectedToLogin)
        }
    }

    private fun fetchStudentProfileSafe(): StudentProfile? {
        return runCatching {
            val req = baseRequestBuilder(GET_STUDENT_URL)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .header("Referer", SCHEDULE_LIST_URL)
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = SecurityValidators.readBoundedText(resp.body)
                if (!raw.trimStart().startsWith("{")) return@runCatching null
                val root = json.parseToJsonElement(raw).jsonObject
                val data = root["data"]?.jsonObject ?: return@runCatching null

                val group = data["group"]?.jsonObject?.get("name")?.jsonPrimitive?.content
                    ?: data["group"]?.jsonPrimitive?.content
                    ?: data["groupName"]?.jsonPrimitive?.content
                    ?: ""

                val studentObj = data["student"]?.jsonObject
                val fullName = if (studentObj != null) {
                    listOfNotNull(
                        studentObj["surname"]?.jsonPrimitive?.content,
                        studentObj["name"]?.jsonPrimitive?.content,
                        studentObj["patronymic"]?.jsonPrimitive?.content,
                        studentObj["fullName"]?.jsonPrimitive?.content
                    ).distinct().joinToString(" ").trim()
                } else {
                    data["student"]?.jsonPrimitive?.content.orEmpty()
                }

                if (group.isBlank() && fullName.isBlank()) null
                else StudentProfile(fullName = fullName, groupName = group)
            }
        }.getOrNull()
    }

    private fun isLoginPageHtml(html: String): Boolean {
        return html.contains("id=\"login-form\"") ||
            html.contains("StudentLoginForm[username]")
    }

    private fun extractLoginError(html: String): String? {
        val doc = Jsoup.parse(html)
        val candidates = listOf(
            doc.selectFirst(".alert-danger")?.text(),
            doc.selectFirst(".invalid-feedback")?.text(),
            doc.selectFirst(".help-block-error")?.text()
        )
        return candidates.firstOrNull { !it.isNullOrBlank() }?.trim()
    }

    private fun baseRequestBuilder(url: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept-Language", "uk-UA,uk;q=0.9,en;q=0.5")
    }

    companion object {
        const val HOST = "cabinet.ztu.edu.ua"
        const val BASE_URL = "https://$HOST"
        const val LOGIN_URL = "$BASE_URL/login"
        const val CSRF_TOKEN_URL = "$BASE_URL/csrf-token/index"
        const val SCHEDULE_LIST_URL = "$BASE_URL/student/schedule/index?type=list"
        const val GET_STUDENT_URL = "$BASE_URL/student/student/get-student"
        const val SESSION_URL = "$BASE_URL/student/session"
        const val SESSION_GET_POINTS_URL = "$BASE_URL/student/session/get-points"
        const val SESSION_AGREE_URL = "$BASE_URL/student/session/agree-point"
        const val SESSION_REMOVE_AGREE_URL = "$BASE_URL/student/session/remove-agree-point"
        const val SESSION_SCHEDULE_URL = "$BASE_URL/student/session-schedule"
        const val FEE_URL = "$BASE_URL/student/fee"
        const val INDIVIDUAL_PLAN_URL = "$BASE_URL/student/individual-plan"
        const val CONTRACT_URL = "$BASE_URL/student/contract"
        const val RESERVE_PLUS_URL = "$BASE_URL/student/reserve-plus"
        const val RESERVE_PLUS_UPLOAD_URL = "$BASE_URL/student/reserve-plus/upload"
    }
}
