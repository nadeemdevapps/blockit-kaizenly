package com.kaizenly.app.widget

import android.content.Context
import android.content.SharedPreferences

/**
 * Widget state, kept in the same prefs file the app uses so a backup/clear
 * behaves like one unit.
 *
 * Keys mirror blockit: `presets_from_widget_<widgetId>` is a "#"-separated list
 * (default "15#0#0"), `selected_preset_widget_<widgetId>` is the active index.
 */
object WidgetPrefs {

    private const val NAME = "kaizenly"
    private const val SEP = "#"

    /**
     * Longest widget preset, in minutes: 15 h — the same ceiling as the manual
     * session wheel (`Prefs.PREMIUM_MAX_MINUTES`, 900). blockit capped presets
     * at 720.
     */
    const val MAX_MINUTES = 900
    const val MAX_PRESETS = 3

    private fun sp(context: Context): SharedPreferences =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun presets(context: Context, widgetId: Int): List<Int> {
        val raw = sp(context).getString("presets_from_widget_$widgetId", "15#0#0") ?: "15#0#0"
        return raw.split(SEP)
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..MAX_MINUTES }
            .take(MAX_PRESETS)
            .ifEmpty { listOf(15) }
    }

    fun selected(context: Context, widgetId: Int): Int {
        val index = sp(context).getInt("selected_preset_widget_$widgetId", 0)
        val size = presets(context, widgetId).size
        return index.coerceIn(0, size - 1)
    }

    fun setSelected(context: Context, widgetId: Int, index: Int) {
        sp(context).edit().putInt("selected_preset_widget_$widgetId", index).apply()
    }

    fun savePresets(context: Context, widgetId: Int, presets: List<Int>) {
        val clean = presets.filter { it in 1..MAX_MINUTES }.take(MAX_PRESETS)
        if (clean.isEmpty()) return
        sp(context).edit()
            .putString("presets_from_widget_$widgetId", clean.joinToString(SEP))
            .apply()
    }
}
