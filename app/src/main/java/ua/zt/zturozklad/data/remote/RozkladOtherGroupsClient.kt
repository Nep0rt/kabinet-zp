package ua.zt.zturozklad.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import ua.zt.zturozklad.data.security.SecureCredentialStore
import ua.zt.zturozklad.data.security.SecurityValidators
import java.io.IOException

@Serializable
enum class RozkladEntityKind {
    GROUP,
    TEACHER
}

@Serializable
data class RozkladEntityRef(
    val name: String,
    val url: String,
    val category: String,
    val kind: RozkladEntityKind
)

@Serializable
data class RozkladDirectoryCache(
    val items: List<RozkladEntityRef>,
    val syncedAtMillis: Long
)

@Serializable
data class RozkladPairItem(
    val startTime: String,
    val endTime: String,
    val subject: String,
    val activityType: String,
    val teacherOrGroups: String,
    val room: String,
    val subgroup: Int? = null
)

@Serializable
data class RozkladDayColumn(
    val dayName: String,
    val shortName: String,
    val pairs: List<RozkladPairItem>,
    val isToday: Boolean = false
)

@Serializable
data class RozkladWeekTable(
    val title: String,
    val days: List<RozkladDayColumn>,
    val isActive: Boolean = false
)

@Serializable
data class OtherEntitySchedule(
    val entityName: String,
    val kind: RozkladEntityKind,
    val weeks: List<RozkladWeekTable>,
    val syncedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Автономний клієнт для https://rozklad.ztu.edu.ua — використовується ТІЛЬКИ на вкладці «Групи»
 * для перегляду розкладу інших груп та викладачів, не змішується з основним кешем кабінету.
 */
class RozkladOtherGroupsClient(
    private val credentialStore: SecureCredentialStore,
    private val cookieJar: CabinetCookieJar,
    private val client: OkHttpClient
) {
    private val loginMutex = Mutex()
    @Volatile
    private var lastLoginMillis: Long = 0L

    fun resetSessionState() {
        lastLoginMillis = 0L
    }

    suspend fun fetchGroupsList(): RozkladDirectoryCache = withContext(Dispatchers.IO) {
        val html = authenticatedGet(GROUP_LIST_URL)
        RozkladDirectoryCache(
            items = RozkladHtmlParser.parseDirectoryList(html, RozkladEntityKind.GROUP),
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    suspend fun fetchStaffList(): RozkladDirectoryCache = withContext(Dispatchers.IO) {
        val html = authenticatedGet(STAFF_LIST_URL)
        RozkladDirectoryCache(
            items = RozkladHtmlParser.parseDirectoryList(html, RozkladEntityKind.TEACHER),
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    suspend fun fetchEntitySchedule(entity: RozkladEntityRef): OtherEntitySchedule = withContext(Dispatchers.IO) {
        if (!SecurityValidators.isAllowedInternalUrl(entity.url, HOST)) {
            throw SecurityException("Недозволене посилання розкладу")
        }
        val html = authenticatedGet(entity.url)
        RozkladHtmlParser.parseEntitySchedule(entity.name, entity.kind, html)
    }

    private suspend fun authenticatedGet(url: String): String {
        val creds = credentialStore.getCredentials()
            ?: throw NotAuthenticatedException("Потрібен вхід у кабінет")

        val attemptTime = System.currentTimeMillis()
        val first = executeGet(url)
        if (!first.isLoginPage) return first.html

        loginMutex.withLock {
            if (lastLoginMillis <= attemptTime) {
                cookieJar.clearForHost(HOST)
                performLogin(creds.username, creds.password)
                lastLoginMillis = System.currentTimeMillis()
            }
        }
        val second = executeGet(url)
        if (second.isLoginPage) {
            throw InvalidCredentialsException("Не вдалося увійти на rozklad.ztu.edu.ua")
        }
        return second.html
    }

    private fun performLogin(username: String, password: String) {
        client.newCall(baseRequest(LOGIN_URL).get().build()).execute().close()

        val form = FormBody.Builder()
            .add("login", username)
            .add("password", password)
            .build()

        val post = baseRequest(LOGIN_URL)
            .header("Origin", BASE_URL)
            .header("Referer", LOGIN_URL)
            .post(form)
            .build()

        client.newCall(post).execute().use { resp ->
            val body = SecurityValidators.readBoundedText(resp.body)
            val finalPath = resp.request.url.encodedPath
            if (finalPath.contains("/users/login", ignoreCase = true) || isLoginHtml(body)) {
                throw InvalidCredentialsException("Логін або пароль не підійшли для rozklad.ztu.edu.ua")
            }
            if (!resp.isSuccessful) {
                throw IOException("Помилка входу на rozklad.ztu.edu.ua (HTTP ${resp.code})")
            }
        }
    }

    private data class GetResult(val html: String, val isLoginPage: Boolean)

    private fun executeGet(url: String): GetResult {
        val req = baseRequest(url).get().build()
        return client.newCall(req).execute().use { resp ->
            val body = SecurityValidators.readBoundedText(resp.body)
            val path = resp.request.url.encodedPath
            val isLogin = path.contains("/users/login", ignoreCase = true) || isLoginHtml(body)
            if (!isLogin && !resp.isSuccessful) {
                throw IOException("Помилка завантаження rozklad.ztu.edu.ua (HTTP ${resp.code})")
            }
            GetResult(body, isLogin)
        }
    }

    private fun isLoginHtml(html: String): Boolean {
        return html.contains("name=\"login\"") && html.contains("name=\"password\"") &&
            html.contains("form-signin")
    }

    private fun baseRequest(url: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept-Language", "uk-UA,uk;q=0.9")
    }

    companion object {
        const val HOST = "rozklad.ztu.edu.ua"
        const val BASE_URL = "https://$HOST"
        const val LOGIN_URL = "$BASE_URL/schedule/users/login"
        const val GROUP_LIST_URL = "$BASE_URL/schedule/group/list"
        const val STAFF_LIST_URL = "$BASE_URL/schedule/staff/list"
    }
}

object RozkladHtmlParser {

    private val timeRegex = Regex("""(\d{1,2}:\d{2})""")
    private val defaultPairTimes = mapOf(
        1 to ("08:30" to "09:50"),
        2 to ("10:00" to "11:20"),
        3 to ("11:40" to "13:00"),
        4 to ("13:30" to "14:50"),
        5 to ("15:00" to "16:20"),
        6 to ("16:30" to "17:50"),
        7 to ("18:00" to "19:20")
    )

    fun parseDirectoryList(html: String, kind: RozkladEntityKind): List<RozkladEntityRef> {
        val doc = Jsoup.parse(html, RozkladOtherGroupsClient.BASE_URL)
        val result = mutableListOf<RozkladEntityRef>()
        val seenUrls = mutableSetOf<String>()

        if (kind == RozkladEntityKind.GROUP) {
            // 1. Актуальний формат rozklad.ztu.edu.ua (2026):
            // div.accordion-item[data-dir-group] -> .gl-fac-name + .gl-groups > a[href*="/schedule/group?id="]
            // Ігноруємо [data-dir-extra] ("Розклад сесії" -> зовнішні Google Sheets)
            doc.select(".accordion-item[data-dir-group], .accordion-item:not([data-dir-extra])").forEach { item ->
                if (item.hasAttr("data-dir-extra")) return@forEach
                val faculty = item.selectFirst(".gl-fac-name, .accordion-button")?.text()?.trim().orEmpty()
                    .ifBlank { "Групи" }
                item.select(".gl-groups a[href*=/schedule/group], .groups-list a[href*=/schedule/group]").forEach { a ->
                    val name = a.text().trim()
                    val url = a.absUrl("href").trim()
                    if (isValidEntityUrl(url, kind) && name.isNotBlank() && seenUrls.add(url)) {
                        result.add(RozkladEntityRef(name = name, url = url, category = faculty, kind = kind))
                    }
                }
            }

            // 2. Запасний пошук прямих посилань на групи
            if (result.isEmpty()) {
                doc.select("a[href*=/schedule/group?id=], a[href*=/schedule/group/]").forEach { a ->
                    val name = a.text().trim()
                    val url = a.absUrl("href").trim()
                    if (isValidEntityUrl(url, kind) && name.isNotBlank() && seenUrls.add(url)) {
                        val parentHeading = a.parents()
                            .firstOrNull { it.selectFirst(".gl-fac-name, .accordion-button, h3, h4, h5, .card-header") != null }
                            ?.selectFirst(".gl-fac-name, .accordion-button, h3, h4, h5, .card-header")
                            ?.text()?.trim()
                            ?.takeIf { it.isNotBlank() }
                            ?: "Групи"
                        result.add(RozkladEntityRef(name = name, url = url, category = parentHeading, kind = kind))
                    }
                }
            }
        } else {
            // 1. Актуальний формат rozklad.ztu.edu.ua (2026) для викладачів:
            // section.dir-section -> h2.dir-section-title (літера) + .dir-names > a[href*="/schedule/staff?id="]
            doc.select("section.dir-section").forEach { section ->
                val letter = section.selectFirst(".dir-section-title, h2, h3")?.text()?.trim().orEmpty()
                    .ifBlank { "Викладачі" }
                section.select(".dir-names a[href*=/schedule/staff], a[href*=/schedule/staff?id=]").forEach { a ->
                    val name = a.text().trim()
                    val url = a.absUrl("href").trim()
                    if (isValidEntityUrl(url, kind) && name.isNotBlank() && seenUrls.add(url)) {
                        result.add(RozkladEntityRef(name = name, url = url, category = letter, kind = kind))
                    }
                }
            }

            // 2. Запасний пошук (старий акордеон або прямі посилання)
            if (result.isEmpty()) {
                doc.select("a[href*=/schedule/staff?id=], a[href*=/schedule/staff/]").forEach { a ->
                    val name = a.text().trim()
                    val url = a.absUrl("href").trim()
                    if (isValidEntityUrl(url, kind) && name.isNotBlank() && seenUrls.add(url)) {
                        val parentHeading = a.parents()
                            .firstOrNull { it.selectFirst(".dir-section-title, .accordion-button, h2, h3, h4, .card-header") != null }
                            ?.selectFirst(".dir-section-title, .accordion-button, h2, h3, h4, .card-header")
                            ?.text()?.trim()
                            ?.takeIf { it.isNotBlank() }
                            ?: name.firstOrNull()?.uppercaseChar()?.toString()
                            ?: "Викладачі"
                        result.add(RozkladEntityRef(name = name, url = url, category = parentHeading, kind = kind))
                    }
                }
            }
        }

        return result
    }

    private fun isValidEntityUrl(url: String, kind: RozkladEntityKind): Boolean {
        if (!SecurityValidators.isAllowedInternalUrl(url, RozkladOtherGroupsClient.HOST)) return false
        if (url.endsWith("/list") || url.contains("/list?")) return false
        return if (kind == RozkladEntityKind.GROUP) {
            url.contains("/schedule/group?id=") ||
                (url.contains("/schedule/group/") && !url.endsWith("/schedule/group/"))
        } else {
            url.contains("/schedule/staff?id=") ||
                (url.contains("/schedule/staff/") && !url.endsWith("/schedule/staff/"))
        }
    }

    fun parseEntitySchedule(
        entityName: String,
        kind: RozkladEntityKind,
        html: String
    ): OtherEntitySchedule {
        val doc = Jsoup.parse(html, RozkladOtherGroupsClient.BASE_URL)

        // 1. Актуальний формат rozklad.ztu.edu.ua (2026): section.sch-week > details.sch-fold > table.sch-table
        val schWeeks = doc.select("section.sch-week")
        val weeks = if (schWeeks.isNotEmpty()) {
            schWeeks.mapIndexedNotNull { idx, section ->
                val details = section.selectFirst("details.sch-fold")
                val isActive = details?.hasAttr("open") == true
                val title = section.selectFirst("h2.sch-week-title, summary")?.text()?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "Тиждень ${idx + 1}"
                val table = section.selectFirst("table.sch-table") ?: section.selectFirst("table")
                    ?: return@mapIndexedNotNull null
                parseModernWeekTable(title = title, table = table, kind = kind, isActive = isActive)
            }
        } else {
            // 2. Fallback на старий формат table.schedule
            val tables = doc.select("table.schedule").ifEmpty { doc.select("table") }
            tables.mapIndexedNotNull { tableIdx, table ->
                val heading = findPrecedingHeading(table) ?: "Тиждень ${tableIdx + 1}"
                parseLegacyWeekTable(heading, table)
            }
        }

        return OtherEntitySchedule(
            entityName = entityName,
            kind = kind,
            weeks = weeks,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    private fun parseModernWeekTable(
        title: String,
        table: Element,
        kind: RozkladEntityKind,
        isActive: Boolean
    ): RozkladWeekTable? {
        val dayHeaderCells = table.select("thead tr th.sch-day-name")
            .ifEmpty { table.select("thead tr").lastOrNull()?.select("th")?.drop(1).orEmpty() }
        if (dayHeaderCells.isEmpty()) return null

        val dayMeta = dayHeaderCells.map { th ->
            val isToday = th.hasClass("is-today")
            val dateText = th.selectFirst(".sch-date")?.text()?.trim().orEmpty()
            val cleanClone = th.clone().apply {
                select(".sch-date, .sch-day-flag, .sch-day-today, .message").remove()
            }
            val pureDayName = cleanClone.text().trim().replace('`', '\'')
            val displayName = if (dateText.isNotBlank()) "$pureDayName · $dateText" else pureDayName
            Triple(displayName, shortDay(pureDayName), isToday)
        }

        val dayBuckets = dayMeta.map { mutableListOf<RozkladPairItem>() }
        val bodyRows = table.select("tbody tr").ifEmpty { table.select("tr").drop(1) }

        bodyRows.forEachIndexed { rowIdx, tr ->
            val hourCell = tr.selectFirst("th.sch-hour") ?: tr.selectFirst("th")
            val (startTime, endTime) = extractModernTimes(hourCell, rowIdx + 1)

            val tds = tr.select("td.sch-cell").ifEmpty { tr.select("td") }
            tds.forEachIndexed { colIdx, td ->
                if (colIdx !in dayBuckets.indices) return@forEachIndexed
                val pairNodes = td.select(".sch-pair:not(.is-placeholder)")
                pairNodes.forEach { pairEl ->
                    extractModernPair(pairEl, startTime, endTime, kind)?.let { dayBuckets[colIdx].add(it) }
                }
            }
        }

        val days = dayMeta.mapIndexed { idx, (displayName, shortName, isToday) ->
            RozkladDayColumn(
                dayName = displayName,
                shortName = shortName,
                pairs = dayBuckets[idx],
                isToday = isToday
            )
        }

        return RozkladWeekTable(title = title, days = days, isActive = isActive)
    }

    private fun extractModernPair(
        el: Element,
        startTime: String,
        endTime: String,
        kind: RozkladEntityKind
    ): RozkladPairItem? {
        val subjectEl = el.selectFirst(".sch-subject")
        val subgroupText = subjectEl?.selectFirst(".sch-subgroup")?.text()?.trim().orEmpty()
        val subject = subjectEl?.clone()?.apply { select(".sch-subgroup").remove() }?.text()?.trim().orEmpty()
        if (subject.isBlank()) return null

        val activity = el.selectFirst(".sch-kind")?.text()?.trim().orEmpty()

        val roomEl = el.selectFirst(".sch-room")
        val roomMain = roomEl?.selectFirst("a")?.text()?.trim().orEmpty()
            .ifBlank {
                roomEl?.clone()?.apply { select(".sch-eq, .sch-room-sep, .sch-shelter").remove() }
                    ?.text()?.trim().orEmpty()
            }
        val shelter = roomEl?.selectFirst(".sch-shelter")?.text()?.trim().orEmpty()
        val room = when {
            roomMain.isNotBlank() && shelter.isNotBlank() -> "$roomMain / $shelter"
            roomMain.isNotBlank() -> roomMain
            shelter.isNotBlank() -> shelter
            else -> ""
        }

        val teachers = el.select(".sch-teachers a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
            .ifBlank { el.selectFirst(".sch-teachers")?.text()?.trim().orEmpty() }

        val flowGroups = el.select(".sch-flow a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")

        // Для групи головна інформація — викладач; для викладача — список груп (включаючи [1]/[2] підгрупи)
        val teacherOrGroups = if (kind == RozkladEntityKind.TEACHER) {
            flowGroups.ifBlank { teachers }
        } else {
            teachers.ifBlank { flowGroups }
        }

        val subgroup = when {
            subgroupText.contains("1") -> 1
            subgroupText.contains("2") -> 2
            kind == RozkladEntityKind.GROUP && el.attr("style").contains("order: 1") -> 1
            kind == RozkladEntityKind.GROUP && el.attr("style").contains("order: 2") -> 2
            else -> null
        }

        return RozkladPairItem(
            startTime = startTime,
            endTime = endTime,
            subject = subject,
            activityType = activity,
            teacherOrGroups = teacherOrGroups,
            room = room,
            subgroup = subgroup
        )
    }

    private fun extractModernTimes(hourCell: Element?, fallbackPairNum: Int): Pair<String, String> {
        val timeText = hourCell?.selectFirst(".sch-hour-time")?.text()?.trim().orEmpty()
            .ifBlank { hourCell?.text().orEmpty() }
        val matches = timeRegex.findAll(timeText).map { it.groupValues[1] }.toList()
        if (matches.size >= 2) return matches[0] to matches[1]
        if (matches.size == 1) return matches[0] to ""

        val num = hourCell?.selectFirst(".sch-hour-num, .name")?.text()?.trim()?.toIntOrNull()
            ?: fallbackPairNum
        return defaultPairTimes[num] ?: ("$num пара" to "")
    }

    private fun parseLegacyWeekTable(title: String, table: Element): RozkladWeekTable? {
        val headerCells = table.select("thead tr").lastOrNull()?.select("th")
            ?: table.select("tr").firstOrNull()?.select("th")
            ?: return null

        val dayHeaders = headerCells.drop(1).map { th ->
            val clone = th.clone().apply { select(".message").remove() }
            clone.text().trim().replace('`', '\'')
        }.filter { it.isNotBlank() }

        if (dayHeaders.isEmpty()) return null

        val dayBuckets = dayHeaders.map { mutableListOf<RozkladPairItem>() }
        val bodyRows = table.select("tbody tr").ifEmpty { table.select("tr").drop(1) }

        bodyRows.forEachIndexed { rowIdx, tr ->
            val hourCell = tr.selectFirst("th.hour-name") ?: tr.selectFirst("th")
            val (startTime, endTime) = extractTimes(hourCell, rowIdx + 1)

            val tds = tr.select("td")
            tds.forEachIndexed { colIdx, td ->
                if (colIdx !in dayBuckets.indices) return@forEachIndexed
                val cellPairs = parseCellPairs(td, startTime, endTime)
                dayBuckets[colIdx].addAll(cellPairs)
            }
        }

        val days = dayHeaders.mapIndexed { idx, name ->
            RozkladDayColumn(
                dayName = name,
                shortName = shortDay(name),
                pairs = dayBuckets[idx]
            )
        }

        return RozkladWeekTable(title = title, days = days)
    }

    private fun parseCellPairs(td: Element, startTime: String, endTime: String): List<RozkladPairItem> {
        if (td.text().isBlank()) return emptyList()

        val horizontalContainer = td.selectFirst(".pairs.horizontal, .horizontal")
        if (horizontalContainer != null) {
            val cols = horizontalContainer.children()
            val out = mutableListOf<RozkladPairItem>()
            cols.forEachIndexed { subIdx, subEl ->
                val pairNodes = subEl.select(".pair").ifEmpty { listOf(subEl) }
                pairNodes.forEach { p ->
                    extractPair(p, startTime, endTime, forcedSubgroup = subIdx + 1)?.let { out.add(it) }
                }
            }
            if (out.isNotEmpty()) return out
        }

        val pairNodes = td.select(".pair")
        if (pairNodes.isNotEmpty()) {
            return pairNodes.mapNotNull { extractPair(it, startTime, endTime, forcedSubgroup = null) }
        }

        val raw = td.text().trim()
        if (raw.isBlank()) return emptyList()
        return listOf(
            RozkladPairItem(
                startTime = startTime,
                endTime = endTime,
                subject = raw,
                activityType = "",
                teacherOrGroups = "",
                room = ""
            )
        )
    }

    private fun extractPair(
        el: Element,
        startTime: String,
        endTime: String,
        forcedSubgroup: Int?
    ): RozkladPairItem? {
        val subject = el.selectFirst(".subject")?.text()?.trim().orEmpty()
        val activity = el.selectFirst(".activity-tag")?.text()?.trim().orEmpty()
        // У розкладі групи тут .teacher, у розкладі викладача — .group / .groups або посилання на групи
        val teacher = el.selectFirst(".teacher")?.text()?.trim().orEmpty()
        val groups = el.selectFirst(".group, .groups")?.text()?.trim().orEmpty()
            .ifBlank {
                el.select("a[href*=/schedule/group/]").map { it.text().trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(", ")
            }
        val teacherOrGroups = listOf(teacher, groups).filter { it.isNotBlank() }.distinct().joinToString(" · ")
        val room = el.selectFirst(".room")?.text()?.trim().orEmpty()

        val resolvedSubject = subject.ifBlank {
            if (activity.isBlank() && teacherOrGroups.isBlank() && room.isBlank()) el.text().trim() else ""
        }
        if (resolvedSubject.isBlank()) return null

        val subgroup = forcedSubgroup ?: when {
            el.text().contains("[1]") || el.text().contains("1 підгр", ignoreCase = true) -> 1
            el.text().contains("[2]") || el.text().contains("2 підгр", ignoreCase = true) -> 2
            else -> null
        }

        return RozkladPairItem(
            startTime = startTime,
            endTime = endTime,
            subject = resolvedSubject,
            activityType = activity,
            teacherOrGroups = teacherOrGroups,
            room = room,
            subgroup = subgroup
        )
    }

    private fun extractTimes(hourCell: Element?, fallbackPairNum: Int): Pair<String, String> {
        val text = hourCell?.text().orEmpty()
        val matches = timeRegex.findAll(text).map { it.groupValues[1] }.toList()
        if (matches.size >= 2) return matches[0] to matches[1]
        if (matches.size == 1) return matches[0] to ""

        val num = hourCell?.selectFirst(".name")?.text()?.trim()?.toIntOrNull() ?: fallbackPairNum
        return defaultPairTimes[num] ?: ("$num пара" to "")
    }

    private fun findPrecedingHeading(table: Element): String? {
        var prev = table.previousElementSibling()
        var steps = 0
        while (prev != null && steps < 4) {
            val tag = prev.tagName().lowercase()
            if (tag in setOf("h1", "h2", "h3", "h4", "h5")) {
                val txt = prev.text().trim()
                if (txt.isNotBlank()) return txt
            }
            prev = prev.previousElementSibling()
            steps++
        }
        return null
    }

    private fun shortDay(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.startsWith("понед") -> "Пн"
            lower.startsWith("вівтор") -> "Вт"
            lower.startsWith("серед") -> "Ср"
            lower.startsWith("четвер") -> "Чт"
            lower.startsWith("п'ятн") || lower.startsWith("пятн") -> "Пт"
            lower.startsWith("субот") -> "Сб"
            lower.startsWith("неділ") -> "Нд"
            else -> name.take(2)
        }
    }
}
