package ua.zt.zturozklad.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import ua.zt.zturozklad.data.security.SecurityValidators
import ua.zt.zturozklad.domain.model.ContractCard
import ua.zt.zturozklad.domain.model.ContractDocItem
import ua.zt.zturozklad.domain.model.ContractSnapshot
import ua.zt.zturozklad.domain.model.FeeFact
import ua.zt.zturozklad.domain.model.FeeHistoryItem
import ua.zt.zturozklad.domain.model.FeeRequisiteTile
import ua.zt.zturozklad.domain.model.FeeSnapshot
import ua.zt.zturozklad.domain.model.FeeTabData
import ua.zt.zturozklad.domain.model.IndividualPlanSnapshot
import ua.zt.zturozklad.domain.model.PlanDisciplineRow
import ua.zt.zturozklad.domain.model.PlanMetaItem
import ua.zt.zturozklad.domain.model.PlanSemester
import ua.zt.zturozklad.domain.model.ReserveFieldRow
import ua.zt.zturozklad.domain.model.ReservePlusSnapshot
import ua.zt.zturozklad.domain.model.ReserveVersionRow
import ua.zt.zturozklad.domain.model.SessionAgreement
import ua.zt.zturozklad.domain.model.SessionDiscipline
import ua.zt.zturozklad.domain.model.SessionPartScore
import ua.zt.zturozklad.domain.model.SessionScheduleEvent
import ua.zt.zturozklad.domain.model.SessionScheduleSnapshot
import ua.zt.zturozklad.domain.model.SessionSemester
import ua.zt.zturozklad.domain.model.SessionSnapshot

object CabinetParsers {

    private val json = Json { ignoreUnknownKeys = true }
    private val digitsRegex = Regex("""(\d+)""")

    // =========================================================================
    // 1. СЕСІЯ — JSON із GET /student/session/get-points
    // =========================================================================
    fun parseSessionJson(rawJson: String): SessionSnapshot {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: throw ScheduleParseException("Некоректна відповідь сесії")
        val dataObj = root["data"]?.asObj() ?: JsonObject(emptyMap())

        val semesters = dataObj.entries.map { (semLabel, arrElem) ->
            val items = arrElem.asArr().orEmpty().mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                parseSessionDiscipline(obj)
            }
            SessionSemester(label = semLabel, disciplines = items)
        }

