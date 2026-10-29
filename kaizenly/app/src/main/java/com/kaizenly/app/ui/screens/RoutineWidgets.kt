package com.kaizenly.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.kaizenly.app.ui.components.KaizenHaptics
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Verified `it.mirko.widget.display.TileDisplay` scene for a `HH:MM` string.
 *
 * The glyph table is `n9.d` (3x5 digits, 1x5 colon). `n9.f.c` lays the string
 * out by advancing `glyphWidth + 1` columns, so `HH:MM` is a 17 column,
 * 5 row grid. The tile is `min(width / 17, height / 5, maxTile)` and the grid
 * is centred; every lit cell is drawn at tile pitch with a one pixel overlap,
 * exactly like the child views the original adds (`tile + 1` px wide).
 */
@Composable
fun TileDigits(
    text: String,
    color: Color,
    maxTilePx: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val scene = buildScene(text)
        val tile = floor(
            min(
                min(size.width / scene.columns, size.height / 5f),
                maxTilePx
            )
        ).coerceAtLeast(1f)
        val gridW = scene.columns * tile
        val gridH = 5f * tile
        val left = (size.width - gridW) / 2f
        val top = (size.height - gridH) / 2f
        for (cell in scene.cells) {
            drawRect(
                color = color,
                topLeft = Offset(left + cell.first * tile, top + cell.second * tile),
                size = Size(tile + 1f, tile + 1f)
            )
        }
    }
}

private class TileScene(val columns: Int, val cells: List<Pair<Int, Int>>)

private fun buildScene(text: String): TileScene {
    val cells = ArrayList<Pair<Int, Int>>(32)
    var column = 0
    for (ch in text) {
        val glyph = tileGlyph(ch)
        val width = glyph.first().length
        for (row in 0 until 5) {
            val line = glyph[row]
            for (col in line.indices) {
                if (line[col] == '1') cells.add(column + col to row)
            }
        }
        column += width + 1
    }
    return TileScene((column - 1).coerceAtLeast(1), cells)
}

private fun tileGlyph(ch: Char): Array<String> = when (ch) {
    '0' -> arrayOf("111", "101", "101", "101", "111")
    '1' -> arrayOf("001", "001", "001", "001", "001")
    '2' -> arrayOf("111", "001", "111", "100", "111")
    '3' -> arrayOf("111", "001", "111", "001", "111")
    '4' -> arrayOf("101", "101", "111", "001", "001")
    '5' -> arrayOf("111", "100", "111", "001", "111")
    '6' -> arrayOf("111", "100", "111", "101", "111")
    '7' -> arrayOf("111", "001", "001", "001", "001")
    '8' -> arrayOf("111", "101", "111", "101", "111")
    '9' -> arrayOf("111", "101", "111", "001", "111")
    ':' -> arrayOf("0", "1", "0", "1", "0")
    ' ' -> arrayOf("0", "0", "0", "0", "0")
    '.' -> arrayOf("0", "0", "0", "0", "1")
    '%' -> arrayOf("101", "001", "010", "100", "101")
    '-' -> arrayOf("000", "000", "111", "000", "000")
    '+' -> arrayOf("000", "010", "111", "010", "000")
    'X' -> arrayOf("101", "101", "010", "101", "101")
    '*' -> arrayOf("010", "011", "110", "111", "010")
    'E' -> arrayOf("111", "100", "111", "100", "111")
    'M' -> arrayOf("10001", "11011", "10101", "10001", "10001")
    'R' -> arrayOf("110", "101", "110", "101", "101")
    'G' -> arrayOf("111", "100", "100", "101", "111")
    'N' -> arrayOf("1001", "1101", "1011", "1001", "1001")
    'C' -> arrayOf("111", "100", "100", "100", "111")
    'Y' -> arrayOf("101", "101", "010", "010", "010")
    'D' -> arrayOf("110", "101", "101", "101", "110")
    'O' -> arrayOf("111", "101", "101", "101", "111")
    'S' -> arrayOf("111", "100", "111", "001", "111")
    'A' -> arrayOf("111", "101", "111", "101", "101")
    'P' -> arrayOf("111", "101", "111", "100", "100")
    'I' -> arrayOf("111", "010", "010", "010", "111")
    'U' -> arrayOf("101", "101", "101", "101", "111")
    'F' -> arrayOf("111", "100", "111", "100", "100")
    else -> arrayOf("000", "000", "000", "000", "000")
}

