package ua.zt.zturozklad.ui.schedule

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ua.zt.zturozklad.data.security.SecurityValidators
import ua.zt.zturozklad.domain.model.AppSettings
import ua.zt.zturozklad.domain.model.LessonItem
import ua.zt.zturozklad.domain.model.LessonLink
import ua.zt.zturozklad.domain.model.LessonType
import ua.zt.zturozklad.domain.model.ScheduleDay
import ua.zt.zturozklad.domain.model.ScheduleSnapshot
import ua.zt.zturozklad.domain.model.ScheduleWeek
import ua.zt.zturozklad.domain.model.SessionScheduleSnapshot
import ua.zt.zturozklad.domain.model.SubgroupFilter
import ua.zt.zturozklad.ui.LiveLessonStatus
import ua.zt.zturozklad.ui.MainUiState
import ua.zt.zturozklad.ui.components.AppIcons
import ua.zt.zturozklad.ui.components.OfflineCacheBanner
import ua.zt.zturozklad.ui.theme.RozkladTheme
import ua.zt.zturozklad.ui.theme.UnslopEasing
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val URL_REGEX = Regex("""https?://[^\s<>"]+""")
private val SCHEDULE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    snapshot: ScheduleSnapshot?,
    sessionScheduleSnapshot: SessionScheduleSnapshot?,
    settings: AppSettings,
    uiState: MainUiState,
    currentTimeFlow: StateFlow<LocalTime>,
    unreadChangesCount: Int,
    computeLiveStatus: (List<LessonItem>, Boolean, LocalTime) -> LiveLessonStatus?,
    onSelectWeek: (Int) -> Unit,
    onSelectDay: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onSelectSubgroup: (SubgroupFilter) -> Unit,
    onRefresh: () -> Unit,
    onRefreshSessionSchedule: () -> Unit,
    onOpenChanges: () -> Unit,
    onOpenSettings: () -> Unit,
    onReLoginClick: () -> Unit
) {
    val colors = RozkladTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scheduleMode by rememberSaveable { mutableIntStateOf(0) } // 0 = Пари, 1 = Розклад сесії

    LaunchedEffect(scheduleMode) {
        if (scheduleMode == 1 && sessionScheduleSnapshot == null) {
            onRefreshSessionSchedule()
        }
    }

    val weeks = snapshot?.weeks.orEmpty()
    val currentWeek: ScheduleWeek? = weeks.getOrNull(uiState.selectedWeekIndex)
    val days = currentWeek?.days.orEmpty()
    val todayIso = remember(uiState.currentDate) {
        uiState.currentDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    }

    val openUrl: (String) -> Unit = remember(context) {
        { url ->
            if (SecurityValidators.isSafeExternalWebUrl(url)) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())))
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        // 1. Верхня панель: група, контекст оновлення, зміни, налаштування
        TopHeader(
            groupName = snapshot?.profile?.groupName?.takeIf { it.isNotBlank() } ?: "Розклад",
            syncedAtMillis = snapshot?.syncedAtMillis,
            isOffline = uiState.isOfflineError,
            isSyncing = uiState.isSyncing || uiState.isSessionScheduleLoading,
            unreadChangesCount = unreadChangesCount,
            onOpenChanges = onOpenChanges,
            onOpenSettings = onOpenSettings
        )

        // Перемикач Пари / Розклад сесії
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .border(1.dp, colors.hairline, RoundedCornerShape(10.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf("Пари", "Розклад сесії").forEachIndexed { idx, label ->
                val selected = scheduleMode == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) colors.surfaceRaised else Color.Transparent)
                        .clickable { scheduleMode = idx }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) colors.textPrimary else colors.textMuted,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Банер, якщо сесія/пароль перестали діяти
        if (uiState.authExpiredBanner) {
            Surface(
                color = colors.negative.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, colors.negative.copy(alpha = 0.28f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable { onReLoginClick() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Потрібен повторний вхід у кабінет",
                        color = colors.negative,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Оновити",
                        color = colors.negative,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Офлайн-банер із точним часом кешування (окремо для Пари / Розклад сесії)
        val offlineSyncedAt = if (scheduleMode == 1) sessionScheduleSnapshot?.syncedAtMillis else snapshot?.syncedAtMillis
        if (uiState.isOfflineError && offlineSyncedAt != null && !uiState.authExpiredBanner) {
            OfflineCacheBanner(
                syncedAtMillis = offlineSyncedAt,
                onRetry = if (scheduleMode == 1) onRefreshSessionSchedule else onRefresh,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (scheduleMode == 1) {
            HorizontalDivider(thickness = 1.dp, color = colors.hairline)
            PullToRefreshBox(
                isRefreshing = uiState.isSessionScheduleLoading,
                onRefresh = onRefreshSessionSchedule,
                modifier = Modifier.fillMaxSize()
            ) {
                SessionSchedulePane(
                    snapshot = sessionScheduleSnapshot,
                    isLoading = uiState.isSessionScheduleLoading
                )
            }
        } else if (currentWeek != null) {
            WeekBar(
                week = currentWeek,
                weekIndex = uiState.selectedWeekIndex,
                totalWeeks = weeks.size,
                isViewingToday = days.getOrNull(uiState.selectedDayIndex)?.isoDate == todayIso,
                onPrevWeek = { onSelectWeek(uiState.selectedWeekIndex - 1) },
                onNextWeek = { onSelectWeek(uiState.selectedWeekIndex + 1) },
                onJumpToToday = onJumpToToday
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 3. Смуга днів тижня (Пн..Нд)
            DayStrip(
                days = days,
                selectedDayIndex = uiState.selectedDayIndex,
                todayIso = todayIso,
                subgroupFilter = settings.subgroupFilter,
                onSelectDay = onSelectDay
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 4. Сегментований перемикач підгрупи
            SubgroupRow(
                selected = settings.subgroupFilter,
                syncMessage = uiState.syncMessage,
                onSelect = onSelectSubgroup
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.hairline)

            // 5. Контент дня зі свайпом та pull-to-refresh
            val pagerState = rememberPagerState(
                initialPage = uiState.selectedDayIndex.coerceIn(0, (days.size - 1).coerceAtLeast(0)),
                pageCount = { days.size.coerceAtLeast(1) }
            )

            LaunchedEffect(uiState.selectedDayIndex, uiState.selectedWeekIndex, days.size) {
                val target = uiState.selectedDayIndex.coerceIn(0, (days.size - 1).coerceAtLeast(0))
                if (pagerState.currentPage != target && target < pagerState.pageCount) {
                    pagerState.animateScrollToPage(
                        page = target,
                        animationSpec = tween(durationMillis = 220, easing = UnslopEasing)
                    )
                }
            }

            LaunchedEffect(pagerState.settledPage) {
                if (pagerState.settledPage != uiState.selectedDayIndex && pagerState.settledPage in days.indices) {
                    onSelectDay(pagerState.settledPage)
                }
            }

            PullToRefreshBox(
                isRefreshing = uiState.isSyncing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    val day = days.getOrNull(pageIndex)
                    if (day != null) {
                        val filteredLessons = remember(day.lessons, settings.subgroupFilter) {
                            day.lessons.filter { it.matchesSubgroup(settings.subgroupFilter) }
                        }
                        val isToday = day.isoDate == todayIso
                        val currentTime by currentTimeFlow.collectAsStateWithLifecycle()
                        val liveStatus = remember(filteredLessons, isToday, currentTime) {
                            computeLiveStatus(filteredLessons, isToday, currentTime)
                        }

                        DayLessonsList(
                            groupName = snapshot?.profile?.groupName.orEmpty(),
                            day = day,
                            lessons = filteredLessons,
                            showSubgroupBadge = settings.subgroupFilter == SubgroupFilter.ALL,
                            liveStatus = liveStatus,
                            shelterNote = currentWeek.shelterNote,
                            onOpenUrl = openUrl,
                            onShareDay = {
                                val text = formatDayForShare(
                                    groupName = snapshot?.profile?.groupName.orEmpty(),
                                    day = day,
                                    lessons = filteredLessons
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Поділитися розкладом"))
                                }
                            }
                        )
                    }
                }
            }
        } else {
            // Порожній стан до першого завантаження
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (uiState.isSyncing) "Завантаження розкладу" else "Дані ще не завантажені",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (!uiState.isSyncing) {
                        Surface(
                            color = colors.surfaceRaised,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.hairline),
                            modifier = Modifier.clickable {
                                scope.launch { onRefresh() }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = AppIcons.Refresh,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Оновити",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopHeader(
    groupName: String,
    syncedAtMillis: Long?,
    isOffline: Boolean,
    isSyncing: Boolean,
    unreadChangesCount: Int,
    onOpenChanges: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = RozkladTheme.colors
    val syncLabel = remember(syncedAtMillis, isOffline, isSyncing) {
        when {
            isSyncing -> "Оновлення"
            isOffline -> "Офлайн-копія"
            syncedAtMillis != null -> {
                val t = Instant.ofEpochMilli(syncedAtMillis)
                    .atZone(ZoneId.systemDefault())
                    .format(SCHEDULE_TIME_FMT)
                "Оновлено о $t"
            }
            else -> "Житомирська політехніка"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = groupName,
                color = colors.textPrimary,
                fontSize = 22.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isOffline) {
                    Icon(
                        imageVector = AppIcons.WifiOff,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = syncLabel,
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenChanges() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Bell,
                    contentDescription = "Історія змін",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                if (unreadChangesCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Settings,
                    contentDescription = "Налаштування",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun WeekBar(
    week: ScheduleWeek,
    weekIndex: Int,
    totalWeeks: Int,
    isViewingToday: Boolean,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onJumpToToday: () -> Unit
) {
    val colors = RozkladTheme.colors
    val hasPrev = weekIndex > 0
    val hasNext = weekIndex < totalWeeks - 1

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Перемикач тижня
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .border(1.dp, colors.hairline, RoundedCornerShape(10.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable(enabled = hasPrev) { onPrevWeek() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.ChevronLeft,
                    contentDescription = "Попередній тиждень",
                    tint = if (hasPrev) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = week.weekLabel,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = week.weekTypeBadge,
                    color = colors.textMuted,
                    fontSize = 11.sp
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable(enabled = hasNext) { onNextWeek() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = "Наступний тиждень",
                    tint = if (hasNext) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = !isViewingToday,
            enter = fadeIn(tween(160, easing = UnslopEasing)),
            exit = fadeOut(tween(140, easing = UnslopEasing))
        ) {
            Surface(
                color = colors.surfaceRaised,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, colors.hairline),
                modifier = Modifier.clickable { onJumpToToday() }
            ) {
                Text(
                    text = "Сьогодні",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun DayStrip(
    days: List<ScheduleDay>,
    selectedDayIndex: Int,
    todayIso: String,
    subgroupFilter: SubgroupFilter,
    onSelectDay: (Int) -> Unit
) {
    val colors = RozkladTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        days.forEachIndexed { idx, day ->
            val isSelected = idx == selectedDayIndex
            val isToday = day.isoDate == todayIso
            val hasLessons = remember(day.lessons, subgroupFilter) {
                day.lessons.any { it.matchesSubgroup(subgroupFilter) }
            }
            val dayNum = day.dateLabel.substringBefore(".")

            val bgColor by animateColorAsState(
                targetValue = when {
                    isSelected -> colors.accent
                    isToday -> colors.surfaceRaised
                    else -> Color.Transparent
                },
                animationSpec = tween(150, easing = UnslopEasing),
                label = "dayBg"
            )

            val primaryInk = when {
                isSelected -> colors.onAccent
                isToday -> colors.accent
                else -> colors.textPrimary
            }

            val secondaryInk = when {
                isSelected -> colors.onAccent.copy(alpha = 0.78f)
                else -> colors.textMuted
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgColor)
                    .then(
                        if (isToday && !isSelected) {
                            Modifier.border(1.dp, colors.hairline, RoundedCornerShape(10.dp))
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onSelectDay(idx) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = day.shortDayName,
                    color = secondaryInk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal
                )
                Text(
                    text = dayNum.ifBlank { "—" },
                    color = primaryInk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                !hasLessons -> Color.Transparent
                                isSelected -> colors.onAccent.copy(alpha = 0.85f)
                                else -> colors.textMuted.copy(alpha = 0.55f)
                            }
                        )
                )
            }
        }
    }
}

@Composable
private fun SubgroupRow(
    selected: SubgroupFilter,
    syncMessage: String?,
    onSelect: (SubgroupFilter) -> Unit
) {
    val colors = RozkladTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surface)
                .border(1.dp, colors.hairline, RoundedCornerShape(8.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            SubgroupFilter.entries.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) colors.surfaceRaised else Color.Transparent)
                        .clickable { onSelect(option) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.shortLabel,
                        color = if (isSelected) colors.textPrimary else colors.textMuted,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal
                    )
                }
            }
        }

        if (!syncMessage.isNullOrBlank()) {
            Text(
                text = syncMessage,
                color = colors.textMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}

@Composable
private fun DayLessonsList(
    groupName: String,
    day: ScheduleDay,
    lessons: List<LessonItem>,
    showSubgroupBadge: Boolean,
    liveStatus: LiveLessonStatus?,
    shelterNote: String?,
    onOpenUrl: (String) -> Unit,
    onShareDay: () -> Unit
) {
    val colors = RozkladTheme.colors

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Заголовок дня + кнопка "Поділитися днем"
        item(key = "header_${day.isoDate}_${day.dayName}") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = day.dayName,
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = buildString {
                            append(day.dateLabel)
                            if (lessons.isNotEmpty()) {
                                append(" · ")
                                append(formatLessonsCount(lessons.size))
                            }
                        },
                        color = colors.textMuted,
                        fontSize = 13.sp,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                if (lessons.isNotEmpty()) {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.hairline),
                        modifier = Modifier.clickable { onShareDay() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = AppIcons.Share,
                                contentDescription = "Поділитися днем",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Поділитися",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Живий момент: статус поточної або наступної пари
        if (liveStatus != null) {
            item(key = "live_${liveStatus.lesson.id}") {
                LiveStatusCard(
                    status = liveStatus,
                    onOpenUrl = onOpenUrl
                )
            }
        }

        if (lessons.isEmpty()) {
            item(key = "empty_${day.isoDate}") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Пар немає",
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "На цей день для обраної підгрупи занять не заплановано",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        } else {
            items(lessons, key = { it.id }) { lesson ->
                val isCurrent = liveStatus?.isInProgress == true && liveStatus.lesson.id == lesson.id
                LessonCard(
                    lesson = lesson,
                    isCurrent = isCurrent,
                    showSubgroupBadge = showSubgroupBadge,
                    onOpenUrl = onOpenUrl
                )
            }

            if (!shelterNote.isNullOrBlank() && lessons.any { !it.shelterSector.isNullOrBlank() }) {
                item(key = "shelter_note") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = AppIcons.Shield,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = shelterNote,
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStatusCard(
    status: LiveLessonStatus,
    onOpenUrl: (String) -> Unit
) {
    val colors = RozkladTheme.colors
    val videoLink = status.lesson.links.firstOrNull { it.isVideoConference }
    val statusHeading = if (status.isInProgress) {
        "Зараз іде · залишилось ${formatDurationUk(status.minutesRemainingOrUntil)}"
    } else {
        "Наступна через ${formatDurationUk(status.minutesRemainingOrUntil)}"
    }

    Surface(
        color = colors.surfaceRaised,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusHeading,
                        color = colors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                Text(
                    text = "${status.lesson.startTime}–${status.lesson.endTime}",
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = status.lesson.title,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val locSummary = buildString {
                        append(status.lesson.location)
                        if (!status.lesson.shelterSector.isNullOrBlank()) {
                            append(" · Укриття ")
                            append(status.lesson.shelterSector)
                        }
                    }
                    if (locSummary.isNotBlank()) {
                        Text(
                            text = locSummary,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (videoLink != null) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        color = colors.accent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { onOpenUrl(videoLink.url) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = AppIcons.Video,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Зустріч",
                                color = colors.onAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (status.isInProgress) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { status.progressFraction },
                    color = colors.accent,
                    trackColor = colors.hairline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonCard(
    lesson: LessonItem,
    isCurrent: Boolean,
    showSubgroupBadge: Boolean,
    onOpenUrl: (String) -> Unit
) {
    val colors = RozkladTheme.colors
    val typeInk = when (lesson.type) {
        LessonType.LECTURE -> colors.lectureInk
        LessonType.PRACTICE -> colors.practiceInk
        LessonType.LAB -> colors.labInk
        LessonType.OTHER -> colors.textSecondary
    }

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrent) colors.accent.copy(alpha = 0.45f) else colors.hairline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // Часова колонка (фіксована ширина 54dp — усі картки ідеально вирівняні)
                Column(
                    modifier = Modifier.width(56.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = lesson.startTime,
                        color = if (isCurrent) colors.accent else colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = lesson.endTime,
                        color = colors.textMuted,
                        fontSize = 12.sp,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                // Тонка вертикальна лінія-сигнатура (акцент лише на поточній парі)
                Box(
                    modifier = Modifier
                        .padding(end = 12.dp, top = 2.dp)
                        .width(2.dp)
                        .height(40.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (isCurrent) colors.accent else typeInk.copy(alpha = 0.45f))
                )

                // Основний блок предмету
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Бейджі типу та підгрупи
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(typeInk.copy(alpha = 0.12f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = lesson.rawType,
                                color = typeInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        if (showSubgroupBadge && lesson.subgroup != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.surfaceRaised)
                                    .border(1.dp, colors.hairline, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Підгрупа ${lesson.subgroup}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Text(
                        text = lesson.title,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Medium
                    )

                    // Метадані: викладач та аудиторія / укриття
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (lesson.teacher.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = AppIcons.User,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = lesson.teacher,
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }

                        if (lesson.location.isNotBlank() || !lesson.shelterSector.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = AppIcons.MapPin,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = lesson.location,
                                        color = colors.textSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )
                                }

                                if (!lesson.shelterSector.isNullOrBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.shelterBg)
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Shield,
                                            contentDescription = null,
                                            tint = colors.shelterText,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Укриття ${lesson.shelterSector}",
                                            color = colors.shelterText,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Коментар викладача (якщо є)
            if (!lesson.teacherNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                TeacherNoteBlock(
                    note = lesson.teacherNote,
                    onOpenUrl = onOpenUrl
                )
            }

            // Кнопки посилань (Відеоконференція / Електронний курс)
            if (lesson.links.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    lesson.links.forEach { link ->
                        LessonLinkButton(link = link, onClick = { onOpenUrl(link.url) })
                    }
                }
            }
        }
    }
}

@Composable
private fun TeacherNoteBlock(
    note: String,
    onOpenUrl: (String) -> Unit
) {
    val colors = RozkladTheme.colors
    val annotated = remember(note, colors.accent) {
        buildAnnotatedString {
            append(note)
            URL_REGEX.findAll(note).forEach { match ->
                val url = match.value.trimEnd('.', ',', ';', ')')
                val end = match.range.first + url.length
                addLink(
                    url = LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = colors.accent,
                                textDecoration = TextDecoration.Underline
                            )
                        ),
                        linkInteractionListener = { onOpenUrl(url) }
                    ),
                    start = match.range.first,
                    end = end
                )
            }
        }
    }

    Surface(
        color = colors.warningBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.warningBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = AppIcons.Info,
                contentDescription = null,
                tint = colors.warningText.copy(alpha = 0.8f),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(15.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = annotated,
                color = colors.warningText,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun LessonLinkButton(
    link: LessonLink,
    onClick: () -> Unit
) {
    val colors = RozkladTheme.colors
    val isPrimary = link.isVideoConference
    val bg = if (isPrimary) colors.accentSubtle else colors.surfaceRaised
    val border = if (isPrimary) colors.accent.copy(alpha = 0.30f) else colors.hairline
    val contentColor = if (isPrimary) colors.accent else colors.textPrimary

    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, border),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isPrimary) AppIcons.Video else AppIcons.ExternalLink,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = link.label,
                color = contentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

private fun formatLessonsCount(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "$count пара"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "$count пари"
    else -> "$count пар"
}

private fun formatDurationUk(minutes: Int): String {
    if (minutes < 60) return "$minutes хв"
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0) "$h год" else "$h год $m хв"
}

private fun formatDayForShare(
    groupName: String,
    day: ScheduleDay,
    lessons: List<LessonItem>
): String = buildString {
    append("Розклад")
    if (groupName.isNotBlank()) append(" · $groupName")
    append("\n${day.dayName}, ${day.dateLabel}\n\n")
    lessons.forEachIndexed { idx, l ->
        append("${l.startTime}–${l.endTime} · ${l.title} (${l.rawType})")
        if (l.subgroup != null) append(" [Підгр. ${l.subgroup}]")
        append("\n")
        val loc = buildString {
            append(l.location)
            if (!l.shelterSector.isNullOrBlank()) append(" · Укриття ${l.shelterSector}")
        }.trim()
        val details = listOf(loc, l.teacher).filter { it.isNotBlank() }.joinToString(" · ")
        if (details.isNotBlank()) append("$details\n")
        val video = l.links.firstOrNull { it.isVideoConference }
        if (video != null) append("${video.url}\n")
        if (idx < lessons.lastIndex) append("\n")
    }
}.trim()

@Composable
private fun SessionSchedulePane(
    snapshot: SessionScheduleSnapshot?,
    isLoading: Boolean
) {
    val colors = RozkladTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (snapshot == null) {
            item {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isLoading) "Завантаження розкладу сесії" else "Немає даних",
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else if (snapshot.events.isEmpty()) {
            item {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = snapshot.groupHeader.ifBlank { "Розклад сесії" },
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = snapshot.emptyMessage ?: "Розклад сесії ще не опубліковано",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        } else {
            items(snapshot.events) { event ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = listOf(event.date, event.time).filter { it.isNotBlank() }.joinToString(" · "),
                                color = colors.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                            )
                            if (event.controlType.isNotBlank()) {
                                Text(
                                    text = event.controlType,
                                    color = colors.textMuted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Text(
                            text = event.title,
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (event.teacher.isNotBlank()) {
                            Text(text = event.teacher, color = colors.textSecondary, fontSize = 13.sp)
                        }
                        if (event.location.isNotBlank()) {
                            Text(text = event.location, color = colors.textMuted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
