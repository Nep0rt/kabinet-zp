package ua.zt.zturozklad.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.zt.zturozklad.ZtuRozkladApp
import ua.zt.zturozklad.domain.model.AppSettings
import ua.zt.zturozklad.domain.model.ThemeMode
import ua.zt.zturozklad.ui.theme.RozkladTheme
import ua.zt.zturozklad.ui.theme.ZtuRozkladTheme
import ua.zt.zturozklad.ui.theme.buildRozkladColors

class ScheduleWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setResult(Activity.RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        // Перевіряємо, що переданий appWidgetId справді належить нашому ScheduleWidgetProvider
        val widgetInfo = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)
        if (widgetInfo == null || widgetInfo.provider.className != ScheduleWidgetProvider::class.java.name) {
            finish()
            return
        }

        val initialConfig = WidgetPrefs.load(this, appWidgetId)
        val app = application as ZtuRozkladApp

        setContent {
            val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AppSettings()
            )
            val systemDark = isSystemInDarkTheme()
            val isDarkApp = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(isDarkApp) {
                val style = if (isDarkApp) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            ZtuRozkladTheme(
                themeMode = settings.themeMode,
                colorPalette = settings.colorPalette,
                customAccentArgb = settings.customAccentArgb
            ) {
                WidgetConfigScreen(
                    initial = initialConfig,
                    appSettings = settings,
                    onSave = { updated ->
                        WidgetPrefs.save(this, appWidgetId, updated)
                        ScheduleWidgetProvider.updateWidgetAsync(
                            this,
                            AppWidgetManager.getInstance(this),
                            appWidgetId
                        )
                        val resultIntent = Intent().putExtra(
                            AppWidgetManager.EXTRA_APPWIDGET_ID,
                            appWidgetId
                        )
                        setResult(Activity.RESULT_OK, resultIntent)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun WidgetConfigScreen(
    initial: WidgetConfig,
    appSettings: AppSettings,
    onSave: (WidgetConfig) -> Unit
) {
    val colors = RozkladTheme.colors
    val systemDark = isSystemInDarkTheme()

    var opacityPercent by remember { mutableIntStateOf(initial.opacityPercent) }
    var themeStyle by remember { mutableStateOf(initial.themeStyle) }
    var autoTomorrow by remember { mutableStateOf(initial.autoSwitchTomorrow) }
    var showLocation by remember { mutableStateOf(initial.showLocationAndShelter) }

    val previewIsDark = when (themeStyle) {
        WidgetThemeStyle.DARK -> true
        WidgetThemeStyle.LIGHT -> false
        WidgetThemeStyle.SYSTEM -> systemDark
    }
    val previewPalette = remember(previewIsDark, appSettings.colorPalette, appSettings.customAccentArgb) {
        buildRozkladColors(
            palette = appSettings.colorPalette,
            isDark = previewIsDark,
            customAccentArgb = appSettings.customAccentArgb
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Шапка
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = "Налаштування віджета",
                color = colors.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Прозорість, фон та відображення пар",
                color = colors.textMuted,
                fontSize = 13.sp
            )
        }

        HorizontalDivider(thickness = 1.dp, color = colors.hairline)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Живе прев'ю віджета на спокійній підкладці (щоб бачити прозорість у реальному часі)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            if (previewIsDark) {
                                listOf(Color(0xFF1F2937), Color(0xFF111827), Color(0xFF1E293B))
                            } else {
                                listOf(Color(0xFFDCE4EE), Color(0xFFCBD5E1), Color(0xFFE2E8F0))
                            }
                        )
                    )
                    .padding(18.dp)
            ) {
                val bgAlpha = (opacityPercent / 100f).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(previewPalette.surface.copy(alpha = bgAlpha))
                        .border(
                            width = if (opacityPercent < 15) 1.dp else 0.dp,
                            color = previewPalette.textPrimary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(22.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Сьогодні · Четвер, 24.12",
                            color = previewPalette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "КН-26-1 · 1 підгр.",
                            color = previewPalette.textMuted,
                            fontSize = 11.sp
                        )
                    }

                    Text(
                        text = "Зараз іде · залишилось 25 хв",
                        color = previewPalette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )

                    PreviewLessonRow(
                        start = "10:00",
                        end = "11:20",
                        title = "Основи програмування",
                        meta = if (showLocation) "Лекц. · 238 · Укриття У14" else "Лекц.",
                        barColor = previewPalette.accent,
                        textPrimary = previewPalette.textPrimary,
                        textSecondary = previewPalette.textSecondary,
                        textMuted = previewPalette.textMuted,
                        highlightTime = true
                    )
                    PreviewLessonRow(
                        start = "11:40",
                        end = "13:00",
                        title = "Лінійна алгебра",
                        meta = if (showLocation) "Практ. · Дистанційно 3" else "Практ.",
                        barColor = previewPalette.practiceInk,
                        textPrimary = previewPalette.textPrimary,
                        textSecondary = previewPalette.textSecondary,
                        textMuted = previewPalette.textMuted,
                        highlightTime = false
                    )
                }
            }

            // Прозорість фону (як у One UI)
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
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Непрозорість фону",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "$opacityPercent%",
                            color = colors.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }

                    Slider(
                        value = opacityPercent.toFloat(),
                        onValueChange = { opacityPercent = (it / 5f).toInt() * 5 },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.accent,
                            inactiveTrackColor = colors.hairline
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0 to "Прозорий", 40 to "40%", 75 to "75%", 100 to "100%").forEach { (pct, label) ->
                            val selected = opacityPercent == pct
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) colors.accentSubtle else colors.surfaceRaised)
                                    .border(
                                        1.dp,
                                        if (selected) colors.accent.copy(alpha = 0.45f) else colors.hairline,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { opacityPercent = pct }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) colors.accent else colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }
            }

            // Тема фону віджета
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
                        text = "Колір фону віджета",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WidgetThemeStyle.entries.forEach { style ->
                            val selected = themeStyle == style
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) colors.accentSubtle else colors.surfaceRaised)
                                    .border(
                                        1.dp,
                                        if (selected) colors.accent.copy(alpha = 0.45f) else colors.hairline,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { themeStyle = style }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = style.label,
                                    color = if (selected) colors.accent else colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // Додаткові опції
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    WidgetSwitchRow(
                        title = "Автоперехід на завтра",
                        subtitle = "Після завершення пар показувати розклад на наступний день",
                        checked = autoTomorrow,
                        onCheckedChange = { autoTomorrow = it }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.hairline)
                    Spacer(modifier = Modifier.height(12.dp))
                    WidgetSwitchRow(
                        title = "Аудиторія та укриття",
                        subtitle = "Відображати номер аудиторії, сектор укриття або дистанційний формат",
                        checked = showLocation,
                        onCheckedChange = { showLocation = it }
                    )
                }
            }
        }

        // Нижня кнопка збереження
        HorizontalDivider(thickness = 1.dp, color = colors.hairline)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Button(
                onClick = {
                    onSave(
                        WidgetConfig(
                            opacityPercent = opacityPercent,
                            themeStyle = themeStyle,
                            autoSwitchTomorrow = autoTomorrow,
                            showLocationAndShelter = showLocation
                        )
                    )
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Зберегти віджет",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun PreviewLessonRow(
    start: String,
    end: String,
    title: String,
    meta: String,
    barColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    textMuted: Color,
    highlightTime: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.width(42.dp)) {
            Text(
                text = start,
                color = if (highlightTime) barColor else textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = end,
                color = textMuted,
                fontSize = 10.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
        Box(
            modifier = Modifier
                .padding(start = 6.dp, top = 2.dp, end = 10.dp)
                .width(2.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(barColor)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = meta,
                color = textSecondary,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun WidgetSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = RozkladTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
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
                text = title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = colors.textMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textMuted,
                uncheckedTrackColor = colors.surfaceRaised,
                uncheckedBorderColor = colors.hairline
            )
        )
    }
}
