package com.kaizenly.app.engine

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Verified: blockit `com.hypenet.focused.utils.ActiveAdminBroadcast`.
 * Only the `force-lock` policy is requested; used as the lock-screen fallback when the
 * accessibility service is not available.
 */
class AdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Log.i(TAG, "device admin enabled")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Log.i(TAG, "device admin disabled")
    }

    override fun onLockTaskModeEntering(context: Context, intent: Intent, pkg: String) = Unit

    override fun onLockTaskModeExiting(context: Context, intent: Intent) = Unit

    companion object {
        private const val TAG = "KaizenlyAdmin"
    }
}
