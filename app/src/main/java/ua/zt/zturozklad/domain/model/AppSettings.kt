package ua.zt.zturozklad.domain.model

enum class ThemeMode(val label: String) {
    SYSTEM("Системна"),
    LIGHT("Світла"),
    DARK("Темна")
}

enum class ColorPaletteId(val label: String, val subtitle: String) {
    DYNAMIC("Системна", "Кольори телефону"),
    COBALT("Кобальт", "Графіт і синій акцент"),
    GRAPHITE("Графіт", "Спокійний монохром"),
    WARM("Папір", "Теплі нейтрали і бурштин"),
    SAGE("Хвоя", "Нейтральний зелений"),
    INK("Чорнило", "Глибокий синьо-сірий"),
    CUSTOM("Свій колір", "Власний основний акцент")
}

enum class SubgroupFilter(val label: String, val shortLabel: String) {
    ALL("Усі підгрупи", "Усі"),
    FIRST("1 підгрупа", "1 підгр."),
    SECOND("2 підгрупа", "2 підгр.")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorPalette: ColorPaletteId = ColorPaletteId.COBALT,
    val customAccentArgb: Long = 0xFF3B82F6L,
    val subgroupFilter: SubgroupFilter = SubgroupFilter.FIRST,
    val backgroundSyncEnabled: Boolean = true,
    val syncIntervalMinutes: Int = 15,
    val quietHoursEnabled: Boolean = true,
    val notifyOnChanges: Boolean = true,
    val notifyOnGrades: Boolean = true,
    val firstLessonReminderEnabled: Boolean = true,
    val reminderMinutesBefore: Int = 30
)
