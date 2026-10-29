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
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.engine.LockManager
import com.kaizenly.app.engine.RoutineScheduler
import com.kaizenly.app.ui.HomeShell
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

class MainActivity : ComponentActivity() {

    companion object {
        /** Widget: open the app with this timer preselected. */
        const val EXTRA_SET_TIMER_MINUTES = "set_timer_minutes"

        /** Widget: start a session with this duration right away (overlay in a later loop). */
        const val EXTRA_START_SESSION_MINUTES = "start_session_minutes"
    }

    private var timerExtra by mutableStateOf<Int?>(null)
    private var startExtra by mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LockManager.init(this)
        enableEdgeToEdge()
        consumeIntent(intent)
        setContent {
            KaizenlyRoot(
                initialMinutes = timerExtra,
                startMinutes = startExtra,
                onExtrasConsumed = {
                    timerExtra = null
                    startExtra = null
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
    }

    override fun onResume() {
        super.onResume()
        if (LockManager.isActive()) LockManager.ensureRunning()
        com.kaizenly.app.widget.StreakWidgetProvider.refresh(this)
        com.kaizenly.app.widget.PresetWidgetProvider.refresh(this)
    }
}

private enum class Sheet { NONE, SETTINGS, PROFILE, PREMIUM, INFO }

@Composable
private fun KaizenlyRoot(
    initialMinutes: Int? = null,
    startMinutes: Int? = null,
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
            if (event == Lifecycle.Event.ON_RESUME) revision++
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

                    lockState.active -> {
                        BackHandler { /* a running block is not dismissible */ }
                        BlockSessionScreen(
                            state = lockState,
                            now = now,
                            prefs = prefs,
                            onStopWithParachute = {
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
                            onNeedPermission = { permissionHelp = true },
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
                            initialMinutes = initialMinutes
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

            if (permissionHelp) {
                PermissionHelpDialog(onDismiss = { permissionHelp = false })
            }
        }
    }
}

@Composable
private fun PermissionHelpDialog(onDismiss: () -> Unit) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        titleContentColor = c.cream,
        textContentColor = c.creamVariant,
        title = { Text("The block needs its guardian") },
        text = {
            Text(
                "Turn on the Kaizenly accessibility service so the phone can come back " +
                    "to the session when an app is not in your bag. It reads nothing on screen."
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                try {
                    context.startActivity(com.kaizenly.app.core.Permissions.accessibilityIntent())
                } catch (_: Throwable) {
                    // Settings handles a missing activity on its own.
                }
            }) { Text("Open settings", color = c.accent) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Later", color = c.creamVariant)
            }
        }
    )
}
