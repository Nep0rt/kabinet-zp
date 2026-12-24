package ua.zt.zturozklad.widget

import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import kotlinx.coroutines.runBlocking
import ua.zt.zturozklad.ZtuRozkladApp
import ua.zt.zturozklad.domain.model.AppSettings
import ua.zt.zturozklad.domain.model.ColorPaletteId
import ua.zt.zturozklad.domain.model.LessonItem
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class WidgetScheduleState(
    val dayTitle: String,
    val subtitle: String,
    val liveStatus: String?,
    val currentLessonId: String?,
    val lessons: List<LessonItem>,
    val emptyText: String,
    val settings: AppSettings = AppSettings()
)

object ScheduleWidgetDataHelper {

    fun resolveDynamicAccent(context: Context, palette: ColorPaletteId, isDark: Boolean): Color? {
        if (palette != ColorPaletteId.DYNAMIC || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val resId = if (isDark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600
        return runCatching { Color(ContextCompat.getColor(context, resId)) }.getOrNull()
    }

    fun loadState(context: Context, config: WidgetConfig): WidgetScheduleState =
        runBlocking { loadStateSuspend(context, config) }

    suspend fun loadStateSuspend(context: Context, config: WidgetConfig): WidgetScheduleState {
        val app = context.applicationContext as? ZtuRozkladApp
            ?: return WidgetScheduleState("Розклад", "Кабінет ЖП", null, null, emptyList(), "Відкрийте додаток")

        val settings = app.settingsRepository.getCurrentSettings()

        if (!app.credentialStore.hasCredentials()) {
            return WidgetScheduleState(
                dayTitle = "Кабінет ЖП",
                subtitle = "Потрібен вхід",
                liveStatus = null,
                currentLessonId = null,
                lessons = emptyList(),
                emptyText = "Натисніть, щоб увійти в кабінет",
                settings = settings
            )
        }

        val snapshot = app.repository.getCachedSnapshot()

        if (snapshot == null) {
            return WidgetScheduleState(
                dayTitle = "Кабінет ЖП",
                subtitle = "Очікування даних",
                liveStatus = null,
                currentLessonId = null,
                lessons = emptyList(),
                emptyText = "Натисніть для завантаження розкладу",
                settings = settings
            )
        }

        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val tomorrowIso = tomorrow.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val allDays = snapshot.weeks.flatMap { it.days }
        val todayDay = allDays.firstOrNull { it.isoDate == todayIso }
        val tomorrowDay = allDays.firstOrNull { it.isoDate == tomorrowIso }

        val todayLessons = todayDay?.lessons
            ?.filter { it.matchesSubgroup(settings.subgroupFilter) }
            .orEmpty()

        val now = LocalTime.now()
        val nowMin = now.hour * 60 + now.minute
        val todayFinished = todayLessons.isNotEmpty() && todayLessons.all { lesson ->
            val end = parseMinutes(lesson.endTime) ?: ((parseMinutes(lesson.startTime) ?: 0) + 80)
            nowMin >= end
        }

        val showTomorrow = config.autoSwitchTomorrow && (todayFinished || (todayLessons.isEmpty() && now.hour >= 17)) &&
            tomorrowDay != null

        val targetDay = if (showTomorrow) tomorrowDay else todayDay
        val targetLessons = targetDay?.lessons
            ?.filter { it.matchesSubgroup(settings.subgroupFilter) }
            .orEmpty()

        val group = snapshot.profile.groupName.ifBlank { "Кабінет ЖП" }
        val subgroupSuffix = if (settings.subgroupFilter.shortLabel != "Усі") {
            " · ${settings.subgroupFilter.shortLabel}"
        } else ""

        val dayTitle = when {
            showTomorrow && targetDay != null -> "Завтра · ${targetDay.dayName}, ${targetDay.dateLabel}"
            targetDay != null -> "Сьогодні · ${targetDay.dayName}, ${targetDay.dateLabel}"
            else -> "Сьогодні"
        }

        var liveStatus: String? = null
        var currentLessonId: String? = null

        if (!showTomorrow && targetLessons.isNotEmpty()) {
            val timed = targetLessons.mapNotNull { l ->
                val s = parseMinutes(l.startTime) ?: return@mapNotNull null
                val e = parseMinutes(l.endTime) ?: (s + 80)
                Triple(l, s, e)
            }.sortedBy { it.second }

            val active = timed.firstOrNull { nowMin in it.second until it.third }
            if (active != null) {
                val left = (active.third - nowMin).coerceAtLeast(1)
                currentLessonId = active.first.id
                liveStatus = "Зараз іде · залишилось ${formatDuration(left)}"
            } else {
                val next = timed.firstOrNull { it.second > nowMin }
                if (next != null) {
                    val wait = next.second - nowMin
                    liveStatus = "Наступна о ${next.first.startTime} · через ${formatDuration(wait)}"
                }
            }
        }

        val emptyText = if (showTomorrow) "На завтра пар немає" else "На сьогодні пар немає"

        return WidgetScheduleState(
            dayTitle = dayTitle,
            subtitle = "$group$subgroupSuffix",
            liveStatus = liveStatus,
            currentLessonId = currentLessonId,
            lessons = targetLessons,
            emptyText = emptyText,
            settings = settings
        )
    }

    private fun parseMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun formatDuration(minutes: Int): String {
        if (minutes < 60) return "$minutes хв"
        val h = minutes / 60
        val m = minutes % 60
        return if (m == 0) "$h год" else "$h год $m хв"
    }
}
