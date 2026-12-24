package ua.zt.zturozklad.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.zt.zturozklad.ZtuRozkladApp
import ua.zt.zturozklad.data.remote.InvalidCredentialsException
import ua.zt.zturozklad.data.remote.NotAuthenticatedException
import ua.zt.zturozklad.data.remote.OtherEntitySchedule
import ua.zt.zturozklad.data.remote.RozkladEntityKind
import ua.zt.zturozklad.data.remote.RozkladEntityRef
import ua.zt.zturozklad.data.security.SecurityValidators
import ua.zt.zturozklad.domain.model.AppSettings
import ua.zt.zturozklad.domain.model.ColorPaletteId
import ua.zt.zturozklad.domain.model.ContractSnapshot
import ua.zt.zturozklad.domain.model.FeeSnapshot
import ua.zt.zturozklad.domain.model.IndividualPlanSnapshot
import ua.zt.zturozklad.domain.model.LessonItem
import ua.zt.zturozklad.domain.model.ReservePlusSnapshot
import ua.zt.zturozklad.domain.model.ScheduleChange
import ua.zt.zturozklad.domain.model.ScheduleSnapshot
import ua.zt.zturozklad.domain.model.SessionScheduleSnapshot
import ua.zt.zturozklad.domain.model.SessionSnapshot
import ua.zt.zturozklad.domain.model.SubgroupFilter
import ua.zt.zturozklad.domain.model.ThemeMode
import ua.zt.zturozklad.notification.NotificationHelper
import ua.zt.zturozklad.widget.ScheduleWidgetProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class LiveLessonStatus(
    val lesson: LessonItem,
    val isInProgress: Boolean,
    val minutesRemainingOrUntil: Int,
    val progressFraction: Float
)

