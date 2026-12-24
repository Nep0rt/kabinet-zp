package ua.zt.zturozklad

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import ua.zt.zturozklad.data.ScheduleRepository
import ua.zt.zturozklad.data.local.ScheduleDatabase
import ua.zt.zturozklad.data.local.SettingsRepository
import ua.zt.zturozklad.data.remote.CabinetAuthClient
import ua.zt.zturozklad.data.remote.CabinetCookieJar
import ua.zt.zturozklad.data.remote.RozkladOtherGroupsClient
import ua.zt.zturozklad.data.security.HostAllowlistInterceptor
import ua.zt.zturozklad.data.security.SecureCredentialStore
import ua.zt.zturozklad.notification.NotificationHelper
import ua.zt.zturozklad.worker.ScheduleSyncWorker
import java.io.File
import java.util.concurrent.TimeUnit

class ZtuRozkladApp : Application() {

    internal val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var credentialStore: SecureCredentialStore
        private set
    lateinit var sharedCookieJar: CabinetCookieJar
        private set
    lateinit var sharedHttpClient: OkHttpClient
        private set
    lateinit var authClient: CabinetAuthClient
        private set
    lateinit var otherGroupsClient: RozkladOtherGroupsClient
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var repository: ScheduleRepository
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)

        credentialStore = SecureCredentialStore(this)
        sharedCookieJar = CabinetCookieJar(credentialStore)
        sharedHttpClient = OkHttpClient.Builder()
            .cookieJar(sharedCookieJar)
            .addNetworkInterceptor(HostAllowlistInterceptor())
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .connectionPool(ConnectionPool(4, 2, TimeUnit.MINUTES))
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()

        authClient = CabinetAuthClient(credentialStore, sharedCookieJar, sharedHttpClient)
        otherGroupsClient = RozkladOtherGroupsClient(credentialStore, sharedCookieJar, sharedHttpClient)
        settingsRepository = SettingsRepository(this)
        val db = ScheduleDatabase.getInstance(this)
        repository = ScheduleRepository(
            context = this,
            dataSource = authClient,
            authClient = authClient,
            otherGroupsClient = otherGroupsClient,
            dao = db.scheduleDao(),
            settingsRepository = settingsRepository,
            credentialStore = credentialStore
        )

        rescheduleBackgroundSync(forceUpdate = false)
        cleanupOldDownloadCache()
    }

    fun rescheduleBackgroundSync(forceUpdate: Boolean = false) {
        appScope.launch {
            val settings = settingsRepository.getCurrentSettings()
            if (credentialStore.hasCredentials() && !credentialStore.isAuthMarkedInvalid()) {
                ScheduleSyncWorker.scheduleOrCancel(this@ZtuRozkladApp, settings, forceUpdate = forceUpdate)
            } else {
                ScheduleSyncWorker.cancel(this@ZtuRozkladApp)
            }
        }
    }

    /**
     * Видаляє тимчасові PDF/DOCX файли старші за 7 днів, щоб кеш не займав місце на пристрої.
     */
    private fun cleanupOldDownloadCache() {
        appScope.launch {
            val dir = File(cacheDir, "downloads")
            if (!dir.exists()) return@launch
            val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) {
                    runCatching { file.delete() }
                }
            }
        }
    }
}
