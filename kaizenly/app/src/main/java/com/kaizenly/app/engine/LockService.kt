package com.kaizenly.app.engine

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import com.kaizenly.app.MainActivity
import com.kaizenly.app.R
import com.kaizenly.app.core.Permissions
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.TimeUtils
import java.util.Date
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Foreground service that owns the 1-second session clock.
 *
 * Ported from blockit's `it.mirko.timer.LockService`:
 *  - keeps a partial wake lock for the session,
 *  - posts an ongoing countdown notification,
 *  - drives the floating pill,
 *  - runs the guardian fallback (`j9.a.o()`) when the accessibility service is dead.
 */
class LockService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var ticker: ScheduledExecutorService? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var guardianFailures = 0
    private var lastBrokeSet = false
    private var protectionNoticeSent = false

    override fun onCreate() {
        super.onCreate()
        LockManager.init(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfSafely()
            return START_NOT_STICKY
        }
        if (!LockManager.isActive()) {
            stopSelfSafely()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        acquireWakeLock()
        startTicker()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        ticker?.shutdownNow()
        ticker = null
        handler.removeCallbacksAndMessages(null)
        releaseWakeLock()
        OverlayController.hideAll()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ ticker

    private fun startTicker() {
        if (ticker != null) return
        val executor = Executors.newSingleThreadScheduledExecutor()
        executor.scheduleWithFixedDelay(
            { handler.post { tick() } },
            0L,
            1L,
            TimeUnit.SECONDS
        )
        ticker = executor
    }

    private fun tick() {
        if (!LockManager.isActive()) {
            stopSelfSafely()
            return
        }
        if (!LockManager.tick()) {
            stopSelfSafely()
            return
        }
        val state = LockManager.state.value
        val now = System.currentTimeMillis()
        val breakLeft = state.breakUntil - now
        if (breakLeft > 0L) {
            updateBreakNotification(breakLeft / 1000L)
        } else {
            updateNotification(state.remainingSeconds(now))
        }
        val allowedAppInForeground =
            BlockAccessibilityService.instance?.isAllowedAppForeground() == true
        OverlayController.update(this, state.remainingSeconds(now), allowedAppInForeground)
        guardianTick()
    }

    private fun stopSelfSafely() {
        OverlayController.hideAll()
        ProtectionNotices.clear(this)
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ------------------------------------------------------------------ guardian

    /**
     * Verified: `j9.a.o()`.
     * When the accessibility engine is not connected we still enforce the block with
     * UsageStats and the device-admin lock. In-call modes are exempt.
     */
    private fun guardianTick() {
        if (!LockManager.isEnforcing()) return
        if (BlockAccessibilityService.instance != null) {
            guardianFailures = 0
            protectionNoticeSent = false
            return
        }
        if (isKeyguardLocked()) return
        if (isCallActive()) return

        val prefs = Prefs.get(this)
        if (prefs.hasSettingsPass(prefs.sessionStartAt)) return

        val foreground = foregroundPackage() ?: return
        if (foreground == packageName) return
        if (LockManager.isAllowedPackage(foreground)) return

        LockManager.showBlockScreen()
        guardianFailures++

        if (!lastBrokeSet && guardianFailures >= 2) {
            lastBrokeSet = true
            prefs.protectionBroke = true
        }
        // Verified: blockit warns once when the guard has failed five ticks in a row.
        if (!protectionNoticeSent && guardianFailures >= PROTECTION_NOTICE_TICK) {
            protectionNoticeSent = true
            if (Permissions.isAccessibilityEnabled(this, BlockAccessibilityService::class.java)) {
                ProtectionNotices.notifyStuck(this)
            } else {
                ProtectionNotices.notifyDisabled(this)
            }
        }
        // Verified: lock the screen every 3rd threshold tick.
        if (guardianFailures >= 2 && guardianFailures % 3 == 0) {
            LockManager.lockScreen()
        }
    }

    private fun foregroundPackage(): String? = try {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 2000, now + 1000)
        var last: String? = null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                last = event.packageName
            }
        }
        last
    } catch (_: Throwable) {
        null
    }

    private fun isKeyguardLocked(): Boolean = try {
        (getSystemService(KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true
    } catch (_: Throwable) {
        false
    }

    private fun isCallActive(): Boolean = try {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.mode == AudioManager.MODE_IN_CALL ||
            audio.mode == AudioManager.MODE_IN_COMMUNICATION ||
            audio.mode == AudioManager.MODE_RINGTONE
    } catch (_: Throwable) {
        false
    }

    // ------------------------------------------------------------------ wake lock

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Kaizenly:session")
            lock.setReferenceCounted(false)
            lock.acquire()
            wakeLock = lock
        } catch (_: Throwable) {
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (_: Throwable) {
        }
        wakeLock = null
    }

    // ------------------------------------------------------------------ notification

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_session),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_session_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(remainingSeconds: Long = -1L): Notification {
        val state = LockManager.state.value
        val remaining = if (remainingSeconds >= 0) remainingSeconds else state.remainingSeconds()

        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Verified: blockit names the end time in the title and the remainder in the text,
        // and puts the countdown ring on the large icon.
        val endClock = DateFormat.getTimeFormat(this).format(Date(state.endAt))
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kaizenly)
            .setLargeIcon(NotificationArt.sessionRing(this, state.progress()))
            .setContentTitle(getString(R.string.notif_session_title, endClock))
            .setContentText(getString(R.string.notif_session_text, TimeUtils.formatDuration(remaining)))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(remainingSeconds: Long) {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIFICATION_ID, buildNotification(remainingSeconds))
        } catch (_: Throwable) {
        }
    }

    /** While the user is on a break the notification shows the time until the block returns. */
    private fun updateBreakNotification(secondsLeft: Long) {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            val open = PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_kaizenly)
                .setContentTitle(getString(R.string.notif_session_break_title))
                .setContentText(
                    getString(
                        R.string.notif_session_break_text,
                        TimeUtils.formatDuration(secondsLeft)
                    )
                )
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
        } catch (_: Throwable) {
        }
    }

    companion object {
        /** Verified: blockit counts `u` and warns at 5 consecutive failed guard ticks. */
        private const val PROTECTION_NOTICE_TICK = 5

        const val ACTION_START = "com.kaizenly.app.action.START_LOCK"
        const val ACTION_STOP = "com.kaizenly.app.action.STOP_LOCK"
        const val CHANNEL_ID = "kaizenly_session"
        const val NOTIFICATION_ID = 4210
        private const val TAG = "KaizenlyLockService"
    }
}
