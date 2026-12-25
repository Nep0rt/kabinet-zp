package ua.zt.zturozklad.ui.session

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.zt.zturozklad.data.remote.CabinetAuthClient
import ua.zt.zturozklad.domain.model.LessonType
import ua.zt.zturozklad.domain.model.ScheduleSnapshot
import ua.zt.zturozklad.domain.model.SessionDiscipline
import ua.zt.zturozklad.domain.model.SessionSnapshot
import ua.zt.zturozklad.domain.model.SubgroupFilter
import ua.zt.zturozklad.ui.components.AppIcons
import ua.zt.zturozklad.ui.components.OfflineCacheBanner
import ua.zt.zturozklad.ui.theme.RozkladTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SESSION_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val MULTI_SPACE_REGEX = Regex("""\s+""")
private val YEAR_REGEX = Regex("""(20\d{2})""")
private val SEM_REGEX = Regex("""(\d+)\s*семестр""", RegexOption.IGNORE_CASE)

private data class PendingAgreementAction(
    val disciplineName: String,
    val pointId: Long?,
    val choiceType: Int?,
    val removeAgreementId: Long?,
    val confirmTitle: String,
    val confirmMessage: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    snapshot: SessionSnapshot?,
    scheduleSnapshot: ScheduleSnapshot?,
    subgroupFilter: SubgroupFilter,
    isLoading: Boolean,
    isOffline: Boolean,
    onRefresh: () -> Unit,
    onAgreePoint: (pointId: Long, choiceType: Int) -> Unit,
    onRemoveAgreement: (agreementId: Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = RozkladTheme.colors
    val context = LocalContext.current
    val semesters = snapshot?.semesters.orEmpty()
    val latestSemIndex = remember(semesters) { findLatestSemesterIndex(semesters.map { it.label }) }
    val scheduleTeachersBySubject = remember(scheduleSnapshot, subgroupFilter) {
        buildScheduleTeacherPriorityMap(scheduleSnapshot, subgroupFilter)
    }
    var selectedSemIndex by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(latestSemIndex, semesters.size) {
        if (semesters.isNotEmpty() && selectedSemIndex !in semesters.indices) {
            selectedSemIndex = latestSemIndex
        }
    }
    val safeSemIndex = (if (selectedSemIndex in semesters.indices) selectedSemIndex else latestSemIndex)
        .coerceIn(0, (semesters.size - 1).coerceAtLeast(0))
    val currentSemester = semesters.getOrNull(safeSemIndex)

    var pendingAction by remember { mutableStateOf<PendingAgreementAction?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        // Шапка
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Сесія",
                    color = colors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium
                )
                val subtitle = remember(snapshot?.syncedAtMillis, isLoading) {
                    when {
                        isLoading -> "Оновлення"
                        snapshot?.syncedAtMillis != null -> {
                            val t = Instant.ofEpochMilli(snapshot.syncedAtMillis)
                                .atZone(ZoneId.systemDefault())
                                .format(SESSION_TIME_FMT)
                            "Оновлено о $t"
                        }
                        else -> "Оцінки та погодження балів"
                    }
                }
                Text(
                    text = subtitle,
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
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

        // Перемикач семестрів
        if (semesters.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                semesters.forEachIndexed { idx, sem ->
                    val selected = idx == safeSemIndex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) colors.accentSubtle else colors.surface)
                            .border(
                                width = 1.dp,
                                color = if (selected) colors.accent.copy(alpha = 0.45f) else colors.hairline,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedSemIndex = idx }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = sem.label,
                            color = if (selected) colors.accent else colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (isOffline && snapshot != null) {
            OfflineCacheBanner(
                syncedAtMillis = snapshot.syncedAtMillis,
                onRetry = onRefresh,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        HorizontalDivider(thickness = 1.dp, color = colors.hairline)

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (currentSemester == null || currentSemester.disciplines.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isLoading) "Завантаження даних сесії" else "Дані сесії відсутні",
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                val scored = currentSemester.disciplines.mapNotNull { it.pointsFinal }
                val avgScore = if (scored.isNotEmpty()) scored.average() else null

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Компактне зведення (2 показники: складено та середній бал)
                    item(key = "session_summary") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatTile(
                                label = "Оцінено",
                                value = "${scored.size} / ${currentSemester.disciplines.size}",
                                accent = false,
                                modifier = Modifier.weight(1f)
                            )
                            StatTile(
                                label = "Середній бал",
                                value = avgScore?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                                accent = avgScore != null,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    items(
                        items = currentSemester.disciplines,
                        key = { "${it.examSheetId}_${it.name}" }
                    ) { item ->
                        val orderedTeachers = remember(item.teachers, item.name, scheduleTeachersBySubject) {
                            orderTeachersForStudent(
                                teachers = item.teachers,
                                disciplineName = item.name,
                                scheduleTeachersBySubject = scheduleTeachersBySubject
                            )
                        }
                        val targetAccusative = remember(item.admissionTarget, item.controlForm) {
                            formatAdmissionTargetAccusative(item.admissionTarget, item.controlForm)
                        }
                        SessionDisciplineCard(
                            item = item,
                            orderedTeachers = orderedTeachers,
                            targetAccusative = targetAccusative,
                            onAgreeClick = {
                                val pid = item.pointId ?: return@SessionDisciplineCard
                                pendingAction = PendingAgreementAction(
                                    disciplineName = item.name,
                                    pointId = pid,
                                    choiceType = 1,
                                    removeAgreementId = null,
                                    confirmTitle = "Погодити оцінку",
                                    confirmMessage = "Підтвердити ${formatScore(item.pointsFinal)} балів з «${item.name}»?"
                                )
                            },
                            onGoToExamClick = {
                                val pid = item.pointId ?: return@SessionDisciplineCard
                                pendingAction = PendingAgreementAction(
                                    disciplineName = item.name,
                                    pointId = pid,
                                    choiceType = 2,
                                    removeAgreementId = null,
                                    confirmTitle = "Йду на $targetAccusative",
                                    confirmMessage = "Зафіксувати, що ви йдете на $targetAccusative з «${item.name}»?"
                                )
                            },
                            onCancelChoiceClick = {
                                val agId = item.agreement?.id ?: return@SessionDisciplineCard
                                pendingAction = PendingAgreementAction(
                                    disciplineName = item.name,
                                    pointId = null,
                                    choiceType = null,
                                    removeAgreementId = agId,
                                    confirmTitle = "Скасувати вибір",
                                    confirmMessage = "Скасувати погодження для «${item.name}»?"
                                )
                            },
                            onOpenTestingClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(CabinetAuthClient.SESSION_URL))
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    pendingAction?.let { act ->
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(act.confirmTitle, fontWeight = FontWeight.Medium) },
            text = { Text(act.confirmMessage) },
            confirmButton = {
                TextButton(onClick = {
                    pendingAction = null
                    when {
                        act.removeAgreementId != null -> onRemoveAgreement(act.removeAgreementId)
                        act.pointId != null && act.choiceType != null -> onAgreePoint(act.pointId, act.choiceType)
                    }
                }) {
                    Text("Підтвердити", color = colors.accent, fontWeight = FontWeight.Medium)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }) {
                    Text("Скасувати", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    accent: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = RozkladTheme.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.hairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                color = colors.textMuted,
                fontSize = 12.sp
            )
            Text(
                text = value,
                color = if (accent) colors.accent else colors.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun SessionDisciplineCard(
    item: SessionDiscipline,
    orderedTeachers: List<String>,
    targetAccusative: String,
    onAgreeClick: () -> Unit,
    onGoToExamClick: () -> Unit,
    onCancelChoiceClick: () -> Unit,
    onOpenTestingClick: () -> Unit
) {
    val colors = RozkladTheme.colors
    var showAllTeachers by remember(item.examSheetId, item.name) { mutableStateOf(false) }
    val scoreColor = when {
        item.pointsFinal == null -> colors.textMuted
        item.isFail || item.pointsFinal < item.minPoints -> colors.negative
        else -> colors.positive
    }

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Бейджі контролю та дати
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.controlForm.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.surfaceRaised)
                                    .border(1.dp, colors.hairline, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = item.controlForm,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        if (item.controlDate.isNotBlank()) {
                            val dateStr = buildString {
                                append(item.controlDate)
                                if (!item.controlTime.isNullOrBlank()) {
                                    append(" · ")
                                    append(item.controlTime.take(5))
                                }
                            }
                            Text(
                                text = dateStr,
                                color = colors.textMuted,
                                fontSize = 11.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }

                    Text(
                        text = item.name,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Medium
                    )

                    if (orderedTeachers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (showAllTeachers) {
                                orderedTeachers.forEach { teacherName ->
                                    Text(
                                        text = teacherName,
                                        color = colors.textSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )
                                }
                            } else {
                                Text(
                                    text = orderedTeachers.first(),
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                            }
                            if (orderedTeachers.size > 1) {
                                Text(
                                    text = if (showAllTeachers) {
                                        "Згорнути"
                                    } else {
                                        "Показати всіх (${orderedTeachers.size})"
                                    },
                                    color = colors.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { showAllTeachers = !showAllTeachers }
                                        .padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Колонка оцінки праворуч
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = formatScore(item.pointsFinal),
                        color = scoreColor,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    val gradeMeta = listOfNotNull(item.ectsGrade, item.nationalGrade)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (gradeMeta.isNotBlank()) {
                        Text(
                            text = gradeMeta,
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    } else if (item.admitted != null) {
                        Text(
                            text = if (item.admitted) "Допущено" else "Не допущено",
                            color = if (item.admitted) colors.positive else colors.negative,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Розбивка по частинах (Поточний / Підсумковий контроль)
            if (item.twoPart.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceRaised)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item.twoPart.forEach { part ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = part.name,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "${formatScore(part.value)} / ${formatScore(part.max)}",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                            val frac = if (part.max > 0 && part.value != null) {
                                (part.value / part.max).toFloat().coerceIn(0f, 1f)
                            } else 0f
                            LinearProgressIndicator(
                                progress = { frac },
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

            // Погодження або вибір
            if (item.agreement != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val statusText = if (item.agreement.choiceType == 1) {
                        "Оцінку погоджено"
                    } else {
                        "Обрано: йду на $targetAccusative"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = null,
                            tint = colors.positive,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusText,
                            color = colors.positive,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (item.isOpened && !item.isExpired) {
                        Text(
                            text = "Скасувати",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onCancelChoiceClick() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            } else if (item.canAgree) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = colors.accent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onAgreeClick() }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Погодити",
                                color = colors.onAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Surface(
                        color = colors.surfaceRaised,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.hairline),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onGoToExamClick() }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Йду на $targetAccusative",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (item.hasOnlineTesting) {
                Surface(
                    color = colors.accentSubtle,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
                    modifier = Modifier.clickable { onOpenTestingClick() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.ExternalLink,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Онлайн-тестування у браузері",
                            color = colors.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

private fun formatScore(value: Double?): String {
    if (value == null) return "—"
    return if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)
}

/**
 * Автоматично знаходить найновіший семестр (наприклад "2 семестр 2026/2027" > "1 семестр 2026/2027",
 * "1 семестр 2027/2028" > "2 семестр 2026/2027") незалежно від порядку, в якому його віддає сервер.
 */
internal fun findLatestSemesterIndex(labels: List<String>): Int {
    if (labels.isEmpty()) return 0
    return labels.indices.maxByOrNull { idx ->
        val label = labels[idx]
        val year = YEAR_REGEX.find(label)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val sem = SEM_REGEX.find(label)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        year * 10 + sem
    } ?: 0
}

/**
 * Перетворює форму контролю з родового відмінка («до заліку», «до екзамену»)
 * у правильний знахідний відмінок для кнопки «Йду на ...».
 */
internal fun formatAdmissionTargetAccusative(
    rawTarget: String,
    controlForm: String = ""
): String {
    val clean = rawTarget.trim().lowercase()
    return when {
        clean == "диференційованого заліку" -> "диференційований залік"
        clean == "диф. заліку" -> "диф. залік"
        clean == "заліку" -> "залік"
        clean == "екзамену" -> "екзамен"
        clean == "іспиту" -> "іспит"
        clean == "курсової роботи" -> "курсову роботу"
        clean == "курсового проєкту" -> "курсовий проєкт"
        clean == "курсового проекту" -> "курсовий проєкт"
        clean == "практики" -> "практику"
        clean == "атестації" -> "атестацію"
        clean == "перездачі" -> "перездачу"
        clean.isNotBlank() -> rawTarget.trim()
        controlForm.contains("екзамен", ignoreCase = true) -> "екзамен"
        controlForm.contains("диф", ignoreCase = true) -> "диф. залік"
        else -> "залік"
    }
}

private fun normalizeKey(raw: String): String =
    raw.trim()
        .lowercase()
        .replace('’', '\'')
        .replace('`', '\'')
        .replace(MULTI_SPACE_REGEX, " ")

/**
 * Будує мапу «нормалізована назва предмета -> упорядкований список викладачів із розкладу студента»
 * з урахуванням обраної підгрупи (лектори мають вищий пріоритет за практиків/лаборантів).
 */
internal fun buildScheduleTeacherPriorityMap(
    scheduleSnapshot: ScheduleSnapshot?,
    subgroupFilter: SubgroupFilter
): Map<String, List<String>> {
    if (scheduleSnapshot == null) return emptyMap()
    val scores = mutableMapOf<String, MutableMap<String, Int>>()

    scheduleSnapshot.weeks.forEach { week ->
        week.days.forEach { day ->
            day.lessons.forEach { lesson ->
                val subjKey = normalizeKey(lesson.title)
                val teacherKey = normalizeKey(lesson.teacher)
                if (subjKey.isBlank() || teacherKey.isBlank()) return@forEach

                val matchesSubgroup = lesson.matchesSubgroup(subgroupFilter)
                val weight = when {
                    matchesSubgroup && lesson.type == LessonType.LECTURE -> 4
                    matchesSubgroup -> 3
                    lesson.type == LessonType.LECTURE -> 2
                    else -> 1
                }
                val perSubject = scores.getOrPut(subjKey) { mutableMapOf() }
                val prev = perSubject[teacherKey] ?: 0
                if (weight > prev) {
                    perSubject[teacherKey] = weight
                }
            }
        }
    }

    return scores.mapValues { (_, teacherWeights) ->
        teacherWeights.entries
            .sortedByDescending { it.value }
            .map { it.key }
    }
}

/**
 * Піднімає викладача, який веде цю дисципліну в розкладі студента, на перше місце,
 * зберігаючи повний список усіх викладачів під кнопкою «Показати всіх».
 */
internal fun orderTeachersForStudent(
    teachers: List<String>,
    disciplineName: String,
    scheduleTeachersBySubject: Map<String, List<String>>
): List<String> {
    if (teachers.size <= 1) return teachers
    val preferred = scheduleTeachersBySubject[normalizeKey(disciplineName)].orEmpty()
    if (preferred.isEmpty()) return teachers

    return teachers.sortedBy { candidate ->
        val normCandidate = normalizeKey(candidate)
        val exactIdx = preferred.indexOf(normCandidate)
        if (exactIdx >= 0) {
            exactIdx * 2
        } else {
            val candParts = normCandidate.split(" ")
            val candSurname = candParts.getOrNull(0).orEmpty()
            val candFirstInitial = candParts.getOrNull(1)?.firstOrNull()
            val surnameIdx = preferred.indexOfFirst { pref ->
                val prefParts = pref.split(" ")
                val prefSurname = prefParts.getOrNull(0).orEmpty()
                val prefFirstInitial = prefParts.getOrNull(1)?.firstOrNull()
                candSurname.length >= 3 &&
                    prefSurname == candSurname &&
                    (candFirstInitial == null || prefFirstInitial == null || candFirstInitial == prefFirstInitial)
            }
            if (surnameIdx >= 0) surnameIdx * 2 + 1 else Int.MAX_VALUE
        }
    }
}
