package ua.zt.zturozklad.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.zt.zturozklad.ui.theme.RozkladTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val OFFLINE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM 'о' HH:mm")

/**
 * Спокійний офлайн-банер із точною датою й часом останнього кешування даних.
 */
@Composable
fun OfflineCacheBanner(
    syncedAtMillis: Long?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RozkladTheme.colors
    val timeText = remember(syncedAtMillis) {
        if (syncedAtMillis == null || syncedAtMillis <= 0L) {
            "Дані з локального кешу"
        } else {
            val formatted = Instant.ofEpochMilli(syncedAtMillis)
                .atZone(ZoneId.systemDefault())
                .format(OFFLINE_TIME_FORMATTER)
            "Оновлено $formatted"
        }
    }

    Surface(
        color = colors.warningBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.warningBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            ) {
                Icon(
                    imageVector = AppIcons.WifiOff,
                    contentDescription = null,
                    tint = colors.warningText,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(15.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Офлайн · $timeText",
                        color = colors.warningText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "Підключіться до інтернету, щоб отримати актуальну інформацію",
                        color = colors.warningText.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
            Text(
                text = "Оновити",
                color = colors.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable { onRetry() }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}
