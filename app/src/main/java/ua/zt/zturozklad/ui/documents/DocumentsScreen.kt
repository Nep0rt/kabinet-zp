package ua.zt.zturozklad.ui.documents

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.zt.zturozklad.domain.model.ContractSnapshot
import ua.zt.zturozklad.domain.model.IndividualPlanSnapshot
import ua.zt.zturozklad.domain.model.ReservePlusSnapshot
import ua.zt.zturozklad.ui.components.AppIcons
import ua.zt.zturozklad.ui.components.OfflineCacheBanner
import ua.zt.zturozklad.ui.theme.RozkladTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsScreen(
    planSnapshot: IndividualPlanSnapshot?,
    contractSnapshot: ContractSnapshot?,
    reserveSnapshot: ReservePlusSnapshot?,
    isLoading: Boolean,
    isOffline: Boolean,
    isUploadingReserve: Boolean,
    isDownloadingFile: Boolean,
    onSelectSubTab: (Int) -> Unit,
    onRefreshSubTab: (Int) -> Unit,
    onDownloadFile: (url: String, fileName: String) -> Unit,
    onPickReservePdf: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = RozkladTheme.colors
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    val subTabs = listOf("План", "Договір", "Резерв+")

    LaunchedEffect(subTab) {
        onSelectSubTab(subTab)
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
                    text = "Документи",
                    color = colors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (isDownloadingFile) "Завантаження файлу" else "Індивідуальний план, договір та Резерв+",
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

        // Сегмент План / Договір / Резерв+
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
            subTabs.forEachIndexed { idx, label ->
                val selected = idx == subTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) colors.surfaceRaised else Color.Transparent)
                        .clickable { subTab = idx }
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

        val activeDocSyncedAt = when (subTab) {
            0 -> planSnapshot?.syncedAtMillis
            1 -> contractSnapshot?.syncedAtMillis
            else -> reserveSnapshot?.syncedAtMillis
        }
        if (isOffline && activeDocSyncedAt != null) {
            Spacer(modifier = Modifier.height(8.dp))
            OfflineCacheBanner(
                syncedAtMillis = activeDocSyncedAt,
                onRetry = { onRefreshSubTab(subTab) },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.hairline)

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = { onRefreshSubTab(subTab) },
            modifier = Modifier.fillMaxSize()
        ) {
            when (subTab) {
                0 -> IndividualPlanTab(
                    snapshot = planSnapshot,
                    isLoading = isLoading,
                    onDownloadFile = onDownloadFile
                )
                1 -> ContractTab(
                    snapshot = contractSnapshot,
                    isLoading = isLoading,
                    onDownloadFile = onDownloadFile
                )
                else -> ReservePlusTab(
                    snapshot = reserveSnapshot,
                    isLoading = isLoading,
                    isUploading = isUploadingReserve,
                    onDownloadFile = onDownloadFile,
                    onPickReservePdf = onPickReservePdf
                )
            }
        }
    }
}

