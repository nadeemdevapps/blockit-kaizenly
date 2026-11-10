package com.kaizenly.app.engine

import android.app.NotificationManager
import android.content.Context
import com.kaizenly.app.core.Prefs

/**
 * Silence during sessions: Do Not Disturb goes on when the block starts
 * and the user's own interruption filter comes back at the end. Calls
 * still follow the rules the user already had. (Free for everyone since
 * Premium was removed 2026-11-10.)
 */
object Silence {

    fun apply(context: Context, prefs: Prefs) {
        // Premium removed 2026-11-10: silence is free for everyone now.
        if (!prefs.dndDuringSession) return
        if (prefs.dndPreviousFilter >= 0) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!nm.isNotificationPolicyAccessGranted) return
            prefs.dndPreviousFilter = nm.currentInterruptionFilter
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        } catch (_: Throwable) {
            prefs.dndPreviousFilter = -1
        }
    }

    fun restore(context: Context, prefs: Prefs) {
        val previous = prefs.dndPreviousFilter
        if (previous < 0) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                nm.setInterruptionFilter(previous)
            }
        } catch (_: Throwable) {
            // The grant can be revoked while a block runs; the filter then stays as it is.
        }
        prefs.dndPreviousFilter = -1
    }
}
