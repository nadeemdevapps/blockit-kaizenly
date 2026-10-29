package com.kaizenly.app.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kaizenly.app.core.Permissions
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.engine.BlockAccessibilityService
import com.kaizenly.app.ui.components.BatteryTileArt
import com.kaizenly.app.ui.components.GuardianTileArt
import com.kaizenly.app.ui.components.PixelWordmark
import com.kaizenly.app.ui.components.PlayGlyph
import com.kaizenly.app.ui.components.SlideToAction
import com.kaizenly.app.ui.components.TimerGlyph
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.theme.EaseFast
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

private data class BoardingStepData(
    val title: String,
    val desc: String,
    val note: String,
    val isPermission: Boolean = false,
    val permKind: Int = 0, // 1=Accessibility, 2=Overlay, 3=Battery
)

/**
 * Onboarding screen rebuilt directly from blockit's `_activity_boarding.xml` + `BoardingActivity.java`.
 *
 * Visual hierarchy:
 *  - Top band: centered `PixelWordmark` (height 22 dp)
 *  - Upper card (`boardingGlass`): 24 dp corners, `colorSurfaceBright` card holding
 *    2-digit solid 3x5 square step counter ("01".."06") + 6-segment progress dots
 *  - Middle section:
 *      - Left stack: title card with icon + 16 sp bold uppercase title;
 *        body card with 15 sp regular text + 7 dp accent dot note row
 *      - Right control: `AdvanceLever` (96 dp width vertical lever with 12 tick marks,
 *        draggable handle, haptic clicks when pulling down, advances on 80% commit)
 *  - Bottom action:
 *      - Steps 0..2: hint bar
 *      - Steps 3..5: 72 dp "GRANT" / "GRANTED" pill button with 24 dp corners
 *      - Step 6 / All granted: `SlideToAction` ("SLIDE TO START") to complete onboarding
 *  - Footer: "Privacy policy" · "Terms of use"
 */
