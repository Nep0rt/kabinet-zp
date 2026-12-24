package ua.zt.zturozklad.ui.groups

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.zt.zturozklad.data.remote.OtherEntitySchedule
import ua.zt.zturozklad.data.remote.RozkladDayColumn
import ua.zt.zturozklad.data.remote.RozkladEntityKind
import ua.zt.zturozklad.data.remote.RozkladEntityRef
import ua.zt.zturozklad.data.remote.RozkladPairItem
import ua.zt.zturozklad.ui.components.AppIcons
import ua.zt.zturozklad.ui.components.OfflineCacheBanner
import ua.zt.zturozklad.ui.theme.RozkladTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OtherGroupsScreen(
    groups: List<RozkladEntityRef>,
    groupsSyncedAt: Long?,
    staff: List<RozkladEntityRef>,
    staffSyncedAt: Long?,
    recentEntities: List<RozkladEntityRef>,
    selectedEntity: RozkladEntityRef?,
    selectedSchedule: OtherEntitySchedule?,
    isLoadingGroups: Boolean,
    isLoadingStaff: Boolean,
    isLoadingSchedule: Boolean,
    isOffline: Boolean,
    errorMessage: String?,
    onEnsureLoaded: (RozkladEntityKind) -> Unit,
    onRefreshDirectory: (RozkladEntityKind) -> Unit,
    onSelectEntity: (RozkladEntityRef) -> Unit,
    onBackToList: () -> Unit,
    onRefreshSelected: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = RozkladTheme.colors

    if (selectedEntity != null) {
        EntityScheduleDetailView(
            entity = selectedEntity,
            schedule = selectedSchedule,
            isLoading = isLoadingSchedule,
            isOffline = isOffline,
            errorMessage = errorMessage,
            onBack = onBackToList,
            onRefresh = onRefreshSelected
        )
        return
    }

    var modeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Групи, 1 = Викладачі
    val activeKind = if (modeTab == 0) RozkladEntityKind.GROUP else RozkladEntityKind.TEACHER
    val activeItems = if (modeTab == 0) groups else staff
    val activeSyncedAt = if (modeTab == 0) groupsSyncedAt else staffSyncedAt
    val isLoadingList = if (modeTab == 0) isLoadingGroups else isLoadingStaff

    LaunchedEffect(activeKind) {
        onEnsureLoaded(activeKind)
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    val filteredByCategory = remember(activeItems, searchQuery) {
        val q = searchQuery.trim()
        val matched = if (q.isBlank()) {
            activeItems
        } else {
            activeItems.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.category.contains(q, ignoreCase = true)
            }
        }
        matched.groupBy { it.category }.toList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Пошук розкладу",
                    color = colors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Інші групи та викладачі · rozklad.ztu.edu.ua",
                    color = colors.textMuted,
                    fontSize = 12.sp
                )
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

        // Сегмент Групи / Викладачі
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
            listOf("Групи", "Викладачі").forEachIndexed { idx, label ->
                val selected = modeTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) colors.surfaceRaised else Color.Transparent)
                        .clickable {
                            modeTab = idx
                            searchQuery = ""
                        }
                        .padding(vertical = 8.dp),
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

        // Поле пошуку
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .border(1.dp, colors.hairline, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = AppIcons.Search,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = if (modeTab == 0) "Пошук групи (наприклад, КН-26-2)" else "Пошук викладача (прізвище)",
                        color = colors.textMuted,
                        fontSize = 14.sp
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (searchQuery.isNotEmpty()) {
                Text(
                    text = "Стерти",
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { searchQuery = "" }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (isOffline && activeItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            OfflineCacheBanner(
                syncedAtMillis = activeSyncedAt,
                onRetry = { onRefreshDirectory(activeKind) },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.hairline)

        PullToRefreshBox(
            isRefreshing = isLoadingList,
            onRefresh = { onRefreshDirectory(activeKind) },
            modifier = Modifier.fillMaxSize()
        ) {
            if (activeItems.isEmpty() && isLoadingList) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp)
                }
            } else if (activeItems.isEmpty() && !errorMessage.isNullOrBlank()) {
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
                        Text(text = errorMessage, color = colors.textSecondary, fontSize = 14.sp)
                        Surface(
                            color = colors.surfaceRaised,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.hairline),
                            modifier = Modifier.clickable { onRefreshDirectory(activeKind) }
                        ) {
                            Text(
                                text = "Спробувати ще раз",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (searchQuery.isBlank() && recentEntities.isNotEmpty()) {
                        item(key = "recent_entities") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Нещодавні",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    recentEntities.forEach { item ->
                                        Surface(
                                            color = colors.accentSubtle,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
                                            modifier = Modifier.clickable { onSelectEntity(item) }
                                        ) {
                                            Text(
                                                text = item.name,
                                                color = colors.accent,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filteredByCategory.isEmpty()) {
                        item(key = "no_matches") {
                            Text(
                                text = "Нічого не знайдено за запитом «$searchQuery»",
                                color = colors.textSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(filteredByCategory, key = { "${activeKind.name}_${it.first}" }) { (cat, list) ->
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, colors.hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = cat,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (activeKind == RozkladEntityKind.GROUP) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            list.forEach { g ->
                                                Surface(
                                                    color = colors.surfaceRaised,
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, colors.hairline),
                                                    modifier = Modifier.clickable { onSelectEntity(g) }
                                                ) {
                                                    Text(
                                                        text = g.name,
                                                        color = colors.textPrimary,
                                                        fontSize = 13.sp,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        // Викладачі краще читаються чистим вертикальним списком
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            list.forEach { t ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(colors.surfaceRaised)
                                                        .border(1.dp, colors.hairline, RoundedCornerShape(8.dp))
                                                        .clickable { onSelectEntity(t) }
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = t.name,
                                                        color = colors.textPrimary,
                                                        fontSize = 14.sp,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Icon(
                                                        imageVector = AppIcons.ChevronRight,
                                                        contentDescription = null,
                                                        tint = colors.textMuted,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntityScheduleDetailView(
    entity: RozkladEntityRef,
    schedule: OtherEntitySchedule?,
    isLoading: Boolean,
    isOffline: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val colors = RozkladTheme.colors
    val context = LocalContext.current
    val weeks = schedule?.weeks.orEmpty()
    var selectedWeekIdx by rememberSaveable(entity.url) { mutableIntStateOf(-1) }
    var selectedDayIdx by rememberSaveable(entity.url) { mutableIntStateOf(-1) }

    LaunchedEffect(weeks) {
        if (weeks.isNotEmpty() && selectedWeekIdx !in weeks.indices) {
            val activeIdx = weeks.indexOfFirst { it.isActive }.takeIf { it >= 0 } ?: 0
            selectedWeekIdx = activeIdx
            val todayIdx = weeks[activeIdx].days.indexOfFirst { it.isToday }.takeIf { it >= 0 } ?: 0
            selectedDayIdx = todayIdx
        }
    }

    val safeWeekIdx = selectedWeekIdx.coerceIn(0, (weeks.size - 1).coerceAtLeast(0))
    val currentWeek = weeks.getOrNull(safeWeekIdx)
    val days = currentWeek?.days.orEmpty()
    val safeDayIdx = selectedDayIdx.coerceIn(0, (days.size - 1).coerceAtLeast(0))
    val currentDay = days.getOrNull(safeDayIdx)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.ArrowLeft,
                    contentDescription = "Назад",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entity.name,
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    text = entity.category,
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }

        if (isOffline && schedule != null) {
            OfflineCacheBanner(
                syncedAtMillis = schedule.syncedAtMillis,
                onRetry = onRefresh,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (weeks.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                weeks.forEachIndexed { idx, w ->
                    val selected = idx == safeWeekIdx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) colors.accentSubtle else colors.surface)
                            .border(
                                1.dp,
                                if (selected) colors.accent.copy(alpha = 0.45f) else colors.hairline,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedWeekIdx = idx }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = w.title,
                            color = if (selected) colors.accent else colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
            }
        }

        if (days.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                days.forEachIndexed { idx, d ->
                    val selected = idx == safeDayIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) colors.accent else colors.surface)
                            .border(
                                1.dp,
                                if (selected) colors.accent else colors.hairline,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedDayIdx = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = d.shortName,
                            color = if (selected) colors.onAccent else colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        HorizontalDivider(thickness = 1.dp, color = colors.hairline)

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (isLoading && schedule == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp)
                }
            } else if (currentDay == null || currentDay.pairs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = errorMessage ?: "На цей день пар немає",
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "day_head_${currentDay.dayName}") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentDay.dayName,
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, colors.hairline),
                                modifier = Modifier.clickable {
                                    val shareText = formatOtherDayForShare(entity.name, currentWeek?.title.orEmpty(), currentDay)
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(intent, "Поділитися розкладом"))
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Share,
                                        contentDescription = "Поділитися",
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
                    items(currentDay.pairs) { pair ->
                        OtherPairCard(pair = pair, isTeacherSchedule = entity.kind == RozkladEntityKind.TEACHER)
                    }
                }
            }
        }
    }
}

@Composable
private fun OtherPairCard(
    pair: RozkladPairItem,
    isTeacherSchedule: Boolean
) {
    val colors = RozkladTheme.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.width(52.dp)) {
                Text(
                    text = pair.startTime,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                if (pair.endTime.isNotBlank()) {
                    Text(
                        text = pair.endTime,
                        color = colors.textMuted,
                        fontSize = 11.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(end = 12.dp, top = 2.dp)
                    .width(2.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(colors.accent.copy(alpha = 0.5f))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (pair.activityType.isNotBlank() || pair.subgroup != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (pair.activityType.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.surfaceRaised)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = pair.activityType,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        if (pair.subgroup != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.accentSubtle)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Підгрупа ${pair.subgroup}",
                                    color = colors.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Text(
                    text = pair.subject,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium
                )
                if (pair.teacherOrGroups.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isTeacherSchedule) AppIcons.Users else AppIcons.User,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = pair.teacherOrGroups,
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
                if (pair.room.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.MapPin,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = pair.room,
                            color = colors.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

private fun formatOtherDayForShare(
    entityName: String,
    weekTitle: String,
    day: RozkladDayColumn
): String = buildString {
    append("Розклад · $entityName\n")
    if (weekTitle.isNotBlank()) append("$weekTitle · ")
    append("${day.dayName}\n\n")
    day.pairs.forEachIndexed { idx, p ->
        val time = if (p.endTime.isNotBlank()) "${p.startTime}–${p.endTime}" else p.startTime
        append("$time · ${p.subject}")
        if (p.activityType.isNotBlank()) append(" (${p.activityType})")
        if (p.subgroup != null) append(" [Підгр. ${p.subgroup}]")
        append("\n")
        val details = listOf(p.room, p.teacherOrGroups).filter { it.isNotBlank() }.joinToString(" · ")
        if (details.isNotBlank()) append("$details\n")
        if (idx < day.pairs.lastIndex) append("\n")
    }
}.trim()
