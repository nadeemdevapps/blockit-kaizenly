package com.kaizenly.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.TimeUtils
import com.kaizenly.app.data.SessionRepository
import com.kaizenly.app.engine.LockManager
import com.kaizenly.app.ui.components.BagGlyph
import com.kaizenly.app.ui.components.ChuteToken
import com.kaizenly.app.ui.components.KaizenBottomSheet
import com.kaizenly.app.ui.components.SheetPrimaryButton
import com.kaizenly.app.ui.components.SheetSecondaryButton
import com.kaizenly.app.ui.components.SheetTitleBody
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.pow
import java.util.Locale
import kotlinx.coroutines.delay
import com.kaizenly.app.ui.components.GridGlyph
import com.kaizenly.app.ui.components.KaizenHaptics
import com.kaizenly.app.ui.components.PixelWordmark
import com.kaizenly.app.ui.components.ProfileGlyph
import com.kaizenly.app.ui.components.StatsGlyph
import com.kaizenly.app.ui.components.TimerGlyph
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.screens.BagsScreen
import com.kaizenly.app.ui.screens.RoutinesScreen
import com.kaizenly.app.ui.screens.SessionScreen
import com.kaizenly.app.ui.screens.StatsScreen
import com.kaizenly.app.ui.screens.TowerScreen
import com.kaizenly.app.ui.theme.EaseA
import com.kaizenly.app.ui.theme.EaseFast
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun HomeShell(
    prefs: Prefs,
    revision: Int,
    onRevision: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenParachuteHelp: () -> Unit,
    onNeedPermission: () -> Unit,
    onStartSession: (Int) -> Unit,
    onRoutineChanged: () -> Unit,
    initialMinutes: Int? = null,
    initialShowTower: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    val pager = rememberPagerState(initialPage = 0) { 4 }

    // The Bag tab's "Totally free" sheet lives here, above the pager — never
    // inside a pager page. KaizenBottomSheet is an inline overlay (Box
    // fillMaxSize), not a Dialog: hosted inside the Bag page it rendered
    // merged into the Routines tab, because the pager keeps the page composed
    // (beyondViewportPageCount = 1) while its remembered state stays true. Up
    // here it is a proper overlay on the current tab. The help page it opens
    // is a full page (Sheet.PARACHUTE_HELP in MainActivity), reached through
    // the onOpenParachuteHelp callback — not a sheet hosted here.
    var freeSheet by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) {
        tab = pager.currentPage
        // The free sheet belongs to the Bag tab only: leaving the tab dismisses
        // it, so it can never appear on any other tab.
        if (pager.currentPage != 1) freeSheet = false
    }

    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(revision, prefs.sessionStartAt) {
        val repo = SessionRepository(context)
        streak = repo.currentStreak()
    }

    var minutes by rememberSaveable { mutableIntStateOf(initialMinutes ?: 45) }
    var presetAnimationRequest by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var presetAnimationId by remember { mutableIntStateOf(0) }
    // The preset widget opens the app with its timer; apply it when it changes.
    LaunchedEffect(initialMinutes) {
        if (initialMinutes != null && initialMinutes in 1..Prefs.PREMIUM_MAX_MINUTES) {
            minutes = initialMinutes
        }
    }
    LaunchedEffect(presetAnimationRequest) {
        val request = presetAnimationRequest ?: return@LaunchedEffect
        val (target, requestId) = request
        val start = minutes
        if (start != target) {
            val duration = maxOf(1000, (abs(target - start) % Prefs.PREMIUM_MAX_MINUTES) * 10)
            var lastMinute = start
            var lastHapticAt = System.currentTimeMillis()
            animate(
                initialValue = start.toFloat(),
                targetValue = target.toFloat(),
                animationSpec = tween(duration, easing = EaseFast)
            ) { value, _ ->
                val next = value.roundToInt()
                if (next != lastMinute) {
                    val now = System.currentTimeMillis()
                    val hapticDuration = sqrt((now - lastHapticAt) * 2.0)
                        .toLong()
                        .coerceIn(1L, 2L)
                    if (currentHapticsEnabled) haptics.minuteStep(hapticDuration)
                    lastMinute = next
                    lastHapticAt = now
                    minutes = next
                }
            }
        }
        if (presetAnimationRequest?.second == requestId) {
            minutes = target
            presetAnimationRequest = null
        }
    }
    var customEditor by rememberSaveable { mutableStateOf(false) }
    var pendingStart by remember { mutableStateOf<Int?>(null) }
    var showTower by rememberSaveable { mutableStateOf(initialShowTower) }
    var closingTower by remember { mutableStateOf(false) }
    var streakBadgeBounds by remember { mutableStateOf<Rect?>(null) }
    var towerPillBounds by remember { mutableStateOf<Rect?>(null) }
    val towerTransition = remember { Animatable(0f) }

    // Break indicator lives in the header (routine tab only) while a session is paused.
    val lockState by LockManager.state.collectAsState()
    var breakNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var breakInfo by remember { mutableStateOf(false) }
    LaunchedEffect(lockState.breakUntil) {
        while (lockState.breakUntil > System.currentTimeMillis()) {
            breakNow = System.currentTimeMillis()
            delay(1000)
        }
        breakNow = System.currentTimeMillis()
    }
    val onBreak = lockState.onBreak(breakNow)
    LaunchedEffect(onBreak) {
        if (!onBreak) breakInfo = false
    }

    LaunchedEffect(showTower, closingTower) {
        if (!showTower) return@LaunchedEffect
        if (closingTower) {
            towerTransition.animateTo(
                targetValue = 0f,
                animationSpec = tween(480, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
            )
            showTower = false
            closingTower = false
        } else {
            snapshotFlow { towerPillBounds }.filterNotNull().first()
            towerTransition.snapTo(0f)
            towerTransition.animateTo(
                targetValue = 1f,
                animationSpec = tween(520, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
            )
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(c.background)) {
            TopBar(
                streak = streak,
                parachutes = prefs.parachutes,
                showStreak = tab != 2,
                breakSecondsLeft = if (onBreak) lockState.breakSecondsLeft(breakNow) else 0L,
                onBreakPill = {
                    if (hapticsEnabled) haptics.tap()
                    breakInfo = true
                },
                streakBadgeAlpha = if (showTower) 0f else 1f,
                onStreakBounds = { streakBadgeBounds = it },
                onStreak = {
                    if (hapticsEnabled) haptics.tap()
                    closingTower = false
                    towerPillBounds = null
                    showTower = true
                },
            onSupply = {
                if (hapticsEnabled) haptics.tap()
                scope.launch { pager.animateScrollToPage(1) }
            },
            onProfile = {
                if (hapticsEnabled) haptics.tap()
                onOpenProfile()
            }
        )

        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            beyondViewportPageCount = 1
        ) { page ->
            when (page) {
                0 -> SessionScreen(
                    minutes = minutes,
                    onMinutesChange = {
                        presetAnimationRequest = null
                        minutes = it
                        customEditor = false
                    },
                    onPresetMinutesChange = {
                        customEditor = false
                        presetAnimationId += 1
                        presetAnimationRequest = it to presetAnimationId
                    },
                    customEditor = customEditor,
                    onOpenCustom = {
                        // Premium removed 2026-11-10: the custom card is free
                        // for everyone now — `s.java` case 12: wheel jumps to
                        // max(180, ceiling) and the wheel range becomes
                        // 180..ceiling; there is no separate screen. The
                        // ceiling is 900 (15 h); blockit used 720.
                        minutes = Prefs.PREMIUM_MAX_MINUTES
                        customEditor = true
                    },
                    // Premium removed 2026-11-10: custom card is free for everyone.
                    premium = true,
                    accessibilityReady = com.kaizenly.app.core.Permissions.isAccessibilityEnabled(
                        context,
                        com.kaizenly.app.engine.BlockAccessibilityService::class.java
                    ),
                    onNeedPermission = onNeedPermission,
                    onStart = {
                        if (minutes > 180 && prefs.parachutes < 1) {
                            pendingStart = minutes
                        } else {
                            onStartSession(minutes)
                        }
                    }
                )

                1 -> BagsScreen(
                    prefs = prefs,
                    revision = revision,
                    onRevision = onRevision,
                    onBuyPack = { freeSheet = true }
                )

                2 -> RoutinesScreen(
                    prefs = prefs,
                    revision = revision,
                    onRevision = onRevision,
                    onOpenBags = { scope.launch { pager.animateScrollToPage(1) } },
                    haptics = haptics
                )

                3 -> StatsScreen(
                    prefs = prefs,
                    revision = revision,
                    haptics = haptics
                )
            }
        }

        BottomNav(tab = tab, parachutes = prefs.parachutes) { index ->
            if (hapticsEnabled) haptics.tap()
            scope.launch { pager.animateScrollToPage(index) }
        }
    }

    pendingStart?.let { value ->
        AlertDialog(
            onDismissRequest = { pendingStart = null },
            containerColor = c.sheet,
            titleContentColor = c.cream,
            textContentColor = c.creamVariant,
            title = { Text("Parachute required") },
            text = {
                Text(
                    "Sessions longer than 3 hours need at least one parachute on board. " +
                        "Get one from the Bag tab, or shorten the session."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingStart = null
                    scope.launch { pager.animateScrollToPage(1) }
                }) { Text("Open the bag", color = c.accent) }
            },
            dismissButton = {
                TextButton(onClick = { pendingStart = null }) {
                    Text("Not now", color = c.creamVariant)
                }
            }
        )
    }

    if (breakInfo) {
        KaizenBottomSheet(visible = true, onDismiss = { breakInfo = false }) {
            SheetTitleBody(
                title = "On a break",
                body = "The block is off. It comes back on its own when the break ends."
            )
            Spacer(Modifier.height(18.dp))
            BreakStatRow("Block returns", TimeUtils.formatClock(lockState.breakUntil))
            Spacer(Modifier.height(8.dp))
            BreakStatRow(
                "Session left",
                TimeUtils.formatMinutes((lockState.remainingSeconds(breakNow) / 60L).toInt())
            )
            Spacer(Modifier.height(8.dp))
            BreakStatRow("Parachutes used", "1")
            Spacer(Modifier.height(18.dp))
            SheetSecondaryButton("Close") { breakInfo = false }
        }
    }

    // Packs are never sold in the free initial version: tapping one opens the
    // free-version sheet instead of the old simulated purchase dialog.
    if (freeSheet) {
        KaizenBottomSheet(visible = true, onDismiss = { freeSheet = false }) {
            SheetTitleBody(
                title = "Totally free",
                body = "This is the free initial version — parachutes are never sold here. " +
                    "Earn them free by focusing: 30 minutes a day, every day in a row, " +
                    "and your parachute streak pays you back."
            )
            Spacer(Modifier.height(24.dp))
            SheetPrimaryButton(
                text = "How to get parachutes",
                onClick = {
                    freeSheet = false
                    onOpenParachuteHelp()
                }
            )
            Spacer(Modifier.height(6.dp))
            SheetSecondaryButton(text = "Got it", onClick = { freeSheet = false })
        }
    }

    TowerScreen(
        visible = showTower,
        transitionProgress = towerTransition.value,
        morphSourceBounds = streakBadgeBounds,
        morphStreak = streak,
        onTargetPillBounds = { towerPillBounds = it },
        onBack = { closingTower = true },
        onGiftGranted = onRevision
    )
}
}

