package com.kaizenly.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.TimeUtils
import com.kaizenly.app.data.SessionRepository
import com.kaizenly.app.engine.LockManager
import com.kaizenly.app.ui.screens.calculateTowerReserves
import com.kaizenly.app.ui.screens.findTowerRepairCandidates
import com.kaizenly.app.ui.screens.shiftDayKey
import com.kaizenly.app.ui.screens.towerDayQualifies
import com.kaizenly.app.engine.RoutineScheduler
import com.kaizenly.app.ui.HomeShell
import com.kaizenly.app.ui.components.PermissionSheet
import com.kaizenly.app.ui.components.PermissionType
import com.kaizenly.app.ui.components.ToastOverlay
import com.kaizenly.app.ui.screens.BlockSessionScreen
import com.kaizenly.app.ui.screens.CelebrationScreen
import com.kaizenly.app.ui.screens.InfoScreen
import com.kaizenly.app.ui.screens.OnboardingScreen
import com.kaizenly.app.ui.screens.PremiumScreen
import com.kaizenly.app.ui.screens.ProfileSheet
import com.kaizenly.app.ui.screens.SettingsScreen
import com.kaizenly.app.ui.theme.KaizenlyTheme
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        /** Widget: open the app with this timer preselected. */
        const val EXTRA_SET_TIMER_MINUTES = "set_timer_minutes"

        /** Widget: start a session with this duration right away (overlay in a later loop). */
        const val EXTRA_START_SESSION_MINUTES = "start_session_minutes"

        /** Widget: open the tower/streak page instead of home. */
        const val EXTRA_OPEN_TOWER = "open_tower"
    }

    private var timerExtra by mutableStateOf<Int?>(null)
    private var startExtra by mutableStateOf<Int?>(null)
    private var openTowerExtra by mutableStateOf<Boolean>(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LockManager.init(this)
        enableEdgeToEdge()
        consumeIntent(intent)
        setContent {
            KaizenlyRoot(
                initialMinutes = timerExtra,
                startMinutes = startExtra,
                openTower = openTowerExtra,
                onExtrasConsumed = {
                    timerExtra = null
                    startExtra = null
                    openTowerExtra = false
                }
            )
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val timer = intent.getIntExtra(EXTRA_SET_TIMER_MINUTES, 0)
        if (timer > 0) {
            timerExtra = timer
            intent.removeExtra(EXTRA_SET_TIMER_MINUTES)
        }
        val start = intent.getIntExtra(EXTRA_START_SESSION_MINUTES, 0)
        if (start > 0) {
            startExtra = start
            intent.removeExtra(EXTRA_START_SESSION_MINUTES)
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_TOWER, false)) {
            openTowerExtra = true
            intent.removeExtra(EXTRA_OPEN_TOWER)
        }
    }

    override fun onResume() {
        super.onResume()
        if (LockManager.isActive()) LockManager.ensureRunning()
        com.kaizenly.app.widget.StreakWidgetProvider.refresh(this)
        com.kaizenly.app.widget.PresetWidgetProvider.refresh(this)

        // Task B: Reserve repair on home resume (Blockit parity).
        // Blockit calls k9.a.a(this) inside HomeActivity.onResume(); Kaizenly previously only
        // repaired inside TowerScreen's LaunchedEffect(visible). Run repair here so streak
        // is corrected as soon as the app opens, before the user reaches Tower.
        lifecycleScope.launch {
            runReserveRepair(this@MainActivity)
        }
    }
}

private enum class Sheet { NONE, SETTINGS, PROFILE, PREMIUM, INFO }

/**
 * Task B: Reserve repair on home resume (Blockit parity).
 * Mirrors TowerScreen's LaunchedEffect(visible) repair logic so streak is corrected
 * as soon as the app opens, before the user reaches Tower.
 */
