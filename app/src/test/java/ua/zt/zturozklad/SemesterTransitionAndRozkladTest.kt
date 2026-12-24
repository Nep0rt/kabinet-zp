package ua.zt.zturozklad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.zt.zturozklad.data.remote.CabinetScheduleParser
import ua.zt.zturozklad.data.remote.RozkladEntityKind
import ua.zt.zturozklad.data.remote.RozkladHtmlParser
import ua.zt.zturozklad.domain.diff.ScheduleDiffEngine
import ua.zt.zturozklad.domain.model.SubgroupFilter
import ua.zt.zturozklad.ui.session.findLatestSemesterIndex
import java.time.LocalDate

class SemesterTransitionAndRozkladTest {

    @Test
    fun resolvesDatesAcrossNewYearAndSecondSemesterAnchoredToActiveWeek() {
        val html = """
            <div id="schedule">
              <div id="week-pane-1" class="schedule-week-pane" data-week-name="1 тиждень" data-week-label="1 тиждень" data-sequence-label="1">
                <div class="schedule-day-content" data-day-name="Понеділок">
                  <div class="schedule-list-content-header"><h4>Понеділок</h4><span>28.12</span></div>
                  <div class="schedule-list-content-body"></div>
                </div>
              </div>
              <div id="week-pane-2" class="schedule-week-pane active" data-week-name="2 тиждень" data-week-label="2 тиждень" data-sequence-label="2">
                <div class="schedule-day-content" data-day-name="Понеділок">
                  <div class="schedule-list-content-header"><h4>Понеділок</h4><span>04.01</span></div>
                  <div class="schedule-list-content-body"></div>
                </div>
              </div>
              <div id="week-pane-3" class="schedule-week-pane" data-week-name="3 тиждень" data-week-label="3 тиждень" data-sequence-label="1">
                <div class="schedule-day-content" data-day-name="Понеділок">
                  <div class="schedule-list-content-header"><h4>Понеділок</h4><span>11.01</span></div>
                  <div class="schedule-list-content-body"></div>
                </div>
              </div>
            </div>
        """.trimIndent()

        // Сьогодні 5 січня 2027 року — 1-й тиждень (28.12) має стати 2026-12-28, а 2-й і 3-й — 2027!
        val parser = CabinetScheduleParser(clockNow = { LocalDate.of(2027, 1, 5) })
        val snap = parser.parse(html)

        assertEquals("2026-12-28", snap.weeks[0].days[0].isoDate)
        assertEquals("2027-01-04", snap.weeks[1].days[0].isoDate)
        assertEquals("2027-01-11", snap.weeks[2].days[0].isoDate)
    }

    @Test
    fun findsLatestSemesterRegardlessOfOrder() {
        val asc = listOf("1 семестр 2026/2027", "2 семестр 2026/2027", "1 семестр 2027/2028")
        assertEquals(2, findLatestSemesterIndex(asc))

        val desc = listOf("2 семестр 2027/2028", "1 семестр 2027/2028", "2 семестр 2026/2027")
        assertEquals(0, findLatestSemesterIndex(desc))
    }

    @Test
    fun collapsesNewSemesterTransitionIntoSingleSummaryChange() {
        val sem1Html = """
            <div id="schedule">
              <div id="week-pane-1" class="schedule-week-pane active" data-week-name="16 тиждень" data-week-label="16 тиждень" data-sequence-label="2">
                <div class="schedule-day-content" data-day-name="Четвер">
                  <div class="schedule-list-content-header"><h4>Четвер</h4><span>24.12</span></div>
                  <div class="schedule-list-content-body">
                    <div class="schedule-list-content-pair">
                      <div class="schedule-list-content-left"><h4 class="schedule-list-content-beginning-time">10:00</h4><div class="schedule-list-content-end-time">11:20</div><div class="badge">Лекц.</div></div>
                      <div class="pair-description"><h5 class="pair-description-title">Основи програмування</h5></div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
        """.trimIndent()

        val sem2Html = """
            <div id="schedule">
              <div id="week-pane-1" class="schedule-week-pane active" data-week-name="1 тиждень" data-week-label="1 тиждень" data-sequence-label="1">
                <div class="schedule-day-content" data-day-name="Понеділок">
                  <div class="schedule-list-content-header"><h4>Понеділок</h4><span>08.02</span></div>
                  <div class="schedule-list-content-body">
                    <div class="schedule-list-content-pair">
                      <div class="schedule-list-content-left"><h4 class="schedule-list-content-beginning-time">08:30</h4><div class="schedule-list-content-end-time">09:50</div><div class="badge">Лекц.</div></div>
                      <div class="pair-description"><h5 class="pair-description-title">Алгоритми та структури даних</h5></div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
        """.trimIndent()

        val oldSnap = CabinetScheduleParser(clockNow = { LocalDate.of(2026, 12, 24) }).parse(sem1Html)
        val newSnap = CabinetScheduleParser(clockNow = { LocalDate.of(2027, 2, 1) }).parse(sem2Html)

        val changes = ScheduleDiffEngine.computeChanges(
            oldSnapshot = oldSnap,
            newSnapshot = newSnap,
            subgroupFilter = SubgroupFilter.FIRST,
            today = LocalDate.of(2026, 12, 24)
        )
        assertEquals(1, changes.size)
        assertEquals("Новий семестр", changes[0].dayName)
    }

