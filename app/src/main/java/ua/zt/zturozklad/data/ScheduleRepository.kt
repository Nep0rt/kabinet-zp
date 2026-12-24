package ua.zt.zturozklad.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ua.zt.zturozklad.data.local.CabinetSectionCacheEntity
import ua.zt.zturozklad.data.local.ChangeLogEntity
import ua.zt.zturozklad.data.local.ScheduleCacheEntity
import ua.zt.zturozklad.data.local.ScheduleDao
import ua.zt.zturozklad.data.local.SettingsRepository
import ua.zt.zturozklad.data.remote.CabinetAuthClient
import ua.zt.zturozklad.data.remote.OtherEntitySchedule
import ua.zt.zturozklad.data.remote.RozkladDirectoryCache
import ua.zt.zturozklad.data.remote.RozkladEntityKind
import ua.zt.zturozklad.data.remote.RozkladEntityRef
import ua.zt.zturozklad.data.remote.RozkladOtherGroupsClient
import ua.zt.zturozklad.data.remote.ScheduleDataSource
import ua.zt.zturozklad.data.security.SecureCredentialStore
import ua.zt.zturozklad.data.security.SecurityValidators
import ua.zt.zturozklad.domain.diff.ScheduleDiffEngine
import ua.zt.zturozklad.domain.diff.SessionDiffEngine
import ua.zt.zturozklad.domain.model.ChangeKind
import ua.zt.zturozklad.domain.model.ContractSnapshot
import ua.zt.zturozklad.domain.model.FeeSnapshot
import ua.zt.zturozklad.domain.model.GradeChange
import ua.zt.zturozklad.domain.model.IndividualPlanSnapshot
import ua.zt.zturozklad.domain.model.ReservePlusSnapshot
import ua.zt.zturozklad.domain.model.ScheduleChange
import ua.zt.zturozklad.domain.model.ScheduleSnapshot
import ua.zt.zturozklad.domain.model.SessionScheduleSnapshot
import ua.zt.zturozklad.domain.model.SessionSnapshot
import ua.zt.zturozklad.notification.FirstLessonAlarmScheduler
import ua.zt.zturozklad.widget.ScheduleWidgetProvider
import java.io.File
import java.util.concurrent.atomic.AtomicReference

