package ua.zt.zturozklad.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.compose.ui.graphics.toArgb
import ua.zt.zturozklad.R
import ua.zt.zturozklad.domain.model.LessonItem
import ua.zt.zturozklad.domain.model.LessonType
import ua.zt.zturozklad.ui.theme.buildRozkladColors

class ScheduleWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        return ScheduleRemoteViewsFactory(applicationContext, appWidgetId)
    }
}

private class ScheduleRemoteViewsFactory(
    private val context: Context,
    private val appWidgetId: Int
) : RemoteViewsService.RemoteViewsFactory {

    private var lessons: List<LessonItem> = emptyList()
    private var currentLessonId: String? = null
    private var config: WidgetConfig = WidgetConfig()
    private var isDark: Boolean = true
    private var textPrimaryArgb: Int = 0xFFEDEDED.toInt()
    private var textSecondaryArgb: Int = 0xFFA1A1A6.toInt()
    private var textMutedArgb: Int = 0xFF85858B.toInt()
    private var accentArgb: Int = 0xFF4F8FF7.toInt()
    private var lectureArgb: Int = 0xFF60A5FA.toInt()
    private var practiceArgb: Int = 0xFF4CC38A.toInt()
    private var labArgb: Int = 0xFFE09F3E.toInt()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        config = WidgetPrefs.load(context, appWidgetId)
        isDark = config.resolveIsDark(context)
        val state = ScheduleWidgetDataHelper.loadState(context, config)
        lessons = state.lessons
        currentLessonId = state.currentLessonId

        val settings = state.settings
        val dynamicAccent = ScheduleWidgetDataHelper.resolveDynamicAccent(
            context = context,
            palette = settings.colorPalette,
            isDark = isDark
        )
        val palette = buildRozkladColors(
            palette = settings.colorPalette,
            isDark = isDark,
            dynamicAccent = dynamicAccent,
            customAccentArgb = settings.customAccentArgb
        )

        textPrimaryArgb = palette.textPrimary.toArgb()
        textSecondaryArgb = palette.textSecondary.toArgb()
        textMutedArgb = palette.textMuted.toArgb()
        accentArgb = palette.accent.toArgb()
        lectureArgb = palette.lectureInk.toArgb()
        practiceArgb = palette.practiceInk.toArgb()
        labArgb = palette.labInk.toArgb()
    }

    override fun onDestroy() {
        lessons = emptyList()
    }

    override fun getCount(): Int = lessons.size

    override fun getViewAt(position: Int): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_lesson_item)
        val lesson = lessons.getOrNull(position) ?: return rv
        val isCurrent = lesson.id == currentLessonId

        val barColor = when {
            isCurrent -> accentArgb
            lesson.type == LessonType.LECTURE -> lectureArgb
            lesson.type == LessonType.PRACTICE -> practiceArgb
            lesson.type == LessonType.LAB -> labArgb
            else -> textMutedArgb
        }

        rv.setTextViewText(R.id.widget_item_start, lesson.startTime)
        rv.setTextViewText(R.id.widget_item_end, lesson.endTime)
        rv.setTextViewText(R.id.widget_item_title, lesson.title)

        val metaParts = mutableListOf<String>()
        if (lesson.rawType.isNotBlank()) metaParts.add(lesson.rawType)
        if (config.showLocationAndShelter) {
            if (lesson.location.isNotBlank()) metaParts.add(lesson.location)
            if (!lesson.shelterSector.isNullOrBlank()) metaParts.add("Укриття ${lesson.shelterSector}")
        }
        rv.setTextViewText(R.id.widget_item_meta, metaParts.joinToString(" · "))

        rv.setTextColor(R.id.widget_item_start, if (isCurrent) accentArgb else textPrimaryArgb)
        rv.setTextColor(R.id.widget_item_end, textMutedArgb)
        rv.setTextColor(R.id.widget_item_title, textPrimaryArgb)
        rv.setTextColor(R.id.widget_item_meta, textSecondaryArgb)
        rv.setInt(R.id.widget_item_bar, "setColorFilter", barColor)

        // Заповнюємо intent для кліку по рядку (відкриває додаток)
        rv.setOnClickFillInIntent(R.id.widget_item_root, Intent())
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