    @Test
    fun parsesRozkladOtherGroupsAndScheduleTable() {
        val listHtml = """
            <div class="accordion-item">
              <button class="accordion-button">ФІКТ</button>
              <div class="groups-list">
                <a href="/schedule/group/КН-26-2">КН-26-2</a>
                <a href="/schedule/group/ІПЗ-26-1">ІПЗ-26-1</a>
              </div>
            </div>
        """.trimIndent()

        val groups = RozkladHtmlParser.parseDirectoryList(listHtml, RozkladEntityKind.GROUP)
        assertEquals(2, groups.size)
        assertEquals("КН-26-2", groups[0].name)
        assertEquals("ФІКТ", groups[0].category)

        val staffHtml = """
            <div class="accordion-item">
              <button class="accordion-button">Кафедра КН</button>
              <div class="groups-list">
                <a href="/schedule/staff/101">Любченко Д.В.</a>
              </div>
            </div>
        """.trimIndent()
        val staff = RozkladHtmlParser.parseDirectoryList(staffHtml, RozkladEntityKind.TEACHER)
        assertEquals(1, staff.size)
        assertEquals("Любченко Д.В.", staff[0].name)

        val tableHtml = """
            <h4>1 тиждень</h4>
            <table class="schedule">
              <thead><tr><th>Пара</th><th class="day-name">Понеділок</th></tr></thead>
              <tbody>
                <tr>
                  <th class="hour-name"><span class="name">2</span> 10:00-11:20</th>
                  <td>
                    <div class="pairs horizontal">
                      <div><div class="pair"><div class="subject">Програмування</div><div class="activity-tag">Лаб.</div><div class="teacher">Любченко Д.В.</div><div class="room">238</div></div></div>
                      <div><div class="pair"><div class="subject">Англійська</div><div class="activity-tag">Практ.</div><div class="teacher">Шадура В.А.</div><div class="room">315</div></div></div>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
        """.trimIndent()

        val sched = RozkladHtmlParser.parseEntitySchedule("КН-26-2", RozkladEntityKind.GROUP, tableHtml)
        assertEquals(1, sched.weeks.size)
        assertEquals("1 тиждень", sched.weeks[0].title)
        val pairs = sched.weeks[0].days[0].pairs
        assertEquals(2, pairs.size)
        assertEquals(1, pairs[0].subgroup)
        assertEquals(2, pairs[1].subgroup)
        assertTrue(pairs[0].startTime == "10:00")
    }