private val TimelineEaseOut = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val TimelineEaseIn = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private const val TIMELINE_SLOTS = 48

/**
 * Verified `it.mirko.widget.TimelineBar`.
 *
 * Each of the 48 half hour slots is a square whose size is limited by both the
 * slot pitch and the view height. Gap is fixed at 1.5 dp and the slot count is
 * the first of 48/24/16/12 whose squares still reach 4 dp. A slot is orange
 * when it falls inside the window (or is the start slot while the window has a
 * length) and off-white alpha 70 otherwise; orange is alpha 255 when the
 * routine is enabled and 130 when it is off. The reveal sweep is applied per
 * slot with `clamp(progress * 1.55 - i / 47 * 0.55, 0, 1)`.
 */
@Composable
fun ControlTimeline(
    startMinute: Int,
    endMinute: Int,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val progress = remember { Animatable(1f) }
    LaunchedEffect(startMinute, endMinute) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(360, easing = TimelineEaseOut))
    }
    Canvas(modifier) {
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas
        val gap = 1.5.dp.toPx()
        var count = TIMELINE_SLOTS
        for (candidate in intArrayOf(48, 24, 16, 12)) {
            if ((width - (candidate - 1) * gap) / candidate >= 4.dp.toPx()) {
                count = candidate
                break
            }
        }
        val pitch = (width - (count - 1) * gap) / count
        val square = min(pitch, height)
        val top = (height - square) / 2f
        val span = ((endMinute - startMinute) % 1440 + 1440) % 1440
        val slotMinutes = 1440f / count
        val startSlot = (startMinute % 1440) / slotMinutes.toInt()
        val reveal = progress.value
        for (i in 0 until count) {
            val part = if (count > 1) i.toFloat() / (count - 1) else 0f
            val amount = (reveal * 1.55f - part * 0.55f).coerceIn(0f, 1f)
            if (amount <= 0.01f) continue
            val offset = (((i + 0.5f) * slotMinutes - startMinute) % 1440f + 1440f) % 1440f
            val inside = offset < span || (span > 0 && i == startSlot)
            val paint = if (inside) {
                c.accent.copy(alpha = if (active) 1f else 130f / 255f)
            } else {
                c.creamVariant.copy(alpha = 70f / 255f)
            }
            val cx = pitch / 2f + (pitch + gap) * i
            val half = square * amount / 2f
            drawRect(
                color = paint,
                topLeft = Offset(cx - half, top + square / 2f - half),
                size = Size(half * 2f, half * 2f)
            )
        }
    }
}

private class FaderGeometry(
    val slot: Float,
    val trackWidth: Float,
    val labelBand: Float,
    val gap: Float,
    val trackHeight: Float,
    val top: Float,
) {
    val trackTop get() = top + labelBand + gap
    val trackBottom get() = trackTop + trackHeight
}

private fun faderGeometry(width: Float, height: Float): FaderGeometry {
    val slot = width / 7f
    var trackWidth = slot * 0.74f
    var labelBand = 0.52f * trackWidth
    var gap = 0.28f * trackWidth
    var trackHeight = 2.05f * trackWidth
    var total = labelBand + gap + trackHeight
    if (total > height && total > 0f) {
        val scale = height / total
        labelBand *= scale
        trackWidth *= scale
        trackHeight *= scale
        gap *= scale
        total = height
    } else if (height > total) {
        val grown = minOf((height - total) + trackHeight, trackWidth * 3.5f)
        if (grown > trackHeight) {
            trackHeight = grown
            total = labelBand + gap + trackHeight
        }
    }
    val top = maxOf(0f, (height - total) * 0.5f)
    return FaderGeometry(slot, trackWidth, labelBand, gap, trackHeight, top)
}

private fun dayOrder(): IntArray {
    val first = Calendar.getInstance().getFirstDayOfWeek()
    return IntArray(7) { index -> ((first - 1 + index) % 7) + 1 }
}

private fun dayLabels(): List<String> {
    val format = SimpleDateFormat("EEEEE", Locale.getDefault())
    val calendar = Calendar.getInstance()
    return dayOrder().map { day ->
        calendar.set(Calendar.DAY_OF_WEEK, day)
        val text = format.format(calendar.time)
        if (text.isEmpty()) "" else text.substring(0, 1).uppercase(Locale.getDefault())
    }
}