data class MainUiState(
    val isLoggedIn: Boolean = false,
    val isLoggingIn: Boolean = false,
    val loginError: String? = null,
    val authExpiredBanner: Boolean = false,
    val isSyncing: Boolean = false,
    val isSessionLoading: Boolean = false,
    val isSessionScheduleLoading: Boolean = false,
    val isFeeLoading: Boolean = false,
    val isDocsLoading: Boolean = false,
    val isUploadingReserve: Boolean = false,
    val isDownloadingFile: Boolean = false,
    val otherGroupsList: List<RozkladEntityRef> = emptyList(),
    val otherGroupsSyncedAt: Long? = null,
    val otherStaffList: List<RozkladEntityRef> = emptyList(),
    val otherStaffSyncedAt: Long? = null,
    val recentOtherEntities: List<RozkladEntityRef> = emptyList(),
    val selectedOtherEntity: RozkladEntityRef? = null,
    val selectedOtherSchedule: OtherEntitySchedule? = null,
    val isOtherGroupsLoading: Boolean = false,
    val isOtherStaffLoading: Boolean = false,
    val isOtherScheduleLoading: Boolean = false,
    val isOtherOffline: Boolean = false,
    val otherGroupsError: String? = null,
    val isOfflineError: Boolean = false,
    val syncMessage: String? = null,
    val actionFeedback: String? = null,
    val selectedWeekIndex: Int = 0,
    val selectedDayIndex: Int = 0,
    val hasInitializedSelection: Boolean = false,
    val currentDate: LocalDate = LocalDate.now()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ZtuRozkladApp
    private val repository = app.repository
    private val settingsRepo = app.settingsRepository
    private val credentialStore = app.credentialStore

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val snapshot: StateFlow<ScheduleSnapshot?> = repository.snapshotFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val sessionSnapshot: StateFlow<SessionSnapshot?> = repository.sessionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val sessionScheduleSnapshot: StateFlow<SessionScheduleSnapshot?> = repository.sessionScheduleFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val feeSnapshot: StateFlow<FeeSnapshot?> = repository.feeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val individualPlanSnapshot: StateFlow<IndividualPlanSnapshot?> = repository.individualPlanFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val contractSnapshot: StateFlow<ContractSnapshot?> = repository.contractsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val reservePlusSnapshot: StateFlow<ReservePlusSnapshot?> = repository.reservePlusFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val changes: StateFlow<List<ScheduleChange>> = repository.changesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadChangesCount: StateFlow<Int> = repository.unreadChangesCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val initialHasCredentials = credentialStore.hasCredentials()
    private val initialAuthInvalid = credentialStore.isAuthMarkedInvalid()

    private val _uiState = MutableStateFlow(
        MainUiState(
            isLoggedIn = initialHasCredentials,
            authExpiredBanner = initialAuthInvalid
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    // Окремий потік часу: 30-секундний тікер перемальовує ТІЛЬКИ ScheduleScreen, а не весь MainActivity
    private val _currentTime = MutableStateFlow(LocalTime.now())
    val currentTimeFlow: StateFlow<LocalTime> = _currentTime.asStateFlow()

    private var lastSemesterSignature: String? = null
    private var openEntityJob: Job? = null

    init {
        viewModelScope.launch {
            snapshot.collect { snap ->
                if (snap != null) {
                    val signature = snap.weeks.joinToString("|") { "${it.weekName}:${it.days.firstOrNull()?.isoDate}" }
                    val semesterChanged = lastSemesterSignature != null && lastSemesterSignature != signature
                    val indexOutOfBounds = _uiState.value.selectedWeekIndex !in snap.weeks.indices
                    lastSemesterSignature = signature

                    if (!_uiState.value.hasInitializedSelection || semesterChanged || indexOutOfBounds) {
                        jumpToToday(snap)
                    }
                }
            }
        }

        if (initialHasCredentials && !initialAuthInvalid) {
            refreshSchedule(silent = true)
        }
    }

    /**
     * Викликається з MainActivity лише коли додаток у foreground (STARTED) на вкладці Розклад —
     * нуль пробуджень ЦП у фоновому режимі та нуль зайвих рекомпозицій на інших вкладках.
     */
    fun tickClock() {
        val nowTime = LocalTime.now()
        val nowDate = LocalDate.now()
        _currentTime.value = nowTime
        if (nowDate != _uiState.value.currentDate) {
            _uiState.update { it.copy(currentDate = nowDate) }
            snapshot.value?.let { jumpToToday(it) }
        }
    }

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(loginError = "Введіть логін та пароль кабінету") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoggingIn = true, loginError = null) }
            try {
                val snap = repository.login(username, password)
                app.rescheduleBackgroundSync()
                _uiState.update {
                    it.copy(
                        isLoggedIn = true,
                        isLoggingIn = false,
                        loginError = null,
                        authExpiredBanner = false,
                        isOfflineError = false,
                        syncMessage = null
                    )
                }
                jumpToToday(snap)
            } catch (e: InvalidCredentialsException) {
                _uiState.update {
                    it.copy(
                        isLoggingIn = false,
                        loginError = e.message ?: "Невірний логін або пароль"
                    )
                }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(
                        isLoggingIn = false,
                        loginError = "Немає з'єднання з cabinet.ztu.edu.ua"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoggingIn = false,
                        loginError = e.message ?: "Помилка входу в кабінет"
                    )
                }
            }
        }
    }

    fun refreshSchedule(silent: Boolean = false) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    syncMessage = if (silent) it.syncMessage else null
                )
            }
            try {
                val detected = repository.syncNow(fromBackground = false)
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        isOfflineError = false,
                        authExpiredBanner = false,
                        syncMessage = when {
                            detected.isNotEmpty() -> "Оновлено · змін: ${detected.size}"
                            !silent -> "Розклад актуальний"
                            else -> null
                        }
                    )
                }
            } catch (_: InvalidCredentialsException) {
                handleAuthExpired()
                _uiState.update { it.copy(isSyncing = false) }
            } catch (_: NotAuthenticatedException) {
                _uiState.update { it.copy(isSyncing = false, isLoggedIn = false) }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        isOfflineError = true,
                        syncMessage = if (!silent) "Офлайн · показано збережену копію" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncMessage = if (!silent) (e.message ?: "Не вдалося оновити") else null
                    )
                }
            }
        }
    }

    fun refreshSession(silent: Boolean = false) {
        if (_uiState.value.isSessionLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSessionLoading = true) }
            try {
                repository.syncSession()
                _uiState.update { it.copy(isSessionLoading = false, isOfflineError = false) }
            } catch (_: InvalidCredentialsException) {
                handleAuthExpired()
                _uiState.update { it.copy(isSessionLoading = false) }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(
                        isSessionLoading = false,
                        isOfflineError = true,
                        actionFeedback = if (!silent) "Немає з'єднання · показано кеш" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSessionLoading = false,
                        actionFeedback = if (!silent) (e.message ?: "Помилка завантаження сесії") else null
                    )
                }
            }
        }
    }

    fun agreeSessionPoint(pointId: Long, choiceType: Int) {
        if (_uiState.value.isSessionLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSessionLoading = true) }
            try {
                repository.agreeSessionPoint(pointId, choiceType)
                val label = if (choiceType == 1) "Оцінку погоджено" else "Вибір збережено"
                _uiState.update { it.copy(isSessionLoading = false, actionFeedback = label) }
            } catch (_: InvalidCredentialsException) {
                handleAuthExpired()
                _uiState.update { it.copy(isSessionLoading = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSessionLoading = false,
                        actionFeedback = e.message ?: "Не вдалося зберегти вибір"
                    )
                }
            }
        }
    }

    fun removeSessionAgreement(agreementId: Long) {
        if (_uiState.value.isSessionLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSessionLoading = true) }
            try {
                repository.removeSessionAgreement(agreementId)
                _uiState.update { it.copy(isSessionLoading = false, actionFeedback = "Вибір скасовано") }
            } catch (_: InvalidCredentialsException) {
                handleAuthExpired()
                _uiState.update { it.copy(isSessionLoading = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSessionLoading = false,
                        actionFeedback = e.message ?: "Не вдалося скасувати вибір"
                    )
                }
            }
        }
    }

    fun refreshSessionSchedule(silent: Boolean = false) {
        if (_uiState.value.isSessionScheduleLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSessionScheduleLoading = true) }
            try {
                repository.syncSessionSchedule()
                _uiState.update { it.copy(isSessionScheduleLoading = false, isOfflineError = false) }
            } catch (_: InvalidCredentialsException) {
                handleAuthExpired()
                _uiState.update { it.copy(isSessionScheduleLoading = false) }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(
                        isSessionScheduleLoading = false,
                        isOfflineError = true,
                        actionFeedback = if (!silent) "Немає з'єднання" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSessionScheduleLoading = false,
                        actionFeedback = if (!silent) (e.message ?: "Не вдалося оновити розклад сесії") else null
                    )
                }
            }
        }
    }

    fun refreshFee(silent: Boolean = false) {
        if (_uiState.value.isFeeLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isFeeLoading = true) }
            try {
                repository.syncFee()
                _uiState.update { it.copy(isFeeLoading = false, isOfflineError = false) }
            } catch (_: InvalidCredentialsException) {
                handleAuthExpired()
                _uiState.update { it.copy(isFeeLoading = false) }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(
                        isFeeLoading = false,
                        isOfflineError = true,
                        actionFeedback = if (!silent) "Немає з'єднання · показано кеш" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isFeeLoading = false,
                        actionFeedback = if (!silent) (e.message ?: "Помилка завантаження оплати") else null
                    )
                }
            }
        }
    }

    fun refreshDocumentsSection(subTab: Int, silent: Boolean = false) {
        if (_uiState.value.isDocsLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDocsLoading = true) }
            try {
                when (subTab) {
                    0 -> repository.syncIndividualPlan()
                    1 -> repository.syncContracts()
                    else -> repository.syncReservePlus()
                }
                _uiState.update { it.copy(isDocsLoading = false, isOfflineError = false) }
            } catch (_: InvalidCredentialsException) {
                handleAuthExpired()
                _uiState.update { it.copy(isDocsLoading = false) }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(
                        isDocsLoading = false,
                        isOfflineError = true,
                        actionFeedback = if (!silent) "Немає з'єднання · показано кеш" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDocsLoading = false,
                        actionFeedback = if (!silent) (e.message ?: "Помилка завантаження документів") else null
                    )
                }
            }
        }
    }

    fun uploadReservePlusPdfUri(uri: Uri) {
        if (_uiState.value.isUploadingReserve) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingReserve = true) }
            try {
                val (fileName, bytes) = withContext(Dispatchers.IO) {
                    val resolver = app.contentResolver
                    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                        ?: "reserve-plus.pdf"

                    val maxBytes = SecurityValidators.MAX_PDF_UPLOAD_BYTES
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    resolver.openInputStream(uri)?.use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            total += read
                            if (total > maxBytes) {
                                throw IOException("Файл перевищує дозволений ліміт 15 МБ")
                            }
                            out.write(buf, 0, read)
                        }
                    } ?: throw IOException("Не вдалося відкрити вибраний файл")

                    val rawBytes = out.toByteArray()
                    if (!SecurityValidators.isValidPdfBytes(rawBytes)) {
                        throw IOException("Файл має бути коректним PDF розміром до 15 МБ")
                    }
                    name to rawBytes
                }

                repository.uploadReservePlusPdf(fileName, bytes)
                _uiState.update {
                    it.copy(
                        isUploadingReserve = false,
                        actionFeedback = "PDF завантажено в Резерв+"
                    )
                }
            } catch (_: InvalidCredentialsException) {
                handleAuthExpired()
                _uiState.update { it.copy(isUploadingReserve = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isUploadingReserve = false,
                        actionFeedback = e.message ?: "Не вдалося завантажити PDF"
                    )
                }
            }
        }
    }

    fun downloadFile(url: String, fileName: String, onReady: (File) -> Unit) {
        if (_uiState.value.isDownloadingFile) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingFile = true) }
            try {
                val file = repository.downloadCabinetFile(url, fileName)
                _uiState.update { it.copy(isDownloadingFile = false) }
                onReady(file)
            } catch (_: InvalidCredentialsException) {
                handleAuthExpired()
                _uiState.update { it.copy(isDownloadingFile = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDownloadingFile = false,
                        actionFeedback = e.message ?: "Не вдалося завантажити файл"
                    )
                }
            }
        }
    }

    fun clearActionFeedback() {
        _uiState.update { it.copy(actionFeedback = null) }
    }

    fun loadOtherDirectory(kind: RozkladEntityKind, force: Boolean = false) {
        val alreadyLoading = if (kind == RozkladEntityKind.GROUP) {
            _uiState.value.isOtherGroupsLoading
        } else {
            _uiState.value.isOtherStaffLoading
        }
        if (alreadyLoading) return

        viewModelScope.launch {
            // 1. Миттєво підтягуємо локальний кеш із Room (працює навіть без інтернету)
            val cachedRecent = repository.getRecentOtherEntities()
            val validCache = repository.getCachedDirectory(kind)?.takeIf { it.items.isNotEmpty() }
            if (validCache != null) {
                _uiState.update { state ->
                    if (kind == RozkladEntityKind.GROUP) {
                        state.copy(
                            otherGroupsList = validCache.items,
                            otherGroupsSyncedAt = validCache.syncedAtMillis,
                            recentOtherEntities = cachedRecent
                        )
                    } else {
                        state.copy(
                            otherStaffList = validCache.items,
                            otherStaffSyncedAt = validCache.syncedAtMillis,
                            recentOtherEntities = cachedRecent
                        )
                    }
                }
            } else if (cachedRecent.isNotEmpty()) {
                _uiState.update { it.copy(recentOtherEntities = cachedRecent) }
            }

            // Якщо не force і кеш свіжіший за 6 годин — не витрачаємо зайвий трафік
            val sixHoursMs = 6L * 60L * 60L * 1000L
            if (!force && validCache != null &&
                System.currentTimeMillis() - validCache.syncedAtMillis < sixHoursMs
            ) {
                return@launch
            }

            val hasValidCache = validCache != null

            _uiState.update { state ->
                if (kind == RozkladEntityKind.GROUP) {
                    state.copy(isOtherGroupsLoading = true, otherGroupsError = null)
                } else {
                    state.copy(isOtherStaffLoading = true, otherGroupsError = null)
                }
            }
            try {
                val fresh = if (kind == RozkladEntityKind.GROUP) {
                    app.otherGroupsClient.fetchGroupsList()
                } else {
                    app.otherGroupsClient.fetchStaffList()
                }
                if (fresh.items.isNotEmpty()) {
                    repository.saveDirectoryCache(kind, fresh)
                }
                _uiState.update { state ->
                    if (kind == RozkladEntityKind.GROUP) {
                        val effectiveItems = if (fresh.items.isNotEmpty()) fresh.items else state.otherGroupsList
                        val effectiveSyncedAt = if (fresh.items.isNotEmpty()) fresh.syncedAtMillis else state.otherGroupsSyncedAt
                        state.copy(
                            otherGroupsList = effectiveItems,
                            otherGroupsSyncedAt = effectiveSyncedAt,
                            isOtherGroupsLoading = false,
                            isOtherOffline = false,
                            otherGroupsError = if (effectiveItems.isEmpty()) "Список груп порожній" else null
                        )
                    } else {
                        val effectiveItems = if (fresh.items.isNotEmpty()) fresh.items else state.otherStaffList
                        val effectiveSyncedAt = if (fresh.items.isNotEmpty()) fresh.syncedAtMillis else state.otherStaffSyncedAt
                        state.copy(
                            otherStaffList = effectiveItems,
                            otherStaffSyncedAt = effectiveSyncedAt,
                            isOtherStaffLoading = false,
                            isOtherOffline = false,
                            otherGroupsError = if (effectiveItems.isEmpty()) "Список викладачів порожній" else null
                        )
                    }
                }
            } catch (_: IOException) {
                _uiState.update { state ->
                    state.copy(
                        isOtherGroupsLoading = if (kind == RozkladEntityKind.GROUP) false else state.isOtherGroupsLoading,
                        isOtherStaffLoading = if (kind == RozkladEntityKind.TEACHER) false else state.isOtherStaffLoading,
                        isOtherOffline = true,
                        otherGroupsError = if (!hasValidCache) "Немає з'єднання з rozklad.ztu.edu.ua" else null
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update { state ->
                    state.copy(
                        isOtherGroupsLoading = if (kind == RozkladEntityKind.GROUP) false else state.isOtherGroupsLoading,
                        isOtherStaffLoading = if (kind == RozkladEntityKind.TEACHER) false else state.isOtherStaffLoading,
                        otherGroupsError = if (!hasValidCache) (e.message ?: "Не вдалося завантажити список") else null
                    )
                }
            }
        }
    }

    fun openOtherEntity(entity: RozkladEntityRef) {
        openEntityJob?.cancel()
        openEntityJob = viewModelScope.launch {
            val updatedRecent = (listOf(entity) + _uiState.value.recentOtherEntities.filterNot { it.url == entity.url }).take(8)
            repository.saveRecentOtherEntities(updatedRecent)

            // 1. Миттєво показуємо кешований розклад цієї групи/викладача, якщо вже відкривали його раніше
            val cachedSched = repository.getCachedOtherSchedule(entity.url)
            _uiState.update {
                it.copy(
                    selectedOtherEntity = entity,
                    selectedOtherSchedule = cachedSched,
                    recentOtherEntities = updatedRecent,
                    isOtherScheduleLoading = true,
                    otherGroupsError = null
                )
            }

            // 2. Оновлюємо з мережі
            try {
                val fresh = app.otherGroupsClient.fetchEntitySchedule(entity)
                if (fresh.weeks.isNotEmpty()) {
                    repository.saveOtherSchedule(entity.url, fresh)
                }
                _uiState.update {
                    val effective = if (fresh.weeks.isNotEmpty()) fresh else cachedSched
                    it.copy(
                        selectedOtherSchedule = effective,
                        isOtherScheduleLoading = false,
                        isOtherOffline = false,
                        otherGroupsError = if (effective == null || effective.weeks.isEmpty()) "Розклад порожній" else null
                    )
                }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(
                        isOtherScheduleLoading = false,
                        isOtherOffline = true,
                        otherGroupsError = if (cachedSched == null) "Немає з'єднання з інтернетом" else null
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isOtherScheduleLoading = false,
                        otherGroupsError = if (cachedSched == null) (e.message ?: "Не вдалося завантажити розклад") else null
                    )
                }
            }
        }
    }

    fun refreshSelectedOtherEntity() {
        val entity = _uiState.value.selectedOtherEntity ?: return
        openOtherEntity(entity)
    }

    fun closeSelectedOtherEntity() {
        openEntityJob?.cancel()
        _uiState.update {
            it.copy(
                selectedOtherEntity = null,
                selectedOtherSchedule = null,
                isOtherScheduleLoading = false,
                otherGroupsError = null
            )
        }
    }

    fun showFeedback(message: String) {
        _uiState.update { it.copy(actionFeedback = message) }
    }

    private fun handleAuthExpired() {
        _uiState.update {
            it.copy(
                authExpiredBanner = true,
                syncMessage = "Сесія кабінету завершилась"
            )
        }
    }

    fun selectWeek(index: Int) {
        val weeks = snapshot.value?.weeks.orEmpty()
        if (index !in weeks.indices) return
        val newDays = weeks[index].days
        val safeDay = _uiState.value.selectedDayIndex.coerceIn(0, (newDays.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(selectedWeekIndex = index, selectedDayIndex = safeDay)
        }
    }

    fun selectDay(index: Int) {
        _uiState.update { it.copy(selectedDayIndex = index) }
    }

    fun jumpToToday(snapOverride: ScheduleSnapshot? = null) {
        val snap = snapOverride ?: snapshot.value ?: return
        if (snap.weeks.isEmpty()) return

        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        var targetWeek = -1
        var targetDay = -1

        for ((wIdx, week) in snap.weeks.withIndex()) {
            val dIdx = week.days.indexOfFirst { it.isoDate == todayIso }
            if (dIdx >= 0) {
                targetWeek = wIdx
                targetDay = dIdx
                break
            }
        }

        if (targetWeek < 0) {
            targetWeek = snap.weeks.indexOfFirst { it.isActiveFromServer }.takeIf { it >= 0 }
                ?: (snap.weeks.size - 1)
            val days = snap.weeks[targetWeek].days
            val dowIndex = (LocalDate.now().dayOfWeek.value - 1).coerceIn(0, (days.size - 1).coerceAtLeast(0))
            targetDay = dowIndex
        }

        _uiState.update {
            it.copy(
                selectedWeekIndex = targetWeek,
                selectedDayIndex = targetDay,
                hasInitializedSelection = true
            )
        }
    }

    fun setSubgroupFilter(filter: SubgroupFilter) {
        viewModelScope.launch {
            settingsRepo.setSubgroupFilter(filter)
            repository.rescheduleFirstLessonReminder()
            ScheduleWidgetProvider.updateAllWidgetsAsync(app)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepo.setThemeMode(mode)
            ScheduleWidgetProvider.updateAllWidgetsAsync(app)
        }
    }

    fun setColorPalette(palette: ColorPaletteId) {
        viewModelScope.launch {
            settingsRepo.setColorPalette(palette)
            ScheduleWidgetProvider.updateAllWidgetsAsync(app)
        }
    }

    fun setCustomAccentArgb(argb: Long) {
        viewModelScope.launch {
            settingsRepo.setCustomAccentArgb(argb)
            ScheduleWidgetProvider.updateAllWidgetsAsync(app)
        }
    }

    fun setBackgroundSync(enabled: Boolean, intervalMinutes: Int? = null) {
        viewModelScope.launch {
            settingsRepo.setBackgroundSync(enabled, intervalMinutes)
            app.rescheduleBackgroundSync(forceUpdate = true)
        }
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setQuietHoursEnabled(enabled) }
    }

    fun setNotifyOnChanges(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setNotifyOnChanges(enabled) }
    }

    fun setNotifyOnGrades(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setNotifyOnGrades(enabled) }
    }

    fun setFirstLessonReminder(enabled: Boolean, minutesBefore: Int? = null) {
        viewModelScope.launch {
            settingsRepo.setFirstLessonReminder(enabled, minutesBefore)
            repository.rescheduleFirstLessonReminder()
        }
    }

    fun sendTestReminderNotification() {
        NotificationHelper.showFirstLessonReminder(
            context = app,
            startTime = "08:30",
            title = "Тестове нагадування",
            location = "Перевірка сповіщень",
            minutesBefore = settings.value.reminderMinutesBefore
        )
    }

    fun markAllChangesRead() {
        viewModelScope.launch { repository.markAllChangesRead() }
    }

    fun clearChanges() {
        viewModelScope.launch { repository.clearChanges() }
    }

    fun logout() {
        openEntityJob?.cancel()
        viewModelScope.launch {
            repository.logout()
            lastSemesterSignature = null
            app.rescheduleBackgroundSync(forceUpdate = true)
            _uiState.value = MainUiState(isLoggedIn = false)
        }
    }

    fun computeLiveStatus(
        lessons: List<LessonItem>,
        isToday: Boolean,
        now: LocalTime = _currentTime.value
    ): LiveLessonStatus? {
        if (!isToday || lessons.isEmpty()) return null
        val nowMin = now.hour * 60 + now.minute

        val timed = lessons.mapNotNull { lesson ->
            val start = parseMinutes(lesson.startTime) ?: return@mapNotNull null
            val end = parseMinutes(lesson.endTime) ?: (start + 80)
            Triple(lesson, start, end)
        }.sortedBy { it.second }

        val active = timed.firstOrNull { nowMin in it.second until it.third }
        if (active != null) {
            val total = (active.third - active.second).coerceAtLeast(1)
            val elapsed = (nowMin - active.second).coerceIn(0, total)
            return LiveLessonStatus(
                lesson = active.first,
                isInProgress = true,
                minutesRemainingOrUntil = (active.third - nowMin).coerceAtLeast(1),
                progressFraction = elapsed.toFloat() / total.toFloat()
            )
        }

        val upcoming = timed.firstOrNull { it.second > nowMin }
        if (upcoming != null) {
            return LiveLessonStatus(
                lesson = upcoming.first,
                isInProgress = false,
                minutesRemainingOrUntil = upcoming.second - nowMin,
                progressFraction = 0f
            )
        }

        return null
    }

    private fun parseMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }
}
