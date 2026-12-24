package ua.zt.zturozklad.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ua.zt.zturozklad.ZtuRozkladApp
import ua.zt.zturozklad.data.remote.InvalidCredentialsException
import ua.zt.zturozklad.data.remote.NotAuthenticatedException
import ua.zt.zturozklad.domain.model.AppSettings
import ua.zt.zturozklad.notification.NotificationHelper
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class ScheduleSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ZtuRozkladApp ?: return Result.success()
        val settings = app.settingsRepository.getCurrentSettings()

        if (!settings.backgroundSyncEnabled) {
            return Result.success()
        }

        if (settings.quietHoursEnabled && isQuietHour(LocalTime.now())) {
            return Result.success()
        }

        if (!app.credentialStore.hasCredentials() || app.credentialStore.isAuthMarkedInvalid()) {
            return Result.success()
        }

        return try {
            val changes = app.repository.syncNow(fromBackground = true)
            if (changes.isNotEmpty() && settings.notifyOnChanges) {
                NotificationHelper.showScheduleChanges(applicationContext, changes)
            }

            if (settings.notifyOnGrades && shouldSyncGradesNow(applicationContext)) {
                runCatching {
                    val (_, gradeChanges) = app.repository.syncSession()
                    markGradesSynced(applicationContext)
                    if (gradeChanges.isNotEmpty()) {
                        NotificationHelper.showGradeChanges(applicationContext, gradeChanges)
                    }
                }
            }
            Result.success()
        } catch (_: InvalidCredentialsException) {
            NotificationHelper.showAuthExpiredNotification(applicationContext)
            Result.success()
        } catch (_: NotAuthenticatedException) {
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }

    private fun isQuietHour(now: LocalTime): Boolean {
        val startQuiet = LocalTime.of(23, 0)
        val endQuiet = LocalTime.of(6, 30)
        return now.isAfter(startQuiet) || now.isBefore(endQuiet)
    }

    private fun shouldSyncGradesNow(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_WORKER, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_GRADES_SYNC, 0L)
        return System.currentTimeMillis() - last >= GRADES_MIN_INTERVAL_MS
    }

    private fun markGradesSynced(context: Context) {
        context.getSharedPreferences(PREFS_WORKER, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_GRADES_SYNC, System.currentTimeMillis())
            .apply()
    }

    companion object {
        private const val WORK_NAME = "ztu_schedule_periodic_sync"
        private const val PREFS_WORKER = "ztu_worker_meta"
        private const val KEY_LAST_GRADES_SYNC = "last_grades_sync"
        private const val GRADES_MIN_INTERVAL_MS = 2 * 60 * 60 * 1000L // раз на 2 години для економії батареї

        fun scheduleOrCancel(context: Context, settings: AppSettings, forceUpdate: Boolean = true) {
            val wm = WorkManager.getInstance(context)
            if (!settings.backgroundSyncEnabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }

            val interval = settings.syncIntervalMinutes.coerceAtLeast(15).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<ScheduleSyncWorker>(interval, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()

            val policy = if (forceUpdate) {
                ExistingPeriodicWorkPolicy.UPDATE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            }

            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                policy,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
