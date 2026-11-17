package com.kaizenly.app.engine

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import com.kaizenly.app.MainActivity
import com.kaizenly.app.R
import com.kaizenly.app.core.Prefs
import java.util.Calendar
import java.util.Date

/**
 * Auto-session routines. Ported from blockit's routine layer:
 *  - up to 3 routines, each with enabled days, a start time and a duration,
 *  - a pre-alert shortly before the start,
 *  - `routineAwareEnd()` extends a manually-started session so it does not end in the
 *    middle of a routine window (only while parachutes are available — verified j9.a.r()).
 */
object RoutineScheduler {

    private const val REQUEST_START = 3200
    private const val REQUEST_PRE = 3300
    /** Verified: blockit `auto_session_prealert` defaults to 15 minutes. */
    private const val PRE_ALERT_MS = 15 * 60 * 1000L
    /** Same ceiling as a session: 15 h (`Prefs.PREMIUM_MAX_MINUTES`), blockit used 12 h. */
    private val MAX_EXTENSION_MS = Prefs.PREMIUM_MAX_MINUTES * 60 * 1000L

    const val ACTION_ROUTINE_START = "com.kaizenly.app.action.ROUTINE_START"
    const val ACTION_ROUTINE_PRE = "com.kaizenly.app.action.ROUTINE_PRE"
    const val EXTRA_BAG = "bag"

    /** Epoch ms of the routine start the pre-alert belongs to (blockit `prealert_session_at`). */
    const val EXTRA_START_AT = "prealert_session_at"
    const val EXTRA_PRE_MINUTES = "prealert_minutes"

    fun rescheduleAll(context: Context) {
        val prefs = Prefs.get(context)
        for (bag in 0 until Prefs.MAX_BAGS) {
            scheduleBag(context, prefs, bag)
        }
    }

    private fun scheduleBag(context: Context, prefs: Prefs, bag: Int) {
        cancelBag(context, bag)
        if (!prefs.routineEnabled(bag)) return
        val days = prefs.routineDays(bag)
        if (days.isEmpty()) return

        val now = System.currentTimeMillis()
        val start = nextOccurrence(prefs.routineHour(bag), prefs.routineMinute(bag), days, now)
        if (start <= 0) return

        val preAt = start - PRE_ALERT_MS
        if (preAt > now) {
            setAlarm(
                context,
                preAt,
                REQUEST_PRE + bag,
                Intent(context, RoutinePreAlertReceiver::class.java)
                    .setAction(ACTION_ROUTINE_PRE)
                    .putExtra(EXTRA_BAG, bag)
                    .putExtra(EXTRA_START_AT, start)
                    .putExtra(EXTRA_PRE_MINUTES, (PRE_ALERT_MS / 60_000L).toInt())
            )
        }
        setAlarm(
            context,
            start,
            REQUEST_START + bag,
            Intent(context, AutoSessionReceiver::class.java)
                .setAction(ACTION_ROUTINE_START)
                .putExtra(EXTRA_BAG, bag)
        )
        Log.d("KaizenlyRoutine", "routine $bag scheduled at $start")
    }

    private fun cancelBag(context: Context, bag: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val startPi = PendingIntent.getBroadcast(
            context,
            REQUEST_START + bag,
            Intent(context, AutoSessionReceiver::class.java).setAction(ACTION_ROUTINE_START),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (startPi != null) am.cancel(startPi)
        val prePi = PendingIntent.getBroadcast(
            context,
            REQUEST_PRE + bag,
            Intent(context, RoutinePreAlertReceiver::class.java).setAction(ACTION_ROUTINE_PRE),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (prePi != null) am.cancel(prePi)
    }

    private fun setAlarm(context: Context, at: Long, request: Int, intent: Intent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            request,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms() ->
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)

                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)

                else -> am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (_: Throwable) {
            try {
                am.set(AlarmManager.RTC_WAKEUP, at, pi)
            } catch (_: Throwable) {
            }
        }
    }