private suspend fun runReserveRepair(context: android.content.Context) {
    val prefs = Prefs.get(context)
    val repo = SessionRepository(context)
    val all = repo.allSessions()
    val dayGroups = all.groupBy { it.day }
    val dayMinutes = dayGroups.mapValues { (_, sessions) ->
        (sessions.sumOf { it.actualSeconds } / 60).toInt()
    }
    val todayKey = TimeUtils.dayKey()
    val fiveMinuteSince = prefs.streakFiveMinuteSince
    var repairedDays = prefs.repairedStreakDays

    val repairCandidates = findTowerRepairCandidates(
        dayMinutes = dayMinutes,
        repairedDates = repairedDays,
        fiveMinuteSince = fiveMinuteSince,
        today = todayKey,
    )
    val availableReserves = calculateTowerReserves(
        (dayMinutes.keys.filter { day ->
            towerDayQualifies(
                date = day,
                minutes = dayMinutes[day] ?: 0,
                fiveMinuteSince = fiveMinuteSince,
                repaired = day in repairedDays,
            )
        } + repairedDays).toSet(),
        repairedDays,
        todayKey,
    )
    if (repairCandidates.isNotEmpty() && repairCandidates.size - availableReserves <= 1) {
        val updatedRepairs = repairedDays.toMutableSet()
        for (day in repairCandidates.asReversed()) {
            val remaining = calculateTowerReserves(
                (dayMinutes.keys.filter { day ->
                    towerDayQualifies(
                        date = day,
                        minutes = dayMinutes[day] ?: 0,
                        fiveMinuteSince = fiveMinuteSince,
                        repaired = day in updatedRepairs,
                    )
                } + updatedRepairs).toSet(),
                updatedRepairs,
                todayKey,
            )
            if (remaining <= 0) break
            updatedRepairs.add(day)
        }
        if (updatedRepairs != repairedDays) {
            prefs.repairedStreakDays = updatedRepairs
        }
    }
}