@Composable
fun OnboardingScreen(
    prefs: Prefs,
    isTour: Boolean = false,
    onFinish: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var grantFlash by remember { mutableStateOf(false) }

    // Track lifecycle to re-check permissions when returning from system settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                tick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val steps = remember {
        listOf(
            BoardingStepData(
                title = "ANALOG CONTROLS",
                desc = "kaizenly works like a machine: wheels, levers and handles, each with its own click. " +
                    "The lever on the right moves you forward. Pull it down until it clicks to continue.",
                note = "The lever clicks when the gesture is done: you feel it in your hand."
            ),
            BoardingStepData(
                title = "THE BLOCK",
                desc = "Pick how long, slide, and the phone stops until zero. Phone, messages, camera and " +
                    "the apps you pack in your bag stay at hand. Leaving early takes a parachute.",
                note = "Calls always work, even during a block."
            ),
            BoardingStepData(
                title = "BEFORE BOARDING",
                desc = "To really lock your phone, kaizenly needs 3 system permissions. I will ask for them " +
                    "one at a time: on some phones they are well hidden, and without them the block does not hold.",
                note = "Nothing is granted yet: they light up one by one as you go."
            ),
            BoardingStepData(
                title = "ACCESSIBILITY",
                desc = "Turns the screen off if you leave to an app that isn't allowed during a session. " +
                    "No data is collected.",
                note = "kaizenly never reads what is on your screen: it only brings you back here.",
                isPermission = true,
                permKind = 1
            ),
            BoardingStepData(
                title = "DISPLAY OVER OTHER APPS",
                desc = "It lets kaizenly bring you back to the session, and show the time left above " +
                    "the apps you allowed.",
                note = "Without it the block screen may fail to come back on its own.",
                isPermission = true,
                permKind = 2
            ),
            BoardingStepData(
                title = "BATTERY",
                desc = "Turns off battery optimization for kaizenly, so the system can't interrupt an ongoing block.",
                note = "The system may otherwise stop a block that is already running.",
                isPermission = true,
                permKind = 3
            )
        )
    }

    val current = steps[step.coerceIn(0, steps.lastIndex)]

    // Check permission status
    val isCurrentGranted = remember(step, tick) {
        when (current.permKind) {
            1 -> Permissions.isAccessibilityEnabled(context, BlockAccessibilityService::class.java)
            2 -> Permissions.hasOverlay(context)
            3 -> Permissions.isIgnoringBatteryOptimizations(context)
            else -> true
        }
    }

    // Check whether all permissions are granted
    val allPermissionsGranted = remember(tick) {
        Permissions.isAccessibilityEnabled(context, BlockAccessibilityService::class.java) &&
            Permissions.hasOverlay(context) &&
            Permissions.isIgnoringBatteryOptimizations(context)
    }

    // Auto-advance if on a permission step that just became granted
    LaunchedEffect(isCurrentGranted) {
        if (current.isPermission && isCurrentGranted && step < steps.lastIndex) {
            // Give user a brief moment to see GRANTED before auto-advancing
            kotlinx.coroutines.delay(400)
            step++
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp)
    ) {
        // --- 1. Top band (wordmark centered, 22 dp height) ---
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = Alignment.Center
        ) {
            PixelWordmark(
                modifier = Modifier,
                height = 20.dp,
                color = c.cream,
                accent = c.accent,
                text = "KAIZENLY"
            )
        }

        Spacer(Modifier.height(8.dp))

        // --- 2. Upper Glass Card: 2-digit solid 3x5 step number + 6-segment progress dots ---
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1.05f)
                .clip(RoundedCornerShape(24.dp))
                .background(c.surfaceBright)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                // Digits: "01", "02", etc.
                SquareStepNumber(
                    step = step + 1,
                    color = c.cream,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))

                // Progress dots (6 segments)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until 6) {
                        val active = i == step
                        val completed = i < step
                        val dotColor = when {
                            completed -> c.accent
                            active    -> c.cream
                            else      -> c.surfaceVariant
                        }
                        Box(
                            Modifier
                                .size(if (active) 10.dp else 7.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(dotColor)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // --- 3. Middle Section: Left stack (title + desc + note) + Right AdvanceLever ---
        Row(
            Modifier
                .fillMaxWidth()
                .weight(1.4f)
        ) {
            // Left stack: Title card + Body card
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                // Title row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .padding(horizontal = 6.dp)
                ) {
                    when (current.permKind) {
                        1 -> GuardianTileArt(tint = c.accent, modifier = Modifier.size(22.dp))
                        2 -> Box(
                            Modifier
                                .size(22.dp)
                                .border(1.5.dp, c.cream, RoundedCornerShape(4.dp))
                        )
                        3 -> BatteryTileArt(tint = c.accent, modifier = Modifier.size(22.dp))
                        else -> when (step) {
                            0 -> PlayGlyph(Modifier.size(20.dp), c.cream)
                            1 -> TimerGlyph(Modifier.size(20.dp), c.cream, c.accent)
                            else -> Box(
                                Modifier
                                    .size(20.dp)
                                    .border(1.5.dp, c.accent, RoundedCornerShape(4.dp))
                            )
                        }
                    }

                    Spacer(Modifier.width(10.dp))

                    Text(
                        text = current.title,
                        color = c.cream,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.1.sp,
                        maxLines = 1
                    )
                }

                Spacer(Modifier.height(6.dp))

                // Body card
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(c.surfaceVariant)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = current.desc,
                        color = c.creamVariant,
                        fontSize = 15.sp,
                        lineHeight = 22.sp
                    )

                    // Note row
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Box(
                            Modifier
                                .padding(top = 5.dp, end = 6.dp)
                                .size(7.dp)
                                .background(c.accent)
                        )
                        Text(
                            text = current.note,
                            color = c.creamVariant.copy(alpha = 0.8f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 3
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            // Right AdvanceLever
            AdvanceLever(
                modifier = Modifier
                    .width(96.dp)
                    .fillMaxHeight(),
                enabled = true,
                onAdvance = {
                    if (current.isPermission && !isCurrentGranted) {
                        // Blocked! Flash the grant button and haptic buzz
                        if (hapticsEnabled) haptics.heavy()
                        scope.launch {
                            grantFlash = true
                            kotlinx.coroutines.delay(450)
                            grantFlash = false
                        }
                    } else {
                        if (step < steps.lastIndex) {
                            if (hapticsEnabled) haptics.tick()
                            step++
                        }
                    }
                }
            )
        }

        Spacer(Modifier.height(16.dp))

        // --- 4. Bottom Action Area: Hint or Grant Button or SlideToStart ---
        Box(
            Modifier
                .fillMaxWidth()
                .height(72.dp),
            contentAlignment = Alignment.Center
        ) {
            val showSlide = step == steps.lastIndex || (step >= 3 && allPermissionsGranted)

            if (showSlide) {
                SlideToAction(
                    label = "SLIDE TO START",
                    onComplete = {
                        prefs.onboardingDone = true
                        onFinish()
                    },
                    modifier = Modifier.fillMaxSize(),
                    accent = true,
                    haptics = haptics
                )
            } else if (current.isPermission) {
                val btnBg by animateColorAsState(
                    targetValue = if (grantFlash) c.accent else if (isCurrentGranted) c.surfaceVariant else c.cream,
                    animationSpec = tween(200),
                    label = "grant_bg"
                )
                val textColor = if (isCurrentGranted) c.accent else c.background

                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(24.dp))
                        .background(btnBg)
                        .clickable {
                            if (!isCurrentGranted) {
                                when (current.permKind) {
                                    1 -> context.startActivity(Permissions.accessibilityIntent())
                                    2 -> context.startActivity(Permissions.overlayIntent(context))
                                    3 -> context.startActivity(Permissions.batteryIntent(context))
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isCurrentGranted) "✓ GRANTED" else "GRANT",
                        color = textColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.12.sp
                    )
                }
            } else {
                // Subtle hint for steps 0, 1, 2
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(24.dp))
                        .background(c.surfaceBright.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "PULL LEVER TO ADVANCE",
                        color = c.creamVariant.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.14.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // --- 5. Footer: Privacy policy · Terms of use ---
        Row(
            Modifier
                .fillMaxWidth()
                .height(36.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Privacy policy",
                color = c.creamVariant.copy(alpha = 0.65f),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Text(
                text = "·",
                color = c.creamVariant.copy(alpha = 0.4f),
                fontSize = 12.sp
            )
            Text(
                text = "Terms of use",
                color = c.creamVariant.copy(alpha = 0.65f),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

/**
 * 2-digit solid 3x5 square step counter ("01", "02", etc.) inside the glass container.
 * Scaled dynamically to fit available dimensions.
 */
@Composable
private fun SquareStepNumber(
    step: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val tens = (step / 10).coerceIn(0, 9)
    val ones = (step % 10).coerceIn(0, 9)

    // Solid 3x5 glyph table matching SquareTimer in PixelText.kt
    val glyphs = remember {
        listOf(
            listOf("111", "101", "101", "101", "111"), // 0
            listOf("010", "110", "010", "010", "111"), // 1
            listOf("111", "001", "111", "100", "111"), // 2
            listOf("111", "001", "111", "001", "111"), // 3
            listOf("101", "101", "111", "001", "001"), // 4
            listOf("111", "100", "111", "001", "111"), // 5
            listOf("111", "100", "111", "101", "111"), // 6
            listOf("111", "001", "001", "010", "010"), // 7
            listOf("111", "101", "111", "101", "111"), // 8
            listOf("111", "101", "111", "001", "111"), // 9
        )
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val widthDp = maxWidth.value.takeIf { it.isFinite() } ?: 160f
        val heightDp = maxHeight.value.takeIf { it.isFinite() } ?: 100f
        // Total cols = 3 + 1 gap + 3 = 7 cols; 5 rows
        val cellDp = floor(min((widthDp - 16f) / 8f, (heightDp - 8f) / 5f)).coerceIn(8f, 26f)

        Canvas(Modifier.size((cellDp * 7.5f).dp, (cellDp * 5f).dp)) {
            val cellPx = cellDp.dp.toPx()
            val gapCol = cellPx * 1.2f

            fun drawDigit(digit: Int, offsetX: Float) {
                val g = glyphs[digit]
                for (r in 0..4) {
                    val row = g[r]
                    for (c in 0..2) {
                        if (row[c] == '1') {
                            drawRect(
                                color = color,
                                topLeft = Offset(offsetX + c * cellPx, r * cellPx),
                                size = Size(cellPx, cellPx)
                            )
                        }
                    }
                }
            }

            drawDigit(tens, 0f)
            drawDigit(ones, 3 * cellPx + gapCol)
        }
    }
}

/**
 * Rebuilt `AdvanceLever` directly from blockit's `it.mirko.widget.AdvanceLever.java`:
 *  - 96 dp wide track with 24 dp rounded corners
 *  - 12 dots spaced evenly along the center line
 *  - Stopper lines at top and bottom
 *  - Draggable handle (width 68 dp, height 56 dp, radius 12 dp) with 3 horizontal grip lines
 *  - Vertical drag: pulling down advances through dots with haptic ticks
 *  - Commit threshold at 65% of travel calls `onAdvance()`
 *  - Also supports tap-to-pull for instant feedback
 */
@Composable
fun AdvanceLever(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onAdvance: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val scope = rememberCoroutineScope()

    val dragY = remember { Animatable(0f) }
    var lastTickIndex by remember { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(c.surfaceVariant)
            .border(1.dp, c.outline.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
            .clickable {
                // Tap fallback: animate pull-down and trigger advance
                if (enabled) {
                    scope.launch {
                        if (hapticsEnabled) haptics.tick()
                        dragY.animateTo(120f, tween(140))
                        onAdvance()
                        dragY.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                    }
                }
            }
    ) {
        val totalHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val handleHeightPx = with(LocalDensity.current) { 56.dp.toPx() }
        val paddingPx = with(LocalDensity.current) { 8.dp.toPx() }
        val maxTravelPx = (totalHeightPx - handleHeightPx - paddingPx * 2f).coerceAtLeast(1f)

        // Draw track elements: 12 center dots + top/bottom stopper lines
        Canvas(Modifier.fillMaxSize()) {
            val midX = size.width / 2f
            val dotRadius = 2.dp.toPx()
            val marginY = paddingPx + handleHeightPx / 2f
            val dotTravel = size.height - marginY * 2f
            val numDots = 12
            val dotStep = dotTravel / (numDots - 1).toFloat()

            // Top stopper line
            drawLine(
                color = c.outline.copy(alpha = 0.35f),
                start = Offset(midX - 10.dp.toPx(), marginY - 4.dp.toPx()),
                end = Offset(midX + 10.dp.toPx(), marginY - 4.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // 12 dots
            for (i in 0 until numDots) {
                val y = marginY + i * dotStep
                drawCircle(
                    color = c.creamVariant.copy(alpha = 0.3f),
                    radius = dotRadius,
                    center = Offset(midX, y)
                )
            }

            // Bottom stopper line
            drawLine(
                color = c.outline.copy(alpha = 0.35f),
                start = Offset(midX - 10.dp.toPx(), marginY + dotTravel + 4.dp.toPx()),
                end = Offset(midX + 10.dp.toPx(), marginY + dotTravel + 4.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Draggable knob handle — gestures mapped on the handle
        val handleOffset = paddingPx + dragY.value

        Box(
            Modifier
                .offset { IntOffset(x = 0, y = handleOffset.roundToInt()) }
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (dragY.value > maxTravelPx * 0.6f) c.accent else c.surfaceBright)
                .border(1.dp, c.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .draggable(
                    orientation = Orientation.Vertical,
                    enabled = enabled,
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            val nextVal = (dragY.value + delta).coerceIn(0f, maxTravelPx)
                            dragY.snapTo(nextVal)

                            val tick = ((nextVal / maxTravelPx) * 11).toInt()
                            if (tick != lastTickIndex) {
                                lastTickIndex = tick
                                if (hapticsEnabled) haptics.tick()
                            }
                        }
                    },
                    onDragStopped = {
                        val fraction = dragY.value / maxTravelPx
                        if (fraction >= 0.6f) {
                            onAdvance()
                        }
                        scope.launch {
                            dragY.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
                            lastTickIndex = 0
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            // 3 horizontal grip marks inside handle
            Canvas(Modifier.size(32.dp, 16.dp)) {
                val strokeW = 1.8.dp.toPx()
                val lineGap = size.height / 2f
                val gripColor = if (dragY.value > maxTravelPx * 0.6f) c.background else c.creamVariant

                for (i in 0..2) {
                    val y = i * lineGap / 1.1f
                    drawLine(
                        color = gripColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}
