package ua.zt.zturozklad.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import ua.zt.zturozklad.domain.model.AppSettings
import ua.zt.zturozklad.domain.model.ColorPaletteId
import ua.zt.zturozklad.domain.model.SubgroupFilter
import ua.zt.zturozklad.domain.model.ThemeMode

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ztu_settings")

class SettingsRepository(private val context: Context) {

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[KEY_THEME_MODE]?.let { name ->
                ThemeMode.entries.firstOrNull { it.name == name }
            } ?: ThemeMode.SYSTEM,
            colorPalette = prefs[KEY_COLOR_PALETTE]?.let { name ->
                ColorPaletteId.entries.firstOrNull { it.name == name }
            } ?: ColorPaletteId.COBALT,
            customAccentArgb = prefs[KEY_CUSTOM_ACCENT] ?: 0xFF3B82F6L,
            subgroupFilter = prefs[KEY_SUBGROUP]?.let { name ->
                SubgroupFilter.entries.firstOrNull { it.name == name }
            } ?: SubgroupFilter.FIRST,
            backgroundSyncEnabled = prefs[KEY_BG_SYNC_ENABLED] ?: true,
            syncIntervalMinutes = prefs[KEY_SYNC_INTERVAL] ?: 15,
            quietHoursEnabled = prefs[KEY_QUIET_HOURS] ?: true,
            notifyOnChanges = prefs[KEY_NOTIFY_CHANGES] ?: true,
            notifyOnGrades = prefs[KEY_NOTIFY_GRADES] ?: true,
            firstLessonReminderEnabled = prefs[KEY_REMINDER_ENABLED] ?: true,
            reminderMinutesBefore = prefs[KEY_REMINDER_MINUTES] ?: 30
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setColorPalette(palette: ColorPaletteId) {
        context.settingsDataStore.edit { it[KEY_COLOR_PALETTE] = palette.name }
    }

    suspend fun setCustomAccentArgb(argb: Long) {
        context.settingsDataStore.edit {
            it[KEY_CUSTOM_ACCENT] = argb
            it[KEY_COLOR_PALETTE] = ColorPaletteId.CUSTOM.name
        }
    }

    suspend fun setSubgroupFilter(filter: SubgroupFilter) {
        context.settingsDataStore.edit { it[KEY_SUBGROUP] = filter.name }
    }

    suspend fun setBackgroundSync(enabled: Boolean, intervalMinutes: Int? = null) {
        context.settingsDataStore.edit {
            it[KEY_BG_SYNC_ENABLED] = enabled
            if (intervalMinutes != null) {
                it[KEY_SYNC_INTERVAL] = intervalMinutes.coerceAtLeast(15)
            }
        }
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_QUIET_HOURS] = enabled }
    }

    suspend fun setNotifyOnChanges(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_NOTIFY_CHANGES] = enabled }
    }

    suspend fun setNotifyOnGrades(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_NOTIFY_GRADES] = enabled }
    }

    suspend fun setFirstLessonReminder(enabled: Boolean, minutesBefore: Int? = null) {
        context.settingsDataStore.edit {
            it[KEY_REMINDER_ENABLED] = enabled
            if (minutesBefore != null) {
                it[KEY_REMINDER_MINUTES] = minutesBefore.coerceIn(5, 180)
            }
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_COLOR_PALETTE = stringPreferencesKey("color_palette")
        private val KEY_CUSTOM_ACCENT = longPreferencesKey("custom_accent_argb")
        private val KEY_SUBGROUP = stringPreferencesKey("subgroup_filter")
        private val KEY_BG_SYNC_ENABLED = booleanPreferencesKey("bg_sync_enabled")
        private val KEY_SYNC_INTERVAL = intPreferencesKey("sync_interval_min")
        private val KEY_QUIET_HOURS = booleanPreferencesKey("quiet_hours_enabled")
        private val KEY_NOTIFY_CHANGES = booleanPreferencesKey("notify_changes")
        private val KEY_NOTIFY_GRADES = booleanPreferencesKey("notify_grades")
        private val KEY_REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        private val KEY_REMINDER_MINUTES = intPreferencesKey("reminder_minutes_before")
    }
}
