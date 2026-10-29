package com.kaizenly.app.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Verified: blockit `it.mirko.timer.LockWatchdogReceiver`.
 * A one-shot alarm (request code 1003) re-armed every 15 seconds keeps the lock service
 * alive even when the OEM battery manager kills it.
 */
class WatchdogReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        LockManager.init(context)
        if (!LockManager.isActive()) {
            disarm(context)
            return
        }
        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, LockService::class.java).setAction(LockService.ACTION_START)
            )
        } catch (t: Throwable) {
            Log.w(TAG, "watchdog could not start the lock service", t)
        }
        arm(context)
    }

    companion object {
        private const val TAG = "KaizenlyWatchdog"
        private const val REQUEST_CODE = 1003
        private const val INTERVAL_MS = 15_000L

        private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, WatchdogReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun arm(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val at = System.currentTimeMillis() + INTERVAL_MS
            val pi = pending(context)
            try {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms() ->
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)

                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)

                    else -> am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
                }
            } catch (t: Throwable) {
                try {
                    am.set(AlarmManager.RTC_WAKEUP, at, pi)
                } catch (_: Throwable) {
                    Log.w(TAG, "watchdog arm failed", t)
                }
            }
        }

        fun disarm(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            try {
                am.cancel(pending(context))
            } catch (_: Throwable) {
            }
        }

        fun nextTickAt(): Long = SystemClock.elapsedRealtime() + INTERVAL_MS
    }
}