@Composable
private fun KaizenlyRoot(
    initialMinutes: Int? = null,
    startMinutes: Int? = null,
    openTower: Boolean = false,
    onExtrasConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember { Prefs.get(context) }
    val lockState by LockManager.state.collectAsState()

    // Widget "play": start the preset right away (blockit shows a 5 s countdown
    // overlay first; that overlay is a later loop).
    LaunchedEffect(startMinutes) {
        if (startMinutes != null) {
            if (startMinutes > 0 && !LockManager.isActive()) LockManager.start(startMinutes)
            onExtrasConsumed()
        }
    }

    var revision by remember { mutableIntStateOf(0) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    var premiumTab by remember { mutableIntStateOf(0) }
    var showTour by remember { mutableStateOf(false) }
    var permissionHelp by remember { mutableStateOf(false) }
    // Which permission is currently being requested (mirrors s2.w index).
    var permissionType by remember { mutableStateOf(PermissionType.ACCESSIBILITY) }

    // Helper — next permission needed; null = all granted
    fun nextPermission(ctx: android.content.Context): PermissionType? {
        if (!com.kaizenly.app.core.Permissions.hasNotificationPermission(ctx)) return PermissionType.NOTIFICATIONS
        if (!com.kaizenly.app.core.Permissions.isAccessibilityEnabled(ctx, com.kaizenly.app.engine.BlockAccessibilityService::class.java))
            return PermissionType.ACCESSIBILITY
        if (!com.kaizenly.app.core.Permissions.isIgnoringBatteryOptimizations(ctx)) return PermissionType.BATTERY
        return null
    }

    // Keeps the countdown fresh; the lock service owns the real clock.
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    LaunchedEffect(Unit) {
        RoutineScheduler.rescheduleAll(context)
        com.kaizenly.app.engine.Reminders.schedule(context)
    }

    // Coming back from a system settings page means permissions may have changed.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                revision++
                if (permissionHelp) {
                    val next = nextPermission(context)
                    if (next == null) {
                        permissionHelp = false
                    } else {
                        permissionType = next
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val showOnboarding = !prefs.onboardingDone || showTour
    // `revision` is a key so that clearing celebrationPending (or any other pref write)
    // invalidates this composition; otherwise nothing reads the counter while the
    // celebration is on screen and the flag change would be invisible.
    val celebrationPending = remember(lockState, revision) { prefs.celebrationPending }
    val showCelebration = !lockState.active && celebrationPending
    // A 30-minute break pauses enforcement but keeps the session alive: the block
    // screen steps aside for the normal home UI until the break runs out.
    val blocking = lockState.active && !lockState.onBreak(now)

    KaizenlyTheme(themeMode = prefs.themeMode) {
        CompositionLocalProvider(LocalKaizenHaptics provides prefs.haptics) {
            Box(Modifier.fillMaxSize().background(LocalKaizenColors.current.background)) {
                when {
                    showOnboarding -> {
                        OnboardingScreen(
                            prefs = prefs,
                            isTour = showTour,
                            onFinish = {
                                prefs.onboardingDone = true
                                showTour = false
                                revision++
                            }
                        )
                    }

                    blocking -> {
                        BackHandler { /* a running block is not dismissible */ }
                        BlockSessionScreen(
                            state = lockState,
                            now = now,
                            prefs = prefs,
                            onStopWithParachute = {
                                revision++
                            },
                            onBreakStarted = {
                                revision++
                            },
                            onExtend = { minutes ->
                                LockManager.extendMinutes(minutes)
                                revision++
                            }
                        )
                    }

                    showCelebration -> {
                        BackHandler { /* read the numbers first */ }
                        CelebrationScreen(
                            prefs = prefs,
                            sessionMinutes = prefs.celebrationMinutes,
                            onDone = {
                                prefs.celebrationPending = false
                                revision++
                            }
                        )
                    }

                    else -> {
                        BackHandler(enabled = sheet != Sheet.NONE) { sheet = Sheet.NONE }
                        HomeShell(
                            prefs = prefs,
                            revision = revision,
                            onRevision = { revision++ },
                            onOpenProfile = { sheet = Sheet.PROFILE },
                            onOpenPremium = {
                                premiumTab = 0
                                sheet = Sheet.PREMIUM
                            },
                            onNeedPermission = {
                                permissionType = nextPermission(context) ?: PermissionType.ACCESSIBILITY
                                permissionHelp = true
                            },
                            onStartSession = { minutes ->
                                if (LockManager.start(minutes)) {
                                    revision++
                                }
                            },
                            onBuyParachutes = { count, _ ->
                                prefs.parachutes = prefs.parachutes + count
                                revision++
                            },
                            onRoutineChanged = {
                                RoutineScheduler.rescheduleAll(context)
                                revision++
                            },
                            initialMinutes = initialMinutes,
                            initialShowTower = openTower
                        )

                        when (sheet) {
                            Sheet.SETTINGS -> SettingsScreen(
                                prefs = prefs,
                                onClose = { sheet = Sheet.NONE },
                                onOpenPremium = {
                                    premiumTab = 0
                                    sheet = Sheet.PREMIUM
                                },
                                onRevision = { revision++ },
                                onInfo = { sheet = Sheet.INFO }
                            )

                            Sheet.INFO -> InfoScreen(
                                onClose = { sheet = Sheet.NONE }
                            )

                            Sheet.PROFILE -> ProfileSheet(
                                prefs = prefs,
                                onDismiss = { sheet = Sheet.NONE },
                                onOpenSettings = { sheet = Sheet.SETTINGS },
                                onOpenPremium = { tab ->
                                    premiumTab = tab
                                    sheet = Sheet.PREMIUM
                                },
                                onOpenTour = {
                                    sheet = Sheet.NONE
                                    showTour = true
                                }
                            )

                            Sheet.PREMIUM -> PremiumScreen(
                                prefs = prefs,
                                initialTab = premiumTab,
                                onClose = { sheet = Sheet.NONE },
                                onChanged = { revision++ }
                            )

                            Sheet.NONE -> Unit
                        }
                    }
                }
            }

            PermissionSheet(
                type = permissionType,
                visible = permissionHelp,
                onDismiss = { permissionHelp = false }
            )

            ToastOverlay()
        }
    }
}
