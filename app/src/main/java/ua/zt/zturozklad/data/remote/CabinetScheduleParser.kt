package ua.zt.zturozklad.data.remote

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import ua.zt.zturozklad.data.security.SecurityValidators
import ua.zt.zturozklad.domain.model.LessonItem
import ua.zt.zturozklad.domain.model.LessonLink
import ua.zt.zturozklad.domain.model.LessonType
import ua.zt.zturozklad.domain.model.ScheduleDay
import ua.zt.zturozklad.domain.model.ScheduleSnapshot
import ua.zt.zturozklad.domain.model.ScheduleWeek
import ua.zt.zturozklad.domain.model.StudentProfile
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Парсер HTML-сторінки https://cabinet.ztu.edu.ua/student/schedule/index?type=list.
 * Використовує якірний розрахунок дат від активного тижня семестру (.active),
 * завдяки чому коректно переходить через Новий рік, 2-й семестр і будь-який наступний навчальний рік.
 */
class CabinetScheduleParser(
    private val clockNow: () -> LocalDate = { LocalDate.now() }
) {
    private val timeRegex = Regex("""(\d{1,2}:\d{2})""")
    private val subgroupNumberRegex = Regex("""(\d+)""")
    private val subgroupBracketRegex = Regex("""\[(\d+)\]""")
    private val dateRegex = Regex("""(\d{1,2})\.(\d{1,2})(?:\.(\d{2,4}))?""")

    private data class RawDay(
        val dayName: String,
        val shortDayName: String,
        val dateText: String,
        val dayOfMonth: Int?,
        val month: Int?,
        val explicitYear: Int?,
        val pairElements: List<Element>
    )

    private data class RawWeek(
        val paneId: String,
        val weekName: String,
        val weekLabel: String,
        val sequenceLabel: String,
        val isActiveFromServer: Boolean,
        val shelterNote: String?,
        val days: List<RawDay>
    )

    fun parse(html: String, apiProfile: StudentProfile? = null): ScheduleSnapshot {
        val doc = Jsoup.parse(html, CabinetAuthClient.BASE_URL)
        val weekPanes = doc.select("div.schedule-week-pane")
        if (weekPanes.isEmpty()) {
            throw ScheduleParseException("На сторінці не знайдено блоків розкладу")
        }

        val rawWeeks = weekPanes.mapIndexed { index, pane -> extractRawWeek(pane, index) }
        val resolvedDatesByWeek = resolveAllWeekDates(rawWeeks, clockNow())

        val parsedWeeks = rawWeeks.mapIndexed { wIdx, rawWeek ->
            val dates = resolvedDatesByWeek[wIdx]
            val days = rawWeek.days.mapIndexed { dIdx, rawDay ->
                val isoDate = dates.getOrNull(dIdx)?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: ""
                val dayKey = isoDate.ifBlank { "${rawWeek.paneId}_${rawDay.dayName}" }
                val lessons = rawDay.pairElements.mapIndexedNotNull { lessonIdx, pairEl ->
                    parseLesson(pairEl, dayKey, lessonIdx)
                }
                ScheduleDay(
                    dayName = rawDay.dayName,
                    shortDayName = rawDay.shortDayName,
                    dateLabel = rawDay.dateText,
                    isoDate = isoDate,
                    lessons = lessons
                )
            }

            ScheduleWeek(
                paneId = rawWeek.paneId,
                weekName = rawWeek.weekName,
                weekLabel = rawWeek.weekLabel,
                sequenceLabel = rawWeek.sequenceLabel,
                isActiveFromServer = rawWeek.isActiveFromServer,
                shelterNote = rawWeek.shelterNote,
                days = days
            )
        }

        val domGroup = doc.selectFirst("#educationSelectButton .group-name")?.text()?.trim().orEmpty()
        val fallbackGroup = inferGroupFromWeeks(parsedWeeks)
        val resolvedGroup = apiProfile?.groupName?.takeIf { it.isNotBlank() }
            ?: domGroup.takeIf { it.isNotBlank() }
            ?: fallbackGroup

        val domStudentName = doc.selectFirst("aside .student-name, .sidebar-user-name, .user-panel .info")
            ?.text()?.trim().orEmpty()
        val resolvedName = apiProfile?.fullName?.takeIf { it.isNotBlank() } ?: domStudentName

        return ScheduleSnapshot(
            profile = StudentProfile(
                fullName = resolvedName,
                groupName = resolvedGroup
            ),
            weeks = parsedWeeks,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    private fun extractRawWeek(pane: Element, index: Int): RawWeek {
        val paneId = pane.id().ifBlank { "week-pane-$index" }
        val weekName = pane.attr("data-week-name").trim()
        val weekLabel = pane.attr("data-week-label").trim().ifBlank { weekName.ifBlank { "Тиждень ${index + 1}" } }
        val sequenceLabel = pane.attr("data-sequence-label").trim()
        val isActive = pane.hasClass("active")
        val shelterNote = pane.selectFirst(".schedule-shelter-note")?.text()?.trim()?.takeIf { it.isNotBlank() }

        val days = pane.select("div.schedule-day-content").map { dayEl ->
            val rawDayName = dayEl.attr("data-day-name").ifBlank {
                dayEl.selectFirst(".schedule-list-content-header h4")?.text().orEmpty()
            }
            val dayName = normalizeDayName(rawDayName)
            val dateText = dayEl.selectFirst(".schedule-list-content-header span")?.text()?.trim().orEmpty()
            val match = dateRegex.find(dateText)
            val dayNum = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            val monthNum = match?.groupValues?.getOrNull(2)?.toIntOrNull()
            val yearNum = match?.groupValues?.getOrNull(3)?.toIntOrNull()?.let { y ->
                if (y < 100) 2000 + y else y
            }

            RawDay(
                dayName = dayName,
                shortDayName = shortDayName(dayName),
                dateText = dateText,
                dayOfMonth = dayNum,
                month = monthNum,
                explicitYear = yearNum,
                pairElements = dayEl.select(".schedule-list-content-pair")
            )
        }

        return RawWeek(
            paneId = paneId,
            weekName = weekName,
            weekLabel = weekLabel,
            sequenceLabel = sequenceLabel,
            isActiveFromServer = isActive,
            shelterNote = shelterNote,
            days = days
        )
    }

    /**
     * Визначає точні LocalDate для всіх тижнів семестру, відштовхуючись від активного тижня (.active)
     * вперед (монотонно зростають) і назад (монотонно спадають).
     */
    private fun resolveAllWeekDates(
        rawWeeks: List<RawWeek>,
        referenceDate: LocalDate
    ): List<List<LocalDate?>> {
        val result = Array<List<LocalDate?>>(rawWeeks.size) { emptyList() }
        if (rawWeeks.isEmpty()) return emptyList()

        val anchorIdx = rawWeeks.indexOfFirst { it.isActiveFromServer }
            .takeIf { it >= 0 }
            ?: (rawWeeks.size - 1)

        // 1. Якірний тиждень — прив'язуємо до найближчого року відносно referenceDate
        result[anchorIdx] = resolveWeekForward(rawWeeks[anchorIdx], previousDate = null, referenceDate = referenceDate)

        // 2. Тижні ПІСЛЯ якірного — дати монотонно зростають
        var lastKnownForward = result[anchorIdx].filterNotNull().lastOrNull()
        for (i in (anchorIdx + 1) until rawWeeks.size) {
            val resolved = resolveWeekForward(rawWeeks[i], previousDate = lastKnownForward, referenceDate = referenceDate)
            result[i] = resolved
            resolved.filterNotNull().lastOrNull()?.let { lastKnownForward = it }
        }

        // 3. Тижні ДО якірного — дати монотонно спадають від першої дати наступного тижня
        var earliestKnownBackward = result[anchorIdx].filterNotNull().firstOrNull()
        for (i in (anchorIdx - 1) downTo 0) {
            val resolved = resolveWeekBackward(rawWeeks[i], nextWeekFirstDate = earliestKnownBackward, referenceDate = referenceDate)
            result[i] = resolved
            resolved.filterNotNull().firstOrNull()?.let { earliestKnownBackward = it }
        }

        return result.toList()
    }

    private fun resolveWeekForward(
        week: RawWeek,
        previousDate: LocalDate?,
        referenceDate: LocalDate
    ): List<LocalDate?> {
        var cursor = previousDate
        return week.days.map { d ->
            val resolved = resolveSingleDayForward(d, cursor, referenceDate)
            if (resolved != null) cursor = resolved
            resolved
        }
    }

    private fun resolveWeekBackward(
        week: RawWeek,
        nextWeekFirstDate: LocalDate?,
        referenceDate: LocalDate
    ): List<LocalDate?> {
        var ceiling = nextWeekFirstDate
        val reversed = week.days.asReversed().map { d ->
            val resolved = resolveSingleDayBackward(d, ceiling, referenceDate)
            if (resolved != null) ceiling = resolved
            resolved
        }
        return reversed.asReversed()
    }

    private fun resolveSingleDayForward(
        day: RawDay,
        previousDate: LocalDate?,
        referenceDate: LocalDate
    ): LocalDate? {
        val d = day.dayOfMonth ?: return null
        val m = day.month ?: return null
        if (day.explicitYear != null) return safeDate(day.explicitYear, m, d)

        if (previousDate != null) {
            val sameYear = safeDate(previousDate.year, m, d)
            if (sameYear != null && !sameYear.isBefore(previousDate)) return sameYear
            return safeDate(previousDate.year + 1, m, d)
        }

        return closestDateTo(m, d, referenceDate)
    }

    private fun resolveSingleDayBackward(
        day: RawDay,
        ceilingDate: LocalDate?,
        referenceDate: LocalDate
    ): LocalDate? {
        val d = day.dayOfMonth ?: return null
        val m = day.month ?: return null
        if (day.explicitYear != null) return safeDate(day.explicitYear, m, d)

        if (ceilingDate != null) {
            val sameYear = safeDate(ceilingDate.year, m, d)
            if (sameYear != null && !sameYear.isAfter(ceilingDate)) return sameYear
            return safeDate(ceilingDate.year - 1, m, d)
        }

        return closestDateTo(m, d, referenceDate)
    }

    private fun closestDateTo(month: Int, day: Int, referenceDate: LocalDate): LocalDate? {
        val candidates = listOf(referenceDate.year - 1, referenceDate.year, referenceDate.year + 1)
            .mapNotNull { year -> safeDate(year, month, day) }
        return candidates.minByOrNull { abs(it.toEpochDay() - referenceDate.toEpochDay()) }
    }

    private fun safeDate(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()

    private fun parseLesson(pairEl: Element, dayKey: String, idx: Int): LessonItem? {
        val descEl = pairEl.selectFirst(".pair-description") ?: return null
        val title = descEl.selectFirst("h5.pair-description-title")?.text()?.trim().orEmpty()
        if (title.isBlank()) return null

        val startRaw = pairEl.selectFirst(".schedule-list-content-beginning-time")?.text().orEmpty()
        val endRaw = pairEl.selectFirst(".schedule-list-content-end-time")?.text().orEmpty()
        val startTime = timeRegex.find(startRaw)?.groupValues?.get(1) ?: startRaw.trim()
        val endTime = timeRegex.find(endRaw)?.groupValues?.get(1) ?: endRaw.trim()

        val rawType = pairEl.selectFirst(".schedule-list-content-left .badge")?.text()?.trim().orEmpty()
        val lessonType = LessonType.fromRaw(rawType)

        val subgroupBadgeText = descEl.selectFirst("span.bg-mandarine")?.text()?.trim().orEmpty()
        var subgroup = subgroupNumberRegex.find(subgroupBadgeText)?.groupValues?.get(1)?.toIntOrNull()

        var groups = ""
        var teacher = ""
        var location = ""
        var shelterSector: String? = null

        for (detailRow in descEl.select(".pair-description-details > div")) {
            when {
                detailRow.selectFirst("i.fa-hashtag") != null -> {
                    groups = detailRow.selectFirst("span")?.text()?.trim() ?: detailRow.text().trim()
                }
                detailRow.selectFirst("i.fa-person") != null -> {
                    teacher = detailRow.selectFirst("span")?.text()?.trim() ?: detailRow.text().trim()
                }
                detailRow.selectFirst("i.fa-building") != null -> {
                    val containerSpan = detailRow.selectFirst("span") ?: detailRow
                    val shelterEl = containerSpan.selectFirst("span.schedule-shelter")
                    if (shelterEl != null) {
                        val rawShelter = shelterEl.text().replace("/", "").trim()
                        shelterSector = rawShelter.takeIf { it.isNotBlank() }
                        val clone = containerSpan.clone()
                        clone.select("span.schedule-shelter").remove()
                        location = clone.text().trim()
                    } else {
                        val fullLoc = containerSpan.text().trim()
                        if (fullLoc.contains("/")) {
                            val parts = fullLoc.split("/", limit = 2)
                            location = parts[0].trim()
                            shelterSector = parts.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
                        } else {
                            location = fullLoc
                        }
                    }
                }
            }
        }

        if (subgroup == null && groups.isNotBlank()) {
            subgroup = subgroupBracketRegex.find(groups)?.groupValues?.get(1)?.toIntOrNull()
        }

        val isRemote = location.contains("дистанційно", ignoreCase = true) ||
            location.contains("онлайн", ignoreCase = true)

        val noteEl = descEl.selectFirst(".pair-description-note")
        val teacherNote = noteEl?.selectFirst("span")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: noteEl?.text()?.trim()?.takeIf { it.isNotBlank() }

        val links = descEl.select(".pair-description-links a.pair-description-btn")
            .mapNotNull { anchor ->
                val href = anchor.absUrl("href").ifBlank { anchor.attr("href").trim() }
                if (!SecurityValidators.isSafeExternalWebUrl(href)) return@mapNotNull null
                val rawLabel = anchor.selectFirst("span")?.text()?.trim()
                    ?.ifBlank { anchor.text().trim() }
                    ?: "Посилання"
                val cleanLabel = when (rawLabel) {
                    "Електроний курс" -> "Електронний курс"
                    else -> rawLabel
                }
                val isVideo = anchor.selectFirst("i.fa-video") != null ||
                    cleanLabel.contains("відео", ignoreCase = true) ||
                    href.contains("meet.google.com", ignoreCase = true) ||
                    href.contains("zoom.us", ignoreCase = true) ||
                    href.contains("teams.microsoft.com", ignoreCase = true)
                LessonLink(label = cleanLabel, url = href, isVideoConference = isVideo)
            }

        val stableId = "${dayKey}_${startTime}_${subgroup ?: 0}_${title.hashCode()}_$idx"

        return LessonItem(
            id = stableId,
            startTime = startTime,
            endTime = endTime,
            title = title,
            type = lessonType,
            rawType = rawType.ifBlank { lessonType.shortLabel },
            subgroup = subgroup,
            groups = groups,
            teacher = teacher,
            location = location,
            shelterSector = shelterSector,
            isRemote = isRemote,
            teacherNote = teacherNote,
            links = links
        )
    }

    private fun inferGroupFromWeeks(weeks: List<ScheduleWeek>): String {
        val singleGroup = weeks.asSequence()
            .flatMap { it.days.asSequence() }
            .flatMap { it.lessons.asSequence() }
            .map { it.groups.trim() }
            .filter { it.isNotBlank() && !it.contains(",") }
            .map { it.replace(subgroupBracketRegex, "").trim() }
            .firstOrNull { it.isNotBlank() }
        return singleGroup ?: ""
    }

    private fun normalizeDayName(raw: String): String {
        return raw.trim()
            .replace('`', '\'')
            .replace('’', '\'')
    }

    private fun shortDayName(dayName: String): String = when (dayName.lowercase()) {
        "понеділок" -> "Пн"
        "вівторок" -> "Вт"
        "середа" -> "Ср"
        "четвер" -> "Чт"
        "п'ятниця" -> "Пт"
        "субота" -> "Сб"
        "неділя" -> "Нд"
        else -> dayName.take(2)
    }
}
