package ua.zt.zturozklad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.zt.zturozklad.data.remote.CabinetScheduleParser
import ua.zt.zturozklad.domain.diff.ScheduleDiffEngine
import ua.zt.zturozklad.domain.model.ChangeKind
import ua.zt.zturozklad.domain.model.LessonType
import ua.zt.zturozklad.domain.model.SubgroupFilter
import java.time.LocalDate

class CabinetScheduleParserAndDiffTest {

    private val sampleHtml = """
        <html>
        <body>
          <aside>
            <button id="educationSelectButton">
              <span data-icon="group"></span>
              <span class="group-name ml-2">КН-26-1</span>
            </button>
          </aside>
          <div id="schedule" class="schedule h-100" data-schedule-view-type="list">
            <div id="week-pane-16" class="schedule-week-pane" data-week-name="15 тиждень" data-week-label="15 тиждень" data-sequence-label="1">
              <p class="schedule-shelter-note">Після аудиторії через «/» вказано сектор в укритті, де проводиться пара в разі оголошення повітряної тривоги.</p>
              <div class="schedule-list-content schedule-day-content" data-day-name="Понеділок">
                <div class="schedule-list-content-header">
                  <h4>Понеділок</h4>
                  <div><span>14.12</span></div>
                </div>
                <div class="schedule-list-content-body">
                  <div class="schedule-list-content-pair">
                    <div class="schedule-list-content-left">
                      <h4 class="schedule-list-content-beginning-time"><i class="fa-clock"></i> 08:30</h4>
                      <div class="schedule-list-content-end-time">09:50</div>
                      <div class="badge badge-blue">Лекц.</div>
                    </div>
                    <div class="schedule-list-content-right pair-description">
                      <h5 class="pair-description-title">Основи програмування</h5>
                      <div class="pair-description-details">
                        <div><i class="fa-solid fa-hashtag"></i><span>КН-26-1</span></div>
                        <div><i class="fa-solid fa-person"></i><span>Любченко Д.В.</span></div>
                        <div><i class="fa-solid fa-building"></i><span>238<span class="schedule-shelter"> / У14</span></span></div>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            <div id="week-pane-17" class="schedule-week-pane active" data-week-name="16 тиждень" data-week-label="16 тиждень" data-sequence-label="2">
              <div class="schedule-list-content schedule-day-content" data-day-name="Четвер">
                <div class="schedule-list-content-header">
                  <h4>Четвер</h4>
                  <div><span>24.12</span></div>
                </div>
                <div class="schedule-list-content-body">
                  <div class="schedule-list-content-pair">
                    <div class="schedule-list-content-left">
                      <h4 class="schedule-list-content-beginning-time">11:40</h4>
                      <div class="schedule-list-content-end-time">13:00</div>
                      <div class="badge badge-blue">Лекц.</div>
                    </div>
                    <div class="schedule-list-content-right pair-description">
                      <h5 class="pair-description-title">Лінійна алгебра та аналітична геометрія</h5>
                      <div class="pair-description-details">
                        <div><i class="fa-solid fa-hashtag"></i><span>ІСТ-26-1, КН-26-1</span></div>
                        <div><i class="fa-solid fa-person"></i><span>Головня Руслан Миколайович</span></div>
                        <div><i class="fa-solid fa-building"></i><span>Дистанційно 3</span></div>
                      </div>
                      <div class="pair-description-note"><span>Посилання на відеодзвінок: https://meet.google.com/dqt-wctb-fxr</span></div>
                      <div class="pair-description-links">
                        <a href="https://meet.google.com/dqt-wctb-fxr" class="pair-description-btn"><i class="fa-solid fa-video"></i><span>Відеоконференція</span></a>
                      </div>
                    </div>
                  </div>

                  <div class="schedule-list-content-pair">
                    <div class="schedule-list-content-left">
                      <h4 class="schedule-list-content-beginning-time">16:30</h4>
                      <div class="schedule-list-content-end-time">17:50</div>
                      <div class="badge badge-green">Лаб.</div>
                    </div>
                    <div class="schedule-list-content-right pair-description">
                      <div><span class="badge bg-mandarine">Підгрупа 2</span></div>
                      <h5 class="pair-description-title">Розвиток комунікаційних навичок</h5>
                      <div class="pair-description-details">
                        <div><i class="fa-solid fa-hashtag"></i><span>КН-26-1 [2]</span></div>
                        <div><i class="fa-solid fa-person"></i><span>Свінцицька Олександра Миколаївна</span></div>
                        <div><i class="fa-solid fa-building"></i><span>Дистанційно 31</span></div>
                      </div>
                      <div class="pair-description-links">
                        <a href="https://meet.google.com/bvn-ojsg-hnk" class="pair-description-btn"><i class="fa-solid fa-video"></i><span>Відеоконференція</span></a>
                        <a href="https://learn.ztu.edu.ua/course/view.php?id=2938" class="pair-description-btn"><span>Електроний курс</span></a>
                      </div>
                    </div>
                  </div>
                </div>
              </div>

              <div class="schedule-list-content schedule-day-content" data-day-name="П`ятниця">
                <div class="schedule-list-content-header">
                  <h4>П`ятниця</h4>
                  <div><span>25.12</span></div>
                </div>
                <div class="schedule-list-content-body">
                  <div class="schedule-list-content-pair">На цей день пари відсутні.</div>
                </div>
              </div>
            </div>
          </div>
        </body>
        </html>
    """.trimIndent()

