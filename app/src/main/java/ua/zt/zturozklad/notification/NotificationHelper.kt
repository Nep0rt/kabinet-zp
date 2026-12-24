package ua.zt.zturozklad.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ua.zt.zturozklad.MainActivity
import ua.zt.zturozklad.R
import ua.zt.zturozklad.domain.model.GradeChange
import ua.zt.zturozklad.domain.model.ScheduleChange

object NotificationHelper {

    const val CHANNEL_CHANGES = "schedule_changes"
    const val CHANNEL_REMINDER = "lesson_reminder"
    const val CHANNEL_GRADES = "session_grades"

    private const val NOTIF_ID_CHANGES = 1001
    private const val NOTIF_ID_REMINDER = 1002
    private const val NOTIF_ID_AUTH = 1003
    private const val NOTIF_ID_GRADES = 1004

    fun createChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val changesChannel = NotificationChannel(
            CHANNEL_CHANGES,
            "Зміни в розкладі",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Повідомлення про перенесення, скасування, зміну аудиторії чи нові коментарі викладачів"
        }

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDER,
            "Нагадування перед першою парою",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Локальне нагадування перед початком першої пари дня"
        }

        val gradesChannel = NotificationChannel(
            CHANNEL_GRADES,
            "Нові оцінки в сесії",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Повідомлення про виставлені або оновлені бали в розділі Сесія"
        }

        manager.createNotificationChannel(changesChannel)
        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(gradesChannel)
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showScheduleChanges(context: Context, changes: List<ScheduleChange>) {
        if (changes.isEmpty() || !canPostNotifications(context)) return
        createChannels(context)

        val title = if (changes.size == 1) {
            "Зміна в розкладі · ${changes.first().dayName}"
        } else {
            "Зміни в розкладі (${changes.size})"
        }

        val firstLine = changes.first().let { "${it.lessonTitle}: ${it.summary}" }
        val inboxStyle = NotificationCompat.InboxStyle().setBigContentTitle(title)
        changes.take(5).forEach { c ->
            inboxStyle.addLine("${c.dateLabel} · ${c.lessonTitle} — ${c.summary}")
        }
        if (changes.size > 5) {
            inboxStyle.setSummaryText("І ще ${changes.size - 5}")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_CHANGES)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(firstLine)
            .setStyle(inboxStyle)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()

        safeNotify(context, NOTIF_ID_CHANGES, notification)
    }

    fun showGradeChanges(context: Context, gradeChanges: List<GradeChange>) {
        if (gradeChanges.isEmpty() || !canPostNotifications(context)) return
        createChannels(context)

        val title = if (gradeChanges.size == 1) {
            "Нова оцінка · Сесія"
        } else {
            "Оновлено оцінки (${gradeChanges.size})"
        }

        val formatScore: (GradeChange) -> String = { gc ->
            val pts = gc.newPoints?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "—"
            val suffix = listOfNotNull(gc.ectsGrade, gc.nationalGrade).joinToString(" · ")
            if (suffix.isNotBlank()) "${gc.disciplineName}: $pts ($suffix)" else "${gc.disciplineName}: $pts"
        }

        val inboxStyle = NotificationCompat.InboxStyle().setBigContentTitle(title)
        gradeChanges.take(5).forEach { inboxStyle.addLine(formatScore(it)) }

        val notification = NotificationCompat.Builder(context, CHANNEL_GRADES)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(formatScore(gradeChanges.first()))
            .setStyle(inboxStyle)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()

        safeNotify(context, NOTIF_ID_GRADES, notification)
    }

    fun showFirstLessonReminder(
        context: Context,
        startTime: String,
        title: String,
        location: String,
        minutesBefore: Int
    ) {
        if (!canPostNotifications(context)) return
        createChannels(context)

        val header = "Перша пара через $minutesBefore хв · $startTime"
        val body = if (location.isNotBlank()) "$title · $location" else title

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(header)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()

        safeNotify(context, NOTIF_ID_REMINDER, notification)
    }

    fun showAuthExpiredNotification(context: Context) {
        if (!canPostNotifications(context)) return
        createChannels(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_CHANGES)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Потрібен повторний вхід")
            .setContentText("Пароль або сесія кабінету змінилися. Відкрийте додаток для оновлення входу")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()

        safeNotify(context, NOTIF_ID_AUTH, notification)
    }

    private fun safeNotify(context: Context, id: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Дозвіл було відкликано під час показу сповіщення
        }
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