    @Test
    fun parsesModernRozklad2026GroupsStaffAndSchedules() {
        val modernGroupsHtml = """
            <div class="accordion accordion-flush" id="accordion">
              <div class="accordion-item" data-dir-extra="">
                <button class="accordion-button"><span class="gl-fac-name">Розклад сесії</span></button>
                <ul class="gl-links"><li><a href="https://docs.google.com/spreadsheets/d/123">ФІКТ</a></li></ul>
              </div>
              <div class="accordion-item" data-dir-group="">
                <button class="accordion-button"><span class="gl-fac-name">Факультет ІКТ</span></button>
                <div class="gl-body">
                  <section class="gl-course" data-dir-group="">
                    <h3 class="gl-course-title">1 курс</h3>
                    <div class="gl-groups">
                      <a href="/schedule/group?id=587" data-group="КН-26-1">КН-26-1</a>
                      <a href="/schedule/group?id=588" data-group="КН-26-2">КН-26-2</a>
                    </div>
                  </section>
                </div>
              </div>
            </div>
        """.trimIndent()

        val groups = RozkladHtmlParser.parseDirectoryList(modernGroupsHtml, RozkladEntityKind.GROUP)
        assertEquals(2, groups.size)
        assertEquals("КН-26-1", groups[0].name)
        assertEquals("https://rozklad.ztu.edu.ua/schedule/group?id=587", groups[0].url)
        assertEquals("Факультет ІКТ", groups[0].category)

        val modernStaffHtml = """
            <div class="dir">
              <nav class="dir-alpha" data-dir-extra=""><a href="#letter-П">П</a></nav>
              <section class="dir-section" id="letter-П">
                <h2 class="dir-section-title">П</h2>
                <div class="dir-names">
                  <a href="/schedule/staff?id=213">Прилипко Олександр Іванович</a>
                </div>
              </section>
            </div>
        """.trimIndent()

        val staff = RozkladHtmlParser.parseDirectoryList(modernStaffHtml, RozkladEntityKind.TEACHER)
        assertEquals(1, staff.size)
        assertEquals("Прилипко Олександр Іванович", staff[0].name)
        assertEquals("https://rozklad.ztu.edu.ua/schedule/staff?id=213", staff[0].url)
        assertEquals("П", staff[0].category)

        val modernTeacherScheduleHtml = """
            <div class="sch">
              <section class="sch-week">
                <details class="sch-fold" data-week="2" open>
                  <summary><h2 class="sch-week-title">Тиждень 2</h2></summary>
                  <div class="sch-scroll">
                    <table class="sch-table">
                      <thead>
                        <tr>
                          <th class="sch-corner"></th>
                          <th class="sch-day-name is-today">Четвер <span class="sch-date">24.12</span> <span class="sch-day-today">сьогодні</span></th>
                        </tr>
                      </thead>
                      <tbody>
                        <tr>
                          <th class="sch-hour"><span class="sch-hour-num">2</span><span class="sch-hour-time">10:00-11:20</span></th>
                          <td class="sch-cell">
                            <div class="sch-stack">
                              <div class="sch-pair is-placeholder" style="order: 1"></div>
                              <div class="sch-pair is-lab">
                                <div class="sch-subject">Математичний аналіз</div>
                                <div class="sch-meta-line">
                                  <span class="sch-kind">Лабораторна</span>
                                  <span class="sch-room"><a href="/schedule/rooms/?id=29">238</a><i class="sch-eq is-tv"></i><span class="sch-room-sep">/</span><span class="sch-shelter">У7</span></span>
                                </div>
                                <div class="sch-teachers"><a href="/schedule/staff?id=213">Прилипко Олександр Іванович</a></div>
                                <div class="sch-flow"><a href="/schedule/group?id=587">КН-26-1[2]</a></div>
                              </div>
                            </div>
                          </td>
                        </tr>
                      </tbody>
                    </table>
                  </div>
                </details>
              </section>
            </div>
        """.trimIndent()

        val teacherSched = RozkladHtmlParser.parseEntitySchedule(
            "Прилипко Олександр Іванович",
            RozkladEntityKind.TEACHER,
            modernTeacherScheduleHtml
        )
        assertEquals(1, teacherSched.weeks.size)
        assertTrue(teacherSched.weeks[0].isActive)
        assertEquals("Тиждень 2", teacherSched.weeks[0].title)
        val day = teacherSched.weeks[0].days[0]
        assertTrue(day.isToday)
        assertEquals("Четвер · 24.12", day.dayName)
        assertEquals("Чт", day.shortName)
        assertEquals(1, day.pairs.size)
        val pair = day.pairs[0]
        assertEquals("Математичний аналіз", pair.subject)
        assertEquals("Лабораторна", pair.activityType)
        assertEquals("238 / У7", pair.room)
        assertEquals("КН-26-1[2]", pair.teacherOrGroups)
        assertEquals("10:00", pair.startTime)
        assertEquals("11:20", pair.endTime)
    }
}
