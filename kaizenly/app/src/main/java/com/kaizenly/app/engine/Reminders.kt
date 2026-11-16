package com.kaizenly.app.engine

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.kaizenly.app.MainActivity
import com.kaizenly.app.R
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.REMINDER_QUALIFYING_MINUTES
import com.kaizenly.app.core.StreakAudience
import com.kaizenly.app.core.TimeUtils
import com.kaizenly.app.core.dangerIsLastChance
import com.kaizenly.app.core.streakReminderVariant
import com.kaizenly.app.data.SessionRepository
import com.kaizenly.app.ui.screens.calculateTowerReserves
import com.kaizenly.app.ui.screens.shiftDayKey
import com.kaizenly.app.ui.screens.towerDayQualifies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.random.Random

/**
 * The two tower nudges, both ported from blockit:
 *
 *  - **evening nudge** — blockit `com.bumptech.glide.d.a0()`, an alarm at the last session
 *    start hour (blockit defaults to 19:00; Kaizenly keeps its own 20:30),
 *  - **danger nudge** — blockit `com.bumptech.glide.d.b0()`, an alarm in a random slot
 *    between 21:40 and 22:20 that counts the day down to midnight.
 *
 * A nudge is skipped when today already has a qualifying block or a session is running.
 */
object Reminders {

    private const val REQUEST = 3408
    private const val REQUEST_DANGER = 3409
    private const val HOUR = 20
    private const val MINUTE = 30

    /** Verified `b0()`: `new Random().nextInt(40) + 1300` minutes = 21:40 … 22:19. */
    private const val DANGER_FIRST_MINUTE = 21 * 60 + 40
    private const val DANGER_WINDOW_MINUTES = 40

    fun schedule(context: Context) {
        val prefs = Prefs.get(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        cancel(context, am, REQUEST, danger = false)
        cancel(context, am, REQUEST_DANGER, danger = true)

        if (!prefs.streakReminders) return

        val now = System.currentTimeMillis()
        arm(context, am, eveningAt(now), REQUEST, danger = false)
        arm(context, am, dangerAt(now), REQUEST_DANGER, danger = true)
    }

    private fun eveningAt(now: Long): Long = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, HOUR)
        set(Calendar.MINUTE, MINUTE)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    private fun dangerAt(now: Long): Long {
        val minutes = DANGER_FIRST_MINUTE + Random.nextInt(DANGER_WINDOW_MINUTES)
        return Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, minutes / 60)
            set(Calendar.MINUTE, minutes % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
    }

    private fun pending(context: Context, request: Int, danger: Boolean, flags: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            request,
            Intent(context, StreakReminderReceiver::class.java)
                .setAction(StreakReminderReceiver.ACTION_STREAK_REMINDER)
                .putExtra(StreakReminderReceiver.EXTRA_DANGER, danger),
            flags
        )