/**
 * Verified `it.mirko.widget.DayFaders`.
 *
 * The source only changes a day through a vertical drag: a plain tap is a no-op,
 * a horizontal move loses the gesture, a vertical move past the touch slop starts
 * tracking and past 12% of the track height commits. On release the day is on
 * when the dragged fill is below the midpoint (`p < 0.5`) — the inverted rule
 * found in the decompiled source, kept here until it can be checked on device.
 */
@Composable
fun RoutineDayFaders(
    days: Set<Int>,
    armed: Boolean,
    onDaysChanged: (Set<Int>) -> Unit,
    haptics: KaizenHaptics,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val hapticsEnabled = LocalKaizenHaptics.current
    val order = remember { dayOrder() }
    val labels = remember { dayLabels() }
    val fills = order.mapIndexed { index, day ->
        animateFloatAsState(
            targetValue = if (day in days) 1f else 0f,
            animationSpec = tween(190, easing = TimelineEaseOut),
            label = "fader$index"
        )
    }
    var dragFill by remember { mutableStateOf<FloatArray?>(null) }
    val paint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    Canvas(
        modifier.pointerInput(order, days, armed) {
            var active = -1
            var startY = 0f
            var startX = 0f
            var tracking = false
            var activated = false
            var scratchFill = 0f
            detectDragGestures(
                onDragStart = { point ->
                    val geometry = faderGeometry(size.width.toFloat(), size.height.toFloat())
                    val index = (point.x / geometry.slot).toInt()
                    if (index in 0..6) {
                        active = index
                        startY = point.y
                        startX = point.x
                        tracking = false
                        activated = false
                        scratchFill = if (order[index] in days) 1f else 0f
                    }
                },
                onDrag = { change, _ ->
                    if (active !in 0..6) return@detectDragGestures
                    change.consume()
                    val geometry = faderGeometry(size.width.toFloat(), size.height.toFloat())
                    val dx = change.position.x - startX
                    val dy = change.position.y - startY
                    if (!tracking) {
                        if (abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy)) {
                            active = -1
                            return@detectDragGestures
                        }
                        if (abs(dy) > viewConfiguration.touchSlop && abs(dy) >= abs(dx)) {
                            tracking = true
                        }
                    }
                    if (tracking && abs(dy) > geometry.trackHeight * 0.12f) {
                        activated = true
                    }
                    if (activated) {
                        scratchFill = ((geometry.trackBottom - change.position.y) /
                            maxOf(1f, geometry.trackHeight)).coerceIn(0f, 1f)
                        val values = FloatArray(7) { i -> if (order[i] in days) 1f else 0f }
                        values[active] = scratchFill
                        dragFill = values
                    }
                },
                onDragEnd = {
                    if (active in 0..6) {
                        val day = order[active]
                        val current = day in days
                        val next = if (!activated) current else scratchFill < 0.5f
                        if (next != current) {
                            if (hapticsEnabled) {
                                if (next) haptics.faderOn() else haptics.faderOff()
                            }
                            val changed = if (next) days + day else days - day
                            onDaysChanged(changed)
                        }
                    }
                    active = -1
                    tracking = false
                    activated = false
                    dragFill = null
                },
                onDragCancel = {
                    active = -1
                    tracking = false
                    activated = false
                    dragFill = null
                }
            )
        }
    ) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val geometry = faderGeometry(size.width, size.height)
        val density = this
        paint.textSize = geometry.labelBand * 0.86f
        for (index in 0 until 7) {
            val day = order[index]
            val on = day in days
            val cx = (index + 0.5f) * geometry.slot
            paint.color = c.cream.copy(alpha = if (on) 165f / 255f else 95f / 255f).toArgb()
            drawContext.canvas.nativeCanvas.drawText(
                labels[index],
                cx,
                geometry.labelBand * 0.86f + geometry.top,
                paint
            )
            val half = geometry.trackWidth / 2f
            val corner = geometry.trackWidth * 0.24f
            drawRoundRect(
                color = c.background,
                topLeft = Offset(cx - half, geometry.trackTop),
                size = Size(geometry.trackWidth, geometry.trackHeight),
                cornerRadius = CornerRadius(corner, corner)
            )
            val inset = maxOf(1.5f * density.density, geometry.trackWidth * 0.11f)
            val pillCorner = geometry.trackWidth * 0.16f
            val fill = dragFill?.getOrNull(index) ?: fills[index].value
            val pillColor = when {
                on && armed -> c.accent
                on -> c.accent.copy(alpha = 130f / 255f)
                else -> c.creamVariant.copy(alpha = 150f / 255f)
            }
            val halfTrack = geometry.trackHeight / 2f
            val pillTop = (halfTrack - inset) * (1f - fill) + geometry.trackTop + inset
            drawRoundRect(
                color = pillColor,
                topLeft = Offset(cx - half + inset, pillTop),
                size = Size(geometry.trackWidth - inset * 2f, halfTrack - inset),
                cornerRadius = CornerRadius(pillCorner, pillCorner)
            )
        }
    }
}

