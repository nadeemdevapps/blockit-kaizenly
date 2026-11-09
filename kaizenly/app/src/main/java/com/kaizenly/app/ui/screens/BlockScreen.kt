package com.kaizenly.app.ui.screens

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.TimeUtils
import com.kaizenly.app.data.SessionRepository
import com.kaizenly.app.engine.LockManager
import com.kaizenly.app.engine.LockState
import com.kaizenly.app.engine.Soundscape
import com.kaizenly.app.ui.components.BagGlyph
import com.kaizenly.app.ui.components.BlockCard
import com.kaizenly.app.ui.components.KaizenBottomSheet
import com.kaizenly.app.ui.components.ParachuteGlyph
import com.kaizenly.app.ui.components.PixelWordmark
import com.kaizenly.app.ui.components.PressScale
import com.kaizenly.app.ui.components.SheetSecondaryButton
import com.kaizenly.app.ui.components.SheetTitleBody
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.graphics.AppIconLoader
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.util.Date
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Verified blockit block-mode constants (`_include_session2.xml`, HomeActivity block state).
private val BlockCardColor = Color(0xFF1A1E1C)
private val BlockLabelColor = Color(0xFF686E62)
private val BlockSegmentEmpty = Color(0xFF353A30)
private val BlockBarSurface = Color(0xFF2A2E26)
private val BlockBarPhone = Color(0xFF2A3327)
private val BlockHandleCream = Color(0xFFF3F3F3)
// _slide_to_start.xml slideHint: @color/colorOnSurfaceVariant of the (always dark) block screen.
private val BlockHintColor = Color(0xFFE4FAD3)

// a9.a path interpolators.
private val EaseA = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val EaseFast = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val EaseIn = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

// Rough stand-ins for android OvershootInterpolator(2.5f) / (3.0f).
private val Overshoot25 = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
private val Overshoot30 = CubicBezierEasing(0.30f, 1.72f, 0.56f, 1f)

private val SoundLabels = listOf("RAIN", "WAVES", "WHITE NOISE", "CITY")

/**
 * The screen shown while a session runs. Rebuilt from the live `blockMiddle`
 * state: black canvas, the HH:MM glass, SEC / ENDS / parachutes on the left,
 * the hold-to-extend +15 card and the sound pager on the right, the reversed
 * slide-to-exit footer (`SlideToStart.o(boolean)`) and the block bottom bar.
 */