    /** Next occurrence of [hour]:[minute] on one of [days] (Calendar 1..7, Sunday = 1). */
    fun nextOccurrence(hour: Int, minute: Int, days: Set<Int>, from: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = from }
        for (offset in 0..8) {
            val probe = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (probe.get(Calendar.DAY_OF_WEEK) in days && probe.timeInMillis > from) {
                return probe.timeInMillis
            }
        }
        return 0L
    }

    /**
     * Verified: `j9.a.r(long,long)`.
     * Extends the planned end up to the end of the next routine window(s), capped at 15 h.
     * Only while at least one routine is enabled and the user has a parachute.
     */
    fun routineAwareEnd(context: Context, plannedEnd: Long, now: Long): Long {
        val prefs = Prefs.get(context)
        if (prefs.parachutes < 1) return plannedEnd
        if ((0 until Prefs.MAX_BAGS).none { prefs.routineEnabled(it) }) return plannedEnd
        if (plannedEnd <= now) return plannedEnd

        val cap = now + MAX_EXTENSION_MS
        var end = plannedEnd
        var cursor = now
        for (i in 0 until 4) {
            val window = nextWindow(prefs, cursor) ?: break
            if (window.first > end) break
            if (window.second > end) end = minOf(window.second, cap)
            cursor = window.first + 1L
        }
        return end
    }

    /** Earliest (start,end) of any enabled routine window after [from]. */
    private fun nextWindow(prefs: Prefs, from: Long): Pair<Long, Long>? {
        var best: Pair<Long, Long>? = null
        for (bag in 0 until Prefs.MAX_BAGS) {
            if (!prefs.routineEnabled(bag)) continue
            val days = prefs.routineDays(bag)
            if (days.isEmpty()) continue
            val start = nextOccurrence(prefs.routineHour(bag), prefs.routineMinute(bag), days, from)
            if (start <= 0) continue
            val end = start + prefs.routineMinutes(bag) * 60_000L
            if (best == null || start < best.first) best = start to end
        }
        return best
    }

    fun onSessionStarted(context: Context) {
        // Verified: blockit cancels the imminent start alert once a session begins (2201).
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.cancel(PRE_ALERT_NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
    }

    fun onSessionEnded(context: Context) {
        rescheduleAll(context)
    }

    private const val PRE_ALERT_NOTIFICATION_ID = 4211
}

class AutoSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val bag = intent?.getIntExtra(RoutineScheduler.EXTRA_BAG, 0) ?: 0
        LockManager.init(context)
        val prefs = Prefs.get(context)
        if (prefs.routineEnabled(bag)) {
            if (!LockManager.isActive()) {
                prefs.applyRoutineBag(bag)
                if (LockManager.start(prefs.routineMinutes(bag), bag)) {
                    // Lets the break/exit logic honour the routine's fixed window.
                    LockManager.markRoutine(bag)
                }
            }
        }
        RoutineScheduler.rescheduleAll(context)
    }
}

class RoutinePreAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val bag = intent?.getIntExtra(RoutineScheduler.EXTRA_BAG, 0) ?: 0
        val prefs = Prefs.get(context)
        if (!prefs.routineEnabled(bag)) return
        if (LockManager.isActive()) return
        val minutes = intent?.getIntExtra(RoutineScheduler.EXTRA_PRE_MINUTES, 15) ?: 15
        val startAt = intent?.getLongExtra(RoutineScheduler.EXTRA_START_AT, 0L) ?: 0L
        showPreAlert(context, bag, startAt, minutes)
        RoutineScheduler.rescheduleAll(context)
    }

    private fun showPreAlert(context: Context, bag: Int, startAt: Long, minutes: Int) {
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_PRE,
                        context.getString(R.string.notif_channel_routine),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = context.getString(R.string.notif_channel_routine_desc)
                        enableVibration(true)
                    }
                )
            }
            val clock = if (startAt > 0L) {
                DateFormat.getTimeFormat(context).format(Date(startAt))
            } else {
                DateFormat.getTimeFormat(context)
                    .format(Date(System.currentTimeMillis() + minutes * 60_000L))
            }
            val body = context.getString(R.string.notif_pre_text, bag + 1, clock, minutes)
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_PRE)
                .setSmallIcon(R.drawable.ic_stat_kaizenly)
                .setColor(0xFF27F24C.toInt())
                .setContentTitle(context.getString(R.string.notif_pre_title))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val CHANNEL_PRE = "kaizenly_routines"
        private const val NOTIFICATION_ID = 4211
    }
}
