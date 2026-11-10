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
    val usedParachute: Boolean = false,
    /** Epoch ms when the current break ends (0 = not on a break). */
    val breakUntil: Long = 0L,
    /** Remaining session millis frozen at the start of the break. */
    val breakRemainingMs: Long = 0L,
    /** True when this session was auto-started by a routine. */
    val routine: Boolean = false
) {
    fun onBreak(now: Long = System.currentTimeMillis()): Boolean = active && breakUntil > now

    fun remainingSeconds(now: Long = System.currentTimeMillis()): Long = when {
        !active -> 0L
        // A paused session shows the frozen remainder, not the wall clock.
        breakUntil > now && breakRemainingMs > 0L -> (breakRemainingMs / 1000L).coerceAtLeast(0L)
        else -> ((endAt - now) / 1000L).coerceAtLeast(0L)
    }

    fun breakSecondsLeft(now: Long = System.currentTimeMillis()): Long =
        if (breakUntil <= 0L) 0L else ((breakUntil - now) / 1000L).coerceAtLeast(0L)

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
        val now = System.currentTimeMillis()
        // A break that ran out while the process was dead has to be closed first,
        // otherwise the clock would have kept running through the paused time.
        if (prefs.sessionBreakUntil in 1..now) closeBreak(prefs, now)
        val end = prefs.sessionEndAt
        val onBreak = prefs.sessionBreakUntil > now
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
                    usedParachute = prefs.sessionUsedParachute,
                    breakUntil = if (onBreak) prefs.sessionBreakUntil else 0L,
                    breakRemainingMs = prefs.sessionBreakRemainingMs,
                    routine = prefs.sessionRoutineBag >= 0
                )
                ensureRunning()
                if (!onBreak) Silence.apply(appContext, prefs)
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
                prefs.sessionBreakUntil = 0L
                prefs.sessionBreakRemainingMs = 0L
                prefs.sessionBreakTotalMs = 0L
                prefs.sessionRoutineBag = -1
            }
        }
    }

    fun isActive(): Boolean = _state.value.active

    /** Verified: j9.a.t(int) — set end of lock, refused while a session is live. */
    fun start(minutes: Int, bag: Int = Prefs.get(appContext).activeBag): Boolean {
        if (_state.value.active) return false
        val prefs = Prefs.get(appContext)
        // Premium removed 2026-11-10: the 12-hour cap is free for everyone now.
        val max = Prefs.PREMIUM_MAX_MINUTES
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
        prefs.sessionBreakUntil = 0L
        prefs.sessionBreakRemainingMs = 0L
        prefs.sessionBreakTotalMs = 0L
        prefs.sessionRoutineBag = -1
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

    // ------------------------------------------------------------------ breaks

    /** A break always lasts 30 minutes and costs one parachute. */
    const val BREAK_MINUTES = 30
    const val BREAK_MS = BREAK_MINUTES * 60_000L

    /** Slide-to-exit only asks when there is more than this much left. */
    const val BREAK_SHEET_THRESHOLD_MS = BREAK_MS

    /**
     * Cost of leaving the session for good: one parachute plus one per started hour
     * still remaining (31–60 min → 2, 61–120 → 3, 4 h → 5).
     */
    fun fullExitCost(remainingMs: Long): Int {
        val hours = ((remainingMs.coerceAtLeast(1L) + 3_599_999L) / 3_600_000L).toInt()
        return (1 + hours).coerceAtLeast(2)
    }

    /**
     * Pauses the block for [BREAK_MINUTES] for one parachute. The session stays alive,
     * the clock freezes (manual sessions), and the block comes back by itself.
     */
    fun startBreak(): Boolean {
        val current = _state.value
        if (!current.active || current.breakUntil > 0L) return false
        val prefs = Prefs.get(appContext)
        val now = System.currentTimeMillis()
        val remaining = current.endAt - now
        if (remaining <= 0L) return false
        if (!prefs.consumeParachute()) return false

        // A routine session has a fixed window: the break can never reach past it.
        val routine = current.routine || prefs.sessionRoutineBag >= 0
        val until = if (routine) minOf(now + BREAK_MS, current.endAt) else now + BREAK_MS

        prefs.sessionBreakUntil = until
        prefs.sessionBreakRemainingMs = remaining
        prefs.sessionBreakTotalMs = prefs.sessionBreakTotalMs + (until - now)
        prefs.protectionBroke = false
        _state.value = current.copy(breakUntil = until, breakRemainingMs = remaining)

        Soundscape.stop()
        OverlayController.hideAll()
        Silence.restore(appContext, prefs)
        // The watchdog only needs [isActive], which stays true through the break.
        ensureRunning()
        return true
    }

    /** True while the block is actually enforced (a break turns enforcement off). */
    fun isEnforcing(): Boolean {
        val state = _state.value
        return state.active && state.breakUntil <= System.currentTimeMillis()
    }

    /** Marks the live session as routine-started (called by AutoSessionReceiver). */
    fun markRoutine(bag: Int) {
        val prefs = Prefs.get(appContext)
        prefs.sessionRoutineBag = bag
        _state.value = _state.value.copy(routine = bag >= 0)
    }

    /** Applies the break that already elapsed. Safe to call from restore/tick. */
    private fun closeBreak(prefs: Prefs, now: Long) {
        if (prefs.sessionBreakUntil <= 0L) return
        val oldEnd = prefs.sessionEndAt
        val routine = prefs.sessionRoutineBag >= 0
        val newEnd = if (routine) oldEnd else now + prefs.sessionBreakRemainingMs
        if (newEnd > oldEnd) prefs.sessionLegEndAt = prefs.sessionLegEndAt + (newEnd - oldEnd)
        prefs.sessionEndAt = newEnd
        prefs.sessionBreakUntil = 0L
        prefs.sessionBreakRemainingMs = 0L
    }

    private fun resumeFromBreak(now: Long) {
        val prefs = Prefs.get(appContext)
        val current = _state.value
        val oldEnd = current.endAt
        val routine = current.routine || prefs.sessionRoutineBag >= 0
        val newEnd = if (routine) oldEnd else now + prefs.sessionBreakRemainingMs
        closeBreak(prefs, now)
        if (newEnd <= now) {
            // A routine window ended during the break: the session is simply over.
            finish(completed = true, parachute = false, record = true)
            return
        }
        _state.value = current.copy(
            endAt = newEnd,
            legEndAt = current.legEndAt + (newEnd - oldEnd),
            breakUntil = 0L,
            breakRemainingMs = 0L
        )
        Silence.apply(appContext, prefs)
        ensureRunning()
        // Bring the block back unless the user is inside one of their allowed apps.
        val allowed = BlockAccessibilityService.instance?.isAllowedAppForeground() == true
        if (!allowed) showBlockScreen()
    }

    fun stop(completed: Boolean, parachute: Boolean = false) {
        finish(completed = completed, parachute = parachute, record = true)
    }

    private fun finish(completed: Boolean, parachute: Boolean, record: Boolean) {
        val current = _state.value
        val prefs = Prefs.get(appContext)
        val now = System.currentTimeMillis()
        // Break time is not part of the session: it is neither blocked nor counted.
        val breakMs = prefs.sessionBreakTotalMs.coerceAtLeast(0L)
        if (record && current.active) {
            val repo = SessionRepository(appContext)
            scope.launch {
                repo.record(
                    startedAt = current.startedAt,
                    endedAt = now,
                    plannedMinutes = current.plannedMinutes,
                    bag = current.bag,
                    completed = completed,
                    usedParachute = parachute,
                    breakSeconds = breakMs / 1000L
                )
            }
            // Parachute streak: a session of 30+ actual minutes qualifies the day.
            // Same actual-seconds computation as the session record above.
            val actualSeconds = ((now - current.startedAt - breakMs) / 1000L).coerceAtLeast(0L)
            prefs.recordParachuteSession(actualSeconds, now)
            prefs.celebrationMinutes = (((now - current.startedAt - breakMs) / 60_000L)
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
        prefs.sessionBreakUntil = 0L
        prefs.sessionBreakRemainingMs = 0L
        prefs.sessionBreakTotalMs = 0L
        prefs.sessionRoutineBag = -1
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
        if (current.breakUntil > 0L) {
            if (now < current.breakUntil) return true
            resumeFromBreak(now)
            return _state.value.active
        }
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
