package ua.zt.zturozklad.domain.diff

import ua.zt.zturozklad.domain.model.ChangeKind
import ua.zt.zturozklad.domain.model.LessonItem
import ua.zt.zturozklad.domain.model.ScheduleChange
import ua.zt.zturozklad.domain.model.ScheduleSnapshot
import ua.zt.zturozklad.domain.model.SubgroupFilter
import java.time.LocalDate

/**
 * Порівнює попередній і новий снапшот розкладу (для поточних та майбутніх днів)
 * з урахуванням обраної підгрупи користувача.
 */
object ScheduleDiffEngine {

    fun computeChanges(
        oldSnapshot: ScheduleSnapshot,
        newSnapshot: ScheduleSnapshot,
        subgroupFilter: SubgroupFilter,
        today: LocalDate = LocalDate.now(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScheduleChange> {
        val oldDays = oldSnapshot.weeks.flatMap { it.days }
            .filter { it.isoDate.isNotBlank() && !isPastDay(it.isoDate, today) }
            .associateBy { it.isoDate }

        val newDays = newSnapshot.weeks.flatMap { it.days }
            .filter { it.isoDate.isNotBlank() && !isPastDay(it.isoDate, today) }
            .associateBy { it.isoDate }

        // Автоперехід на новий семестр / навчальний рік: дати повністю змінились — не спамимо десятками "доданих" пар
        val hasOverlap = oldDays.keys.any { it in newDays.keys }
        if (oldDays.isNotEmpty() && newDays.isNotEmpty() && !hasOverlap) {
            val firstNewDay = newDays.values.minByOrNull { it.isoDate }
            return listOf(
                ScheduleChange(
                    id = "new_semester_${firstNewDay?.isoDate ?: nowMillis}",
                    dateLabel = firstNewDay?.dateLabel.orEmpty(),
                    isoDate = firstNewDay?.isoDate.orEmpty(),
                    dayName = "Новий семестр",
                    lessonTitle = "Оновлено розклад семестру",
                    kind = ChangeKind.ADDED,
                    summary = "Завантажено тижнів: ${newSnapshot.weeks.size}",
                    detectedAtMillis = nowMillis
                )
            )
        }

        val changes = mutableListOf<ScheduleChange>()
        val allDates = (oldDays.keys + newDays.keys).sorted()

        for (isoDate in allDates) {
            val oldDay = oldDays[isoDate]
            val newDay = newDays[isoDate]
            val dayName = newDay?.dayName ?: oldDay?.dayName ?: ""
            val dateLabel = newDay?.dateLabel ?: oldDay?.dateLabel ?: isoDate

            val oldLessons = oldDay?.lessons?.filter { it.matchesSubgroup(subgroupFilter) }.orEmpty()
            val newLessons = newDay?.lessons?.filter { it.matchesSubgroup(subgroupFilter) }.orEmpty()

            val oldBySlot = oldLessons.associateBy { slotKey(it) }
            val newBySlot = newLessons.associateBy { slotKey(it) }

            val unmatchedOld = mutableListOf<LessonItem>()
            val unmatchedNew = mutableListOf<LessonItem>()

            // 1. Збіг за тим самим часом + назвою + підгрупою
            for ((key, newLesson) in newBySlot) {
                val oldLesson = oldBySlot[key]
                if (oldLesson == null) {
                    unmatchedNew.add(newLesson)
                } else {
                    compareMatchingLessons(
                        oldLesson,
                        newLesson,
                        isoDate,
                        dateLabel,
                        dayName,
                        nowMillis,
                        changes
                    )
                }
            }
            for ((key, oldLesson) in oldBySlot) {
                if (key !in newBySlot) {
                    unmatchedOld.add(oldLesson)
                }
            }

            // 2. Перевіряємо перенесення часу (та сама назва і підгрупа, але інший час у той же день)
            val remainingOld = unmatchedOld.toMutableList()
            val remainingNew = unmatchedNew.toMutableList()
            val movedPairs = mutableListOf<Pair<LessonItem, LessonItem>>()

            for (oldItem in unmatchedOld) {
                val movedTo = remainingNew.firstOrNull {
                    it.title.equals(oldItem.title, ignoreCase = true) &&
                        it.subgroup == oldItem.subgroup &&
                        it.type == oldItem.type
                }
                if (movedTo != null) {
                    movedPairs.add(oldItem to movedTo)
                    remainingOld.remove(oldItem)
                    remainingNew.remove(movedTo)
                }
            }

            for ((from, to) in movedPairs) {
                changes.add(
                    ScheduleChange(
                        id = "move_${isoDate}_${from.startTime}_${to.startTime}_${to.title.hashCode()}",
                        dateLabel = dateLabel,
                        isoDate = isoDate,
                        dayName = dayName,
                        lessonTitle = to.title,
                        kind = ChangeKind.TIME_CHANGED,
                        summary = "Перенесено з ${from.startTime} на ${to.startTime}",
                        detectedAtMillis = nowMillis
                    )
                )
            }

            for (removed in remainingOld) {
                changes.add(
                    ScheduleChange(
                        id = "rem_${isoDate}_${removed.startTime}_${removed.title.hashCode()}",
                        dateLabel = dateLabel,
                        isoDate = isoDate,
                        dayName = dayName,
                        lessonTitle = removed.title,
                        kind = ChangeKind.REMOVED,
                        summary = "Скасовано пару о ${removed.startTime}",
                        detectedAtMillis = nowMillis
                    )
                )
            }

            for (added in remainingNew) {
                val loc = formatLocation(added)
                changes.add(
                    ScheduleChange(
                        id = "add_${isoDate}_${added.startTime}_${added.title.hashCode()}",
                        dateLabel = dateLabel,
                        isoDate = isoDate,
                        dayName = dayName,
                        lessonTitle = added.title,
                        kind = ChangeKind.ADDED,
                        summary = "Додано пару о ${added.startTime}" + if (loc.isNotBlank()) " · $loc" else "",
                        detectedAtMillis = nowMillis
                    )
                )
            }
        }

        if (changes.size > 18) {
            val firstNewDay = newDays.values.minByOrNull { it.isoDate }
            return listOf(
                ScheduleChange(
                    id = "bulk_update_${nowMillis / 60_000}",
                    dateLabel = firstNewDay?.dateLabel.orEmpty(),
                    isoDate = firstNewDay?.isoDate.orEmpty(),
                    dayName = "Розклад",
                    lessonTitle = "Масове оновлення розкладу",
                    kind = ChangeKind.ADDED,
                    summary = "Зафіксовано змін: ${changes.size}",
                    detectedAtMillis = nowMillis
                )
            )
        }

        return changes
    }

    private fun compareMatchingLessons(
        oldLesson: LessonItem,
        newLesson: LessonItem,
        isoDate: String,
        dateLabel: String,
        dayName: String,
        nowMillis: Long,
        out: MutableList<ScheduleChange>
    ) {
        val oldLoc = formatLocation(oldLesson)
        val newLoc = formatLocation(newLesson)
        if (oldLoc != newLoc) {
            out.add(
                ScheduleChange(
                    id = "loc_${isoDate}_${newLesson.startTime}_${newLesson.title.hashCode()}",
                    dateLabel = dateLabel,
                    isoDate = isoDate,
                    dayName = dayName,
                    lessonTitle = newLesson.title,
                    kind = ChangeKind.LOCATION_CHANGED,
                    summary = "Локація: $oldLoc → $newLoc",
                    detectedAtMillis = nowMillis
                )
            )
        }

        if (oldLesson.teacher != newLesson.teacher && newLesson.teacher.isNotBlank()) {
            out.add(
                ScheduleChange(
                    id = "tch_${isoDate}_${newLesson.startTime}_${newLesson.title.hashCode()}",
                    dateLabel = dateLabel,
                    isoDate = isoDate,
                    dayName = dayName,
                    lessonTitle = newLesson.title,
                    kind = ChangeKind.TEACHER_CHANGED,
                    summary = "Викладач: ${newLesson.teacher}",
                    detectedAtMillis = nowMillis
                )
            )
        }

        val oldNote = oldLesson.teacherNote.orEmpty().trim()
        val newNote = newLesson.teacherNote.orEmpty().trim()
        val oldLinks = oldLesson.links.map { it.url }.toSet()
        val newLinks = newLesson.links.map { it.url }.toSet()

        if (oldNote != newNote && newNote.isNotBlank()) {
            val preview = if (newNote.length > 90) newNote.take(90) + "…" else newNote
            out.add(
                ScheduleChange(
                    id = "note_${isoDate}_${newLesson.startTime}_${newNote.hashCode()}",
                    dateLabel = dateLabel,
                    isoDate = isoDate,
                    dayName = dayName,
                    lessonTitle = newLesson.title,
                    kind = ChangeKind.NOTE_OR_LINKS_CHANGED,
                    summary = "Коментар викладача: $preview",
                    detectedAtMillis = nowMillis
                )
            )
        } else if (newLinks != oldLinks && newLinks.size > oldLinks.size) {
            out.add(
                ScheduleChange(
                    id = "lnk_${isoDate}_${newLesson.startTime}_${newLinks.hashCode()}",
                    dateLabel = dateLabel,
                    isoDate = isoDate,
                    dayName = dayName,
                    lessonTitle = newLesson.title,
                    kind = ChangeKind.NOTE_OR_LINKS_CHANGED,
                    summary = "Додано посилання на заняття (${newLesson.startTime})",
                    detectedAtMillis = nowMillis
                )
            )
        }
    }

    private fun slotKey(lesson: LessonItem): String =
        "${lesson.startTime}|${lesson.title.lowercase().trim()}|${lesson.subgroup ?: 0}|${lesson.type.name}"

    private fun formatLocation(lesson: LessonItem): String = buildString {
        append(lesson.location)
        if (!lesson.shelterSector.isNullOrBlank()) {
            append(" / ")
            append(lesson.shelterSector)
        }
    }.trim()

    private fun isPastDay(isoDate: String, today: LocalDate): Boolean {
        val parsed = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return false
        return parsed.isBefore(today)
    }
}