@Composable
fun BlockSessionScreen(
    state: LockState,
    now: Long,
    prefs: Prefs,
    onStopWithParachute: () -> Unit,
    onBreakStarted: () -> Unit,
    onExtend: (Int) -> Unit,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val context = LocalContext.current
    val density = LocalDensity.current

    val remaining = state.remainingSeconds(now)
    val hours = (remaining / 3600).toInt().coerceAtMost(99)
    val minutes = ((remaining % 3600) / 60).toInt()
    val seconds = (remaining % 60).toInt()

    var extended by remember { mutableIntStateOf(prefs.extendedMinutes) }
    var soundsLocked by remember { mutableStateOf(false) }
    var bagInfo by remember { mutableStateOf(false) }
    // Slide-to-exit choice: 30-minute break (1 chute) or leave for good (scaled cost).
    var exitSheet by remember { mutableStateOf(false) }
    var exitCost by remember { mutableIntStateOf(2) }
    val infoAlpha = remember { Animatable(0f) }
    val infoShift = remember { Animatable(24f) }

    // Idle "rest" mode, verified in HomeActivity.T() -> z8.t case 27:
    // 3 s without a touch fades ten chrome views out (600 ms), drops the window
    // brightness to 2 %, hides the system bars and lets timerGlass + secBox drift
    // on a 9 s loop (9 dp, 1.5 s start delay, 1.3 s amplitude ramp).
    var idle by remember { mutableStateOf(false) }
    var touchTick by remember { mutableIntStateOf(0) }
    val chromeAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (idle) 0f else 1f,
        animationSpec = tween(if (idle) 600 else 280, easing = EaseFast),
        label = "blockChrome"
    )
    var timerDx by remember { mutableFloatStateOf(0f) }
    var timerDy by remember { mutableFloatStateOf(0f) }
    var secDx by remember { mutableFloatStateOf(0f) }
    var secDy by remember { mutableFloatStateOf(0f) }

    // T(): the 3 s idle timer restarts on every user interaction.
    LaunchedEffect(touchTick, exitSheet) {
        idle = false
        if (exitSheet) return@LaunchedEffect
        delay(3000)
        idle = true
    }

    // z8.t case 27: two circles, phase 0 and 2*phase+1, radius 9 dp.
    LaunchedEffect(idle) {
        if (!idle) {
            timerDx = 0f
            timerDy = 0f
            secDx = 0f
            secDy = 0f
            return@LaunchedEffect
        }
        val radius = with(density) { 9.dp.toPx() }
        val startedAt = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val elapsed = (frame - startedAt) / 1_000_000f
            val ramp = ((elapsed - 1500f) / 1300f).coerceIn(0f, 1f)
            val amp = (3f - 2f * ramp) * ramp * ramp * radius
            val phase = if (elapsed <= 1500f) {
                0f
            } else {
                ((elapsed - 1500f) % 9000f) / 9000f * 2f * PI.toFloat()
            }
            timerDx = sin(phase) * amp
            timerDy = cos(phase) * amp
            secDx = sin(phase * 2f + 1f) * amp
            secDy = cos(phase * 2f + 1f) * amp
        }
    }

    // x0(0.02f) / x0(-1) + Z1(true/false): brightness and system bars follow idle.
    val activity = remember(context) { context.findActivity() }
    LaunchedEffect(idle) {
        val window = activity?.window ?: return@LaunchedEffect
        try {
            val lp = window.attributes
            lp.screenBrightness =
                if (idle) 0.02f else android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        } catch (_: Throwable) {
            // Some OEMs refuse the override; the fade still happens.
        }
        try {
            val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (idle) {
                controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
        } catch (_: Throwable) {
            // No insets controller on this device.
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            try {
                val window = activity?.window ?: return@onDispose
                val lp = window.attributes
                lp.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                    .show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            } catch (_: Throwable) {
                // Nothing to restore.
            }
        }
    }

    // HomeActivity.i1(boolean): denying a parachute shakes the chute card (5 dp for the
    // extend card, 8 dp for the slide) and flashes it to #1A1E1C and back.
    val chuteShakeX = remember { Animatable(0f) }
    val chuteFlash = remember { Animatable(0f) }
    val blockScope = rememberCoroutineScope()
    val nudgeChute: (Boolean) -> Unit = { strong ->
        val amp = with(density) { (if (strong) 8.dp else 5.dp).toPx() }
        blockScope.launch {
            chuteShakeX.snapTo(0f)
            chuteShakeX.animateTo(-amp, tween(50))
            chuteShakeX.animateTo(amp, tween(60))
            chuteShakeX.animateTo(-amp * 0.5f, tween(50))
            chuteShakeX.animateTo(0f, tween(50, easing = EaseFast))
        }
        blockScope.launch {
            val ms = if (strong) 420 else 340
            chuteFlash.snapTo(0f)
            chuteFlash.animateTo(1f, tween(ms / 2))
            chuteFlash.animateTo(0f, tween(ms / 2))
        }
    }

    // Sound never auto-starts: `session_sound_on` gates playback (SPEC Â§12).
    DisposableEffect(Unit) {
        if (prefs.soundOn) Soundscape.play(context, prefs.soundIndex)
        onDispose { Soundscape.stop() }
    }

    // h9.c.f(int,int) via z8.s1's per-second tick: remaining seconds plus the
    // largest remaining value seen so far (blockit's W1), which is what sizes
    // the 15..90 s fade window and the "air" factor.
    var maxRemaining by remember { mutableIntStateOf(0) }
    LaunchedEffect(remaining) {
        val secondsLeft = remaining.toInt()
        if (secondsLeft > maxRemaining) maxRemaining = secondsLeft
        Soundscape.setTiming(secondsLeft, maxOf(maxRemaining, 1))
    }

    // valigiaInfo: 320 ms fade + rise, dismisses itself after 6 s with 240 ms EaseIn.
    LaunchedEffect(bagInfo) {
        if (!bagInfo) return@LaunchedEffect
        infoAlpha.snapTo(0f)
        infoShift.snapTo(24f)
        launch { infoAlpha.animateTo(1f, tween(320, easing = EaseFast)) }
        launch { infoShift.animateTo(0f, tween(320, easing = EaseFast)) }
        delay(6000)
        infoAlpha.animateTo(0f, tween(240, easing = EaseIn))
        infoShift.animateTo(24f, tween(240, easing = EaseIn))
        bagInfo = false
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // onUserInteraction(): every touch wakes the chrome and restarts T().
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        touchTick++
                    }
                }
            }
    ) {
        val width = maxWidth
        // SquareContainer(0.86) minus the 12 dp blockMiddle inset (HomeActivity D0).
        val gridHeight = (width * 0.86f) - 12.dp
        // C0(int, int): fO0 = width - 38 dp; left = max(0.4f, min(gridHeight - 108 dp, 0.6f)).
        val inner = width - 38.dp
        val leftWidth = (inner * 0.4f)
            .coerceAtLeast((gridHeight - 108.dp).coerceAtMost(inner * 0.6f))

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Toolbar wordmark: ink centre 202 px, glass top 335 px (1080x2400, 480 dpi).
            Spacer(Modifier.height(22.dp))
            PixelWordmark(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(114.dp)
                    .graphicsLayer { alpha = chromeAlpha },
                height = 20.dp,
                color = Color.White,
                accent = Color.White,
                letterGapCells = 0.9f
            )
            Spacer(Modifier.height(18.dp))

            // `screen`: weight 1, glass margins 16 top / 12 bottom / 12 sides.
            TimerGlass(
                hours = hours,
                minutes = minutes,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)
                    .graphicsLayer {
                        translationX = timerDx
                        translationY = timerDy
                    }
            )
            // glass_content_gap
            Spacer(Modifier.height(12.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .height(gridHeight)
                    .padding(horizontal = 12.dp)
            ) {
                Column(Modifier.width(leftWidth).fillMaxHeight()) {
                    BlockCard(
                        Modifier
                            .fillMaxWidth()
                            .height(leftWidth)
                            .graphicsLayer {
                                translationX = secDx
                                translationY = secDy
                            },
                        color = BlockCardColor,
                        radius = 24.dp
                    ) {
                        SecContent(seconds = seconds)
                    }
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.fillMaxWidth().weight(1f)) {
                        BlockCard(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .graphicsLayer { alpha = chromeAlpha },
                            color = BlockCardColor,
                            radius = 24.dp
                        ) {
                            EndsContent(endAt = state.endAt)
                        }
                        Spacer(Modifier.height(6.dp))
                        BlockCard(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .graphicsLayer {
                                    translationX = chuteShakeX.value
                                    alpha = chromeAlpha
                                },
                            color = lerp(
                                if (prefs.parachutes > 0) BlockCardColor else Color(0x591A1E1C),
                                BlockCardColor,
                                chuteFlash.value
                            ),
                            radius = 24.dp
                        ) {
                            ChuteContent(count = prefs.parachutes)
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                Column(Modifier.weight(1f).fillMaxHeight()) {
                    ExtendCard(
                        extendedMinutes = extended,
                        parachutes = prefs.parachutes,
                        onComplete = {
                            if (extended >= 60) return@ExtendCard
                            extended += 15
                            prefs.extendedMinutes = extended
                            onExtend(15)
                        },
                        onReject = { nudgeChute(false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(leftWidth)
                            .graphicsLayer { alpha = chromeAlpha }
                    )
                    Spacer(Modifier.height(6.dp))
                    SoundCard(
                        prefs = prefs,
                        onLocked = { soundsLocked = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .graphicsLayer { alpha = chromeAlpha }
                    )
                }
            }

            // sessionSlack on this device (2 px) + the 12 dp blockMiddle inset.
            Spacer(Modifier.height(12.67.dp))
            SlideToExit(
                enabled = prefs.parachutes > 0,
                onShake = { nudgeChute(true) },
                onComplete = {
                    if (prefs.parachutes <= 0) {
                        nudgeChute(true)
                    } else {
                        val msLeft = (state.endAt - System.currentTimeMillis()).coerceAtLeast(0L)
                        if (msLeft > LockManager.BREAK_SHEET_THRESHOLD_MS) {
                            // More than 30 minutes left: ask between a short break and a
                            // full exit whose cost grows with the time thrown away.
                            exitCost = LockManager.fullExitCost(msLeft)
                            exitSheet = true
                        } else if (prefs.consumeParachute()) {
                            LockManager.stop(completed = false, parachute = true)
                            onStopWithParachute()
                        } else {
                            nudgeChute(true)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .padding(horizontal = 12.dp)
                    .graphicsLayer { alpha = chromeAlpha }
            )
            Spacer(Modifier.height(12.dp))

            BlockBar(
                prefs = prefs,
                onBagTap = { bagInfo = true },
                modifier = Modifier.graphicsLayer { alpha = chromeAlpha }
            )
            Spacer(Modifier.height(16.dp))
        }

        // valigiaInfo hint card: fade in + 24 dp rise over 320 ms (EaseFast), auto-hide
        // after 6 s, tapped anywhere to dismiss (HomeActivity.s case 14/15 + R0()).
        if (bagInfo) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { bagInfo = false }
                    }
            )
        }
        if (bagInfo) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = 92.dp)
                    .graphicsLayer {
                        alpha = infoAlpha.value
                        translationY = with(density) { infoShift.value.dp.toPx() }
                    }
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFFE3E8DF))
                    .pointerInput(Unit) {
                        detectTapGestures { bagInfo = false }
                    }
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(
                    "These are the apps that stay usable during a block. " +
                        "You choose them before, in the Bag section.",
                    color = Color(0xFF1A1E1C),
                    fontSize = 15.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }

    if (soundsLocked) {
        AlertDialog(
            onDismissRequest = { soundsLocked = false },
            containerColor = c.sheet,
            titleContentColor = c.cream,
            textContentColor = c.creamVariant,
            title = { Text("The sounds") },
            text = {
                Text(
                    "Rain is free for everyone. Waves, white noise and the distant city " +
                        "come with the sounds add-on."
                )
            },
            confirmButton = {
                TextButton(onClick = { soundsLocked = false }) {
                    Text("Got it", color = c.accent)
                }
            }
        )
    }

    // Slide-to-exit choice, only when more than 30 minutes are left: a cheap short
    // break (session survives, clock freezes) or a full exit whose cost grows with
    // the time the user throws away.
    if (exitSheet) {
        val msLeft = (state.endAt - now).coerceAtLeast(0L)
        val leftLabel = TimeUtils.formatMinutes((msLeft / 60_000L).toInt().coerceAtLeast(1))
        val breakEnd = if (state.routine) {
            minOf(now + LockManager.BREAK_MS, state.endAt)
        } else {
            now + LockManager.BREAK_MS
        }
        val endsWithRoutine = state.routine && breakEnd >= state.endAt
        val breakBody = if (endsWithRoutine) {
            "1 parachute · this routine closes at ${TimeUtils.formatClock(state.endAt)}, " +
                "so the block will not come back"
        } else {
            "1 parachute · the block returns at ${TimeUtils.formatClock(breakEnd)} " +
                "and the clock waits for you"
        }
        KaizenBottomSheet(visible = true, onDismiss = { exitSheet = false }) {
            SheetTitleBody(
                title = "Leave the block?",
                body = "$leftLabel left in this session. Step out for half an hour, " +
                    "or end it for good."
            )
            Spacer(Modifier.height(18.dp))
            ExitChoice(
                title = "Take a 30-minute break",
                body = breakBody,
                enabled = prefs.parachutes >= 1,
                accent = true,
                onClick = {
                    if (LockManager.startBreak()) {
                        exitSheet = false
                        onBreakStarted()
                    } else {
                        nudgeChute(true)
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            ExitChoice(
                title = "End the session",
                body = if (prefs.parachutes >= exitCost) {
                    "$exitCost parachutes · this block never comes back"
                } else {
                    "Needs $exitCost parachutes · you have ${prefs.parachutes}"
                },
                enabled = prefs.parachutes >= exitCost,
                accent = false,
                onClick = {
                    if (prefs.parachutes >= exitCost) {
                        prefs.parachutes = prefs.parachutes - exitCost
                        exitSheet = false
                        LockManager.stop(completed = false, parachute = true)
                        onStopWithParachute()
                    } else {
                        nudgeChute(true)
                    }
                }
            )
            Spacer(Modifier.height(6.dp))
            SheetSecondaryButton("Keep going") { exitSheet = false }
        }
    }
}

/**
 * One row of the leave-the-block sheet: bold title, small body, filled surface.
 * Disabled rows stay visible (so the cost is legible) but cannot be tapped.
 */
@Composable
private fun ExitChoice(
    title: String,
    body: String,
    enabled: Boolean,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    PressScale(
        onClick = if (enabled) onClick else null
    ) { pressModifier ->
        Column(
            pressModifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.45f)
                .clip(RoundedCornerShape(18.dp))
                .background(if (accent) c.accent.copy(alpha = 0.16f) else c.surfaceBright)
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Text(
                title,
                color = if (accent) c.accent else c.cream,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                body,
                color = c.creamVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}

// ------------------------------------------------------------------ glass

@Composable
private fun TimerGlass(hours: Int, minutes: Int, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val tile = 15.dp
    val tilePx = with(density) { tile.toPx() }
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(BlockCardColor)) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(tile * 7).height(tile * 5)) {
                TileDigits(
                    text = "%02d".format(hours),
                    color = Color.White,
                    maxTilePx = tilePx,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.width(tile))
            // Live blockit: only the separator carries alpha 0.7; the minute pair is full white.
            Box(
                Modifier
                    .width(tile)
                    .height(tile * 5)
                    .alpha(0.7f)
            ) {
                TileDigits(
                    text = ":",
                    color = Color.White,
                    maxTilePx = tilePx,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.width(tile))
            Box(Modifier.width(tile * 7).height(tile * 5)) {
                TileDigits(
                    text = "%02d".format(minutes),
                    color = Color.White,
                    maxTilePx = tilePx,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SecContent(seconds: Int) {
    val density = LocalDensity.current
    val tile = 16.dp
    val tilePx = with(density) { tile.toPx() }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(tile * 3).height(tile * 5)) {
                TileDigits(
                    text = "%d".format(seconds / 10),
                    color = Color.White,
                    maxTilePx = tilePx,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.width(tile * 3).height(tile * 5)) {
                TileDigits(
                    text = "%d".format(seconds % 10),
                    color = Color.White,
                    maxTilePx = tilePx,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "SEC",
            color = BlockLabelColor,
            fontSize = 14.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.8.sp
        )
    }
}

@Composable
private fun EndsContent(endAt: Long) {
    val context = LocalContext.current
    // HomeActivity.K2(): DateFormat.getTimeFormat(this) on the end time rounded to the minute.
    val label = remember(endAt) {
        val rounded = (Math.round(endAt / 60000.0) * 60000L)
        android.text.format.DateFormat.getTimeFormat(context).format(Date(rounded))
    }
    Box(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "ENDS",
                color = BlockLabelColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.45.sp,
                maxLines = 1
            )
            Spacer(Modifier.width(12.dp))
            Text(
                label,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ChuteContent(count: Int) {
    val has = count > 0
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            // blockit dims the whole token+count to 0.4 when the bag is empty.
            modifier = if (has) Modifier else Modifier.alpha(0.4f)
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                ParachuteGlyph(
                    Modifier.size(22.dp).rotate(-25f),
                    BlockCardColor
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                count.toString(),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ------------------------------------------------------------------ +15 hold

/**
 * Verified `d9.k` case 1 + `z8.w1` + `z8.x`: a 3000 ms hold tints the card from
 * #1A1E1C to the accent, ticks 12 times, then adds 15 minutes (max 60) and
 * flashes the digits white -> accent -> white over 560 ms. A tap shorter than
 * 160 ms flashes the "HOLD" hint instead.
 */
@Composable
private fun ExtendCard(
    extendedMinutes: Int,
    parachutes: Int,
    onComplete: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val scope = rememberCoroutineScope()

    val tint = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    val labelScale = remember { Animatable(1f) }
    val flash = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    var holdStart by remember { mutableLongStateOf(0L) }
    var holdTicks by remember { mutableIntStateOf(0) }
    var showHold by remember { mutableStateOf(false) }

    val canHold = extendedMinutes < 60 && parachutes > 0
    val accent = c.accentDeep

    // 3000 ms progress loop, exactly `(uptime - start) / 3000`.
    LaunchedEffect(holding) {
        if (!holding) return@LaunchedEffect
        val start = holdStart
        run loop@{
            while (true) {
                val f = ((SystemClock.uptimeMillis() - start) / 3000f).coerceIn(0f, 1f)
                tint.snapTo(f)
                val ticks = (12f * f).toInt()
                if (ticks != holdTicks) {
                    holdTicks = ticks
                    if (hapticsEnabled) haptics.tick()
                }
                if (f >= 1f) {
                    if (hapticsEnabled) haptics.success()
                    onComplete()
                    // digits flash: white -> accent -> white over 560 ms
                    scope.launch {
                        flash.animateTo(
                            1f,
                            tween(560, easing = androidx.compose.animation.core.LinearEasing)
                        )
                        flash.snapTo(0f)
                    }
                    scope.launch {
                        // w1 run(): the card snaps back to #1A1E1C at completion, only the
                        // scale springs back (220 ms, Overshoot 2.5).
                        tint.snapTo(0f)
                        scale.animateTo(1f, tween(220, easing = Overshoot25))
                    }
                    holding = false
                    return@loop
                }
                withFrameNanos { }
            }
        }
    }

    // "HOLD" hint reverts after 1.5 s: scale to 0.4, text back to "min", 1.0 again.
    LaunchedEffect(showHold) {
        if (!showHold) return@LaunchedEffect
        labelScale.snapTo(0.4f)
        labelScale.animateTo(1f, tween(260, easing = Overshoot25))
        delay(1500)
        labelScale.animateTo(0.4f, tween(180, easing = EaseIn))
        showHold = false
        labelScale.animateTo(1f, tween(260, easing = Overshoot25))
    }

    val press = Modifier.pointerInput(canHold) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!canHold) {
                if (hapticsEnabled) haptics.heavy()
                // d9.k: at 60 min blockit only gives performHapticFeedback(17), the
                // no-parachute sheet is opened only when the bag has none left.
                if (extendedMinutes < 60) onReject()
                // wait for the finger to lift so we do not fire twice
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.none { it.pressed }) break
                }
                return@awaitEachGesture
            }
            holdTicks = 0
            holdStart = SystemClock.uptimeMillis()
            holding = true
            scope.launch { scale.animateTo(0.96f, tween(120, easing = EaseFast)) }
            var released = false
            while (!released) {
                val event = awaitPointerEvent()
                released = event.changes.none { it.pressed }
            }
            val elapsed = SystemClock.uptimeMillis() - holdStart
            val stillHolding = holding
            holding = false
            val wasComplete = elapsed >= 3000
            if (!wasComplete) {
                scope.launch { tint.animateTo(0f, tween(200, easing = EaseA)) }
                scope.launch { scale.animateTo(1f, tween(180, easing = Overshoot25)) }
                if (stillHolding && elapsed < 160) showHold = true
            } else {
                scope.launch { scale.animateTo(1f, tween(180, easing = Overshoot25)) }
            }
        }
    }

    val cardColor = lerp(BlockCardColor, accent, tint.value)
    val digitsColor = lerp(Color.White, accent, sin(flash.value * PI.toFloat()).coerceAtLeast(0f))

    Box(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(cardColor)
            .then(press)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "+15",
                color = digitsColor,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                // Compose's Roboto advances are ~3 px wider per glyph than the TextView's
                // here, so a small negative tracking lands on blockit's 169 px ink width.
                letterSpacing = (-1).sp,
                lineHeight = 42.sp
            )
            Text(
                if (showHold) "HOLD" else "min",
                color = if (showHold) accent else BlockLabelColor,
                fontSize = 14.sp,
                // blockit's label box is 33 px tall (includeFontPadding=false); the Compose
                // default line box is 16 px taller and pushes the segments row down.
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                // measured: blockit's label ink starts 1230 px; Compose with no offset lands
                // on 1233, so a half-dp lift closes the 3 px gap.
                modifier = Modifier
                    .offset(y = (-0.5).dp)
                    .graphicsLayerScale(labelScale.value)
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.offset(y = (-1).dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (i in 0 until 4) {
                    Box(
                        Modifier
                            .size(16.dp)
                            .background(if (i < extendedMinutes / 15) accent else BlockSegmentEmpty)
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ sound

@Composable
private fun SoundCard(
    prefs: Prefs,
    onLocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val unlocked = prefs.soundsOwned || prefs.premium

    val pager = rememberPagerState(initialPage = prefs.soundIndex.coerceIn(0, 3)) { 4 }
    val shake = remember { Animatable(0f) }

    // Swiping a locked page shakes the card and opens the sounds sheet.
    LaunchedEffect(pager.settledPage) {
        val page = pager.settledPage
        if (page >= 1 && !unlocked) {
            if (hapticsEnabled) haptics.heavy()
            onLocked()
            // HomeActivity: soundBox.animate() -4 dp (45 ms) -> +4 dp (55 ms) -> 0 (60 ms, EaseFast).
            shake.snapTo(0f)
            shake.animateTo(-4f, tween(45))
            shake.animateTo(4f, tween(55))
            shake.animateTo(0f, tween(60, easing = EaseFast))
            pager.animateScrollToPage(0)
            return@LaunchedEffect
        }
        prefs.soundIndex = page
        if (prefs.soundOn) Soundscape.setSound(page)
        if (hapticsEnabled) haptics.tap()
    }

    Box(
        modifier
            .graphicsLayer { translationX = with(density) { shake.value.dp.toPx() } }
            .clip(RoundedCornerShape(24.dp))
            .background(BlockCardColor)
    ) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1
        ) { page ->
            Column(
                Modifier
                    .fillMaxSize()
                    // measured: blockit's eq column sits 1 dp lower and 0.5 dp left.
                    .offset(x = (-0.5).dp, y = 1.dp)
                    // Tap toggles playback, drags belong to the pager. The handler
                    // lives inside the page so the pager still receives drags.
                    .pointerInput(page) {
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val start = down.position
                            var dragged = false
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if ((change.position - start).getDistance() > touchSlop) dragged = true
                                if (!change.pressed) break
                            }
                            if (dragged) return@awaitEachGesture
                            if (hapticsEnabled) haptics.tap()
                            if (prefs.soundOn) {
                                prefs.soundOn = false
                                prefs.soundIndex = page
                                Soundscape.stop()
                            } else if (page >= 1 && !unlocked) {
                                onLocked()
                            } else {
                                prefs.soundIndex = page
                                prefs.soundOn = true
                                Soundscape.play(context, page)
                            }
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                SoundBars(
                    modifier = Modifier
                        .width(30.dp)
                        .height(26.dp),
                    playing = prefs.soundOn && page == prefs.soundIndex
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    SoundLabels[page],
                    color = BlockLabelColor,
                    fontSize = 14.sp,
                    // b0(): TextAppearance_Material3_BodyMedium (14 sp / 20 sp line height).
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.8.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        // Page dots: alpha = (1 - min(1, |i - f|)) * 0.68 + 0.22, active lifts 4dp.
        val f = pager.currentPage + pager.currentPageOffsetFraction
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (i in 0 until 4) {
                val d = abs(i - f).coerceAtMost(1f)
                val lift = if (d < 1f) sin(d * PI.toFloat()) else 0f
                Box(
                    Modifier
                        .offset(y = (lift * -4).dp)
                        .size(6.dp)
                        .alpha((1f - d) * 0.68f + 0.22f)
                        .background(Color.White)
                )
            }
        }
    }
}

/**
 * `it.mirko.views.SoundBars`: 4 columns of 4 dp squares, 2 dp gaps, heights from
 * the sine style in `androidx.activity.i` (style 1 formula).
 */
@Composable
private fun SoundBars(modifier: Modifier = Modifier, playing: Boolean) {
    val heights = remember { List(4) { mutableIntStateOf(1) } }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var t = 0.0
        while (true) {
            withFrameNanos { }
            t += 0.016
            for (i in 0 until 4) {
                heights[i].intValue = (
                    (sin(i * 0.5 + 0.2 * t) * 0.5 + 0.5) * 3.0 *
                        ((sin(t * 0.045) * 0.5 + 0.5) * 0.65 + 0.35)
                    ).roundToInt() + 1
            }
        }
    }
    val idle = Color.White.copy(alpha = 90f / 255f)   // SoundBars idle alpha 90
    val live = LocalKaizenColors.current.accentDeep.copy(alpha = 200f / 255f) // accent, alpha 200
    Canvas(modifier) {
        val barColor = if (playing) live else idle
        val square = 4.dp.toPx()
        val gap = 2.dp.toPx()
        val cols = 4
        val rows = 4
        val left = (size.width - ((cols - 1) * gap + cols * square)) / 2f
        val bottom = (size.height + ((rows - 1) * gap + rows * square)) / 2f
        for (col in 0 until cols) {
            val lit = heights[col].intValue.coerceIn(1, rows)
            for (row in 0 until lit) {
                val x = left + col * (square + gap)
                val y = bottom - square - row * (square + gap)
                drawRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(square, square)
                )
            }
        }
    }
}

// ------------------------------------------------------------------ slide to exit

/**
 * `SlideToStart.o(boolean)` reversed mode: the 76x56 dp handle starts at the
 * right end of the 24 dp track, drags left, commits at 82% (re-arms below 77%),
 * tints from #F3F3F3 to the accent, ticks every 1/12 of the travel. With no
 * parachute the handle sits at 0.4 alpha and a touch shakes it instead.
 */
@Composable
private fun SlideToExit(
    enabled: Boolean,
    onShake: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val accent = LocalKaizenColors.current.accentDeep

    var pos by remember { mutableFloatStateOf(1f) } // 1 = right, 0 = left
    val currentPos = rememberUpdatedState(pos)
    val posAnimation = remember { Animatable(1f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val pressScale = remember { Animatable(1f) }
    val shakeX = remember { Animatable(0f) }
    val hintAlpha = remember { Animatable(1f) }
    var hint by remember { mutableStateOf("SLIDE TO EXIT") }
    var armed by remember { mutableStateOf(false) }
    var lastTick by remember { mutableIntStateOf(-1) }
    val complete by rememberUpdatedState(onComplete)

    var widthPx by remember { mutableIntStateOf(0) }
    Box(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(BlockCardColor)
            .padding(6.dp)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(enabled, widthPx) {
                val handlePx = with(density) { 76.dp.toPx() }
                val travelPx = (size.width - handlePx).coerceAtLeast(1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val handleLeft = currentPos.value * travelPx
                    if (down.position.x !in handleLeft..(handleLeft + handlePx)) {
                        return@awaitEachGesture
                    }
                    settleJob?.cancel()
                    if (!enabled) {
                        // SlideToStart.onTouchEvent, !B: 6 dp nudge left over 70 ms then
                        // back over 120 ms (EaseFast); the denied listener fires at once.
                        if (hapticsEnabled) haptics.press()
                        onShake()
                        scope.launch {
                            shakeX.snapTo(0f)
                            shakeX.animateTo(with(density) { (-6).dp.toPx() }, tween(70))
                            shakeX.animateTo(0f, tween(120, easing = EaseFast))
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                        return@awaitEachGesture
                    }
                    var lastX = down.position.x
                    var started = false
                    var released = false
                    while (!released) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!started) {
                            started = true
                            if (hapticsEnabled) haptics.press()
                            scope.launch { pressScale.animateTo(0.94f, tween(120, easing = EaseFast)) }
                            // f(int): fade out 180 ms (EaseA), swap the text, fade in 260 ms.
                            scope.launch {
                                hintAlpha.animateTo(0f, tween(180, easing = EaseA))
                                hint = "USES 1 PARACHUTE"
                                hintAlpha.animateTo(1f, tween(260, easing = EaseA))
                            }
                        }
                        if (change.pressed) {
                            val dx = change.position.x - lastX
                            lastX = change.position.x
                            val next = (pos + dx / travelPx).coerceIn(0f, 1f)
                            pos = next
                            val progress = 1f - next
                            val tick = (progress * 12f).toInt()
                            if (tick != lastTick) {
                                lastTick = tick
                                if (hapticsEnabled) haptics.tick()
                            }
                            if (progress >= 0.82f && !armed) armed = true
                            if (progress < 0.77f) armed = false
                            change.consume()
                        } else {
                            released = true
                        }
                    }
                    val commit = armed
                    val travelled = 1f - pos
                    armed = false
                    lastTick = -1
                    scope.launch { pressScale.animateTo(1f, tween(180, easing = Overshoot25)) }
                    scope.launch {
                        hintAlpha.animateTo(0f, tween(180, easing = EaseA))
                        hint = "SLIDE TO EXIT"
                        hintAlpha.animateTo(1f, tween(260, easing = EaseA))
                    }
                    settleJob = scope.launch {
                        posAnimation.snapTo(pos)
                        if (commit) {
                            // UP with the handle at the left: 110 ms EaseFast to rest,
                            // then the complete runnable (c1 case 5).
                            posAnimation.animateTo(0f, tween(110, easing = EaseFast)) {
                                pos = value
                            }
                            complete()
                            pos = 1f
                            pressScale.snapTo(1f)
                        } else if (travelled <= 0.18f) {
                            posAnimation.animateTo(1f, tween(110, easing = EaseFast)) {
                                pos = value
                            }
                        } else {
                            posAnimation.animateTo(1f, tween(300, easing = EaseA)) {
                                pos = value
                            }
                        }
                    }
                }
            }
    ) {
        val handlePx = with(density) { 76.dp.toPx() }
        val travelPx = (widthPx - handlePx).coerceAtLeast(1f)
        val f = 1f - pos

        Text(
            hint,
            color = BlockHintColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(start = 20.dp, end = 92.dp)
                // Live blockit puts the hint's centre at ~325 px (x 191..459); the asymmetric
                // 20/92 dp margins already move it 36 dp left, this is the rest of the measured gap.
                .offset(x = (-35.5).dp)
                .alpha(hintAlpha.value)
        )

        val handleOffsetPx = pos * travelPx
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .size(76.dp, 56.dp)
                .graphicsLayer {
                    translationX = handleOffsetPx + shakeX.value
                    scaleX = pressScale.value
                    scaleY = pressScale.value
                }
                // alpha must wrap the background too (blockit dims the whole card to 0.4).
                .alpha(if (enabled) 1f else 0.4f)
                .clip(RoundedCornerShape(12.dp))
                .background(lerp(BlockHandleCream, accent, f)),
            contentAlignment = Alignment.Center
        ) {
            ParachuteGlyph(
                Modifier
                    .size(24.dp)
                    .rotate(-25f),
                BlockCardColor
            )
        }
    }
}

// ------------------------------------------------------------------ bottom bar

/** `blockValigia`: bag pill (48 dp cells, 6 dp padding) + the phone circle. */
@Composable
private fun BlockBar(
    prefs: Prefs,
    onBagTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val slots = prefs.slots(prefs.activeBag)
    val visible = if (prefs.premium || prefs.sixthSlotOwned) 6 else 3
    val packages = slots.take(visible).filter { it.isNotBlank() }

    Box(
        modifier
            .fillMaxWidth()
            .height(80.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .height(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(BlockBarSurface)
                    .padding(horizontal = 6.dp)
                    // HomeActivity.f2(): the pill itself also carries listener s(14), which
                    // toggles the valigiaInfo hint card.
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown()
                            var released = false
                            while (!released) {
                                val event = awaitPointerEvent()
                                released = event.changes.none { it.pressed }
                            }
                            if (hapticsEnabled) haptics.tap()
                            onBagTap()
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (pkg in packages) {
                    val icon: ImageBitmap? = remember(pkg) { AppIconLoader.load(context, pkg) }
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .pointerInput(pkg) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false).consume()
                                    var released = false
                                    while (!released) {
                                        val event = awaitPointerEvent()
                                        released = event.changes.none { it.pressed }
                                    }
                                    if (hapticsEnabled) haptics.tap()
                                    try {
                                        context.packageManager
                                            .getLaunchIntentForPackage(pkg)
                                            ?.let { context.startActivity(it) }
                                    } catch (_: Throwable) {
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (icon != null) {
                            Image(
                                bitmap = icon,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
                if (packages.isEmpty()) {
                    // HomeActivity.f2(): no launchable app in the bag -> cells 0..2 show the
                    // valigia_slot_dashed_small square (28 dp, 1.5 dp dashed #66FFFFFF, r=12 dp)
                    // holding a 16 dp ic_add.
                    repeat(3) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            DashedSlot(
                                Modifier
                                    .size(28.dp)
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false).consume()
                                            var released = false
                                            while (!released) {
                                                val event = awaitPointerEvent()
                                                released = event.changes.none { it.pressed }
                                            }
                                            if (hapticsEnabled) haptics.tap()
                                            onBagTap()
                                        }
                                    }
                            )
                        }
                    }
                }
            }
            Box(Modifier.width(72.dp).height(72.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(BlockBarPhone),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Call,
                        contentDescription = "Phone",
                        tint = Color(0xFFECFBE1),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

/** `valigia_slot_dashed_small`: 28 dp rounded square, 1.5 dp dashed stroke, ic_add inside. */
@Composable
private fun DashedSlot(modifier: Modifier = Modifier) {
    val dash = with(LocalDensity.current) { 3.dp.toPx() }
    val stroke = with(LocalDensity.current) { 1.5.dp.toPx() }
    Box(
        modifier.drawBehind {
            val inset = stroke / 2f
            drawRoundRect(
                color = Color(0x66FFFFFF),
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                style = Stroke(
                    width = stroke,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), 0f)
                )
            )
        },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = null,
            tint = Color(0x66FFFFFF),
            modifier = Modifier.size(16.dp)
        )
    }
}

// ------------------------------------------------------------------ small helpers

private fun Modifier.graphicsLayerScale(value: Float) = this.then(
    graphicsLayer(scaleX = value, scaleY = value)
)

/** Unwraps the Activity that hosts this composition (window brightness + insets). */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var current: android.content.Context? = this
    while (current is android.content.ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return current as? android.app.Activity
}