    @Test
    fun parsesWeeksRoomsSheltersSubgroupsAndLinks() {
        val parser = CabinetScheduleParser(clockNow = { LocalDate.of(2026, 12, 24) })
        val snap = parser.parse(sampleHtml)

        assertEquals("КН-26-1", snap.profile.groupName)
        assertEquals(2, snap.weeks.size)

        val week15 = snap.weeks[0]
        assertEquals("15 тиждень", week15.weekLabel)
        assertEquals("1", week15.sequenceLabel)
        assertFalse(week15.isActiveFromServer)
        val firstLesson = week15.days[0].lessons[0]
        assertEquals("08:30", firstLesson.startTime)
        assertEquals("09:50", firstLesson.endTime)
        assertEquals("238", firstLesson.location)
        assertEquals("У14", firstLesson.shelterSector)
        assertFalse(firstLesson.isRemote)
        assertNull(firstLesson.subgroup)

        val week16 = snap.weeks[1]
        assertTrue(week16.isActiveFromServer)
        assertEquals("2", week16.sequenceLabel)
        assertEquals(2, week16.days.size)

        val thursday = week16.days[0]
        assertEquals("2026-12-24", thursday.isoDate)
        assertEquals(2, thursday.lessons.size)

        val lecture = thursday.lessons[0]
        assertEquals(LessonType.LECTURE, lecture.type)
        assertTrue(lecture.isRemote)
        assertEquals(1, lecture.links.size)
        assertTrue(lecture.links[0].isVideoConference)
        assertTrue(lecture.teacherNote!!.contains("meet.google.com"))

        val labSub2 = thursday.lessons[1]
        assertEquals(LessonType.LAB, labSub2.type)
        assertEquals(2, labSub2.subgroup)
        assertEquals(2, labSub2.links.size)
        assertEquals("Електронний курс", labSub2.links[1].label)
        assertFalse(labSub2.matchesSubgroup(SubgroupFilter.FIRST))
        assertTrue(labSub2.matchesSubgroup(SubgroupFilter.SECOND))

        val friday = week16.days[1]
        assertEquals("П'ятниця", friday.dayName)
        assertEquals("Пт", friday.shortDayName)
        assertTrue(friday.lessons.isEmpty())
    }

    @Test
    fun detectsLocationAndNoteChangesRespectingSubgroup() {
        val parser = CabinetScheduleParser(clockNow = { LocalDate.of(2026, 12, 24) })
        val oldSnap = parser.parse(sampleHtml)
        val modifiedHtml = sampleHtml
            .replace("Дистанційно 3", "315<span class=\"schedule-shelter\"> / У14</span>")
            .replace("Дистанційно 31", "Дистанційно 99")
        val newSnap = parser.parse(modifiedHtml)

        // Для 1 підгрупи зміна в парі 2 підгрупи НЕ повинна створювати сповіщення
        val changesForFirst = ScheduleDiffEngine.computeChanges(
            oldSnapshot = oldSnap,
            newSnapshot = newSnap,
            subgroupFilter = SubgroupFilter.FIRST,
            today = LocalDate.of(2026, 12, 24)
        )
        assertEquals(1, changesForFirst.size)
        assertEquals(ChangeKind.LOCATION_CHANGED, changesForFirst[0].kind)
        assertTrue(changesForFirst[0].summary.contains("315 / У14"))
    }
}
