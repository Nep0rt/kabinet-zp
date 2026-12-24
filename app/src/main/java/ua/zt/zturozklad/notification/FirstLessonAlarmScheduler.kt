package ua.zt.zturozklad.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ua.zt.zturozklad.ZtuRozkladApp
import ua.zt.zturozklad.domain.model.AppSettings
import ua.zt.zturozklad.domain.model.ScheduleSnapshot
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object FirstLessonAlarmScheduler {

    private const val REQUEST_CODE = 4201
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_START_TIME = "extra_start_time"
    const val EXTRA_LOCATION = "extra_location"
    const val EXTRA_MINUTES_BEFORE = "extra_minutes_before"

    fun reschedule(context: Context, snapshot: ScheduleSnapshot?, settings: AppSettings) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancel(context)

        if (!settings.firstLessonReminderEnabled || snapshot == null) return

        val now = LocalDateTime.now()
        val zone = ZoneId.systemDefault()

        // Шукаємо найближчий день із хоча б однією парою для обраної підгрупи,
        // для якого момент нагадування ще в майбутньому.
        val candidate = snapshot.weeks
            .asSequence()
            .flatMap { it.days.asSequence() }
            .filter { it.isoDate.isNotBlank() }
            .sortedBy { it.isoDate }
            .mapNotNull { day ->
                val date = runCatching { LocalDate.parse(day.isoDate) }.getOrNull() ?: return@mapNotNull null
                val firstLesson = day.lessons
                    .filter { it.matchesSubgroup(settings.subgroupFilter) }
                    .minByOrNull { parseLocalTime(it.startTime) ?: LocalTime.MAX }
                    ?: return@mapNotNull null
                val startTime = parseLocalTime(firstLesson.startTime) ?: return@mapNotNull null
                val triggerDateTime = LocalDateTime.of(date, startTime)
                    .minusMinutes(settings.reminderMinutesBefore.toLong())
                if (triggerDateTime.isAfter(now.plusSeconds(15))) {
                    Triple(triggerDateTime, firstLesson, day.dateLabel)
                } else {
                    null
                }
            }
            .firstOrNull() ?: return

        val (triggerDateTime, lesson, _) = candidate
        val triggerMillis = triggerDateTime.atZone(zone).toInstant().toEpochMilli()

        val locationText = buildString {
            append(lesson.location)
            if (!lesson.shelterSector.isNullOrBlank()) {
                append(" / ")
                append(lesson.shelterSector)
            }
        }.trim()

        val intent = Intent(context, FirstLessonAlarmReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, lesson.title)
            putExtra(EXTRA_START_TIME, lesson.startTime)
            putExtra(EXTRA_LOCATION, locationText)
            putExtra(EXTRA_MINUTES_BEFORE, settings.reminderMinutesBefore)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, FirstLessonAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun parseLocalTime(raw: String): LocalTime? {
        val parts = raw.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return runCatching { LocalTime.of(h, m) }.getOrNull()
    }
}

class FirstLessonAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? ZtuRozkladApp ?: return
        if (!app.credentialStore.hasCredentials()) return

        val title = intent.getStringExtra(FirstLessonAlarmScheduler.EXTRA_TITLE) ?: return
        val startTime = intent.getStringExtra(FirstLessonAlarmScheduler.EXTRA_START_TIME).orEmpty()
        val location = intent.getStringExtra(FirstLessonAlarmScheduler.EXTRA_LOCATION).orEmpty()
        val minutesBefore = intent.getIntExtra(FirstLessonAlarmScheduler.EXTRA_MINUTES_BEFORE, 30)

        NotificationHelper.showFirstLessonReminder(
            context = context,
            startTime = startTime,
            title = title,
            location = location,
            minutesBefore = minutesBefore
        )

        // Одразу переплановуємо нагадування на наступний навчальний день
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.rescheduleFirstLessonReminder()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? ZtuRozkladApp
                app?.repository?.rescheduleFirstLessonReminder()
                app?.rescheduleBackgroundSync(forceUpdate = false)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
