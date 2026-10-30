package com.kaizenly.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import com.kaizenly.app.MainActivity
import com.kaizenly.app.R
import com.kaizenly.app.core.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.content.ComponentName
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Preset widget: hero digits on the left (1.2 weight) and up to three presets plus
 * an add slot and a play button on the right (`_widget_preset_layout`).
 *
 * Behaviour decoded from `WidgetPresetProvider.b()`:
 *  - a running session (end - now > 1000 ms) turns the widget into a countdown with
 *    a lock badge and no preset column; tapping it opens the app;
 *  - otherwise the hero shows the selected preset as mm:ss and opens the app with
 *    that timer, the selected box opens the wheel editor, other boxes select, and
 *    the play box starts a session.
 */
class PresetWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_SELECT_PRESET = "com.kaizenly.app.widgets.ACTION_SELECT_PRESET"
        const val ACTION_REFRESH = "com.kaizenly.app.widgets.ACTION_REFRESH"
        const val EXTRA_WIDGET_ID = "com.kaizenly.app.widgets.EXTRA_WIDGET_ID"
        const val EXTRA_PRESET_INDEX = "com.kaizenly.app.widgets.EXTRA_PRESET_INDEX"

        fun refresh(context: Context, full: Boolean = true) {
            val app = context.applicationContext
            val intent = Intent(app, PresetWidgetProvider::class.java)
                .setAction(ACTION_REFRESH)
                .putExtra("full", full)
            app.sendBroadcast(intent)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch { ids.forEach { render(app, manager, it) } }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle
    ) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch { render(app, manager, id) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        when (intent.action) {
            ACTION_SELECT_PRESET -> {
                val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, 0)
                val index = intent.getIntExtra(EXTRA_PRESET_INDEX, 0)
                if (widgetId == 0) return
                WidgetPrefs.setSelected(app, widgetId, index)
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        render(app, manager, widgetId)
                    } finally {
                        pending?.finish()
                    }
                }
            }

            ACTION_REFRESH -> {
                val ids = manager.getAppWidgetIds(
                    ComponentName(app, PresetWidgetProvider::class.java)
                )
                if (ids.isEmpty()) return
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        ids.forEach { render(app, manager, it) }
                    } finally {
                        pending?.finish()
                    }
                }
            }
        }
    }

    private fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
        try {
            val prefs = Prefs.get(context)
            val dark = darkTheme(context, prefs)
            val density = context.resources.displayMetrics.density

            val options = manager.getAppWidgetOptions(widgetId)
            val portrait = context.resources.configuration.orientation !=
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
            var widthDp = options.getInt(
                if (portrait) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
                else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,
                140
            )
            var heightDp = options.getInt(
                if (portrait) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
                else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,
                110
            )
            if (widthDp <= 0) widthDp = 140
            if (heightDp <= 0) heightDp = 110

            val paddingDp = 20
            val contentW = max(1, widthDp - paddingDp)
            val contentH = max(1, heightDp - paddingDp)
            val presets = WidgetPrefs.presets(context, widgetId)
            val selectedIndex = WidgetPrefs.selected(context, widgetId)
            val selectedMinutes = presets.getOrElse(selectedIndex) { presets.first() }

            val remaining = prefs.sessionEndAt - System.currentTimeMillis()
            val countdown = remaining > 1000
            val views = RemoteViews(context.packageName, R.layout.widget_preset)

            val cell = (15f * density).roundToInt()
            val stacked = WidgetArt.useStackedDigits(
                WidgetArt.presetHeroWidth(contentW.toFloat(), countdown),
                max(1f, contentH - 40f)
            )
            val heroText = if (countdown) {
                WidgetArt.timerText((remaining / 60_000.0).roundToInt().coerceAtLeast(1))
            } else {
                WidgetArt.timerText(selectedMinutes)
            }
            val heroBitmap = if (stacked) {
                WidgetArt.stackedTimerBitmap(cell, heroText)
            } else {
                WidgetArt.timerBitmap(cell, heroText)
            }
            views.setImageViewBitmap(R.id.widget_hero_digits, heroBitmap)

            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (dark) R.drawable.widget_bg else R.drawable.widget_bg_light
            )
            val ink = if (dark) INK_DARK else INK_LIGHT
            views.setInt(R.id.widget_hero_digits, "setColorFilter", ink)

            val openApp = PendingIntent.getActivity(
                context,
                widgetId * 10 + 8,
                Intent(context, MainActivity::class.java).apply {
                    if (!countdown) putExtra(MainActivity.EXTRA_SET_TIMER_MINUTES, selectedMinutes)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_hero, openApp)

            if (countdown) {
                views.setViewVisibility(R.id.widget_preset_column, android.view.View.GONE)
                views.setViewVisibility(R.id.widget_hero_lock, android.view.View.VISIBLE)
                views.setInt(R.id.widget_hero_lock, "setColorFilter", if (dark) LOCK_DARK else LOCK_LIGHT)
                manager.updateAppWidget(widgetId, views)
                return
            }

            views.setViewVisibility(R.id.widget_preset_column, android.view.View.VISIBLE)
            views.setViewVisibility(R.id.widget_hero_lock, android.view.View.GONE)

            val boxIds = intArrayOf(
                R.id.widget_preset1, R.id.widget_preset2, R.id.widget_preset3
            )
            val textIds = intArrayOf(
                R.id.widget_preset1_text, R.id.widget_preset2_text, R.id.widget_preset3_text
            )
            val sizeSp = presetTextSizeSp(contentH, presets.size, density)
            val padV = clampPx(contentH, 2f, 8f, 0.14f)
            val padH = clampPx(max(1, contentW / 2), 4f, 14f, 0.08f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val gap = WidgetArt.boxGap(contentH, presets.size)
                intArrayOf(
                    R.id.widget_preset1,
                    R.id.widget_preset2,
                    R.id.widget_preset3,
                    R.id.widget_add_box
                ).forEach { views.setViewLayoutMargin(it, 3, gap, TypedValue.COMPLEX_UNIT_DIP) }
            }

            for (index in 0..2) {
                val exists = index < presets.size
                views.setViewVisibility(
                    boxIds[index],
                    if (exists) android.view.View.VISIBLE else android.view.View.GONE
                )
                if (!exists) continue
                val active = index == selectedIndex
                views.setInt(
                    boxIds[index],
                    "setBackgroundResource",
                    when {
                        active -> R.drawable.widget_box_filled
                        dark -> R.drawable.widget_box_faded
                        else -> R.drawable.widget_box_faded_light
                    }
                )
                views.setTextViewText(textIds[index], WidgetArt.timerText(presets[index]))
                views.setTextColor(
                    textIds[index],
                    if (active) ON_ACCENT else inkVariant(dark)
                )
                views.setTextViewTextSize(
                    textIds[index],
                    TypedValue.COMPLEX_UNIT_SP,
                    sizeSp
                )
                views.setViewPadding(
                    textIds[index],
                    (padH * density).roundToInt(),
                    (padV * density).roundToInt(),
                    (padH * density).roundToInt(),
                    (padV * density).roundToInt()
                )

                val click = if (active) {
                    PendingIntent.getActivity(
                        context,
                        widgetId * 10 + index,
                        Intent(context, WidgetWheelActivity::class.java).apply {
                            putExtra(WidgetWheelActivity.EXTRA_WIDGET_ID, widgetId)
                            putExtra(WidgetWheelActivity.EXTRA_EDIT_INDEX, index)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                } else {
                    PendingIntent.getBroadcast(
                        context,
                        widgetId * 10 + index,
                        Intent(context, PresetWidgetProvider::class.java).apply {
                            action = ACTION_SELECT_PRESET
                            putExtra(EXTRA_WIDGET_ID, widgetId)
                            putExtra(EXTRA_PRESET_INDEX, index)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                views.setOnClickPendingIntent(boxIds[index], click)
            }

            val canAdd = presets.size < WidgetPrefs.MAX_PRESETS
            views.setViewVisibility(
                R.id.widget_add_box,
                if (canAdd) android.view.View.VISIBLE else android.view.View.GONE
            )
            if (canAdd) {
                views.setInt(
                    R.id.widget_add_box,
                    "setBackgroundResource",
                    if (dark) R.drawable.widget_box_faded else R.drawable.widget_box_faded_light
                )
                views.setOnClickPendingIntent(
                    R.id.widget_add_box,
                    PendingIntent.getActivity(
                        context,
                        widgetId * 10 + 9,
                        Intent(context, WidgetWheelActivity::class.java).apply {
                            putExtra(WidgetWheelActivity.EXTRA_WIDGET_ID, widgetId)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }
            views.setInt(
                R.id.widget_add_icon,
                "setColorFilter",
                inkVariant(dark)
            )
            views.setInt(R.id.widget_play_icon, "setColorFilter", ON_ACCENT)
            val iconPadding = WidgetArt.presetIconVerticalPaddingPx(
                contentH,
                presets.size,
                density
            )
            views.setViewPadding(R.id.widget_play_icon, 0, iconPadding, 0, iconPadding)
            views.setViewPadding(R.id.widget_add_icon, 0, iconPadding, 0, iconPadding)

            // Start the selected preset: the session-start overlay arrives in the next
            // loop; until then the main screen starts it directly.
            views.setOnClickPendingIntent(
                R.id.widget_play_box,
                PendingIntent.getActivity(
                    context,
                    selectedMinutes,
                    Intent(context, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_START_SESSION_MINUTES, selectedMinutes)
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                        )
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            manager.updateAppWidget(widgetId, views)
        } catch (_: Throwable) {
            // RemoteViews failures must not crash the host process.
        }
    }

    /** `WidgetPresetProvider.e()` converted to dp. */
    private fun presetTextSizeSp(heightDp: Int, count: Int, density: Float): Float {
        val box = WidgetArt.boxHeight(heightDp, count)
        val gap = WidgetArt.boxGap(heightDp, count)
        val fromHeight = max(1f, box - 2f * clamp(box * 0.14f, 2f, 8f)) / 1.28f
        val halfWidth = (box * 2.2f) / 2f
        val fromWidth = max(1f, halfWidth - 2f * clamp(halfWidth * 0.08f, 4f, 14f)) / 3.1f
        return max(6f, min(24f, min(fromHeight, fromWidth)))
    }

    private fun clamp(value: Float, low: Float, high: Float): Float =
        max(low, min(high, value))

    private fun clampPx(heightDp: Int, low: Float, high: Float, ratio: Float): Float =
        clamp(heightDp * ratio, low, high)

    private fun inkVariant(dark: Boolean): Int = if (dark) INK_DARK else INK_LIGHT

    private val INK_DARK = 0xFFFBECE1.toInt()
    private val INK_LIGHT = 0xFF2C2A29.toInt()
    private val ON_ACCENT = 0xFF1E1C1A.toInt()
    private val LOCK_DARK = 0xFF9A8E86.toInt()
    private val LOCK_LIGHT = 0xFF787170.toInt()

    private fun darkTheme(context: Context, prefs: Prefs): Boolean = when (prefs.themeMode) {
        2 -> true
        1 -> false
        else -> (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
}