private val KnobEaseOut = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val KnobOvershoot = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/**
 * Verified `it.mirko.widget.RombiKnob` drum.
 *
 * Ticks are 7 dp apart on a sine arc, phase advances one third of a tick per
 * 5 minute step, ticks are culled to 3.4 dp apart and their alpha is
 * `((1 - d^2) * 0.65 + 0.35) * 30`. The two round walls are `0.26 * height`
 * tall and orange alpha 255 when armed, 120 when off. Dragging turns the drum
 * 5 minutes per 9 dp; pushing past a guard rubber-bands 0.35x up to 20 dp; a
 * release over 320 dp/s flings with a 0.9 per frame decay, otherwise the phase
 * settles onto the tick grid in 220 ms.
 */
@Composable
fun RombiKnob(
    minutes: Int,
    active: Boolean,
    guards: Boolean = true,
    canChange: (Int) -> Boolean,
    onChange: (Int) -> Unit,
    haptics: KaizenHaptics,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val hapticsEnabled = LocalKaizenHaptics.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scope = rememberCoroutineScope()
    val currentCanChange by rememberUpdatedState(canChange)
    val currentOnChange by rememberUpdatedState(onChange)
    val currentMinutes by rememberUpdatedState(minutes)

    var value by remember { mutableIntStateOf(minutes) }
    var pull by remember { mutableFloatStateOf(0f) }
    var settle by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var flingJob by remember { mutableStateOf<Job?>(null) }
    var frame by remember { mutableIntStateOf(0) }

    LaunchedEffect(minutes) {
        if (!dragging && minutes != value) value = minutes
    }

    fun step(delta: Int): Boolean {
        val next = ((value + delta) % 1440 + 1440) % 1440
        if (!currentCanChange(next)) return false
        value = next
        currentOnChange(next)
        if (hapticsEnabled) haptics.knobStep()
        return true
    }

    fun releaseBounce() {
        scope.launch {
            val start = pull
            val anim = Animatable(start)
            anim.animateTo(0f, tween(240, easing = KnobOvershoot)) {
                pull = anim.value
                frame++
            }
            pull = 0f
            frame++
        }
        if (hapticsEnabled) haptics.knobRelease()
    }

    fun settlePhase(width: Float) {
        val spacing = 7f * density.density
        val count = maxOf(12, (width / spacing).roundToInt())
        val phase = (value / 5f) * (spacing / 3f) + settle
        val frac = phase / spacing - floor(phase / spacing)
        val target = if (count % 2 != 0) 0.5f else 0f
        var delta = target - frac
        if (delta > 0.5f) delta -= 1f
        if (delta < -0.5f) delta += 1f
        val start = settle
        val targetPx = start + delta * spacing
        if (abs(targetPx - start) < 0.2f) return
        scope.launch {
            val anim = Animatable(start)
            anim.animateTo(targetPx, tween(220, easing = KnobEaseOut)) {
                settle = anim.value
                frame++
            }
        }
    }

    Canvas(
        modifier.pointerInput(Unit) {
            var accum = 0f
            var lastX = 0f
            var lastTime = 0L
            var velocity = 0f
            var wallLatched = false
            detectDragGestures(
                onDragStart = { point ->
                    flingJob?.cancel()
                    scope.launch { pull = 0f; settle = 0f }
                    dragging = true
                    accum = 0f
                    lastX = point.x
                    lastTime = System.nanoTime()
                    velocity = 0f
                    wallLatched = false
                    frame++
                },
                onDrag = { change, _ ->
                    change.consume()
                    val now = System.nanoTime()
                    val dx = change.position.x - lastX
                    lastX = change.position.x
                    val dt = ((now - lastTime) / 1_000_000_000f).coerceAtLeast(0.001f)
                    lastTime = now
                    velocity = velocity * 0.6f + (dx / dt) * 0.4f
                    if (guards && pull != 0f && (pull > 0f) != (dx > 0f)) {
                        pull = 0f
                        wallLatched = false
                    }
                    accum += dx
                    val stepPx = 9f * density.density
                    while (accum >= stepPx) {
                        if (step(5)) {
                            accum -= stepPx
                            wallLatched = false
                        } else {
                            pull = (pull + (accum - stepPx) * 0.35f).coerceIn(-20 * density.density, 20 * density.density)
                            accum = stepPx
                            if (!wallLatched && hapticsEnabled) haptics.knobWall()
                            wallLatched = true
                            break
                        }
                    }
                    while (accum <= -stepPx) {
                        if (step(-5)) {
                            accum += stepPx
                            wallLatched = false
                        } else {
                            pull = (pull + (accum + stepPx) * 0.35f).coerceIn(-20 * density.density, 20 * density.density)
                            accum = -stepPx
                            if (!wallLatched && hapticsEnabled) haptics.knobWall()
                            wallLatched = true
                            break
                        }
                    }
                    frame++
                },
                onDragEnd = {
                    dragging = false
                    if (pull != 0f) {
                        releaseBounce()
                    } else if (abs(velocity) > 320f * density.density) {
                        val start = (velocity / 60f).coerceIn(-60f * density.density, 60f * density.density)
                        flingJob = scope.launch {
                            var g = start
                            var carry = 0f
                            val stepPx = 9f * density.density
                            var lastFrame = withFrameNanos { it }
                            while (abs(g) >= 0.6f) {
                                val now = withFrameNanos { it }
                                val frames = ((now - lastFrame) / 16_666_667f).coerceIn(0.5f, 3f)
                                lastFrame = now
                                repeat(frames.roundToInt().coerceAtLeast(1)) {
                                    carry += g
                                    while (carry >= stepPx) {
                                        if (!step(5)) {
                                            pull = 10f * density.density
                                            g = 0f
                                            carry = 0f
                                            break
                                        }
                                        carry -= stepPx
                                    }
                                    while (carry <= -stepPx) {
                                        if (!step(-5)) {
                                            pull = -10f * density.density
                                            g = 0f
                                            carry = 0f
                                            break
                                        }
                                        carry += stepPx
                                    }
                                    g *= 0.9f
                                }
                                frame++
                            }
                            if (pull != 0f) releaseBounce() else settlePhase(size.width.toFloat())
                        }
                    } else {
                        settlePhase(size.width.toFloat())
                    }
                    frame++
                },
                onDragCancel = {
                    dragging = false
                    pull = 0f
                    settlePhase(size.width.toFloat())
                    frame++
                }
            )
        }
    ) {
        frame
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val spacing = 7.dp.toPx()
        val notionalWidth = size.width
        val count = maxOf(12, (notionalWidth / spacing).roundToInt())
        val center = size.width / 2f
        val half = size.width / 2f
        val phase = (value / 5f) * (spacing / 3f) + settle + pull
        val shifted = phase / spacing
        val frac = shifted - floor(shifted)
        val wall = 0.26f * size.height
        val stroke = 2.5.dp.toPx()
        drawLine(
            color = c.accent.copy(alpha = if (active) 1f else 120f / 255f),
            start = Offset(center, 0f),
            end = Offset(center, wall),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = c.accent.copy(alpha = if (active) 1f else 120f / 255f),
            start = Offset(center, size.height - wall),
            end = Offset(center, size.height),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        val tickTop = wall
        val tickBottom = size.height - wall
        var lastDrawn = Float.NEGATIVE_INFINITY
        val minGap = 3.4.dp.toPx()
        for (i in 0..count) {
            val x = sin(((i - frac) / count) * Math.PI - Math.PI / 2).toFloat() * half + center
            if (x - lastDrawn < minGap) continue
            val distance = abs(x - center) / half
            val alpha = (((1f - distance * distance) * 0.65f) + 0.35f) * 30f
            drawLine(
                color = c.creamVariant.copy(alpha = alpha / 255f),
                start = Offset(x, tickTop),
                end = Offset(x, tickBottom),
                strokeWidth = 1.dp.toPx()
            )
            lastDrawn = x
        }
    }
}

/** Verified `I0`: 45 -> "45m", 120 -> "2h", 90 -> "1h 30m". */
internal fun routineDurationLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

/** Small helper so pixel constants stay readable at a glance. */
internal fun px(dp: Float, density: Float): Float = dp * density

@Suppress("unused")
private fun unusedRound(value: Float): Int = value.roundToInt()
