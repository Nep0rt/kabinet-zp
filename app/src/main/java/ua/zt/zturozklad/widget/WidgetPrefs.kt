package ua.zt.zturozklad.widget

import android.content.Context
import android.content.res.Configuration

enum class WidgetThemeStyle(val label: String) {
    SYSTEM("Системна"),
    DARK("Темна"),
    LIGHT("Світла")
}

data class WidgetConfig(
    val opacityPercent: Int = 85, // 0 = повністю прозорий, 100 = суцільний фон
    val themeStyle: WidgetThemeStyle = WidgetThemeStyle.SYSTEM,
    val autoSwitchTomorrow: Boolean = true,
    val showLocationAndShelter: Boolean = true
) {
    fun resolveIsDark(context: Context): Boolean = when (themeStyle) {
        WidgetThemeStyle.DARK -> true
        WidgetThemeStyle.LIGHT -> false
        WidgetThemeStyle.SYSTEM -> {
            val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            mode == Configuration.UI_MODE_NIGHT_YES
        }
    }
}

object WidgetPrefs {
    private const val PREFS_NAME = "ztu_widget_prefs"

    fun load(context: Context, appWidgetId: Int): WidgetConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefix = "w_${appWidgetId}_"
        val styleName = prefs.getString("${prefix}theme", WidgetThemeStyle.SYSTEM.name)
        val style = WidgetThemeStyle.entries.firstOrNull { it.name == styleName } ?: WidgetThemeStyle.SYSTEM
        return WidgetConfig(
            opacityPercent = prefs.getInt("${prefix}opacity", 85).coerceIn(0, 100),
            themeStyle = style,
            autoSwitchTomorrow = prefs.getBoolean("${prefix}auto_tomorrow", true),
            showLocationAndShelter = prefs.getBoolean("${prefix}show_loc", true)
        )
    }

    fun save(context: Context, appWidgetId: Int, config: WidgetConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefix = "w_${appWidgetId}_"
        prefs.edit()
            .putInt("${prefix}opacity", config.opacityPercent.coerceIn(0, 100))
            .putString("${prefix}theme", config.themeStyle.name)
            .putBoolean("${prefix}auto_tomorrow", config.autoSwitchTomorrow)
            .putBoolean("${prefix}show_loc", config.showLocationAndShelter)
            .apply()
    }

    fun delete(context: Context, appWidgetId: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefix = "w_${appWidgetId}_"
        prefs.edit()
            .remove("${prefix}opacity")
            .remove("${prefix}theme")
            .remove("${prefix}auto_tomorrow")
            .remove("${prefix}show_loc")
            .apply()
    }
}