class ScheduleRepository(
    private val context: Context,
    private val dataSource: ScheduleDataSource,
    private val authClient: CabinetAuthClient,
    private val otherGroupsClient: RozkladOtherGroupsClient,
    private val dao: ScheduleDao,
    private val settingsRepository: SettingsRepository,
    private val credentialStore: SecureCredentialStore
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Легкий in-memory кеш поточного снапшота, щоб віджет та будильник не розшифровували/парсили JSON повторно
    private val inMemorySnapshot = AtomicReference<ScheduleSnapshot?>(null)

    val snapshotFlow: Flow<ScheduleSnapshot?> = dao.observeCache()
        .distinctUntilChanged()
        .map { entity ->
            val decoded = entity?.let {
                val plain = credentialStore.decryptSectionPayload(KEY_SCHEDULE_SNAPSHOT, it.snapshotJson)
                    ?: return@let null
                runCatching { json.decodeFromString<ScheduleSnapshot>(plain) }.getOrNull()
            }
            inMemorySnapshot.set(decoded)
            decoded
        }

    val sessionFlow: Flow<SessionSnapshot?> = observeSection(KEY_SESSION)
    val sessionScheduleFlow: Flow<SessionScheduleSnapshot?> = observeSection(KEY_SESSION_SCHEDULE)
    val feeFlow: Flow<FeeSnapshot?> = observeSection(KEY_FEE)
    val individualPlanFlow: Flow<IndividualPlanSnapshot?> = observeSection(KEY_PLAN)
    val contractsFlow: Flow<ContractSnapshot?> = observeSection(KEY_CONTRACTS)
    val reservePlusFlow: Flow<ReservePlusSnapshot?> = observeSection(KEY_RESERVE)

    val changesFlow: Flow<List<ScheduleChange>> = dao.observeChanges().map { list ->
        list.map { e ->
            ScheduleChange(
                id = e.id,
                dateLabel = e.dateLabel,
                isoDate = e.isoDate,
                dayName = e.dayName,
                lessonTitle = e.lessonTitle,
                kind = runCatching { ChangeKind.valueOf(e.kind) }.getOrDefault(ChangeKind.ADDED),
                summary = e.summary,
                detectedAtMillis = e.detectedAtMillis
            )
        }
    }

    val unreadChangesCountFlow: Flow<Int> = dao.observeUnreadCount()

    suspend fun getCachedSnapshot(): ScheduleSnapshot? {
        inMemorySnapshot.get()?.let { return it }
        val entity = dao.getCache() ?: return null
        val plain = credentialStore.decryptSectionPayload(KEY_SCHEDULE_SNAPSHOT, entity.snapshotJson) ?: return null
        val decoded = runCatching { json.decodeFromString<ScheduleSnapshot>(plain) }.getOrNull()
        inMemorySnapshot.set(decoded)
        return decoded
    }

    suspend fun login(username: String, password: String): ScheduleSnapshot {
        val snapshot = dataSource.loginAndFetch(username, password)
        saveSnapshot(snapshot)
        rescheduleFirstLessonReminder(snapshot)
        return snapshot
    }

    suspend fun syncNow(fromBackground: Boolean = false): List<ScheduleChange> {
        val previous = getCachedSnapshot()
        // У фоні не робимо зайвий GET /student/student/get-student, якщо профіль вже є
        val profileHint = if (fromBackground) previous?.profile else null
        val fresh = authClient.fetchLatest(cachedProfile = profileHint)
        val settings = settingsRepository.getCurrentSettings()

        val changes = if (previous != null) {
            ScheduleDiffEngine.computeChanges(
                oldSnapshot = previous,
                newSnapshot = fresh,
                subgroupFilter = settings.subgroupFilter
            )
        } else {
            emptyList()
        }

        saveSnapshot(fresh)

        if (changes.isNotEmpty()) {
            dao.insertChanges(
                changes.map { c ->
                    ChangeLogEntity(
                        id = c.id,
                        dateLabel = c.dateLabel,
                        isoDate = c.isoDate,
                        dayName = c.dayName,
                        lessonTitle = c.lessonTitle,
                        kind = c.kind.name,
                        summary = c.summary,
                        detectedAtMillis = c.detectedAtMillis,
                        isRead = !fromBackground
                    )
                }
            )
            dao.trimOldChanges(100)
        }

        rescheduleFirstLessonReminder(fresh)
        return changes
    }

    suspend fun syncSession(): Pair<SessionSnapshot, List<GradeChange>> {
        val previous = getSection<SessionSnapshot>(KEY_SESSION)
        val fresh = authClient.fetchSession()
        val gradeChanges = if (previous != null) {
            SessionDiffEngine.computeGradeChanges(previous, fresh)
        } else {
            emptyList()
        }
        saveSection(KEY_SESSION, fresh, fresh.syncedAtMillis)
        return fresh to gradeChanges
    }

    suspend fun agreeSessionPoint(pointId: Long, choiceType: Int): SessionSnapshot {
        val updated = authClient.agreeSessionPoint(pointId, choiceType)
        saveSection(KEY_SESSION, updated, updated.syncedAtMillis)
        return updated
    }

    suspend fun removeSessionAgreement(agreementId: Long): SessionSnapshot {
        val updated = authClient.removeSessionAgreement(agreementId)
        saveSection(KEY_SESSION, updated, updated.syncedAtMillis)
        return updated
    }

    suspend fun syncSessionSchedule(): SessionScheduleSnapshot {
        val fresh = authClient.fetchSessionSchedule()
        saveSection(KEY_SESSION_SCHEDULE, fresh, fresh.syncedAtMillis)
        return fresh
    }

    suspend fun syncFee(): FeeSnapshot {
        val fresh = authClient.fetchFee()
        saveSection(KEY_FEE, fresh, fresh.syncedAtMillis)
        return fresh
    }

    suspend fun syncIndividualPlan(): IndividualPlanSnapshot {
        val fresh = authClient.fetchIndividualPlan()
        saveSection(KEY_PLAN, fresh, fresh.syncedAtMillis)
        return fresh
    }

    suspend fun syncContracts(): ContractSnapshot {
        val fresh = authClient.fetchContracts()
        saveSection(KEY_CONTRACTS, fresh, fresh.syncedAtMillis)
        return fresh
    }

    suspend fun syncReservePlus(): ReservePlusSnapshot {
        val fresh = authClient.fetchReservePlus()
        saveSection(KEY_RESERVE, fresh, fresh.syncedAtMillis)
        return fresh
    }

    suspend fun uploadReservePlusPdf(fileName: String, bytes: ByteArray): ReservePlusSnapshot {
        val fresh = authClient.uploadReservePlusPdf(fileName, bytes)
        saveSection(KEY_RESERVE, fresh, fresh.syncedAtMillis)
        return fresh
    }

    suspend fun downloadCabinetFile(url: String, fileName: String): File {
        val dir = File(context.cacheDir, "downloads")
        return authClient.downloadFile(url, fileName, dir)
    }

    // === Офлайн-кеш для вкладки «Групи / Викладачі» ===

    suspend fun getCachedDirectory(kind: RozkladEntityKind): RozkladDirectoryCache? {
        val key = if (kind == RozkladEntityKind.GROUP) KEY_OTHER_GROUPS else KEY_OTHER_STAFF
        return getSection(key)
    }

    suspend fun saveDirectoryCache(kind: RozkladEntityKind, cache: RozkladDirectoryCache) {
        if (cache.items.isEmpty()) return
        val key = if (kind == RozkladEntityKind.GROUP) KEY_OTHER_GROUPS else KEY_OTHER_STAFF
        saveSection(key, cache, cache.syncedAtMillis)
    }

    suspend fun getRecentOtherEntities(): List<RozkladEntityRef> {
        return getSection<List<RozkladEntityRef>>(KEY_OTHER_RECENT).orEmpty()
    }

    suspend fun saveRecentOtherEntities(items: List<RozkladEntityRef>) {
        saveSection(KEY_OTHER_RECENT, items.take(8), System.currentTimeMillis())
    }

    suspend fun getCachedOtherSchedule(url: String): OtherEntitySchedule? {
        val stableKey = "other_sched_${SecurityValidators.stableCacheKeyHash(url)}"
        return getSection(stableKey)
    }

    suspend fun saveOtherSchedule(url: String, schedule: OtherEntitySchedule) {
        if (schedule.weeks.isEmpty()) return
        val stableKey = "other_sched_${SecurityValidators.stableCacheKeyHash(url)}"
        saveSection(stableKey, schedule, schedule.syncedAtMillis)
        dao.trimOtherSchedulesCache(20)
    }

    suspend fun markAllChangesRead() {
        dao.markAllChangesRead()
    }

    suspend fun clearChanges() {
        dao.clearChanges()
    }

    suspend fun rescheduleFirstLessonReminder(snapshotOverride: ScheduleSnapshot? = null) {
        val snap = snapshotOverride ?: getCachedSnapshot()
        val settings = settingsRepository.getCurrentSettings()
        FirstLessonAlarmScheduler.reschedule(context, snap, settings)
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        authClient.logoutLocal()
        otherGroupsClient.resetSessionState()
        inMemorySnapshot.set(null)
        dao.clearCache()
        dao.clearSections()
        dao.clearChanges()
        // Видаляємо всі завантажені PDF/DOCX файли (договори, Резерв+, план) при виході з акаунта
        runCatching {
            File(context.cacheDir, "downloads").deleteRecursively()
            context.getSharedPreferences("ztu_worker_meta", Context.MODE_PRIVATE).edit().clear().apply()
        }
        FirstLessonAlarmScheduler.cancel(context)
        ScheduleWidgetProvider.updateAllWidgetsAsync(context)
    }

    private suspend fun saveSnapshot(snapshot: ScheduleSnapshot) {
        inMemorySnapshot.set(snapshot)
        val plain = json.encodeToString(snapshot)
        val encrypted = credentialStore.encryptSectionPayload(KEY_SCHEDULE_SNAPSHOT, plain)
        dao.upsertCache(
            ScheduleCacheEntity(
                id = 1,
                snapshotJson = encrypted,
                updatedAtMillis = snapshot.syncedAtMillis
            )
        )
        ScheduleWidgetProvider.updateAllWidgetsAsync(context)
    }

    // distinctUntilChanged() до розшифровки не дає Room повторно дешифрувати інші секції
    // при оновленні непов'язаного рядка у таблиці cabinet_section_cache
    private inline fun <reified T> observeSection(key: String): Flow<T?> =
        dao.observeSection(key)
            .distinctUntilChanged()
            .map { entity ->
                entity?.let {
                    val plain = credentialStore.decryptSectionPayload(key, it.payloadJson) ?: return@let null
                    runCatching { json.decodeFromString<T>(plain) }.getOrNull()
                }
            }

    private suspend inline fun <reified T> getSection(key: String): T? {
        val entity = dao.getSection(key) ?: return null
        val plain = credentialStore.decryptSectionPayload(key, entity.payloadJson) ?: return null
        return runCatching { json.decodeFromString<T>(plain) }.getOrNull()
    }

    private suspend inline fun <reified T> saveSection(key: String, value: T, timestamp: Long) {
        val plain = json.encodeToString(value)
        val encrypted = credentialStore.encryptSectionPayload(key, plain)
        dao.upsertSection(
            CabinetSectionCacheEntity(
                sectionKey = key,
                payloadJson = encrypted,
                updatedAtMillis = timestamp
            )
        )
    }

    companion object {
        private const val KEY_SCHEDULE_SNAPSHOT = "schedule_snapshot"
        private const val KEY_SESSION = "session"
        private const val KEY_SESSION_SCHEDULE = "session_schedule"
        private const val KEY_FEE = "fee"
        private const val KEY_PLAN = "individual_plan"
        private const val KEY_CONTRACTS = "contracts"
        private const val KEY_RESERVE = "reserve_plus"
        private const val KEY_OTHER_GROUPS = "other_groups_dir"
        private const val KEY_OTHER_STAFF = "other_staff_dir"
        private const val KEY_OTHER_RECENT = "other_recent_refs"
    }
}