@Composable
private fun IndividualPlanTab(
    snapshot: IndividualPlanSnapshot?,
    isLoading: Boolean,
    onDownloadFile: (String, String) -> Unit
) {
    val colors = RozkladTheme.colors
    if (snapshot == null) {
        EmptyStateBox(if (isLoading) "Завантаження індивідуального плану" else "Дані відсутні")
        return
    }

    val defaultSemIdx = remember(snapshot.semesters) {
        if (snapshot.semesters.size <= 1) 0
        else {
            val month = java.time.LocalDate.now().monthValue
            val isSpring = month in 2..7
            if (isSpring) snapshot.semesters.lastIndex else (snapshot.semesters.lastIndex - 1).coerceAtLeast(0)
        }
    }
    var semIndex by rememberSaveable { mutableIntStateOf(-1) }
    val safeSemIndex = (if (semIndex in snapshot.semesters.indices) semIndex else defaultSemIdx)
        .coerceIn(0, (snapshot.semesters.size - 1).coerceAtLeast(0))
    val activeSem = snapshot.semesters.getOrNull(safeSemIndex)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Кнопки завантаження PDF / DOCX
        if (snapshot.pdfUrl != null || snapshot.docxUrl != null) {
            item(key = "plan_downloads") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (snapshot.pdfUrl != null) {
                        ActionFileButton(
                            label = "Завантажити PDF",
                            primary = true,
                            onClick = { onDownloadFile(snapshot.pdfUrl, "individual_plan.pdf") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (snapshot.docxUrl != null) {
                        ActionFileButton(
                            label = "Завантажити DOCX",
                            primary = false,
                            onClick = { onDownloadFile(snapshot.docxUrl, "individual_plan.docx") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Метадані
        if (snapshot.meta.isNotEmpty()) {
            item(key = "plan_meta") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        snapshot.meta.forEach { m ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(text = m.label, color = colors.textMuted, fontSize = 11.sp)
                                Text(text = m.value, color = colors.textPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        // Семестри
        if (snapshot.semesters.isNotEmpty()) {
            item(key = "plan_sem_selector") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    snapshot.semesters.forEachIndexed { idx, sem ->
                        val selected = idx == safeSemIndex
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.accentSubtle else colors.surface)
                                .border(
                                    1.dp,
                                    if (selected) colors.accent.copy(alpha = 0.45f) else colors.hairline,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { semIndex = idx }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = sem.title,
                                color = if (selected) colors.accent else colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        if (activeSem != null) {
            if (activeSem.totalCredits.isNotBlank() || activeSem.totalHours.isNotBlank()) {
                item(key = "plan_totals_${activeSem.title}") {
                    Text(
                        text = "Всього: ${activeSem.totalCredits} кредитів · ${activeSem.totalHours} год",
                        color = colors.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            items(activeSem.rows, key = { "${activeSem.title}_${it.number}_${it.name}" }) { row ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = row.name,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            )
                            if (row.controlForm.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.surfaceRaised)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = row.controlForm,
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        Text(
                            text = "${row.credits} кред. · ${row.totalHours} год (Л:${row.lectures} П:${row.practices} Лаб:${row.labs})",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )

                        if (row.gradeText.isNotBlank() && row.gradeText != "–" && row.gradeText != "-") {
                            Text(
                                text = "Оцінка: ${row.gradeText}",
                                color = colors.positive,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContractTab(
    snapshot: ContractSnapshot?,
    isLoading: Boolean,
    onDownloadFile: (String, String) -> Unit
) {
    val colors = RozkladTheme.colors
    if (snapshot == null || snapshot.contracts.isEmpty()) {
        EmptyStateBox(if (isLoading) "Завантаження договорів" else "Договорів не знайдено")
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(snapshot.contracts, key = { it.id }) { card ->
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
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = card.title.ifBlank { "Договір" },
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (card.metadata.isNotBlank()) {
                                Text(
                                    text = card.metadata,
                                    color = colors.textMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                        if (card.status.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.positive.copy(alpha = 0.12f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = card.status,
                                    color = colors.positive,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (card.documents.isNotEmpty()) {
                        HorizontalDivider(thickness = 1.dp, color = colors.hairline)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            card.documents.forEachIndexed { idx, doc ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = doc.name,
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp)
                                    )
                                    if (doc.pdfUrl != null) {
                                        Surface(
                                            color = colors.surfaceRaised,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, colors.hairline),
                                            modifier = Modifier.clickable {
                                                onDownloadFile(doc.pdfUrl, "document_${card.id}_$idx.pdf")
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Download,
                                                    contentDescription = null,
                                                    tint = colors.accent,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "PDF",
                                                    color = colors.accent,
                                                    fontSize = 12.sp,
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
            }
        }
    }
}

@Composable
private fun ReservePlusTab(
    snapshot: ReservePlusSnapshot?,
    isLoading: Boolean,
    isUploading: Boolean,
    onDownloadFile: (String, String) -> Unit,
    onPickReservePdf: () -> Unit
) {
    val colors = RozkladTheme.colors
    if (snapshot == null) {
        EmptyStateBox(if (isLoading) "Завантаження Резерв+" else "Дані Резерв+ відсутні")
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Статус
        if (snapshot.bannerTitle.isNotBlank() || snapshot.currentVersionTitle.isNotBlank()) {
            item(key = "rsv_status") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (snapshot.currentStatusBadge.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.accentSubtle)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = snapshot.currentStatusBadge,
                                    color = colors.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        if (snapshot.bannerTitle.isNotBlank()) {
                            Text(
                                text = snapshot.bannerTitle,
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (snapshot.bannerDescription.isNotBlank()) {
                            Text(
                                text = snapshot.bannerDescription,
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (snapshot.currentPdfUrl != null) {
                                ActionFileButton(
                                    label = "Переглянути PDF",
                                    primary = false,
                                    onClick = { onDownloadFile(snapshot.currentPdfUrl, "reserve_plus_current.pdf") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (snapshot.canUpload) {
                                Surface(
                                    color = colors.accent,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(enabled = !isUploading) { onPickReservePdf() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isUploading) {
                                            CircularProgressIndicator(
                                                color = colors.onAccent,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = AppIcons.Upload,
                                                contentDescription = null,
                                                tint = colors.onAccent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isUploading) "Надсилання" else "Оновити PDF",
                                            color = colors.onAccent,
                                            fontSize = 13.sp,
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

        // Розпарсені дані
        if (snapshot.fields.isNotEmpty()) {
            item(key = "rsv_fields") {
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
                        Text(
                            text = snapshot.currentVersionTitle.ifBlank { "Дані документа" },
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        HorizontalDivider(thickness = 1.dp, color = colors.hairline)
                        snapshot.fields.forEach { field ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(text = field.label, color = colors.textMuted, fontSize = 11.sp)
                                Text(
                                    text = field.value.ifBlank { "—" },
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Історія версій
        if (snapshot.versions.isNotEmpty()) {
            item(key = "rsv_versions_title") {
                Text(
                    text = "Історія завантажень",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            items(snapshot.versions, key = { "${it.number}_${it.uploadedAt}" }) { v ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Версія №${v.number} · ${v.status}",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Завантажено: ${v.uploadedAt}",
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            if (v.comment.isNotBlank() && v.comment != "—") {
                                Text(
                                    text = v.comment,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        if (v.downloadUrl != null) {
                            Surface(
                                color = colors.surfaceRaised,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, colors.hairline),
                                modifier = Modifier.clickable {
                                    onDownloadFile(v.downloadUrl, "reserve_plus_v${v.number}.pdf")
                                }
                            ) {
                                Text(
                                    text = "PDF",
                                    color = colors.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
private fun ActionFileButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RozkladTheme.colors
    Surface(
        color = if (primary) colors.accent else colors.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        border = if (primary) null else BorderStroke(1.dp, colors.hairline),
        modifier = modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = AppIcons.Download,
                contentDescription = null,
                tint = if (primary) colors.onAccent else colors.textPrimary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (primary) colors.onAccent else colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun EmptyStateBox(text: String) {
    val colors = RozkladTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = colors.textSecondary, fontSize = 14.sp)
    }
}
