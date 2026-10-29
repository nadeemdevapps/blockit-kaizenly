package com.kaizenly.app.engine

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.kaizenly.app.MainActivity
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.data.SessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

data class LockState(
    val active: Boolean = false,
    val startedAt: Long = 0L,
    val endAt: Long = 0L,
    val legEndAt: Long = 0L,
    val plannedMinutes: Int = 0,
    val bag: Int = 0,
    val usedParachute: Boolean = false
) {
    fun remainingSeconds(now: Long = System.currentTimeMillis()): Long =
        if (!active) 0L else ((endAt - now) / 1000L).coerceAtLeast(0L)

    fun totalSeconds(): Long = plannedMinutes * 60L

    fun progress(now: Long = System.currentTimeMillis()): Float {
        val total = totalSeconds()
        if (total <= 0) return 0f
        return (remainingSeconds(now).toFloat() / total).coerceIn(0f, 1f)
    }
}

/**
 * Session state machine, ported from blockit's `j9.a`.
 *
 * A session is active iff the stored end time is in the future. All writers go through this
 * object so the accessibility service, the foreground service and the UI agree.
 */
object LockManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(LockState())
    val state: StateFlow<LockState> = _state.asStateFlow()

    private lateinit var appContext: Context

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        restore()
    }

    fun context(): Context = appContext

    private fun restore() {
        val prefs = Prefs.get(appContext)
        val end = prefs.sessionEndAt
        val now = System.currentTimeMillis()
        when {
            end > now -> {
                AllowedPackages.refresh(appContext)
                _state.value = LockState(
                    active = true,
                    startedAt = prefs.sessionStartAt,
                    endAt = end,
                    legEndAt = prefs.sessionLegEndAt.takeIf { it > 0 } ?: end,
                    plannedMinutes = prefs.sessionPlannedMinutes,
                    bag = prefs.activeBag,
                    usedParachute = prefs.sessionUsedParachute
                )
                ensureRunning()
                Silence.apply(appContext, prefs)
            }

            end != 0L -> {
                // The clock ran out while the process was dead: close it silently.
                Silence.restore(appContext, prefs)
                prefs.restorePendingBag()
                prefs.sessionEndAt = 0L
                prefs.sessionStartAt = 0L
                prefs.sessionPlannedMinutes = 0
                prefs.sessionLegEndAt = 0L
                prefs.sessionSecondsToEnd = 0
                prefs.sessionUsedParachute = false
                prefs.settingsPassUntil = 0L
            }
        }
    }

    fun isActive(): Boolean = _state.value.active

    /** Verified: j9.a.t(int) — set end of lock, refused while a session is live. */
    fun start(minutes: Int, bag: Int = Prefs.get(appContext).activeBag): Boolean {
        if (_state.value.active) return false
        val prefs = Prefs.get(appContext)
        val max = if (prefs.premium) Prefs.PREMIUM_MAX_MINUTES else Prefs.FREE_MAX_MINUTES
        val safe = minutes.coerceIn(1, max)

        AllowedPackages.refresh(appContext)

        val now = System.currentTimeMillis()
        val plannedEnd = now + TimeUnit.MINUTES.toMillis(safe.toLong())
        val end = RoutineScheduler.routineAwareEnd(appContext, plannedEnd, now)

        prefs.sessionStartAt = now
        prefs.sessionEndAt = end
        prefs.sessionLegEndAt = plannedEnd
        prefs.sessionPlannedMinutes = safe
        prefs.sessionSecondsToEnd = (((end - now) / 1000L).toInt()).coerceAtLeast(0)
        prefs.sessionUsedParachute = false
        prefs.settingsPassUntil = 0L
        prefs.settingsPassCount = 0
        prefs.settingsPassFor = 0L
        prefs.protectionBroke = false
        prefs.extendedMinutes = 0
        // Verified: HomeActivity reset path writes `session_sound_on = false` and stops
        // the sound engine; only `u2(int)` (user picks a sound) turns it back on.
        prefs.soundOn = false
        Soundscape.stop()

        _state.value = LockState(
            active = true,
            startedAt = now,
            endAt = end,
            legEndAt = plannedEnd,
            plannedMinutes = safe,
            bag = bag
        )
        ensureRunning()
        RoutineScheduler.onSessionStarted(appContext)
        Silence.apply(appContext, prefs)
        return true
    }

    /** Verified: j9.a.c(int) — add seconds to a live session. */
    fun extendSeconds(seconds: Int) {
        if (seconds <= 0) return
        val current = _state.value
        if (!current.active) return
        val prefs = Prefs.get(appContext)
        val newEnd = current.endAt + TimeUnit.SECONDS.toMillis(seconds.toLong())
        prefs.sessionEndAt = newEnd
        prefs.sessionSecondsToEnd += seconds
        _state.value = current.copy(endAt = newEnd)
        WatchdogReceiver.arm(appContext)
    }

    fun extendMinutes(minutes: Int) = extendSeconds(minutes * 60)

    fun stop(completed: Boolean, parachute: Boolean = false) {
        finish(completed = completed, parachute = parachute, record = true)
    }

    private fun finish(completed: Boolean, parachute: Boolean, record: Boolean) {
        val current = _state.value
        val prefs = Prefs.get(appContext)
        if (record && current.active) {
            val repo = SessionRepository(appContext)
            scope.launch {
                repo.record(
                    startedAt = current.startedAt,
                    endedAt = System.currentTimeMillis(),
                    plannedMinutes = current.plannedMinutes,
                    bag = current.bag,
                    completed = completed,
                    usedParachute = parachute
                )
            }
            prefs.celebrationMinutes = (((System.currentTimeMillis() - current.startedAt) / 60_000L)
                .toInt()).coerceIn(0, 24 * 60)
            prefs.celebrationSos = parachute || current.usedParachute
            prefs.celebrationPending = true
        }
        prefs.sessionEndAt = 0L
        prefs.sessionStartAt = 0L
        prefs.sessionPlannedMinutes = 0
        prefs.sessionLegEndAt = 0L
        prefs.sessionSecondsToEnd = 0
        prefs.sessionUsedParachute = false
        prefs.settingsPassUntil = 0L
        prefs.soundOn = false
        Soundscape.stop()
        _state.value = LockState()
        OverlayController.hideAll()
        Silence.restore(appContext, prefs)
        prefs.restorePendingBag()
        stopService()
        RoutineScheduler.onSessionEnded(appContext)
    }

    /**
     * Called by [LockService] every second.
     * Returns true while the session is alive.
     */
    fun tick(): Boolean {
        val current = _state.value
        if (!current.active) return false
        val now = System.currentTimeMillis()
        val remainingMs = current.endAt - now
        if (remainingMs <= 0) {
            finish(completed = true, parachute = false, record = true)
            return false
        }
        val seconds = (remainingMs / 1000L).toInt()
        val prefs = Prefs.get(appContext)
        if (prefs.sessionSecondsToEnd != seconds) prefs.sessionSecondsToEnd = seconds
        return true
    }

    fun isAllowedPackage(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return true
        val prefs = Prefs.get(appContext)
        return AllowedPackages.isAllowed(appContext, prefs, pkg)
    }

    // ------------------------------------------------------------------ block screen

    /** Verified: j9.a.p() — HomeActivity with NEW_TASK|SINGLE_TOP|CLEAR_TOP|NO_ANIMATION. */
    fun showBlockScreen() {
        if (!::appContext.isInitialized) return
        try {
            val intent = Intent(appContext, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            appContext.startActivity(intent)
        } catch (_: Throwable) {
            // Background start restrictions; the watchdog and next event retry.
        }
    }

    /** Verified: j9.a.m() — accessibility lock-screen action, DPM fallback. */
    fun lockScreen() {
        if (!::appContext.isInitialized) return
        val service = BlockAccessibilityService.instance
        if (service != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                if (service.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) {
                    return
                }
            } catch (_: Throwable) {
            }
        }
        try {
            val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = ComponentName(appContext, AdminReceiver::class.java)
            if (dpm.isAdminActive(admin)) dpm.lockNow()
        } catch (_: Throwable) {
        }
    }

    // ------------------------------------------------------------------ settings pass

    /**
     * Verified: j9.a.g()/k()/s(). Three 60 s passes per session, only used by the
     * "guardian down" flow to reopen Accessibility settings.
     */
    fun openSettingsPass(): Boolean {
        val prefs = Prefs.get(appContext)
        val sessionStart = prefs.sessionStartAt
        if (!prefs.hasSettingsPass(sessionStart) && !prefs.openSettingsPass(sessionStart)) {
            return false
        }
        return true
    }

    /** Verified: the pass is revoked as soon as the guardian reconnects. */
    fun revokeSettingsPass() {
        val prefs = Prefs.get(appContext)
        if (prefs.settingsPassUntil != 0L) prefs.settingsPassUntil = 0L
    }

    // ------------------------------------------------------------------ services

    fun ensureRunning() {
        if (!::appContext.isInitialized) return
        if (!_state.value.active) return
        try {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, LockService::class.java).setAction(LockService.ACTION_START)
            )
        } catch (_: Throwable) {
            // Background start restrictions: watchdog or next app resume retries.
        }
        WatchdogReceiver.arm(appContext)
    }

    private fun stopService() {
        try {
            appContext.startService(
                Intent(appContext, LockService::class.java).setAction(LockService.ACTION_STOP)
            )
        } catch (_: Throwable) {
            // ignore
        }
        WatchdogReceiver.disarm(appContext)
    }
}
