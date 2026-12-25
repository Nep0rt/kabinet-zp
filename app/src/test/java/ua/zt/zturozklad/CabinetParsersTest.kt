package ua.zt.zturozklad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.zt.zturozklad.data.remote.CabinetParsers
import ua.zt.zturozklad.domain.diff.SessionDiffEngine
import ua.zt.zturozklad.domain.model.LessonItem
import ua.zt.zturozklad.domain.model.LessonType
import ua.zt.zturozklad.domain.model.ScheduleDay
import ua.zt.zturozklad.domain.model.ScheduleSnapshot
import ua.zt.zturozklad.domain.model.ScheduleWeek
import ua.zt.zturozklad.domain.model.StudentProfile
import ua.zt.zturozklad.domain.model.SubgroupFilter
import ua.zt.zturozklad.ui.session.buildScheduleTeacherPriorityMap
import ua.zt.zturozklad.ui.session.formatAdmissionTargetAccusative
import ua.zt.zturozklad.ui.session.orderTeachersForStudent

class CabinetParsersTest {

    @Test
    fun parsesSessionJsonAndDetectsNewGrade() {
        val raw = """
        {
          "status": "success",
          "data": {
            "1 семестр 2026/2027": [
              {
                "educationalComponent": {"id": 10, "name": "Лінійна алгебра"},
                "teachers": [{"full_name": "Головня Р.М."}],
                "formControl": {"id": 1, "name": "Залік", "short_name": "Зал.", "abbr": "З", "is_to_agreement": 1},
                "examSheet": {"id": 501, "control_date": "25.12.2026", "control_time": "10:00"},
                "point": {"id": 9001, "points_final": 74},
                "settingsExamSheet": {"max_point": 100, "min_point": 60},
                "pointsName": [
                  {"name": "Зараховано", "name_eng": "C", "points_from": 74, "points_to": 81, "is_fail_points": 0}
                ],
                "creditWord": "Зараховано",
                "admission": {"admitted": true, "title": "Допущено"},
                "admissionTarget": "заліку",
                "twoPart": [
                  {"name": "Поточний контроль", "value": 46, "min": 36, "max": 60, "excluded": false},
                  {"name": "Підсумковий контроль", "value": 28, "min": null, "max": 40, "excluded": false}
                ],
                "agreement": [],
                "isOpened": true,
                "isExpired": false
              }
            ]
          }
        }
        """.trimIndent()

        val snap = CabinetParsers.parseSessionJson(raw)
        assertEquals(1, snap.semesters.size)
        val d = snap.semesters[0].disciplines[0]
        assertEquals("Лінійна алгебра", d.name)
        assertEquals(74.0, d.pointsFinal!!, 0.01)
        assertEquals("C", d.ectsGrade)
        assertEquals("Зараховано", d.nationalGrade)
        assertEquals(2, d.twoPart.size)
        assertTrue(d.canAgree)

        val updated = CabinetParsers.parseSessionJson(raw.replace("\"points_final\": 74", "\"points_final\": 86"))
        val changes = SessionDiffEngine.computeGradeChanges(snap, updated)
        assertEquals(1, changes.size)
        assertEquals(86.0, changes[0].newPoints!!, 0.01)
    }

