package com.kaizenly.app.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Verified: blockit `com.hypenet.focused.utils.BootCompletedReceiver`.
 * Restores a live session after boot / update / timezone change and re-arms the routines.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in ACTIONS) return
        LockManager.init(context)
        try {
            if (LockManager.isActive()) LockManager.ensureRunning()
        } catch (t: Throwable) {
            Log.w(TAG, "session restore failed", t)
        }
        try {
            RoutineScheduler.rescheduleAll(context)
        } catch (t: Throwable) {
            Log.w(TAG, "routine reschedule failed", t)
        }
        try {
            Reminders.schedule(context)
        } catch (t: Throwable) {
            Log.w(TAG, "streak reminder reschedule failed", t)
        }
    }

    companion object {
        private const val TAG = "KaizenlyBoot"

        private val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_USER_UNLOCKED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_REBOOT,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }
}
