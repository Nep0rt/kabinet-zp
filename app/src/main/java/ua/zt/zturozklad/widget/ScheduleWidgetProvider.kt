package ua.zt.zturozklad.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ua.zt.zturozklad.MainActivity
import ua.zt.zturozklad.R
import ua.zt.zturozklad.ZtuRozkladApp
import ua.zt.zturozklad.domain.model.LessonItem
import ua.zt.zturozklad.domain.model.LessonType
import ua.zt.zturozklad.ui.theme.RozkladColors
import ua.zt.zturozklad.ui.theme.buildRozkladColors

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for (appWidgetId in appWidgetIds) {
                    updateWidgetSuspend(context, appWidgetManager, appWidgetId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            WidgetPrefs.delete(context, id)
        }
    }

    companion object {
        const val ACTION_REFRESH = "ua.zt.zturozklad.widget.ACTION_REFRESH"

        fun updateAllWidgetsAsync(context: Context) {
            val app = context.applicationContext as? ZtuRozkladApp
            val scope = app?.appScope ?: CoroutineScope(Dispatchers.IO)
            scope.launch(Dispatchers.IO) {
                updateAllWidgetsSuspend(context.applicationContext)
            }
        }

        fun updateWidgetAsync(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val app = context.applicationContext as? ZtuRozkladApp
            val scope = app?.appScope ?: CoroutineScope(Dispatchers.IO)
            scope.launch(Dispatchers.IO) {
                updateWidgetSuspend(context.applicationContext, appWidgetManager, appWidgetId)
            }
        }

        suspend fun updateAllWidgetsSuspend(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, ScheduleWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            for (id in ids) {
                updateWidgetSuspend(context, manager, id)
            }
        }

        suspend fun updateWidgetSuspend(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val config = WidgetPrefs.load(context, appWidgetId)
            val isDark = config.resolveIsDark(context)
            val state = ScheduleWidgetDataHelper.loadStateSuspend(context, config)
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

            val rv = RemoteViews(context.packageName, R.layout.widget_schedule)

            // Прозорість фону 0..100% -> alpha 0..255 (One UI)
            val alpha255 = ((config.opacityPercent.coerceIn(0, 100) / 100f) * 255f).toInt()
            rv.setInt(R.id.widget_bg_image, "setColorFilter", palette.surface.toArgb())
            rv.setInt(R.id.widget_bg_image, "setImageAlpha", alpha255)

            // Тексти й кольори шапки
            rv.setTextViewText(R.id.widget_day_title, state.dayTitle)
            rv.setTextViewText(R.id.widget_subtitle, state.subtitle)
            rv.setTextColor(R.id.widget_day_title, palette.textPrimary.toArgb())
            rv.setTextColor(R.id.widget_subtitle, palette.textMuted.toArgb())
            rv.setInt(R.id.widget_refresh_btn, "setColorFilter", palette.textSecondary.toArgb())

            if (!state.liveStatus.isNullOrBlank()) {
                rv.setViewVisibility(R.id.widget_live_status, View.VISIBLE)
                rv.setTextViewText(R.id.widget_live_status, state.liveStatus)
                rv.setTextColor(R.id.widget_live_status, palette.accent.toArgb())
            } else {
                rv.setViewVisibility(R.id.widget_live_status, View.GONE)
            }

            // Android 12+ (API 31+): використовуємо легкий RemoteCollectionItems без підняття RemoteViewsService
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val itemsBuilder = RemoteViews.RemoteCollectionItems.Builder()
                state.lessons.forEachIndexed { idx, lesson ->
                    itemsBuilder.addItem(
                        idx.toLong(),
                        buildLessonItemView(
                            context = context,
                            lesson = lesson,
                            isCurrent = lesson.id == state.currentLessonId,
                            config = config,
                            palette = palette
                        )
                    )
                }
                itemsBuilder.setHasStableIds(true).setViewTypeCount(1)
                rv.setRemoteAdapter(R.id.widget_lessons_list, itemsBuilder.build())
            } else {
                val serviceIntent = Intent(context, ScheduleWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    data = Uri.parse("ztuwidget://widget/$appWidgetId/${config.opacityPercent}/${config.themeStyle.name}")
                }
                @Suppress("DEPRECATION")
                rv.setRemoteAdapter(R.id.widget_lessons_list, serviceIntent)
            }

            rv.setEmptyView(R.id.widget_lessons_list, R.id.widget_empty_view)
            rv.setTextViewText(R.id.widget_empty_view, state.emptyText)
            rv.setTextColor(R.id.widget_empty_view, palette.textSecondary.toArgb())

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                appWidgetId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rv.setOnClickPendingIntent(R.id.widget_header, openAppPi)
            rv.setOnClickPendingIntent(R.id.widget_empty_view, openAppPi)
            rv.setPendingIntentTemplate(R.id.widget_lessons_list, openAppPi)

            val refreshIntent = Intent(context, WidgetRefreshReceiver::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                appWidgetId + 10000,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rv.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

            appWidgetManager.updateAppWidget(appWidgetId, rv)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                @Suppress("DEPRECATION")
                appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_lessons_list)
            }
        }

        private fun buildLessonItemView(
            context: Context,
            lesson: LessonItem,
            isCurrent: Boolean,
            config: WidgetConfig,
            palette: RozkladColors
        ): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget_lesson_item)
            val barColor = when {
                isCurrent -> palette.accent.toArgb()
                lesson.type == LessonType.LECTURE -> palette.lectureInk.toArgb()
                lesson.type == LessonType.PRACTICE -> palette.practiceInk.toArgb()
                lesson.type == LessonType.LAB -> palette.labInk.toArgb()
                else -> palette.textMuted.toArgb()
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

            rv.setTextColor(
                R.id.widget_item_start,
                if (isCurrent) palette.accent.toArgb() else palette.textPrimary.toArgb()
            )
            rv.setTextColor(R.id.widget_item_end, palette.textMuted.toArgb())
            rv.setTextColor(R.id.widget_item_title, palette.textPrimary.toArgb())
            rv.setTextColor(R.id.widget_item_meta, palette.textSecondary.toArgb())
            rv.setInt(R.id.widget_item_bar, "setColorFilter", barColor)
            rv.setOnClickFillInIntent(R.id.widget_item_root, Intent())
            return rv
        }
    }
}

/**
 * Неекспортований ресивер (exported="false") для ручного оновлення віджета
 * із вбудованим cooldown 60 с для захисту від спаму запитами на сервер університету.
 */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ScheduleWidgetProvider.ACTION_REFRESH) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                val prefs = context.getSharedPreferences("ztu_worker_meta", Context.MODE_PRIVATE)
                val last = prefs.getLong("widget_refresh_ts", 0L)
                if (now - last >= 60_000L) {
                    prefs.edit().putLong("widget_refresh_ts", now).apply()
                    val app = context.applicationContext as? ZtuRozkladApp
                    runCatching { app?.repository?.syncNow(fromBackground = true) }
                }
                ScheduleWidgetProvider.updateAllWidgetsSuspend(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
