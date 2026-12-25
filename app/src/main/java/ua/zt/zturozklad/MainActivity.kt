package ua.zt.zturozklad

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import ua.zt.zturozklad.domain.model.ThemeMode
import ua.zt.zturozklad.ui.MainViewModel
import ua.zt.zturozklad.ui.changes.ChangesBottomSheet
import ua.zt.zturozklad.ui.components.AppIcons
import ua.zt.zturozklad.ui.documents.DocumentsScreen
import ua.zt.zturozklad.ui.fee.FeeScreen
import ua.zt.zturozklad.ui.groups.OtherGroupsScreen
import ua.zt.zturozklad.ui.login.LoginScreen
import ua.zt.zturozklad.ui.schedule.ScheduleScreen
import ua.zt.zturozklad.ui.session.SessionScreen
import ua.zt.zturozklad.ui.settings.SettingsScreen
import ua.zt.zturozklad.ui.theme.RozkladTheme
import ua.zt.zturozklad.ui.theme.ZtuRozkladTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
            val sessionSnapshot by viewModel.sessionSnapshot.collectAsStateWithLifecycle()
            val sessionScheduleSnapshot by viewModel.sessionScheduleSnapshot.collectAsStateWithLifecycle()
            val feeSnapshot by viewModel.feeSnapshot.collectAsStateWithLifecycle()
            val planSnapshot by viewModel.individualPlanSnapshot.collectAsStateWithLifecycle()
            val contractSnapshot by viewModel.contractSnapshot.collectAsStateWithLifecycle()
            val reserveSnapshot by viewModel.reservePlusSnapshot.collectAsStateWithLifecycle()
            val changes by viewModel.changes.collectAsStateWithLifecycle()
            val unreadChangesCount by viewModel.unreadChangesCount.collectAsStateWithLifecycle()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val systemDark = isSystemInDarkTheme()
            val lifecycleOwner = LocalLifecycleOwner.current
            var currentTab by rememberSaveable { mutableIntStateOf(0) } // 0=Розклад, 1=Сесія, 2=Оплата, 3=Документи, 4=Пошук
            var showSettings by rememberSaveable { mutableStateOf(false) }
            var showChangesSheet by rememberSaveable { mutableStateOf(false) }
            var forceReLogin by rememberSaveable { mutableStateOf(false) }

            // Тікер часу працює ТІЛЬКИ коли користувач на вкладці Розклад у foreground (0% ЦП на інших екранах)
            LaunchedEffect(lifecycleOwner, uiState.isLoggedIn, currentTab, showSettings) {
                if (!uiState.isLoggedIn || currentTab != 0 || showSettings) return@LaunchedEffect
                lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (isActive) {
                        viewModel.tickClock()
                        delay(30_000L)
                    }
                }
            }
            val isDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            val context = LocalContext.current
            var notificationsAllowed by remember {
                mutableStateOf(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                    } else {
                        true
                    }
                )
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                notificationsAllowed = granted
            }

            val reservePdfPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    // Читання й валідація PDF виконується у ViewModel на Dispatchers.IO (без блокування UI)
                    viewModel.uploadReservePlusPdfUri(uri)
                }
            }

            LaunchedEffect(uiState.isLoggedIn) {
                if (uiState.isLoggedIn && !notificationsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(uiState.actionFeedback) {
                val msg = uiState.actionFeedback
                if (!msg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                    viewModel.clearActionFeedback()
                }
            }

            // Тихе автопідвантаження даних, якщо кешу немає або він старший за 30 хв
            LaunchedEffect(currentTab, uiState.isLoggedIn) {
                if (!uiState.isLoggedIn) return@LaunchedEffect
                val staleMs = 30L * 60L * 1000L
                val now = System.currentTimeMillis()
                when (currentTab) {
                    1 -> {
                        val synced = sessionSnapshot?.syncedAtMillis ?: 0L
                        if (sessionSnapshot == null || now - synced > staleMs) {
                            viewModel.refreshSession(silent = true)
                        }
                    }
                    2 -> {
                        val synced = feeSnapshot?.syncedAtMillis ?: 0L
                        if (feeSnapshot == null || now - synced > staleMs) {
                            viewModel.refreshFee(silent = true)
                        }
                    }
                }
            }

            ZtuRozkladTheme(
                themeMode = settings.themeMode,
                colorPalette = settings.colorPalette,
                customAccentArgb = settings.customAccentArgb
            ) {
                val colors = RozkladTheme.colors

                when {
                    !uiState.isLoggedIn || forceReLogin -> {
                        LoginScreen(
                            isLoading = uiState.isLoggingIn,
                            errorMessage = uiState.loginError,
                            onLogin = { u, p ->
                                forceReLogin = false
                                viewModel.login(u, p)
                            }
                        )
                    }
                    showSettings -> {
                        BackHandler { showSettings = false }
                        SettingsScreen(
                            settings = settings,
                            profile = snapshot?.profile,
                            notificationsAllowed = notificationsAllowed,
                            onBack = { showSettings = false },
                            onSelectSubgroup = viewModel::setSubgroupFilter,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onSelectColorPalette = viewModel::setColorPalette,
                            onSelectCustomAccent = viewModel::setCustomAccentArgb,
                            onToggleBackgroundSync = { enabled ->
                                viewModel.setBackgroundSync(enabled)
                            },
                            onSelectSyncInterval = { mins ->
                                viewModel.setBackgroundSync(true, mins)
                            },
                            onToggleQuietHours = viewModel::setQuietHoursEnabled,
                            onToggleNotifyChanges = viewModel::setNotifyOnChanges,
                            onToggleNotifyGrades = viewModel::setNotifyOnGrades,
                            onToggleFirstLessonReminder = { enabled ->
                                viewModel.setFirstLessonReminder(enabled)
                            },
                            onSelectReminderMinutes = { mins ->
                                viewModel.setFirstLessonReminder(true, mins)
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onTestNotification = viewModel::sendTestReminderNotification,
                            onLogout = {
                                showSettings = false
                                currentTab = 0
                                viewModel.logout()
                            }
                        )
                    }
                    else -> {
                        Scaffold(
                            containerColor = colors.background,
                            snackbarHost = {
                                SnackbarHost(hostState = snackbarHostState) { data ->
                                    Snackbar(
                                        snackbarData = data,
                                        containerColor = colors.surfaceRaised,
                                        contentColor = colors.textPrimary,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                            },
                            bottomBar = {
                                QuietBottomBar(
                                    selectedTab = currentTab,
                                    onSelectTab = { currentTab = it }
                                )
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = innerPadding.calculateBottomPadding())
                            ) {
                                when (currentTab) {
                                    0 -> ScheduleScreen(
                                        snapshot = snapshot,
                                        sessionScheduleSnapshot = sessionScheduleSnapshot,
                                        settings = settings,
                                        uiState = uiState,
                                        currentTimeFlow = viewModel.currentTimeFlow,
                                        unreadChangesCount = unreadChangesCount,
                                        computeLiveStatus = viewModel::computeLiveStatus,
                                        onSelectWeek = viewModel::selectWeek,
                                        onSelectDay = viewModel::selectDay,
                                        onJumpToToday = { viewModel.jumpToToday() },
                                        onSelectSubgroup = viewModel::setSubgroupFilter,
                                        onRefresh = { viewModel.refreshSchedule(silent = false) },
                                        onRefreshSessionSchedule = { viewModel.refreshSessionSchedule(silent = false) },
                                        onOpenChanges = {
                                            viewModel.markAllChangesRead()
                                            showChangesSheet = true
                                        },
                                        onOpenSettings = { showSettings = true },
                                        onReLoginClick = { forceReLogin = true }
                                    )
                                    1 -> SessionScreen(
                                        snapshot = sessionSnapshot,
                                        scheduleSnapshot = snapshot,
                                        subgroupFilter = settings.subgroupFilter,
                                        isLoading = uiState.isSessionLoading,
                                        isOffline = uiState.isOfflineError,
                                        onRefresh = { viewModel.refreshSession(silent = false) },
                                        onAgreePoint = viewModel::agreeSessionPoint,
                                        onRemoveAgreement = viewModel::removeSessionAgreement,
                                        onOpenSettings = { showSettings = true }
                                    )
                                    2 -> FeeScreen(
                                        snapshot = feeSnapshot,
                                        isLoading = uiState.isFeeLoading,
                                        isOffline = uiState.isOfflineError,
                                        onRefresh = { viewModel.refreshFee(silent = false) },
                                        onCopied = viewModel::showFeedback,
                                        onOpenSettings = { showSettings = true }
                                    )
                                    3 -> DocumentsScreen(
                                        planSnapshot = planSnapshot,
                                        contractSnapshot = contractSnapshot,
                                        reserveSnapshot = reserveSnapshot,
                                        isLoading = uiState.isDocsLoading,
                                        isOffline = uiState.isOfflineError,
                                        isUploadingReserve = uiState.isUploadingReserve,
                                        isDownloadingFile = uiState.isDownloadingFile,
                                        onSelectSubTab = { sub ->
                                            val staleMs = 30L * 60L * 1000L
                                            val now = System.currentTimeMillis()
                                            val syncedAt = when (sub) {
                                                0 -> planSnapshot?.syncedAtMillis
                                                1 -> contractSnapshot?.syncedAtMillis
                                                else -> reserveSnapshot?.syncedAtMillis
                                            }
                                            if (syncedAt == null || now - syncedAt > staleMs) {
                                                viewModel.refreshDocumentsSection(sub, silent = true)
                                            }
                                        },
                                        onRefreshSubTab = { sub ->
                                            viewModel.refreshDocumentsSection(sub, silent = false)
                                        },
                                        onDownloadFile = { url, name ->
                                            viewModel.downloadFile(url, name) { file ->
                                                openDownloadedFile(file)
                                            }
                                        },
                                        onPickReservePdf = {
                                            reservePdfPicker.launch(arrayOf("application/pdf"))
                                        },
                                        onOpenSettings = { showSettings = true }
                                    )
                                    else -> {
                                        if (uiState.selectedOtherEntity != null) {
                                            BackHandler { viewModel.closeSelectedOtherEntity() }
                                        }
                                        OtherGroupsScreen(
                                            groups = uiState.otherGroupsList,
                                            groupsSyncedAt = uiState.otherGroupsSyncedAt,
                                            staff = uiState.otherStaffList,
                                            staffSyncedAt = uiState.otherStaffSyncedAt,
                                            recentEntities = uiState.recentOtherEntities,
                                            selectedEntity = uiState.selectedOtherEntity,
                                            selectedSchedule = uiState.selectedOtherSchedule,
                                            isLoadingGroups = uiState.isOtherGroupsLoading,
                                            isLoadingStaff = uiState.isOtherStaffLoading,
                                            isLoadingSchedule = uiState.isOtherScheduleLoading,
                                            isOffline = uiState.isOtherOffline,
                                            errorMessage = uiState.otherGroupsError,
                                            onEnsureLoaded = { kind -> viewModel.loadOtherDirectory(kind, force = false) },
                                            onRefreshDirectory = { kind -> viewModel.loadOtherDirectory(kind, force = true) },
                                            onSelectEntity = viewModel::openOtherEntity,
                                            onBackToList = viewModel::closeSelectedOtherEntity,
                                            onRefreshSelected = viewModel::refreshSelectedOtherEntity,
                                            onOpenSettings = { showSettings = true }
                                        )
                                    }
                                }
                            }
                        }

                        if (showChangesSheet) {
                            ChangesBottomSheet(
                                changes = changes,
                                onClear = viewModel::clearChanges,
                                onDismiss = { showChangesSheet = false }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun openDownloadedFile(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val mime = when {
            file.name.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
            file.name.endsWith(".docx", ignoreCase = true) ->
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            startActivity(Intent.createChooser(intent, "Відкрити документ"))
        }.onFailure {
            viewModel.showFeedback("Не знайдено програму для відкриття ${file.name}")
        }
    }
}

private data class NavTabItem(
    val label: String,
    val icon: ImageVector
)

@Composable
private fun QuietBottomBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    val colors = RozkladTheme.colors
    val items = remember {
        listOf(
            NavTabItem("Розклад", AppIcons.Calendar),
            NavTabItem("Сесія", AppIcons.Award),
            NavTabItem("Оплата", AppIcons.Wallet),
            NavTabItem("Док-ти", AppIcons.FileText),
            NavTabItem("Пошук", AppIcons.Users)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            items.forEachIndexed { idx, item ->
                val selected = idx == selectedTab
                val ink = if (selected) colors.accent else colors.textMuted
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(idx) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = ink,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = item.label,
                        color = ink,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                    )
                }
            }
        }
    }
}
