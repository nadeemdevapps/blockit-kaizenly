package com.kaizenly.app.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kaizenly.app.R
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ------------------------------------------------------------------ haptics

class KaizenHaptics(private val context: Context) {
    private val vibrator: Vibrator? =
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    private fun vibrate(ms: Long, amplitude: Int) {
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val resolvedAmplitude = if (amplitude == VibrationEffect.DEFAULT_AMPLITUDE) {
                    amplitude
                } else {
                    amplitude.coerceIn(1, 255)
                }
                v.vibrate(VibrationEffect.createOneShot(ms, resolvedAmplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        } catch (_: Throwable) {
        }
    }

    fun tap() = vibrate(10, 90)

    /** Long-press feedback: verified `createOneShot(8, -1)` from HomeActivity.P0(). */
    fun press() = vibrate(8, VibrationEffect.DEFAULT_AMPLITUDE)

    fun tick() = vibrate(6, 60)
    fun rotaryStep() = vibrate(8, VibrationEffect.DEFAULT_AMPLITUDE)
    fun minuteStep(durationMs: Long) =
        vibrate(durationMs.coerceIn(1L, 2L), VibrationEffect.DEFAULT_AMPLITUDE)
    fun success() = vibrate(24, 180)
    fun heavy() = vibrate(30, 240)

    private fun waveform(timings: LongArray, amplitudes: IntArray) {
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(timings, -1)
            }
        } catch (_: Throwable) {
        }
    }

    /** Day fader toggled on: verified `{0,10,70,22}` / `{0,110,0,255}`. */
    fun faderOn() = waveform(longArrayOf(0, 10, 70, 22), intArrayOf(0, 110, 0, 255))

    /** Day fader toggled off: verified `{0,30}` / `{0,90}`. */
    fun faderOff() = waveform(longArrayOf(0, 30), intArrayOf(0, 90))

    /** RombiKnob stepped one notch: 5 ms. */
    fun knobStep() = vibrate(5, VibrationEffect.DEFAULT_AMPLITUDE)

    /** RombiKnob hit a wall: 16 ms. */
    fun knobWall() = vibrate(16, VibrationEffect.DEFAULT_AMPLITUDE)

    /** RombiKnob released after a drag/bounce: verified `{0,18,80,18}` / `{0,220,0,220}`. */
    fun knobRelease() = waveform(longArrayOf(0, 18, 80, 18), intArrayOf(0, 220, 0, 220))
}

@Composable
fun rememberKaizenHaptics(): KaizenHaptics {
    val context = LocalContext.current
    return remember(context) { KaizenHaptics(context) }
}

@Composable
fun hapticTap(h: KaizenHaptics) {
    if (LocalKaizenHaptics.current) h.tap()
}

// ------------------------------------------------------------------ press

fun Modifier.kaizenClick(
    haptics: KaizenHaptics? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = this.pointerInput(enabled, haptics, onClick) {
    if (!enabled) return@pointerInput
    detectTapGestures(onTap = {
        haptics?.tap()
        onClick()
    })
}

// ------------------------------------------------------------------ cards

@Composable
fun BlockCard(
    modifier: Modifier = Modifier,
    color: Color = LocalKaizenColors.current.surfaceVariant,
    radius: Dp = 24.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(color)
    ) { content() }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    color: Color = LocalKaizenColors.current.surfaceBright,
    radius: Dp = 24.dp,
    content: @Composable () -> Unit,
) = BlockCard(modifier, color, radius, content)

// ------------------------------------------------------------------ sled switch

/**
 * Verified `it.mirko.widget.SledSwitch`, vertical orientation.
 *
 * The card is twice as tall as the knob: knob is `width - 10dp` by
 * `height/2 - 10dp` and its top is `5dp + height/2 * D`, D = 0 while on and
 * 1 while off. The empty half gets a 1.2 dp `#33000000` outline. Labels are
 * 11 sp bold; `I` fades out under the padlock while `O` stays. The padlock is
 * `min(height/2 * 0.44, 20dp)` wide, centred in the upper half, scaled
 * 0.86..1.0 by its fade. Dragging is vertical only and must travel more than
 * 15% of the half height to commit; a tap is a no-op, exactly like the source.
 * `locked` only fades the lock in: the owning screen decides whether a drag
 * may actually change the value.
 */
