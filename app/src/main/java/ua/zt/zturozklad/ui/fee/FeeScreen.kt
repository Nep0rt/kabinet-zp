package ua.zt.zturozklad.ui.fee

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.zt.zturozklad.domain.model.FeeSnapshot
import ua.zt.zturozklad.domain.model.FeeTabData
import ua.zt.zturozklad.ui.components.AppIcons
import ua.zt.zturozklad.ui.components.OfflineCacheBanner
import ua.zt.zturozklad.ui.theme.RozkladTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val FEE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeeScreen(
    snapshot: FeeSnapshot?,
    isLoading: Boolean,
    isOffline: Boolean,
    onRefresh: () -> Unit,
    onCopied: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = RozkladTheme.colors
    val context = LocalContext.current
    val tabs = snapshot?.tabs.orEmpty()
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val safeIndex = selectedTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val currentTab = tabs.getOrNull(safeIndex)

    val copyToClipboard: (String, String) -> Unit = remember(context, onCopied) {
        { label, text ->
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            onCopied("Скопійовано: $label")
        }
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
                    text = "Оплата",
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
                                .format(FEE_TIME_FMT)
                            "Оновлено о $t"
                        }
                        else -> "Реквізити та історія платежів"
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

        // Сегмент Навчання / Гуртожиток
        if (tabs.size > 1) {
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
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == safeIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) colors.surfaceRaised else Color.Transparent)
                            .clickable { selectedTabIndex = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.title,
                            color = if (selected) colors.textPrimary else colors.textMuted,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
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
            if (currentTab == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isLoading) "Завантаження даних оплати" else "Дані оплати відсутні",
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                FeeTabContent(
                    tab = currentTab,
                    onCopy = copyToClipboard
                )
            }
        }
    }
}

@Composable
private fun FeeTabContent(
    tab: FeeTabData,
    onCopy: (label: String, text: String) -> Unit
) {
    val colors = RozkladTheme.colors
    val statusColor = when {
        tab.isDebt -> colors.negative
        tab.isOverpayment -> colors.positive
        else -> colors.textSecondary
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Картка балансу
        item(key = "balance_${tab.key}") {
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
                    if (tab.badgeText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(statusColor.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = tab.badgeText,
                                color = statusColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (tab.amountLabel.isNotBlank()) {
                        Text(
                            text = tab.amountLabel,
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }

                    if (tab.amountValue.isNotBlank()) {
                        Text(
                            text = tab.amountValue,
                            color = colors.textPrimary,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }

                    if (tab.updatedNote.isNotBlank()) {
                        Text(
                            text = tab.updatedNote,
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }

                    if (tab.facts.isNotEmpty()) {
                        HorizontalDivider(thickness = 1.dp, color = colors.hairline)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            tab.facts.forEach { fact ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = fact.label,
                                        color = colors.textMuted,
                                        fontSize = 13.sp
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = if (fact.copyValue != null) {
                                            Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { onCopy(fact.label, fact.copyValue) }
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        } else Modifier
                                    ) {
                                        Text(
                                            text = fact.value,
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                        if (fact.copyValue != null) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = AppIcons.Copy,
                                                contentDescription = "Скопіювати",
                                                tint = colors.textMuted,
                                                modifier = Modifier.size(14.dp)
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

        // Реквізити для оплати
        if (tab.requisites.isNotEmpty()) {
            item(key = "requisites_${tab.key}") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Реквізити для оплати",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (!tab.copyAllText.isNullOrBlank()) {
                            Surface(
                                color = colors.accentSubtle,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
                                modifier = Modifier.clickable {
                                    onCopy("Усі реквізити", tab.copyAllText)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Copy,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Скопіювати все",
                                        color = colors.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(4.dp)) {
                            tab.requisites.forEachIndexed { idx, tile ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = colors.hairline,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            val toCopy = tile.copyValue ?: tile.value
                                            onCopy(tile.label, toCopy)
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = tile.label,
                                            color = colors.textMuted,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = tile.value,
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp,
                                            fontFamily = if (tile.isMonospace) FontFamily.Monospace else FontFamily.SansSerif,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                        if (!tile.note.isNullOrBlank()) {
                                            Text(
                                                text = tile.note,
                                                color = colors.textMuted,
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = AppIcons.Copy,
                                        contentDescription = "Скопіювати",
                                        tint = colors.textMuted,
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Історія нарахувань і оплат
        if (tab.history.isNotEmpty()) {
            item(key = "history_title_${tab.key}") {
                Text(
                    text = "Історія нарахувань і оплат",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            items(tab.history) { row ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = row.title,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = row.date,
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        Text(
                            text = row.amount,
                            color = if (row.isAccrued) colors.textPrimary else colors.positive,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }
    }
}
