package com.kaizenly.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.kaizenly.app.MainActivity
import com.kaizenly.app.R
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.TimeUtils
import com.kaizenly.app.data.SessionRepository
import com.kaizenly.app.data.db.KaizenDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Streak widget: the last 28 days as four week rows under the current streak
 * count, built from `d9.e.g` / `c0.d` (index 27 = today, three tinted layers).
 *
 * Deviations from blockit (documented): widget art is always our own glyphs and
 * palette; a day counts as done with the same target rule the celebration uses
 * (5 minutes on the first-ever day, 1 minute after that).
 */
class StreakWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val app = context.applicationContext
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            ids.forEach { render(app, manager, it) }
        }
        scheduleNextFace(app)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle
    ) {
        val app = context.applicationContext
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { render(app, manager, id) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_REFRESH) return
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, StreakWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            try {
                ids.forEach { render(app, manager, it) }
            } finally {
                pending?.finish()
            }
        }
        scheduleNextFace(app)
    }

    companion object {
        const val ACTION_REFRESH = "com.kaizenly.app.STREAK_WIDGET_REFRESH"

        /** Evening pulse: accent flips between 255 and 55 alpha every 1100 ms. */
        private const val PULSE_HOUR = 19

        fun refresh(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, StreakWidgetProvider::class.java).setAction(ACTION_REFRESH)
            app.sendBroadcast(intent)
        }

        /** Alarm for 19:00:05 today (or midnight tomorrow) so the pulse can start. */
        fun scheduleNextFace(context: Context) {
            try {
                val calendar = Calendar.getInstance()
                val hour = calendar.get(Calendar.HOUR_OF_DAY)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 5)
                calendar.set(Calendar.MILLISECOND, 0)
                if (hour < PULSE_HOUR) {
                    calendar.set(Calendar.HOUR_OF_DAY, PULSE_HOUR)
                } else {
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                    calendar.set(Calendar.HOUR_OF_DAY, 0)
                }
                val alarm = context.getSystemService(AlarmManager::class.java) ?: return
                val pending = PendingIntent.getBroadcast(
                    context,
                    7701,
                    Intent(context, StreakWidgetProvider::class.java).setAction(ACTION_REFRESH),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pending)
            } catch (_: Throwable) {
                // Widget chrome must never crash the app.
            }
        }

        private fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            try {
                val prefs = Prefs.get(context)
                val dark = darkTheme(context, prefs)
                val density = context.resources.displayMetrics.density
                val padding = (10f * density).roundToInt() * 2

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

                val widthPx = max(1, widthDp - padding)
                val heightPx = max(1, heightDp - padding)
                val cap = min(1f, (640f / max(widthPx, heightPx).toFloat()) / density)
                val bitmapWidth = max(1, (widthPx * density * cap).roundToInt())
                val bitmapHeight = max(1, (heightPx * density * cap).roundToInt())

                val data = load(context)
                val todayDone = data.met.getOrElse(27) { false }
                val sessionRunning = prefs.sessionEndAt > System.currentTimeMillis()
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val pulse = !todayDone && hour >= PULSE_HOUR && !sessionRunning

                val layers = WidgetArt.streakLayers(bitmapWidth, bitmapHeight, data)
                val layout = if (pulse) R.layout.widget_streak_pulse else R.layout.widget_streak
                val views = RemoteViews(context.packageName, layout)

                views.setImageViewBitmap(R.id.widget_streak_quiet, layers[0])
                views.setImageViewBitmap(R.id.widget_streak_ink, layers[1])
                views.setImageViewBitmap(R.id.widget_streak_accent, layers[2])
                if (pulse) {
                    val dim = WidgetArt.streakLayers(bitmapWidth, bitmapHeight, data, quietAlpha = 55)
                    views.setImageViewBitmap(R.id.widget_streak_accent_dim, dim[2])
                }

                views.setInt(
                    R.id.widget_streak_root,
                    "setBackgroundResource",
                    if (dark) R.drawable.widget_bg else R.drawable.widget_bg_light
                )
                views.setInt(R.id.widget_streak_quiet, "setColorFilter", if (dark) QUIET_DARK else QUIET_LIGHT)
                views.setInt(R.id.widget_streak_ink, "setColorFilter", if (dark) INK_DARK else INK_LIGHT)
                views.setInt(R.id.widget_streak_accent, "setColorFilter", if (dark) ACCENT_DARK else ACCENT_LIGHT)
                if (pulse) {
                    views.setInt(R.id.widget_streak_accent_dim, "setColorFilter", if (dark) ACCENT_DARK else ACCENT_LIGHT)
                }

                views.setOnClickPendingIntent(
                    R.id.widget_streak_root,
                    PendingIntent.getActivity(
                        context,
                        widgetId * 10 + 7,
                        Intent(context, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            putExtra(MainActivity.EXTRA_OPEN_TOWER, true)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                manager.updateAppWidget(widgetId, views)
            } catch (_: Throwable) {
                // A widget that cannot render must stay silent.
            }
        }

        private fun load(context: Context): WidgetArt.Streak = runBlocking(Dispatchers.IO) {
            val sessions = KaizenDatabase.get(context).sessionDao().allSessions()
            val perDay = sessions.groupBy { it.day }.mapValues { entry ->
                entry.value.sumOf { it.actualSeconds }
            }
            val firstDay = sessions.minOfOrNull { it.day }
            val today = System.currentTimeMillis()

            val met = BooleanArray(28)
            val days = ArrayList<String>(28)
            val calendar = Calendar.getInstance()
            calendar.add(Calendar.DAY_OF_YEAR, -27)
            for (index in 0 until 28) {
                val key = TimeUtils.dayKey(calendar.timeInMillis)
                days.add(key)
                val targetSeconds = (if (key == firstDay) 5 else 1) * 60L
                met[index] = (perDay[key] ?: 0L) >= targetSeconds
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }

            // Use the same full-history source as the home streak badge and the Tower.
            // Counting only the 28 cells above capped the widget at 28 even when the
            // tower has 366 days (the 28-day array is only for the grid, not the number).
            val streak = SessionRepository(context).currentStreak()
            WidgetArt.Streak(
                streak = streak,
                met = met,
                repaired = BooleanArray(28)
            )
        }

        /** Dark ink of the glass cards, or the light palette equivalent.
         *  Quiet cells are `colorOnSurface` at 16 % alpha, exactly like
         *  `res/color/widget_tile_quiet.xml`. */
        private val INK_DARK = 0xFFECFBE1.toInt()
        private val INK_LIGHT = 0xFF2A2C29.toInt()
        private val QUIET_DARK = 0x29ECFBE1
        private val QUIET_LIGHT = 0x662A2C29
        private val ACCENT_DARK = 0xFF27F24C.toInt()
        private val ACCENT_LIGHT = 0xFF1DBF3A.toInt()

        /** 0 = system, 1 = light, 2 = dark (Prefs.themeMode). */
        private fun darkTheme(context: Context, prefs: Prefs): Boolean = when (prefs.themeMode) {
            2 -> true
            1 -> false
            else -> (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
    }
}