    @Test
    fun parsesFeePlanContractsReserveAndSessionSchedule() {
        val feeHtml = """
            <div class="sfee-page">
              <div class="sfee-tabs">
                <button class="sfee-tab" data-tab="tuition">Навчання</button>
                <button class="sfee-tab" data-tab="hostel">Гуртожиток</button>
              </div>
              <section id="sfee-panel-tuition" class="sfee-panel">
                <section class="sfee-card sfee-summary sfee-summary--over">
                  <span class="sfee-summary__badge">Переплата</span>
                  <div class="sfee-summary__label">Баланс</div>
                  <div class="sfee-summary__amount">1 200 грн</div>
                  <p class="sfee-muted">Дані станом на 24.12.2026</p>
                  <dl class="sfee-facts">
                    <div><dt>№ студента</dt><dd>12345<button class="sfee-copy" data-copy="12345"></button></dd></div>
                  </dl>
                </section>
                <section class="sfee-pay">
                  <button class="sfee-pay__copy-all sfee-copy" data-copy="ALL_TEXT"></button>
                  <div class="sfee-tile sfee-tile--iban">
                    <div class="sfee-tile__label">Рахунок (IBAN)</div>
                    <div class="sfee-tile__value">UA000000000000000000000000000</div>
                    <button class="sfee-copy" data-copy="UA000000000000000000000000000"></button>
                  </div>
                </section>
                <ul class="sfee-history">
                  <li class="sfee-history__item sfee-history__item--accrued">
                    <span class="sfee-history__title">Нараховано до сплати</span>
                    <span class="sfee-history__date">01.12.2026</span>
                    <span class="sfee-history__amount">800 грн</span>
                  </li>
                </ul>
              </section>
            </div>
        """.trimIndent()

        val fee = CabinetParsers.parseFeeHtml(feeHtml)
        assertEquals(1, fee.tabs.size)
        assertTrue(fee.tabs[0].isOverpayment)
        assertEquals("ALL_TEXT", fee.tabs[0].copyAllText)
        assertEquals(1, fee.tabs[0].requisites.size)
        assertEquals(1, fee.tabs[0].history.size)

        val planHtml = """
            <div class="inp-view">
              <h1 class="inp-view__title">Індивідуальний план</h1>
              <div class="inp-view__actions">
                <a href="/student/individual-plan/download?format=pdf">PDF</a>
                <a href="/student/individual-plan/download?format=docx">DOCX</a>
              </div>
              <dl class="inp-header-grid"><div><dt>Факультет</dt><dd>ФІКТ</dd></div></dl>
              <div class="inp-semester">
                <div class="inp-semester__title">1 семестр</div>
                <table class="inp-table"><tbody>
                  <tr><td colspan="14">Обов'язкові</td></tr>
                  <tr><td>1</td><td>Матаналіз</td><td>4</td><td>120</td><td>2</td><td>1</td><td>1</td><td>60</td><td>–</td><td>–</td><td>–</td><td>–</td><td>Екзамен</td><td>82 B</td></tr>
                  <tr><td colspan="2">Всього</td><td>30</td><td>900</td></tr>
                </tbody></table>
              </div>
            </div>
        """.trimIndent()
        val plan = CabinetParsers.parseIndividualPlanHtml(planHtml)
        assertNotNull(plan.pdfUrl)
        assertNotNull(plan.docxUrl)
        assertEquals(1, plan.semesters[0].rows.size)
        assertEquals("82 B", plan.semesters[0].rows[0].gradeText)

        val contractHtml = """
            <div class="contract-card ce-contract" data-contract-id="77">
              <div class="contract-card__header">
                <p class="font-weight-bold">Договір № 100</p>
                <p class="text-muted">ФІКТ | КН</p>
                <span class="badge">Підписано</span>
              </div>
              <div class="package-docs__item">
                <span class="package-docs__name">Договір про навчання</span>
                <a class="package-docs__pdf" href="/student/contract/package-document-pdf?id=5">PDF</a>
              </div>
            </div>
        """.trimIndent()
        val contracts = CabinetParsers.parseContractsHtml(contractHtml)
        assertEquals(1, contracts.contracts.size)
        assertEquals(1, contracts.contracts[0].documents.size)

        val rsvHtml = """
            <div class="rsv-page">
              <div class="rsv-state"><h2>Документ на розгляді</h2><p>Завантажено сьогодні</p></div>
              <div class="rsv-block__head">
                <h2 class="rsv-block__title">Поточна версія (№2) <span class="rsv-badge">На розгляді</span></h2>
                <a class="rsv-btn" href="/student/reserve-plus/download?id=13905">Переглянути PDF</a>
              </div>
              <table class="rsv-table rsv-table--fields"><tr><th>ТЦК</th><td>Житомирський</td></tr></table>
              <table class="rsv-table"><tbody><tr><td>2</td><td>24.12</td><td>23.12</td><td>На розгляді</td><td>—</td><td><a href="/student/reserve-plus/download?id=13905">PDF</a></td></tr></tbody></table>
              <form id="rsv-upload-form"><input type="hidden" name="_csrf-frontend" value="tok123"></form>
            </div>
        """.trimIndent()
        val rsv = CabinetParsers.parseReservePlusHtml(rsvHtml)
        assertTrue(rsv.canUpload)
        assertEquals(1, rsv.fields.size)
        assertEquals(1, rsv.versions.size)
        assertEquals("tok123", CabinetParsers.extractReserveUploadCsrf(rsvHtml))

        val sessSchedHtml = """
            <div class="student-session-schedule">
              <div class="card-header"><h5>Група КН-26-1</h5><span class="badge">Подій: 0</span></div>
              <div class="card-body"><div class="text-muted">Розклад сесії ще не опубліковано.</div></div>
            </div>
        """.trimIndent()
        val sessSched = CabinetParsers.parseSessionScheduleHtml(sessSchedHtml)
        assertFalse(sessSched.emptyMessage.isNullOrBlank())
        assertEquals(0, sessSched.eventsCount)
    }

