package ua.zt.zturozklad.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import ua.zt.zturozklad.BuildConfig
import ua.zt.zturozklad.domain.model.AppSettings
import ua.zt.zturozklad.domain.model.ColorPaletteId
import ua.zt.zturozklad.domain.model.StudentProfile
import ua.zt.zturozklad.domain.model.SubgroupFilter
import ua.zt.zturozklad.domain.model.ThemeMode
import ua.zt.zturozklad.ui.components.AppIcons
import ua.zt.zturozklad.ui.theme.RozkladTheme
import ua.zt.zturozklad.ui.theme.palettePreviewAccent

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    profile: StudentProfile?,
    notificationsAllowed: Boolean,
    onBack: () -> Unit,
    onSelectSubgroup: (SubgroupFilter) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectColorPalette: (ColorPaletteId) -> Unit,
    onSelectCustomAccent: (Long) -> Unit,
    onToggleBackgroundSync: (Boolean) -> Unit,
    onSelectSyncInterval: (Int) -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onToggleNotifyChanges: (Boolean) -> Unit,
    onToggleNotifyGrades: (Boolean) -> Unit,
    onToggleFirstLessonReminder: (Boolean) -> Unit,
    onSelectReminderMinutes: (Int) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onTestNotification: () -> Unit,
    onLogout: () -> Unit
) {
    val colors = RozkladTheme.colors
    val context = LocalContext.current
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showColorPickerDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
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
            Text(
                text = "Налаштування",
                color = colors.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium
            )
        }

        HorizontalDivider(thickness = 1.dp, color = colors.hairline)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Профіль
            SectionBlock(title = "Акаунт кабінету") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = profile?.groupName?.takeIf { it.isNotBlank() } ?: "Група з кабінету",
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = profile?.fullName?.takeIf { it.isNotBlank() } ?: "cabinet.ztu.edu.ua",
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                    Surface(
                        color = colors.surfaceRaised,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.hairline),
                        modifier = Modifier.clickable { showLogoutDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = AppIcons.LogOut,
                                contentDescription = null,
                                tint = colors.negative,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Вийти",
                                color = colors.negative,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Підгрупа
            SectionBlock(title = "Підгрупа") {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Показувати заняття та нагадувати лише для обраної підгрупи",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SubgroupFilter.entries.forEach { option ->
                            ChoiceChip(
                                label = option.label,
                                selected = settings.subgroupFilter == option,
                                onClick = { onSelectSubgroup(option) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Оформлення + свій основний колір
            SectionBlock(title = "Оформлення") {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Тема інтерфейсу",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                ChoiceChip(
                                    label = mode.label,
                                    selected = settings.themeMode == mode,
                                    onClick = { onSelectThemeMode(mode) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = colors.hairline)

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Колірна база",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )

                        val availablePalettes = remember {
                            ColorPaletteId.entries.filter {
                                it != ColorPaletteId.DYNAMIC || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            availablePalettes.forEach { palette ->
                                val selected = settings.colorPalette == palette
                                val isCustom = palette == ColorPaletteId.CUSTOM
                                val previewAccent = palettePreviewAccent(
                                    palette = palette,
                                    isDark = colors.isDark,
                                    customAccentArgb = settings.customAccentArgb
                                )
                                val customHex = remember(settings.customAccentArgb) {
                                    String.format("#%06X", (settings.customAccentArgb.toInt() and 0xFFFFFF))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) colors.surfaceRaised else Color.Transparent)
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) colors.accent.copy(alpha = 0.45f) else colors.hairline,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            onSelectColorPalette(palette)
                                            if (isCustom) {
                                                showColorPickerDialog = true
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(previewAccent)
                                                .border(1.dp, colors.hairline, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = palette.label,
                                                color = colors.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = if (isCustom) "RGB-палітра · $customHex" else palette.subtitle,
                                                color = colors.textMuted,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isCustom) {
                                            Surface(
                                                color = if (selected) colors.accentSubtle else colors.surfaceRaised,
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (selected) colors.accent.copy(alpha = 0.45f) else colors.hairline
                                                )
                                            ) {
                                                Text(
                                                    text = "Палітра",
                                                    color = if (selected) colors.accent else colors.textSecondary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        if (selected) {
                                            Icon(
                                                imageVector = AppIcons.Check,
                                                contentDescription = null,
                                                tint = colors.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Фонове оновлення та сповіщення
            SectionBlock(title = "Фонове оновлення") {
                Column(modifier = Modifier.padding(16.dp)) {
                    ToggleRow(
                        title = "Перевіряти кабінет у фоні",
                        subtitle = "Якщо вимкнути, оновлення відбуватиметься лише при відкритті додатку",
                        checked = settings.backgroundSyncEnabled,
                        onCheckedChange = onToggleBackgroundSync
                    )

                    if (settings.backgroundSyncEnabled) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Інтервал перевірки",
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val intervals = listOf(15 to "15 хв", 30 to "30 хв", 60 to "1 год", 120 to "2 год")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            intervals.forEach { (mins, label) ->
                                ChoiceChip(
                                    label = label,
                                    selected = settings.syncIntervalMinutes == mins,
                                    onClick = { onSelectSyncInterval(mins) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(thickness = 1.dp, color = colors.hairline)
                        Spacer(modifier = Modifier.height(14.dp))

                        ToggleRow(
                            title = "Тихий режим уночі",
                            subtitle = "Не опитувати сервер з 23:00 до 06:30 для економії заряду",
                            checked = settings.quietHoursEnabled,
                            onCheckedChange = onToggleQuietHours
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(thickness = 1.dp, color = colors.hairline)
                        Spacer(modifier = Modifier.height(14.dp))

                        ToggleRow(
                            title = "Сповіщення про зміни розкладу",
                            subtitle = "Перенесення, скасування, зміна аудиторії та коментарі викладачів",
                            checked = settings.notifyOnChanges,
                            onCheckedChange = onToggleNotifyChanges
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(thickness = 1.dp, color = colors.hairline)
                        Spacer(modifier = Modifier.height(14.dp))

                        ToggleRow(
                            title = "Сповіщення про нові оцінки",
                            subtitle = "Повідомляти, коли у розділі Сесія з'явились або змінились бали",
                            checked = settings.notifyOnGrades,
                            onCheckedChange = onToggleNotifyGrades
                        )
                    }
                }
            }

            // Нагадування перед першою парою
            SectionBlock(title = "Нагадування перед першою парою") {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (!notificationsAllowed) {
                        Surface(
                            color = colors.warningBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.warningBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRequestNotificationPermission() }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Сповіщення вимкнені в системі",
                                    color = colors.warningText,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Дозволити",
                                    color = colors.accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    ToggleRow(
                        title = "Нагадувати перед першою парою",
                        subtitle = "Працює локально навіть без інтернету для першої фактичної пари дня",
                        checked = settings.firstLessonReminderEnabled,
                        onCheckedChange = onToggleFirstLessonReminder
                    )

                    if (settings.firstLessonReminderEnabled) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "За скільки хвилин нагадати",
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val reminderOptions = listOf(15, 30, 45, 60, 90)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            reminderOptions.forEach { mins ->
                                ChoiceChip(
                                    label = "$mins хв",
                                    selected = settings.reminderMinutesBefore == mins,
                                    onClick = { onSelectReminderMinutes(mins) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            color = colors.surfaceRaised,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.hairline),
                            modifier = Modifier.clickable { onTestNotification() }
                        ) {
                            Text(
                                text = "Перевірити сповіщення",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Контактна інформація та версія
            SectionBlock(title = "Контакти та про додаток") {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceRaised)
                            .border(1.dp, colors.hairline, RoundedCornerShape(10.dp))
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Nep0rt"))
                                    )
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = AppIcons.Send,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Telegram розробника",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "@Nep0rt",
                                    color = colors.accent,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        Icon(
                            imageVector = AppIcons.ExternalLink,
                            contentDescription = "Відкрити Telegram",
                            tint = colors.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Кабінет ЖП",
                            color = colors.textMuted,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "Версія ${BuildConfig.VERSION_NAME}",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showColorPickerDialog) {
        Dialog(onDismissRequest = { showColorPickerDialog = false }) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Свій колір оформлення",
                        color = colors.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium
                    )
                    CustomAccentColorPicker(
                        currentArgb = settings.customAccentArgb,
                        onColorSelected = onSelectCustomAccent
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showColorPickerDialog = false }) {
                            Text(
                                text = "Готово",
                                color = colors.accent,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Вийти з акаунта", fontWeight = FontWeight.Medium) },
            text = { Text("Збережений логін, пароль, сесія та локальний кеш будуть видалені з пристрою.") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    onLogout()
                }) {
                    Text("Вийти", color = colors.negative, fontWeight = FontWeight.Medium)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Скасувати", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun CustomAccentColorPicker(
    currentArgb: Long,
    onColorSelected: (Long) -> Unit
) {
    val colors = RozkladTheme.colors
    val initialHsv = remember(currentArgb) {
        FloatArray(3).apply {
            val c = currentArgb.toInt()
            android.graphics.Color.RGBToHSV(
                android.graphics.Color.red(c),
                android.graphics.Color.green(c),
                android.graphics.Color.blue(c),
                this
            )
        }
    }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var previewArgb by remember { mutableLongStateOf(currentArgb) }
    var hexInput by remember {
        mutableStateOf(String.format("#%06X", (currentArgb.toInt() and 0xFFFFFF)))
    }

    // Debounce: під час перетягування піпетки оновлюємо локальне прев'ю на 60 fps,
    // а запис у DataStore та перемальовку віджета виконуємо не частіше разу на 140 мс.
    LaunchedEffect(previewArgb) {
        if (previewArgb != currentArgb) {
            delay(140L)
            onColorSelected(previewArgb)
        }
    }

    fun emitHsv(h: Float, s: Float, v: Float) {
        val rgb = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
        val argb = (0xFF000000L or (rgb.toLong() and 0xFFFFFFL))
        previewArgb = argb
        hexInput = String.format("#%06X", (rgb and 0xFFFFFF))
    }

    val currentColorInt = previewArgb.toInt()
    val rVal = android.graphics.Color.red(currentColorInt)
    val gVal = android.graphics.Color.green(currentColorInt)
    val bVal = android.graphics.Color.blue(currentColorInt)
    val pureHueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))

    Surface(
        color = colors.surfaceRaised,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Оберіть будь-який RGB-колір на палітрі",
                color = colors.textSecondary,
                fontSize = 12.sp
            )

            // 1. 2D квадрат палітри (Насиченість × Яскравість) з піпеткою-прицілом
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, colors.hairline, RoundedCornerShape(10.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val newS = (offset.x / size.width).coerceIn(0f, 1f)
                            val newV = (1f - offset.y / size.height).coerceIn(0f, 1f)
                            sat = newS
                            value = newV
                            emitHsv(hue, sat, value)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val newS = (change.position.x / size.width).coerceIn(0f, 1f)
                            val newV = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                            sat = newS
                            value = newV
                            emitHsv(hue, sat, value)
                        }
                    }
            ) {
                // Горизонтальний градієнт: білий -> чистий відтінок
                drawRect(
                    brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor))
                )
                // Вертикальний градієнт: прозорий -> чорний
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
                )
                // Курсор-піпетка
                val cx = (sat * size.width).coerceIn(0f, size.width)
                val cy = ((1f - value) * size.height).coerceIn(0f, size.height)
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f),
                    radius = 11.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 9.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }

            // 2. Веселкова смуга відтінку (Hue 0..360)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, colors.hairline, RoundedCornerShape(8.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            hue = ((offset.x / size.width).coerceIn(0f, 1f)) * 360f
                            emitHsv(hue, sat, value)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            hue = ((change.position.x / size.width).coerceIn(0f, 1f)) * 360f
                            emitHsv(hue, sat, value)
                        }
                    }
            ) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color(0xFFFF0000),
                            Color(0xFFFFFF00),
                            Color(0xFF00FF00),
                            Color(0xFF00FFFF),
                            Color(0xFF0000FF),
                            Color(0xFFFF00FF),
                            Color(0xFFFF0000)
                        )
                    )
                )
                val hx = ((hue / 360f).coerceIn(0f, 1f)) * size.width
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f),
                    radius = 9.dp.toPx(),
                    center = Offset(hx, size.height / 2f),
                    style = Stroke(width = 3.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 7.5.dp.toPx(),
                    center = Offset(hx, size.height / 2f),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }

            // 3. Поточний RGB та HEX
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(currentColorInt))
                        .border(1.dp, colors.hairline, RoundedCornerShape(8.dp))
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.hairline, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val clean = raw.uppercase().take(7)
                            hexInput = clean
                            val stripped = clean.removePrefix("#")
                            if (stripped.length == 6 && stripped.all { it in "0123456789ABCDEF" }) {
                                val parsed = runCatching {
                                    0xFF000000L or stripped.toLong(16)
                                }.getOrNull()
                                if (parsed != null) {
                                    val c = parsed.toInt()
                                    val hsv = FloatArray(3)
                                    android.graphics.Color.RGBToHSV(
                                        android.graphics.Color.red(c),
                                        android.graphics.Color.green(c),
                                        android.graphics.Color.blue(c),
                                        hsv
                                    )
                                    hue = hsv[0]
                                    sat = hsv[1]
                                    value = hsv[2]
                                    previewArgb = parsed
                                    onColorSelected(parsed)
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        ),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = "R $rVal · G $gVal · B $bVal",
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
private fun SectionBlock(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = RozkladTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, colors.hairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            content()
        }
    }
}

@Composable
private fun ToggleRow(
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

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RozkladTheme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.accentSubtle else colors.surfaceRaised)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent.copy(alpha = 0.45f) else colors.hairline,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) colors.accent else colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}