        return SessionSnapshot(
            semesters = semesters,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    private fun parseSessionDiscipline(obj: JsonObject): SessionDiscipline? {
        val comp = obj["educationalComponent"]?.asObj()
        val name = comp?.str("name")?.takeIf { it.isNotBlank() } ?: return null

        val examSheet = obj["examSheet"]?.asObj()
        val examSheetId = examSheet?.long("id") ?: 0L
        val controlDate = examSheet?.str("control_date").orEmpty()
        val controlTime = examSheet?.str("control_time")?.takeIf { it.isNotBlank() }

        val point = obj["point"]?.asObj()
        val pointId = point?.long("id")
        val pointsFinal = point?.dbl("points_final")

        val preferredTeacherId = point?.long("teacher_id")
            ?: point?.long("examiner_id")
            ?: examSheet?.long("teacher_id")
            ?: examSheet?.long("main_teacher_id")

        val rawTeacherObjs = obj["teachers"]?.asArr().orEmpty().mapNotNull { it.asObj() }
        val teachers = rawTeacherObjs
            .sortedByDescending { t ->
                val tId = t.long("id") ?: t.long("teacher_id")
                val isMarkedMain = t.bool("is_main") == true ||
                    t.int("is_main") == 1 ||
                    t.bool("main") == true ||
                    t.int("main") == 1 ||
                    t.bool("is_primary") == true ||
                    t.int("is_primary") == 1 ||
                    t.bool("is_signer") == true ||
                    t.int("is_signer") == 1 ||
                    t.bool("is_head") == true ||
                    t.int("is_head") == 1
                when {
                    preferredTeacherId != null && tId == preferredTeacherId -> 2
                    isMarkedMain -> 1
                    else -> 0
                }
            }
            .mapNotNull { it.str("full_name").trim().takeIf { s -> s.isNotBlank() } }
            .distinct()

        val formControl = obj["formControl"]?.asObj()
        val controlForm = formControl?.str("name").orEmpty().ifBlank { formControl?.str("short_name").orEmpty() }
        val controlAbbr = formControl?.str("short_name").orEmpty().ifBlank { formControl?.str("abbr").orEmpty() }
        val isToAgreement = (formControl?.int("is_to_agreement") ?: 0) == 1

        val settingsSheet = obj["settingsExamSheet"]?.asObj()
        val maxPoints = settingsSheet?.dbl("max_point") ?: 100.0
        val minPoints = settingsSheet?.dbl("min_point") ?: 60.0

        val pointsNames = obj["pointsName"]?.asArr().orEmpty().mapNotNull { it.asObj() }
        val matchedScale = if (pointsFinal != null) {
            pointsNames.firstOrNull { scale ->
                val from = scale.dbl("points_from") ?: Double.MIN_VALUE
                val to = scale.dbl("points_to") ?: Double.MAX_VALUE
                pointsFinal in from..to
            }
        } else null

        val ectsGrade = matchedScale?.str("name_eng")?.takeIf { it.isNotBlank() }
        val creditWord = obj.str("creditWord").takeIf { it.isNotBlank() }
        val nationalGrade = creditWord ?: matchedScale?.str("name")?.takeIf { it.isNotBlank() }
        val isFail = (matchedScale?.int("is_fail_points") ?: 0) == 1

        val admissionObj = obj["admission"]?.asObj()
        val admitted = admissionObj?.bool("admitted")
        val admissionTitle = admissionObj?.str("title")?.takeIf { it.isNotBlank() }
        val admissionTarget = obj.str("admissionTarget").ifBlank { "заліку" }

        val twoPart = obj["twoPart"]?.asArr().orEmpty().mapNotNull { pElem ->
            val pObj = pElem.asObj() ?: return@mapNotNull null
            val partName = pObj.str("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            SessionPartScore(
                name = partName,
                value = pObj.dbl("value"),
                min = pObj.dbl("min"),
                max = pObj.dbl("max") ?: 100.0,
                excluded = pObj.bool("excluded") == true
            )
        }

        val agreementArr = obj["agreement"]?.asArr().orEmpty()
        val firstAgreement = agreementArr.firstOrNull()?.asObj()?.let { ag ->
            val agId = ag.long("id")
            val choiceType = ag.int("choice_type")
            if (agId != null && choiceType != null) SessionAgreement(agId, choiceType) else null
        }

        val isOpened = obj.bool("isOpened") == true
        val isExpired = obj.bool("isExpired") == true
        val hasOnlineTesting = obj["testing"]?.asObj() != null

        return SessionDiscipline(
            examSheetId = examSheetId,
            pointId = pointId,
            name = name,
            teachers = teachers,
            controlForm = controlForm,
            controlAbbr = controlAbbr,
            controlDate = controlDate,
            controlTime = controlTime,
            pointsFinal = pointsFinal,
            maxPoints = maxPoints,
            minPoints = minPoints,
            ectsGrade = ectsGrade,
            nationalGrade = nationalGrade,
            isFail = isFail,
            admitted = admitted,
            admissionTitle = admissionTitle,
            admissionTarget = admissionTarget,
            twoPart = twoPart,
            canAgree = isToAgreement && isOpened && !isExpired && pointId != null && pointsFinal != null,
            isOpened = isOpened,
            isExpired = isExpired,
            agreement = firstAgreement,
            hasOnlineTesting = hasOnlineTesting
        )
    }

    // =========================================================================
    // 2. РОЗКЛАД СЕСІЇ — HTML із GET /student/session-schedule
    // =========================================================================
    fun parseSessionScheduleHtml(html: String): SessionScheduleSnapshot {
        val doc = Jsoup.parse(html, CabinetAuthClient.BASE_URL)
        val root = doc.selectFirst(".student-session-schedule") ?: doc.body()
        val groupHeader = root.selectFirst(".card-header h5")?.text()?.trim().orEmpty()
        val badgeText = root.selectFirst(".card-header .badge")?.text()?.trim().orEmpty()
        val countFromBadge = digitsRegex.find(badgeText)?.groupValues?.get(1)?.toIntOrNull() ?: 0

        val events = mutableListOf<SessionScheduleEvent>()
        // Якщо розклад сесії опубліковано у вигляді таблиці або карток
        root.select("table tbody tr").forEach { tr ->
            val tds = tr.select("td").map { it.text().trim() }
            if (tds.size >= 3) {
                events.add(
                    SessionScheduleEvent(
                        date = tds.getOrElse(0) { "" },
                        time = tds.getOrElse(1) { "" },
                        title = tds.getOrElse(2) { "" },
                        controlType = tds.getOrElse(3) { "" },
                        teacher = tds.getOrElse(4) { "" },
                        location = tds.getOrElse(5) { "" }
                    )
                )
            }
        }
        if (events.isEmpty()) {
            root.select(".schedule-list-content-pair, .session-event, .list-group-item").forEach { item ->
                val title = item.selectFirst("h5, h6, .font-weight-bold, strong")?.text()?.trim().orEmpty()
                if (title.isNotBlank() && !title.contains("не опубліковано", ignoreCase = true)) {
                    events.add(
                        SessionScheduleEvent(
                            date = item.selectFirst(".date, time, small")?.text()?.trim().orEmpty(),
                            time = "",
                            title = title,
                            location = item.text().replace(title, "").trim()
                        )
                    )
                }
            }
        }

        val emptyMessage = if (events.isEmpty()) {
            root.selectFirst(".card-body .text-muted, .card-body .text-center")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "Розклад сесії ще не опубліковано."
        } else null

        return SessionScheduleSnapshot(
            groupHeader = groupHeader,
            eventsCount = maxOf(countFromBadge, events.size),
            emptyMessage = emptyMessage,
            events = events,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    // =========================================================================
    // 3. ОПЛАТА — HTML із GET /student/fee
    // =========================================================================
    fun parseFeeHtml(html: String): FeeSnapshot {
        val doc = Jsoup.parse(html, CabinetAuthClient.BASE_URL)
        val tabTitles = doc.select(".sfee-tabs .sfee-tab").associate { btn ->
            btn.attr("data-tab").trim() to btn.text().trim()
        }

        val panels = doc.select("section.sfee-panel")
        val tabs = panels.mapNotNull { panel ->
            val id = panel.id()
            val key = when {
                id.contains("tuition") -> "tuition"
                id.contains("hostel") -> "hostel"
                else -> id.removePrefix("sfee-panel-")
            }
            val title = tabTitles[key] ?: when (key) {
                "tuition" -> "Навчання"
                "hostel" -> "Гуртожиток"
                else -> key
            }
            parseFeePanel(panel, key, title)
        }

        return FeeSnapshot(
            tabs = tabs,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    private fun parseFeePanel(panel: Element, key: String, title: String): FeeTabData {
        val summary = panel.selectFirst("section.sfee-summary")
        val summaryClasses = summary?.className().orEmpty()
        val badgeText = summary?.selectFirst(".sfee-summary__badge")?.text()?.trim().orEmpty()
        val isOver = summaryClasses.contains("--over") || badgeText.contains("переплата", ignoreCase = true)
        val isDebt = summaryClasses.contains("--debt") || badgeText.contains("борг", ignoreCase = true) ||
            badgeText.contains("до сплати", ignoreCase = true)
        val amountLabel = summary?.selectFirst(".sfee-summary__label")?.text()?.trim().orEmpty()
        val amountValue = summary?.selectFirst(".sfee-summary__amount")?.text()?.trim().orEmpty()
        val updatedNote = summary?.selectFirst(".sfee-muted")?.text()?.trim().orEmpty()

        val facts = summary?.select("dl.sfee-facts > div").orEmpty().mapNotNull { row ->
            val dt = row.selectFirst("dt")?.text()?.trim().orEmpty()
            val ddEl = row.selectFirst("dd") ?: return@mapNotNull null
            val copyBtn = ddEl.selectFirst("button.sfee-copy")
            val copyVal = copyBtn?.attr("data-copy")?.trim()?.takeIf { it.isNotBlank() }
            val ddClone = ddEl.clone().apply { select("button").remove() }
            val ddText = ddClone.text().trim().ifBlank { copyVal.orEmpty() }
            if (dt.isBlank() && ddText.isBlank()) null
            else FeeFact(label = dt, value = ddText, copyValue = copyVal)
        }

        val paySection = panel.selectFirst("section.sfee-pay")
        val copyAllText = paySection?.selectFirst("button.sfee-pay__copy-all")
            ?.attr("data-copy")?.trim()?.takeIf { it.isNotBlank() }

        val requisites = paySection?.select(".sfee-tile").orEmpty().mapNotNull { tile ->
            val label = tile.selectFirst(".sfee-tile__label")?.text()?.trim().orEmpty()
            val valueEl = tile.selectFirst(".sfee-tile__value")
            val value = valueEl?.text()?.trim().orEmpty()
            if (label.isBlank() && value.isBlank()) return@mapNotNull null
            val note = tile.selectFirst(".sfee-tile__note")?.text()?.trim()?.takeIf { it.isNotBlank() }
            val copyVal = tile.selectFirst("button.sfee-copy")?.attr("data-copy")?.trim()
                ?.takeIf { it.isNotBlank() } ?: value
            val isMono = tile.hasClass("sfee-tile--mono") || tile.hasClass("sfee-tile--iban") ||
                label.contains("IBAN", ignoreCase = true) || label.contains("ЄДРПОУ", ignoreCase = true)
            FeeRequisiteTile(
                label = label,
                value = value,
                note = note,
                copyValue = copyVal,
                isMonospace = isMono
            )
        }

        val history = panel.select("ul.sfee-history > li.sfee-history__item").map { li ->
            FeeHistoryItem(
                title = li.selectFirst(".sfee-history__title")?.text()?.trim().orEmpty(),
                date = li.selectFirst(".sfee-history__date")?.text()?.trim().orEmpty(),
                amount = li.selectFirst(".sfee-history__amount")?.text()?.trim().orEmpty(),
                isAccrued = li.hasClass("sfee-history__item--accrued")
            )
        }

        return FeeTabData(
            key = key,
            title = title,
            badgeText = badgeText,
            isOverpayment = isOver,
            isDebt = isDebt,
            amountLabel = amountLabel,
            amountValue = amountValue,
            updatedNote = updatedNote,
            facts = facts,
            copyAllText = copyAllText,
            requisites = requisites,
            history = history
        )
    }

    // =========================================================================
    // 4. ІНДИВІДУАЛЬНИЙ ПЛАН — HTML із GET /student/individual-plan
    // =========================================================================
    fun parseIndividualPlanHtml(html: String): IndividualPlanSnapshot {
        val doc = Jsoup.parse(html, CabinetAuthClient.BASE_URL)
        val title = doc.selectFirst(".inp-view__title")?.text()?.trim().orEmpty().ifBlank { "Індивідуальний план" }
        val subtitle = doc.selectFirst(".inp-view__subtitle")?.text()?.trim().orEmpty()

        val meta = doc.select("dl.inp-header-grid > div").mapNotNull { row ->
            val label = row.selectFirst("dt")?.text()?.trim().orEmpty()
            val value = row.selectFirst("dd")?.text()?.trim().orEmpty()
            if (label.isBlank() || value.isBlank()) null else PlanMetaItem(label, value)
        }

        val pdfUrl = doc.selectFirst(".inp-view__actions a[href*=format=pdf]")
            ?.absUrl("href")?.takeIf { SecurityValidators.isAllowedInternalUrl(it, CabinetAuthClient.HOST) }
        val docxUrl = doc.selectFirst(".inp-view__actions a[href*=format=docx]")
            ?.absUrl("href")?.takeIf { SecurityValidators.isAllowedInternalUrl(it, CabinetAuthClient.HOST) }

        val semesters = doc.select(".inp-semester").map { semEl ->
            val semTitle = semEl.selectFirst(".inp-semester__title")?.text()?.trim().orEmpty()
            val rows = mutableListOf<PlanDisciplineRow>()
            var currentSection = ""
            var totalCredits = ""
            var totalHours = ""

            semEl.select("table.inp-table tbody tr").forEach { tr ->
                val tds = tr.select("td")
                if (tds.size == 1 && tds[0].attr("colspan").toIntOrNull()?.let { it >= 10 } == true) {
                    currentSection = tds[0].text().trim()
                } else if (tds.isNotEmpty() && tds[0].text().trim().equals("Всього", ignoreCase = true)) {
                    totalCredits = tds.getOrNull(1)?.text()?.trim().orEmpty()
                    totalHours = tds.getOrNull(2)?.text()?.trim().orEmpty()
                } else if (tds.size >= 14) {
                    val number = tds[0].text().trim()
                    val name = tds[1].text().trim()
                    if (name.isNotBlank()) {
                        rows.add(
                            PlanDisciplineRow(
                                number = number,
                                name = name,
                                groupSection = currentSection,
                                credits = tds[2].text().trim(),
                                totalHours = tds[3].text().trim(),
                                lectures = tds[4].text().trim(),
                                practices = tds[5].text().trim(),
                                labs = tds[6].text().trim(),
                                selfStudy = tds[7].text().trim(),
                                controlForm = tds[12].text().trim(),
                                gradeText = tds[13].text().trim()
                            )
                        )
                    }
                }
            }

            PlanSemester(
                title = semTitle,
                rows = rows,
                totalCredits = totalCredits,
                totalHours = totalHours
            )
        }

        return IndividualPlanSnapshot(
            title = title,
            subtitle = subtitle,
            meta = meta,
            semesters = semesters,
            pdfUrl = pdfUrl,
            docxUrl = docxUrl,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    // =========================================================================
    // 5. МІЙ ДОГОВІР — HTML із GET /student/contract
    // =========================================================================
    fun parseContractsHtml(html: String): ContractSnapshot {
        val doc = Jsoup.parse(html, CabinetAuthClient.BASE_URL)
        val cards = doc.select(".contract-card.ce-contract").mapIndexed { idx, cardEl ->
            val id = cardEl.attr("data-contract-id").ifBlank { "contract_$idx" }
            val header = cardEl.selectFirst(".contract-card__header")
            val title = header?.selectFirst("p.font-weight-bold")?.text()?.trim().orEmpty()
            val metadata = header?.selectFirst("p.text-muted")?.text()?.trim().orEmpty()
            val status = header?.selectFirst(".badge")?.text()?.trim().orEmpty()

            val docs = cardEl.select(".package-docs__item").mapNotNull { item ->
                val name = item.selectFirst(".package-docs__name")?.text()?.trim().orEmpty()
                val pdfHref = item.selectFirst("a.package-docs__pdf")
                    ?.absUrl("href")?.takeIf { SecurityValidators.isAllowedInternalUrl(it, CabinetAuthClient.HOST) }
                if (name.isBlank()) null else ContractDocItem(name = name, pdfUrl = pdfHref)
            }

            ContractCard(
                id = id,
                title = title,
                metadata = metadata,
                status = status,
                documents = docs
            )
        }

        return ContractSnapshot(
            contracts = cards,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    // =========================================================================
    // 6. РЕЗЕРВ+ — HTML із GET /student/reserve-plus
    // =========================================================================
    fun parseReservePlusHtml(html: String): ReservePlusSnapshot {
        val doc = Jsoup.parse(html, CabinetAuthClient.BASE_URL)
        val page = doc.selectFirst(".rsv-page") ?: doc.body()

        val stateEl = page.selectFirst(".rsv-state")
        val bannerTitle = stateEl?.selectFirst("h2")?.text()?.trim().orEmpty()
        val bannerDesc = stateEl?.selectFirst("p")?.text()?.trim().orEmpty()

        val headEl = page.selectFirst(".rsv-block__head")
        val statusBadge = headEl?.selectFirst(".rsv-badge")?.text()?.trim().orEmpty()
        val titleClone = headEl?.selectFirst("h2.rsv-block__title")?.clone()?.apply {
            select(".rsv-badge").remove()
        }
        val currentVersionTitle = titleClone?.text()?.trim().orEmpty()
        val currentPdfUrl = headEl?.selectFirst("a.rsv-btn[href*=download]")
            ?.absUrl("href")?.takeIf { SecurityValidators.isAllowedInternalUrl(it, CabinetAuthClient.HOST) }

        val fields = page.select("table.rsv-table--fields tbody tr, table.rsv-table--fields tr")
            .mapNotNull { tr ->
                val label = tr.selectFirst("th")?.text()?.trim().orEmpty()
                val value = tr.selectFirst("td")?.text()?.trim().orEmpty()
                if (label.isBlank()) null else ReserveFieldRow(label, value)
            }

        val versions = page.select("table.rsv-table:not(.rsv-table--fields) tbody tr")
            .mapNotNull { tr ->
                val tds = tr.select("td")
                if (tds.size < 4) return@mapNotNull null
                val pdfHref = tr.selectFirst("a[href*=download]")
                    ?.absUrl("href")?.takeIf { SecurityValidators.isAllowedInternalUrl(it, CabinetAuthClient.HOST) }
                ReserveVersionRow(
                    number = tds[0].text().trim(),
                    uploadedAt = tds.getOrNull(1)?.text()?.trim().orEmpty(),
                    formedAt = tds.getOrNull(2)?.text()?.trim().orEmpty(),
                    status = tds.getOrNull(3)?.text()?.trim().orEmpty(),
                    comment = tds.getOrNull(4)?.text()?.trim().orEmpty(),
                    downloadUrl = pdfHref
                )
            }

        val canUpload = page.selectFirst("form#rsv-upload-form") != null

        return ReservePlusSnapshot(
            bannerTitle = bannerTitle,
            bannerDescription = bannerDesc,
            currentVersionTitle = currentVersionTitle,
            currentStatusBadge = statusBadge,
            currentPdfUrl = currentPdfUrl,
            fields = fields,
            versions = versions,
            canUpload = canUpload,
            syncedAtMillis = System.currentTimeMillis()
        )
    }

    fun extractReserveUploadCsrf(html: String): String? {
        val doc = Jsoup.parse(html, CabinetAuthClient.BASE_URL)
        return doc.selectFirst("form#rsv-upload-form input[name=_csrf-frontend]")?.attr("value")
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=csrf-token]")?.attr("content")?.takeIf { it.isNotBlank() }
    }

    // =========================================================================
    // JSON helpers
    // =========================================================================
    private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArr(): JsonArray? = this as? JsonArray
    private fun JsonObject.str(key: String): String {
        val v = this[key] ?: return ""
        if (v is JsonNull) return ""
        return (v as? JsonPrimitive)?.content.orEmpty()
    }
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.dbl(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
}