    @Test
    fun prioritizesStudentScheduleTeacherAndFixesAccusativeAdmissionTarget() {
        val schedule = ScheduleSnapshot(
            profile = StudentProfile(fullName = "Студент", groupName = "КН-26-1"),
            weeks = listOf(
                ScheduleWeek(
                    paneId = "w1",
                    weekName = "1 тиждень",
                    weekLabel = "1 тиждень",
                    sequenceLabel = "1",
                    isActiveFromServer = true,
                    days = listOf(
                        ScheduleDay(
                            dayName = "П'ятниця",
                            shortDayName = "Пт",
                            dateLabel = "25.12",
                            isoDate = "2026-12-25",
                            lessons = listOf(
                                LessonItem(
                                    id = "l1",
                                    startTime = "15:00",
                                    endTime = "16:20",
                                    title = "Іноземна мова",
                                    type = LessonType.PRACTICE,
                                    rawType = "Практ.",
                                    subgroup = null,
                                    groups = "КН-26-1",
                                    teacher = "Шадура Валентина Анатоліївна",
                                    location = "Дистанційно 23",
                                    isRemote = true
                                ),
                                LessonItem(
                                    id = "l2",
                                    startTime = "13:30",
                                    endTime = "14:50",
                                    title = "Технології та інструменти електронної документації",
                                    type = LessonType.LECTURE,
                                    rawType = "Лекц.",
                                    subgroup = null,
                                    groups = "КН-26-1",
                                    teacher = "Желізко Віктор Вікторович",
                                    location = "Дистанційно 6",
                                    isRemote = true
                                ),
                                LessonItem(
                                    id = "l3",
                                    startTime = "15:00",
                                    endTime = "16:20",
                                    title = "Технології та інструменти електронної документації",
                                    type = LessonType.LAB,
                                    rawType = "Лаб.",
                                    subgroup = 2,
                                    groups = "КН-26-1 [2]",
                                    teacher = "Оринчак Андрій Іванович",
                                    location = "Дистанційно 46",
                                    isRemote = true
                                )
                            )
                        )
                    )
                )
            ),
            syncedAtMillis = 1000L
        )

        val priorityMap = buildScheduleTeacherPriorityMap(schedule, SubgroupFilter.FIRST)
        val orderedEnglish = orderTeachersForStudent(
            teachers = listOf(
                "Динович Анна Вікторівна",
                "Суховецька Світлана Володимирівна",
                "Шадура Валентина Анатоліївна"
            ),
            disciplineName = "ІНОЗЕМНА МОВА",
            scheduleTeachersBySubject = priorityMap
        )
        assertEquals("Шадура Валентина Анатоліївна", orderedEnglish.first())
        assertEquals(3, orderedEnglish.size)

        val orderedTied = orderTeachersForStudent(
            teachers = listOf(
                "Оринчак Андрій Іванович",
                "Желізко Віктор Вікторович"
            ),
            disciplineName = "Технології та інструменти електронної документації",
            scheduleTeachersBySubject = priorityMap
        )
        assertEquals("Желізко Віктор Вікторович", orderedTied.first())

        // Перевірка відмінювання кнопки «Йду на ...»
        assertEquals("залік", formatAdmissionTargetAccusative("заліку"))
        assertEquals("екзамен", formatAdmissionTargetAccusative("екзамену"))
        assertEquals("диференційований залік", formatAdmissionTargetAccusative("диференційованого заліку"))
        assertEquals("курсову роботу", formatAdmissionTargetAccusative("курсової роботи"))
        assertEquals("залік", formatAdmissionTargetAccusative("залік"))
    }
}