// ------------------------------------------------------------------ top bar

@Composable
private fun TopBar(
    streak: Int,
    parachutes: Int,
    showStreak: Boolean,
    breakSecondsLeft: Long,
    onBreakPill: () -> Unit,
    streakBadgeAlpha: Float,
    onStreakBounds: (Rect) -> Unit,
    onStreak: () -> Unit,
    onSupply: () -> Unit,
    onProfile: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val shouldPulse = parachutes > 0
    // Blockit toolbarChutePill glow pulse: pill background animates from surfaceBright to
    // blend(surfaceBright, accent, 0.55) over 3400ms (linear), cosine pulse curve
    // pow(0.5 - cos(value*2π)*0.5, 0.55), restarts after 2000ms delay while parachutes > 0.
    // Animatable loop: snapTo(0f) happens AFTER the 2000ms delay (when pulse is already dark),
    // so the reset jump is invisible; first cycle starts smoothly from 0f.
    val glowAnim = remember { Animatable(0f) }
    LaunchedEffect(shouldPulse) {
        if (shouldPulse) {
            while (true) {
                glowAnim.animateTo(1f, tween(3400, easing = LinearEasing))
                delay(2000)
                glowAnim.snapTo(0f)
            }
        } else {
            glowAnim.snapTo(0f)
        }
    }
    val pulse = (0.5 - cos(glowAnim.value * 2 * PI) * 0.5).coerceIn(0.0, 1.0).pow(0.55).toFloat()
    // Blockit: blend(colorSurfaceBright, colorPrimaryContainer, 0.55) — peak is 55% toward accent,
    // not pure accent. Keeps the glow muted so it doesn't go too dark/bright at the extreme.
    val blendTo = Color(
        red = c.surfaceBright.red + (c.accent.red - c.surfaceBright.red) * 0.55f,
        green = c.surfaceBright.green + (c.accent.green - c.surfaceBright.green) * 0.55f,
        blue = c.surfaceBright.blue + (c.accent.blue - c.surfaceBright.blue) * 0.55f,
        alpha = c.surfaceBright.alpha + (c.accent.alpha - c.surfaceBright.alpha) * 0.55f
    )
    val from = c.surfaceBright
    val pillBg = Color(
        red = from.red + (blendTo.red - from.red) * pulse,
        green = from.green + (blendTo.green - from.green) * pulse,
        blue = from.blue + (blendTo.blue - from.blue) * pulse,
        alpha = from.alpha + (blendTo.alpha - from.alpha) * pulse
    )
    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(60.dp)
            .padding(horizontal = 12.dp)
    ) {
        if (showStreak) {
            Row(
                Modifier
                    .align(Alignment.CenterStart)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .graphicsLayer { alpha = streakBadgeAlpha }
                    .background(c.surfaceBright)
                    .clickable { onStreak() }
                    .onGloballyPositioned { onStreakBounds(it.boundsInRoot()) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(c.cream.copy(alpha = 0.6f))
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    streak.toString(),
                    color = c.cream,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else if (breakSecondsLeft > 0L) {
            // Same slot, same size as the streak badge, grows only as far as the text needs
            // (the wordmark stays untouched). Routine tab only, while a session is paused.
            Row(
                Modifier
                    .align(Alignment.CenterStart)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.accent)
                    .clickable { onBreakPill() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(c.background.copy(alpha = 0.85f))
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    String.format(
                        Locale.US,
                        "%02d:%02d",
                        breakSecondsLeft / 60L,
                        breakSecondsLeft % 60L
                    ),
                    color = c.background,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        PixelWordmark(
            modifier = Modifier
                .align(Alignment.Center)
                .width(124.dp),
            height = 20.dp,
            color = c.cream,
            accent = c.accent,
            letterGapCells = 0.9f
        )

        Row(
            Modifier
                .align(Alignment.CenterEnd)
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(pillBg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .height(40.dp)
                    .clickable { onSupply() }
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChuteToken(
                    modifier = Modifier.size(24.dp),
                    background = c.cream,
                    glyph = c.surfaceBright
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    parachutes.toString(),
                    color = c.cream,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(c.cream.copy(alpha = 0.35f))
            )
            Spacer(Modifier.width(3.dp))
            Box(
                Modifier
                    .size(40.dp)
                    .clickable { onProfile() },
                contentAlignment = Alignment.Center
            ) {
                ProfileGlyph(
                    modifier = Modifier.size(34.dp),
                    background = c.cream,
                    color = c.background
                )
            }
        }
    }
}

// ------------------------------------------------------------------ break sheet

/** Read-only line in the break status sheet. Deliberately not tappable. */
@Composable
private fun BreakStatRow(label: String, value: String) {
    val c = LocalKaizenColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surfaceBright)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = c.creamVariant, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = c.cream, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

// ------------------------------------------------------------------ bottom nav
@Composable
private fun BottomNav(tab: Int, parachutes: Int, onSelect: (Int) -> Unit) {
    val c = LocalKaizenColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 4.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        // Blockit _alt_navigation_bar.xml: items row carries 6dp start/end margin inside the
        // 64dp / 32dp-radius nav card, so the selector pill never touches the card edge.
        Row(
            Modifier
                .height(64.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(c.navBackground)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (index in 0 until 4) {
                val selected = tab == index
                // Blockit o9.b.setMenuItemSelectedAnim: selector pill alpha 0->1 over 340ms (a9.a.f167a
// = EaseA). Tint set instantly in target but kept animated here at the same 340ms.
val pill by animateFloatAsState(if (selected) 1f else 0f, tween(340, easing = EaseA), label = "navPill")
                val tint by animateColorAsState(
                    if (selected) c.onSelectedPill else c.peach,
                    tween(340, easing = EaseA),
                    label = "navTint"
                )
                Box(
                    Modifier
                        .width(56.dp)
                        .height(64.dp)
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .width(48.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(c.selectedPill.copy(alpha = pill))
                    )
                    NavGlyph(index, tint, c.accent.copy(alpha = 0.95f), selected)
                    // Blockit `HomeActivity.u(int)` -> `nav.setBadge(R.id.nav_bag)` when the
                    // parachute count hits 0: a 6dp square badge (6dp margin, sharp corners)
                    // on the Bag item, scaling 0<->1 over 200ms. Same signal as the
                    // BagsScreen supply-box dot, so both appear/disappear together.
                    if (index == 1) {
                        val badgeScale by animateFloatAsState(
                            targetValue = if (parachutes == 0) 1f else 0f,
                            animationSpec = tween(200),
                            label = "navBagBadge"
                        )
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(6.dp)
                                .scale(badgeScale)
                                .clip(RoundedCornerShape(2.dp))
                                .background(c.accent)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavGlyph(index: Int, color: Color, accent: Color, selected: Boolean) {
    val m = Modifier.size(24.dp)
    val morphDuration = when (index) {
        1 -> 570
        2 -> 440
        3 -> 540
        else -> 340
    }
    val morphAnim = remember(index) { Animatable(1f) }
    val morph by snapshotFlow { morphAnim.value }.collectAsState(initial = 1f)
    LaunchedEffect(selected, index) {
        if (selected && index in 1..3) {
            morphAnim.snapTo(0f)
            morphAnim.animateTo(
                1f,
                animationSpec = tween(morphDuration, easing = LinearEasing)
            )
        } else {
            morphAnim.snapTo(1f)
        }
    }

    // Session icon (index 0): rotation keyframes 0→-22→16→-9→4→0 over 640ms (f167a = EaseA),
    // replayed each time the session tab becomes selected.
    val rotationAnim = remember { Animatable(0f) }
    val rotation by snapshotFlow { rotationAnim.value }.collectAsState(initial = 0f)
    LaunchedEffect(selected) {
        if (selected && index == 0) {
            rotationAnim.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 640
                    0f at 0
                    -22f at 100
                    16f at 250
                    -9f at 400
                    4f at 550
                    0f at 640
                }
            )
        } else {
            rotationAnim.snapTo(0f)
        }
    }

    when (index) {
        0 -> TimerGlyph(m, color, rotation = rotation)
        1 -> BagGlyph(m, color, if (selected) color else accent, morph = morph)
        2 -> GridGlyph(m, color, accent, morph = morph)
        else -> StatsGlyph(m, color, if (selected) color else accent, morph = morph)
    }
}