@Composable
fun SledSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Boolean,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    width: Dp = 46.dp,
    height: Dp = 60.dp,
    background: Color = LocalKaizenColors.current.background,
    haptics: KaizenHaptics = rememberKaizenHaptics(),
) {
    val c = LocalKaizenColors.current
    val hapticsEnabled = LocalKaizenHaptics.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(if (checked) 0f else 1f) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(if (checked) 0f else 1f) }
    val lockAlpha by animateFloatAsState(
        targetValue = if (locked) 1f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "sledLock"
    )

    LaunchedEffect(checked) {
        if (!dragging) {
            offset.animateTo(
                targetValue = if (checked) 0f else 1f,
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            )
        }
    }

    Box(
        modifier
            .size(width, height)
            .pointerInput(checked) {
                var startY = 0f
                var startX = 0f
                var startD = 0f
                var totalDx = 0f
                var totalDy = 0f
                var accepted = false
                var aborted = false
                detectDragGestures(
                    onDragStart = { point ->
                        dragging = true
                        startY = point.y
                        startX = point.x
                        startD = offset.value
                        dragValue = offset.value
                        totalDx = 0f
                        totalDy = 0f
                        accepted = false
                        aborted = false
                        scope.launch { offset.stop() }
                    },
                    onDragEnd = {
                        dragging = false
                        if (aborted) {
                            scope.launch {
                                offset.animateTo(
                                    if (checked) 0f else 1f,
                                    tween(260, easing = FastOutSlowInEasing)
                                )
                            }
                            return@detectDragGestures
                        }
                        val moved = kotlin.math.abs(dragValue - startD)
                        val next = if (moved > 0.15f) dragValue < 0.5f else checked
                        if (next != checked) {
                            val accepted = onCheckedChange(next)
                            if (accepted && hapticsEnabled) {
                                if (next) haptics.faderOn() else haptics.faderOff()
                            }
                            val target = if (accepted) (if (next) 0f else 1f) else (if (checked) 0f else 1f)
                            scope.launch {
                                offset.animateTo(
                                    target,
                                    tween(260, easing = FastOutSlowInEasing)
                                )
                            }
                        } else {
                            scope.launch {
                                offset.animateTo(
                                    if (checked) 0f else 1f,
                                    tween(260, easing = FastOutSlowInEasing)
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        dragging = false
                        scope.launch {
                            offset.animateTo(
                                if (checked) 0f else 1f,
                                tween(260, easing = FastOutSlowInEasing)
                            )
                        }
                    }
                ) { change, _ ->
                    change.consume()
                    totalDx += change.position.x - startX
                    totalDy += change.position.y - startY
                    startX = change.position.x
                    startY = change.position.y
                    if (!accepted && !aborted) {
                        val slop = viewConfiguration.touchSlop
                        if (kotlin.math.abs(totalDx) > slop &&
                            kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy)
                        ) {
                            aborted = true
                        } else if (kotlin.math.abs(totalDy) > slop &&
                            kotlin.math.abs(totalDy) >= kotlin.math.abs(totalDx)
                        ) {
                            accepted = true
                        }
                    }
                    if (!accepted || aborted) return@detectDragGestures
                    val travel = (size.height / 2f).coerceAtLeast(1f)
                    val next = (startD + totalDy / travel).coerceIn(0f, 1f)
                    dragValue = next
                    scope.launch { offset.snapTo(next) }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = 5.dp.toPx()
            val r = CornerRadius(12.dp.toPx())
            drawRoundRect(color = background, cornerRadius = r)

            val knobW = size.width - inset * 2f
            val knobH = size.height / 2f - inset * 2f
            val half = size.height / 2f
            val d = offset.value
            val top = inset + half * d

            val outlineTop = if (d > 0.5f) inset else half + inset
            drawRoundRect(
                color = Color(0x33000000),
                topLeft = Offset(inset, outlineTop),
                size = Size(size.width - inset * 2f, half - inset * 2f),
                cornerRadius = CornerRadius(7.dp.toPx()),
                style = Stroke(1.2.dp.toPx())
            )

            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 11.sp.toPx()
                letterSpacing = 0.1f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textAlign = android.graphics.Paint.Align.CENTER
                color = c.creamVariant.toArgb()
            }
            val baseline = -(paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
            paint.alpha = ((1f - lockAlpha.coerceIn(0f, 1f)) * 255).roundToInt()
            drawContext.canvas.nativeCanvas.drawText("I", size.width / 2f, size.height / 4f + baseline, paint)
            paint.alpha = 255
            drawContext.canvas.nativeCanvas.drawText("O", size.width / 2f, size.height * 3f / 4f + baseline, paint)

            val knobColor = if (dragging) {
                if (d < 0.5f) c.accent else c.creamVariant
            } else {
                if (checked) c.accent else c.creamVariant
            }
            drawRoundRect(
                color = knobColor,
                topLeft = Offset(inset, top),
                size = Size(knobW, knobH),
                cornerRadius = CornerRadius(7.dp.toPx())
            )
        }

        if (lockAlpha > 0.01f) {
            val lockSize = minOf(height * 0.22f, 20.dp)
            LockGlyph(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = height / 4 - lockSize / 2)
                    .scale(0.86f + 0.14f * lockAlpha)
                    .size(lockSize),
                c.creamVariant.copy(alpha = lockAlpha.coerceIn(0f, 1f))
            )
        }
    }
}

// ------------------------------------------------------------------ theme selector

/**
 * `ThemeSelector.java`: three equal cards, 8 dp gaps, radius 12 dp, hand-drawn
 * sun / half circle / moon at 2 dp strokes, underline 0.48 × card width at
 * centre + 17 dp, selected fill = `blend(surface, onSurface, 0.12)`.
 */
@Composable
fun ThemeSelector(
    selected: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeCard(1, selected == 1, Modifier.weight(1f).fillMaxHeight(), onSelected, c)
        ThemeCard(0, selected == 0, Modifier.weight(1f).fillMaxHeight(), onSelected, c)
        ThemeCard(2, selected == 2, Modifier.weight(1f).fillMaxHeight(), onSelected, c)
    }
}

