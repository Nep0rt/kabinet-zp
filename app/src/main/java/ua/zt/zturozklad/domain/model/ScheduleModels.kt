package ua.zt.zturozklad.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class LessonType(val shortLabel: String) {
    LECTURE("Лекц."),
    PRACTICE("Практ."),
    LAB("Лаб."),
    OTHER("Заняття");

    companion object {
        fun fromRaw(raw: String): LessonType {
            val normalized = raw.trim().lowercase()
            return when {
                normalized.startsWith("лекц") -> LECTURE
                normalized.startsWith("практ") || normalized.startsWith("семін") -> PRACTICE
                normalized.startsWith("лаб") -> LAB
                else -> OTHER
            }
        }
    }
}

@Serializable
data class LessonLink(
    val label: String,
    val url: String,
    val isVideoConference: Boolean = false
)

@Serializable
data class LessonItem(
    val id: String,
    val startTime: String,
    val endTime: String,
    val title: String,
    val type: LessonType,
    val rawType: String,
    val subgroup: Int? = null,
    val groups: String = "",
    val teacher: String = "",
    val location: String = "",
    val shelterSector: String? = null,
    val isRemote: Boolean = false,
    val teacherNote: String? = null,
    val links: List<LessonLink> = emptyList()
) {
    fun matchesSubgroup(filter: SubgroupFilter): Boolean = when (filter) {
        SubgroupFilter.ALL -> true
        SubgroupFilter.FIRST -> subgroup == null || subgroup == 1
        SubgroupFilter.SECOND -> subgroup == null || subgroup == 2
    }
}

@Serializable
data class ScheduleDay(
    val dayName: String,
    val shortDayName: String,
    val dateLabel: String,
    val isoDate: String,
    val lessons: List<LessonItem>
)

@Serializable
data class ScheduleWeek(
    val paneId: String,
    val weekName: String,
    val weekLabel: String,
    val sequenceLabel: String,
    val isActiveFromServer: Boolean,
    val shelterNote: String? = null,
    val days: List<ScheduleDay>
) {
    val weekTypeBadge: String
        get() = when (sequenceLabel.trim()) {
            "0" -> "Тиждень 0 · лекційний"
            "1" -> "Тиждень 1"
            "2" -> "Тиждень 2"
            "" -> weekLabel
            else -> "Тиждень $sequenceLabel"
        }
}

@Serializable
data class StudentProfile(
    val fullName: String = "",
    val groupName: String = ""
)

@Serializable
data class ScheduleSnapshot(
    val profile: StudentProfile,
    val weeks: List<ScheduleWeek>,
    val syncedAtMillis: Long
)

@Serializable
enum class ChangeKind {
    ADDED,
    REMOVED,
    TIME_CHANGED,
    LOCATION_CHANGED,
    TEACHER_CHANGED,
    NOTE_OR_LINKS_CHANGED
}

@Serializable
data class ScheduleChange(
    val id: String,
    val dateLabel: String,
    val isoDate: String,
    val dayName: String,
    val lessonTitle: String,
    val kind: ChangeKind,
    val summary: String,
    val detectedAtMillis: Long
)
