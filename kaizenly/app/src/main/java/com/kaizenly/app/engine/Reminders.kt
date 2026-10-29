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
import com.kaizenly.app.data.SessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Evening streak nudge, from the shipped `streak_reminder_*` strings:
 * one notification at 20:30 if today has less than five minutes of session.
 */
object Reminders {

    private const val REQUEST = 3408
    private const val HOUR = 20
    private const val MINUTE = 30

    fun schedule(context: Context) {
        val prefs = Prefs.get(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pending(context, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        am.cancel(pi)
        if (!prefs.streakReminders) return

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, HOUR)
            set(Calendar.MINUTE, MINUTE)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val at = cal.timeInMillis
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

    private fun pending(context: Context, flags: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, StreakReminderReceiver::class.java)
            .setAction(StreakReminderReceiver.ACTION_STREAK_REMINDER),
        flags
    )
}

class StreakReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_STREAK_REMINDER) return
        val prefs = Prefs.get(context)
        if (!prefs.streakReminders) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val seconds = SessionRepository(context).secondsToday()
                if (seconds < 5 * 60) notify(context)
            } catch (_: Throwable) {
            } finally {
                Reminders.schedule(context)
                pending.finish()
            }
        }
    }

    private fun notify(context: Context) {
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL,
                        context.getString(R.string.notif_channel_streak),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = context.getString(R.string.notif_channel_streak_desc)
                    }
                )
            }
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_kaizenly)
                .setContentTitle(context.getString(R.string.notif_streak_title))
                .setContentText(context.getString(R.string.notif_streak_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val ACTION_STREAK_REMINDER = "com.kaizenly.app.action.STREAK_REMINDER"
        private const val CHANNEL = "kaizenly_streak"
        private const val NOTIFICATION_ID = 4212
    }
}