    private fun cancel(context: Context, am: AlarmManager, request: Int, danger: Boolean) {
        try {
            am.cancel(pending(context, request, danger, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        } catch (_: Throwable) {
        }
    }

    private fun arm(context: Context, am: AlarmManager, at: Long, request: Int, danger: Boolean) {
        val pi = pending(context, request, danger, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (_: Throwable) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } catch (_: Throwable) {
            }
        }
    }
}

private class TowerSnapshot(
    val todayMet: Boolean,
    val streakDays: Int,
    val reserves: Int,
    val lastFiveMinuteDay: String?,
    val hasAnySession: Boolean,
)

class StreakReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_STREAK_REMINDER) return
        val prefs = Prefs.get(context)
        if (!prefs.streakReminders) return
        val danger = intent.getBooleanExtra(EXTRA_DANGER, false)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                deliver(context, prefs, danger)
            } catch (_: Throwable) {
            } finally {
                Reminders.schedule(context)
                pending.finish()
            }
        }
    }

    private suspend fun deliver(context: Context, prefs: Prefs, danger: Boolean) {
        // Verified: blockit skips both nudges while a session is running.
        if (prefs.sessionEndAt > System.currentTimeMillis()) return
        val snapshot = snapshot(context)
        if (snapshot.todayMet) return
        if (danger) postDanger(context, snapshot) else postEvening(context, prefs, snapshot)
    }

    /** Verified: blockit reads today's rows, the repaired days and the reserve count. */
    private suspend fun snapshot(context: Context): TowerSnapshot {
        val prefs = Prefs.get(context)
        val sessions = SessionRepository(context).allSessions()
        val dayMinutes = sessions
            .groupBy { it.day }
            .mapValues { (_, rows) -> (rows.sumOf { it.actualSeconds } / 60).toInt() }
        val today = TimeUtils.dayKey()
        val since = prefs.streakFiveMinuteSince
        val repaired = prefs.repairedStreakDays

        fun qualifies(day: String): Boolean =
            towerDayQualifies(day, dayMinutes[day] ?: 0, since, day in repaired)

        var streak = 0
        var cursor: String? = if (qualifies(today)) today else shiftDayKey(today, -1)
        while (cursor != null && qualifies(cursor)) {
            streak++
            cursor = shiftDayKey(cursor, -1)
        }

        val eligible = (dayMinutes.keys.filter(::qualifies) + repaired).toSet()
        return TowerSnapshot(
            todayMet = qualifies(today),
            streakDays = streak,
            reserves = calculateTowerReserves(eligible, repaired, today),
            lastFiveMinuteDay = dayMinutes
                .filterValues { it >= REMINDER_QUALIFYING_MINUTES }
                .keys
                .maxOrNull(),
            hasAnySession = sessions.isNotEmpty(),
        )
    }

    private fun postEvening(context: Context, prefs: Prefs, snapshot: TowerSnapshot) {
        val installAge = try {
            System.currentTimeMillis() -
                context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        } catch (_: Throwable) {
            Long.MAX_VALUE
        }
        val variant = streakReminderVariant(
            lastFiveMinuteDay = snapshot.lastFiveMinuteDay,
            hasAnySession = snapshot.hasAnySession,
            today = TimeUtils.dayKey(),
            installAgeMs = installAge,
            inviteSent = prefs.streakInviteSent,
            streakDays = snapshot.streakDays,
        )
        if (variant == StreakAudience.NONE) return
        if (variant == StreakAudience.FIRST_BLOCK) prefs.streakInviteSent = true

        val title = when (variant) {
            StreakAudience.FIRST_BLOCK -> R.string.notif_streak_invite_title
            StreakAudience.RESTART -> R.string.notif_streak_restart_title
            else -> R.string.notif_streak_title
        }
        val text = when (variant) {
            StreakAudience.FIRST_BLOCK -> R.string.notif_streak_invite_text
            StreakAudience.RESTART -> R.string.notif_streak_restart_text
            else -> R.string.notif_streak_text
        }
        post(
            context = context,
            id = NOTIFICATION_ID,
            title = context.getString(title),
            text = context.getString(text),
        )
    }

    /** Verified: the danger push only fires with a tower to lose, and counts down to midnight. */
    private fun postDanger(context: Context, snapshot: TowerSnapshot) {
        if (snapshot.streakDays <= 0) return
        val lastChance = dangerIsLastChance(snapshot.reserves)
        val midnight = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val text = context.getString(
            if (lastChance) R.string.notif_danger_text_last else R.string.notif_danger_text
        )
        notify(
            context = context,
            id = DANGER_ID,
            builder = builder(context)
                .setContentTitle(
                    context.getString(
                        if (lastChance) R.string.notif_danger_title_last else R.string.notif_danger_title
                    )
                )
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setWhen(midnight)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setShowWhen(true)
                .addAction(
                    0,
                    context.getString(R.string.notif_danger_action),
                    openIntent(context, 2)
                )
        )
    }

    private fun post(context: Context, id: Int, title: String, text: String) {
        notify(
            context = context,
            id = id,
            builder = builder(context)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        )
    }

    private fun builder(context: Context): NotificationCompat.Builder {
        ensureChannel(context)
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_kaizenly)
            .setColor(0xFF27F24C.toInt())
            .setContentIntent(openIntent(context, 0))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
    }

    private fun notify(context: Context, id: Int, builder: NotificationCompat.Builder) {
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.notify(id, builder.build())
        } catch (_: Throwable) {
        }
    }

    private fun openIntent(context: Context, request: Int): PendingIntent = PendingIntent.getActivity(
        context,
        request,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    context.getString(R.string.notif_channel_streak),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.notif_channel_streak_desc)
                }
            )
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val ACTION_STREAK_REMINDER = "com.kaizenly.app.action.STREAK_REMINDER"
        const val EXTRA_DANGER = "danger"
        private const val CHANNEL = "kaizenly_streak"
        private const val NOTIFICATION_ID = 4212
        private const val DANGER_ID = 4213
    }
}