/** `OvershootInterpolator(2.2)` on a 220 ms release. */
private val ThemeOvershoot = CubicBezierEasing(0.22f, 1.5f, 0.52f, 1f)

@Composable
private fun ThemeCard(
    mode: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onSelected: (Int) -> Unit,
    c: com.kaizenly.app.ui.theme.KaizenColors,
) {
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val fill = if (selected) lerp(c.background, c.cream, 0.12f) else c.background
    val ink = c.cream
    val inkDim = c.cream.copy(alpha = 45f / 255f)

    Box(
        modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(RoundedCornerShape(12.dp))
            .background(fill)
            .pointerInput(mode) {
                detectTapGestures(
                    onPress = {
                        scope.launch { scale.animateTo(0.88f, tween(90)) }
                        tryAwaitRelease()
                        scope.launch { scale.animateTo(1f, tween(220, easing = ThemeOvershoot)) }
                    },
                    onTap = {
                        if (hapticsEnabled) haptics.tap()
                        onSelected(mode)
                    }
                )
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val iconY = cy - 7.dp.toPx()
            when (mode) {
                // Light: 6 dp disc + eight rays from 1.5 r to 2.2 r.
                1 -> {
                    val r = 6.dp.toPx()
                    drawCircle(ink, r, Offset(cx, iconY))
                    var i = 0
                    while (i < 8) {
                        val a = Math.toRadians((i * 45).toDouble())
                        val dx = cos(a).toFloat()
                        val dy = sin(a).toFloat()
                        drawLine(
                            color = ink,
                            start = Offset(cx + dx * r * 1.5f, iconY + dy * r * 1.5f),
                            end = Offset(cx + dx * r * 2.2f, iconY + dy * r * 2.2f),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        i++
                    }
                }
                // Auto: half-filled circle, 9 dp radius.
                0 -> {
                    val r = 9.dp.toPx()
                    drawArc(
                        color = ink,
                        startAngle = -90f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(cx - r, iconY - r),
                        size = Size(r * 2f, r * 2f)
                    )
                    drawCircle(ink, r, Offset(cx, iconY), style = Stroke(2.dp.toPx()))
                }
                // Dark: 9 dp disc with a 0.92 r cut-out in the card colour.
                else -> {
                    val r = 9.dp.toPx()
                    drawCircle(ink, r, Offset(cx, iconY))
                    drawCircle(fill, r * 0.92f, Offset(cx + 0.55f * r, iconY - 0.28f * r))
                }
            }
            val underlineY = cy + 17.dp.toPx()
            val half = 0.24f * size.width
            drawLine(
                color = if (selected) c.accent else inkDim,
                start = Offset(cx - half, underlineY),
                end = Offset(cx + half, underlineY),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}


// ------------------------------------------------------------------ double chevrons

@Composable
fun StepChevrons(
    onUp: () -> Unit,
    onDown: () -> Unit,
    modifier: Modifier = Modifier,
    upEnabled: Boolean = true,
    downEnabled: Boolean = true,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()

    Column(modifier) {
        StepHalf(
            up = true,
            enabled = upEnabled,
            color = c.creamVariant,
            haptics = haptics,
            onStep = onUp,
            modifier = Modifier.weight(1f)
        )
        // `View` 1dp, colorOutline, alpha 0.5 between the two halves.
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.outline.copy(alpha = 0.5f)))
        StepHalf(
            up = false,
            enabled = downEnabled,
            color = c.creamVariant,
            haptics = haptics,
            onStep = onDown,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StepHalf(
    up: Boolean,
    enabled: Boolean,
    color: Color,
    haptics: KaizenHaptics,
    onStep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnStep by rememberUpdatedState(onStep)
    val currentEnabled by rememberUpdatedState(enabled)
    val hapticsEnabled = LocalKaizenHaptics.current
    // `HomeActivity.O1`: tint alpha animates to 1 or 0.28 over 160 ms.
    val iconAlpha = remember { Animatable(if (enabled) 1f else 0.28f) }
    LaunchedEffect(enabled) {
        iconAlpha.animateTo(if (enabled) 1f else 0.28f, tween(160))
    }
    Box(
        modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                while (true) {
                    awaitPointerEventScope {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentEnabled) return@awaitPointerEventScope
                        if (hapticsEnabled) haptics.tick()
                        currentOnStep()
                        var wait = 200L
                        var held = 0L
                        while (true) {
                            val event = withTimeoutOrNull(wait) { awaitPointerEvent() }
                            if (event == null) {
                                currentOnStep()
                                held += wait
                                wait = if (held > 900) 30L else 85L
                            } else if (event.changes.none { it.pressed }) {
                                break
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // `ic_prev` 24dp, rotation 90 (up) / -90 (down), tint colorOnSurfaceVariant.
        Icon(
            painter = painterResource(R.drawable.ic_chevron_left),
            contentDescription = if (up) "Increase" else "Decrease",
            tint = color,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    rotationZ = if (up) 90f else -90f
                    alpha = iconAlpha.value
                }
        )
    }
}

// ------------------------------------------------------------------ minute wheel

/**
 * The ruler wheel, verified against `it.mirko.widget.HapticSlider.onDraw`:
 * 60 lines at a height/30 pitch, line paint = colorOnSurfaceVariant at alpha
 * 30/255 with a 2dp round stroke, inset 24dp + half stroke; the accent band is
 * colorPrimaryContainer, 6dp round stroke, inset 2dp further, drawn at
 * `shift +/- height/2`. Dragging vertically changes the value by 60 per height.
 * While custom mode is armed the band blinks 1.0 <-> 0.12 every 460 ms
 * (`setAccentActive`, 920 ms linear repeat).
 */
@Composable
fun MinuteWheel(
    minutes: Int,
    onMinutes: (Int) -> Unit,
    min: Int,
    max: Int,
    modifier: Modifier = Modifier,
    accentPulse: Boolean = false,
    haptics: KaizenHaptics = rememberKaizenHaptics(),
) {
    val c = LocalKaizenColors.current
    val hapticsEnabled = LocalKaizenHaptics.current
    val context = LocalContext.current
    val vibrator = remember { context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator }
    val scope = rememberCoroutineScope()
    val currentMinutes by rememberUpdatedState(minutes)
    val currentOnMinutes by rememberUpdatedState(onMinutes)
    var dragStart by remember { mutableStateOf(currentMinutes) }
    var dragAmount by remember { mutableStateOf(0f) }
    var lastSent by remember { mutableStateOf(currentMinutes) }
    // Blockit HapticSlider: at min/max limit the knob wobbles (ofFloat 0,-f/8,f/8,-f/6,f/6,0)
    // and fires a 3-pulse waveform buzz once per approach to the limit.
    val wobble = remember { Animatable(0f) }
    var wobbleArmed by remember { mutableStateOf(true) }
    var lastDragAmount by remember { mutableStateOf(0f) }

    // `setAccentActive`: a 920 ms linear repeat; fraction < 0.5 -> 1.0 else 0.12.
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(accentPulse) {
        if (accentPulse) {
            while (true) {
                pulse.snapTo(0f)
                pulse.animateTo(1f, tween(920, easing = androidx.compose.animation.core.LinearEasing))
            }
        } else {
            pulse.snapTo(0f)
        }
    }
    val accentAlpha = if (accentPulse && pulse.value >= 0.5f) 0.12f else 1f

    Canvas(
        modifier.pointerInput(min, max) {
            detectDragGestures(
                onDragStart = {
                    dragStart = currentMinutes
                    dragAmount = 0f
                    lastSent = currentMinutes
                    wobbleArmed = true
                    lastDragAmount = 0f
                },
                onDragEnd = { dragAmount = 0f; wobbleArmed = true; lastDragAmount = 0f },
                onDragCancel = { dragAmount = 0f; wobbleArmed = true; lastDragAmount = 0f }
            ) { change, drag ->
                change.consume()
                dragAmount += drag.y
                val delta = (dragAmount / size.height * 60f).roundToInt()
                val raw = dragStart - delta
                val next = raw.coerceIn(min, max)
                val clamped = (raw != next)
                if (next != lastSent) {
                    lastSent = next
                    if (hapticsEnabled) haptics.tick()
                    currentOnMinutes(next)
                }
                val atLimit = (next == min || next == max)
                // wobble + waveform buzz once per approach to a limit
                if (atLimit && wobbleArmed && dragAmount != lastDragAmount) {
                    wobbleArmed = false
                    if (hapticsEnabled && vibrator != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(
                            VibrationEffect.createWaveform(
                                longArrayOf(0, 10, 60, 15, 60, 20),
                                intArrayOf(0, 255, 0, 255, 0, 255),
                                -1
                            )
                        )
                    }
                    scope.launch {
                        wobble.snapTo(0f)
                        wobble.animateTo(
                            targetValue = 0f,
                            animationSpec = keyframes {
                                durationMillis = 300
                                0f at 0
                                -1f / 8f at 50
                                1f / 8f at 100
                                -1f / 6f at 150
                                1f / 6f at 200
                                0f at 300
                            }
                        )
                    }
                }
                if (!atLimit) wobbleArmed = true
                lastDragAmount = dragAmount
            }
        }
    ) {
        val h = size.height
        val w = size.width
        val lineStroke = 2.dp.toPx()
        val lineInset = 24.dp.toPx() + lineStroke / 2f
        val accentStroke = 6.dp.toPx()
        val accentInset = lineInset + accentStroke / 2f - lineStroke / 2f
        val shift = h * (1f - (minutes % 60) / 60f)
        clipRect(0f, 0f, w, h) {
            for (i in 0 until 60) {
                val y = -h + 2f * h * i / 60f + shift
                if (y > -lineStroke && y < h + lineStroke) {
                    drawLine(
                        color = c.creamVariant.copy(alpha = 30f / 255f),
                        start = Offset(lineInset, y),
                        end = Offset(w - lineInset, y),
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round
                    )
                }
            }
            // wobble shifts the accent band horizontally (Blockit HapticSlider.P).
            val wobblePx = wobble.value * 24.dp.toPx()
            for (dy in floatArrayOf(-h / 2f, h / 2f)) {
                drawLine(
                    color = c.accent.copy(alpha = accentAlpha),
                    start = Offset(accentInset + wobblePx, shift + dy),
                    end = Offset(w - accentInset + wobblePx, shift + dy),
                    strokeWidth = accentStroke,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

// ------------------------------------------------------------------ slide to action

@Composable
fun SlideToAction(
    label: String,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    hintColor: Color = LocalKaizenColors.current.creamVariant,
    icon: @Composable (Color) -> Unit = { PlayGlyph(Modifier.size(20.dp), it) },
    haptics: KaizenHaptics = rememberKaizenHaptics(),
) {
    val c = LocalKaizenColors.current
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val handleWidth = 76.dp
    var armed by remember { mutableStateOf(false) }
    val currentComplete by rememberUpdatedState(onComplete)
    val hapticsEnabled = LocalKaizenHaptics.current

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.surfaceVariant)
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val handlePx = with(density) { handleWidth.toPx() }
        val padPx = with(density) { 8.dp.toPx() }
        val travel = (widthPx - handlePx - padPx * 2f).coerceAtLeast(1f)

        Text(
            label,
            color = hintColor.copy(alpha = (1f - offset.value * 2.2f).coerceIn(0f, 1f) * 0.72f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.12.em,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 64.dp)
        )
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 34.dp)
                .size(11.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(c.cream.copy(alpha = 0.35f * (1f - offset.value)))
        )

        Box(
            Modifier
                .fillMaxHeight()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { armed = false },
                        onDragEnd = {
                            scope.launch {
                                if (offset.value >= 0.85f) {
                                    offset.animateTo(1f, tween(110))
                                    if (hapticsEnabled) haptics.success()
                                    currentComplete()
                                    offset.snapTo(0f)
                                } else {
                                    offset.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
                                }
                                armed = false
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                offset.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
                                armed = false
                            }
                        }
                    ) { change, drag ->
                        change.consume()
                        val next = (offset.value + drag.x / travel).coerceIn(0f, 1f)
                        if (next >= 0.85f && !armed) {
                            armed = true
                            if (hapticsEnabled) haptics.heavy()
                        } else if (next < 0.8f && armed) {
                            armed = false
                        } else if (hapticsEnabled && next > 0f) {
                            // a soft tick every ~10% of the track
                            if ((next * 10).roundToInt() != (offset.value * 10).roundToInt()) haptics.tick()
                        }
                        scope.launch { offset.snapTo(next) }
                    }
                }
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
                    .offset(x = with(density) { (offset.value * travel).toDp() })
                    .size(handleWidth, 56.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (accent) c.accent else c.cream),
                contentAlignment = Alignment.Center
            ) {
                icon(if (accent) c.cream else c.background)
            }
        }
    }
}

// ------------------------------------------------------------------ rotary knob

/**
 * The routine START/END knob: a dark rectangle with vertical ticks, a groove
 * down the middle and two orange markers around the current index.
 */
@Composable
fun RotaryKnob(
    hour: Int,
    minute: Int,
    onChange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    haptics: KaizenHaptics = rememberKaizenHaptics(),
) {
    val c = LocalKaizenColors.current
    val hapticsEnabled = LocalKaizenHaptics.current
    val currentHour by rememberUpdatedState(hour)
    val currentMinute by rememberUpdatedState(minute)
    val currentOnChange by rememberUpdatedState(onChange)
    var startTotal by remember { mutableStateOf(hour * 60 + minute) }
    var dragY by remember { mutableStateOf(0f) }

    Canvas(
        modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = {
                    startTotal = currentHour * 60 + currentMinute
                    dragY = 0f
                }
            ) { change, drag ->
                change.consume()
                dragY += drag.y
                val delta = (-dragY / size.height * 24f * 60f).roundToInt()
                var total = (startTotal + delta) % (24 * 60)
                if (total < 0) total += 24 * 60
                val h = total / 60
                val m = (total % 60) / 5 * 5
                if (hapticsEnabled) haptics.tick()
                currentOnChange(h, m)
            }
        }
    ) {
        val w = size.width
        val h = size.height
        val stroke = 1.4.dp.toPx()
        val count = 11
        val spacing = w / (count + 1)
        for (i in 1..count) {
            val x = spacing * i
            drawLine(
                c.creamVariant.copy(alpha = 0.42f),
                Offset(x, h * 0.2f),
                Offset(x, h * 0.8f),
                strokeWidth = stroke
            )
        }
        drawLine(
            c.creamVariant.copy(alpha = 0.55f),
            Offset(w / 2f, h * 0.1f),
            Offset(w / 2f, h * 0.9f),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            c.accent,
            Offset(w / 2f, h * 0.12f),
            Offset(w / 2f, h * 0.34f),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            c.accent,
            Offset(w / 2f, h * 0.66f),
            Offset(w / 2f, h * 0.88f),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

// ------------------------------------------------------------------ misc

@Composable
fun DottedLine(
    modifier: Modifier = Modifier,
    color: Color,
    dotSize: Dp = 3.dp,
    gap: Dp = 5.dp,
) {
    Canvas(modifier) {
        val d = dotSize.toPx()
        val g = gap.toPx()
        var x = 0f
        while (x < size.width) {
            drawRect(color, Offset(x, size.height / 2f - d / 2f), Size(d, d))
            x += d + g
        }
    }
}

@Composable
fun ThinDivider(color: Color = LocalKaizenColors.current.outline.copy(alpha = 0.6f)) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun StatPill(text: String, modifier: Modifier = Modifier) {
    val c = LocalKaizenColors.current
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text, color = c.creamVariant, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Verified `z8.b` card press: the card shrinks to 0.955 in 90 ms and springs
 * back to 1.0 in 240 ms with an `OvershootInterpolator(2.4)`.
 *
 * `onClick` is optional: when it is null the modifier only draws the press
 * (useful when the child owns the gesture). When it is set the whole surface
 * becomes the button, exactly like blockit's `setOnClickListener` on the card.
 */
@Composable
fun PressScale(
    onClick: (() -> Unit)? = null,
    downScale: Float = 0.955f,
    content: @Composable (Modifier) -> Unit,
) {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberKaizenHaptics()
    val click by rememberUpdatedState(onClick)
    content(
        Modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .pointerInput(click == null) {
                if (click != null) {
                    detectTapGestures(
                        onPress = {
                            scope.launch { scale.animateTo(downScale, tween(90)) }
                            tryAwaitRelease()
                            scope.launch {
                                scale.animateTo(1f, tween(240, easing = OvershootEase))
                            }
                        },
                        onTap = { click?.invoke(); haptics.tap() }
                    )
                }
            }
    )
}

/** `OvershootInterpolator(2.4)`: undershoot-free spring past 1.0 around 60 %. */
private val OvershootEase = CubicBezierEasing(0.25f, 1.55f, 0.55f, 1f)
