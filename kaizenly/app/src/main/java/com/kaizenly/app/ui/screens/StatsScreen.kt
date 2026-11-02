package com.kaizenly.app.ui.screens

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.data.SessionRepository
import com.kaizenly.app.data.db.SessionEntity
import com.kaizenly.app.ui.components.BlockCard
import com.kaizenly.app.ui.components.KaizenHaptics
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Statistics tab, mirroring `_include_stats.xml` and the verified loader in
 * `HomeActivity.E1()`:
 *
 *  - a bright card holding a tile graph (one column every two cells, a dotted
 *    baseline, future periods dimmed to 22%, the selected column in accent),
 *  - a "TUESDAY 27 · 0 MIN" readout,
 *  - an 80 dp period stepper that can only walk into the past,
 *  - the Day / Month / Year segmented column and the rotary wheel.
 *
 * Defaults match the shipped app: month view (F0 = 1), selected column today,
 * arrow back only when older records exist.
 */
@Composable
fun StatsScreen(
    prefs: Prefs,
    revision: Int,
    haptics: KaizenHaptics,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current
    val hapticsEnabled = LocalKaizenHaptics.current
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val configuration = LocalConfiguration.current
    val squareHeight = (0.86f * configuration.screenWidthDp - 80f).coerceAtLeast(190f).dp

    var mode by remember { mutableIntStateOf(1) }
    var offset by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(defaultSelected(mode, offset)) }
    var sessions by remember { mutableStateOf<List<SessionEntity>>(emptyList()) }

    LaunchedEffect(revision) {
        sessions = withContext(Dispatchers.IO) {
            SessionRepository(context).allSessions()
        }
    }

    val data = remember(sessions, mode, offset) { buildStats(sessions, mode, offset) }

    LaunchedEffect(mode, offset) {
        selected = defaultSelected(mode, offset).coerceIn(0, (data.values.size - 1).coerceAtLeast(0))
    }

    val safeSelected = selected.coerceIn(0, (data.values.size - 1).coerceAtLeast(0))

    Column(modifier.fillMaxSize()) {
        Spacer(Modifier.height(16.dp))

        BlockCard(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(174.7.dp),
            color = c.surfaceBright,
            radius = 24.dp
        ) {
            StatsGraph(
                values = data.values,
                selected = safeSelected,
                futureFrom = data.futureFrom,
                modifier = Modifier.fillMaxSize().padding(24.dp)
            )
        }

        Spacer(Modifier.height(12.dp))

        // statsPeriodOut: 13 sp bold readout, 12 dp below the card, 60 dp band
        Box(Modifier.fillMaxWidth().height(60.dp)) {
            Text(
                data.detailPrefix(safeSelected) +
                    "  ·  " +
                    "${data.values.getOrNull(safeSelected)?.roundToInt() ?: 0} MIN",
                color = c.cream,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.18.em,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .fillMaxWidth()
            )
        }

        PeriodStepper(
            label = data.stepLabel.uppercase(Locale.getDefault()),
            prevEnabled = data.prevEnabled,
            nextEnabled = offset < 0,
            onPrev = {
                if (hapticsEnabled) haptics.tap()
                offset -= 1
            },
            onNext = {
                if (hapticsEnabled) haptics.tap()
                if (offset < 0) offset += 1
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(80.dp)
        )

        Spacer(Modifier.height(24.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .height(squareHeight)
                .padding(horizontal = 12.dp)
        ) {
            Column(Modifier.width(96.dp).fillMaxHeight()) {
                val labels = listOf("Day", "Month", "Year")
                for (index in 0 until 3) {
                    if (index > 0) Spacer(Modifier.height(6.dp))
                    val shape = when (index) {
                        0 -> RoundedCornerShape(
                            topStart = 24.dp,
                            topEnd = 12.dp,
                            bottomStart = 12.dp,
                            bottomEnd = 12.dp
                        )
                        1 -> RoundedCornerShape(12.dp)
                        else -> RoundedCornerShape(
                            topStart = 12.dp,
                            topEnd = 12.dp,
                            bottomStart = 24.dp,
                            bottomEnd = 12.dp
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(shape)
                            .background(if (mode == index) c.cream else c.surfaceVariant)
                            .clickable {
                                if (hapticsEnabled) haptics.tap()
                                if (mode != index) {
                                    mode = index
                                    offset = 0
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            labels[index],
                            color = if (mode == index) c.background else c.cream,
                            fontSize = 16.sp
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(
                        RoundedCornerShape(
                            topStart = 12.dp,
                            topEnd = 24.dp,
                            bottomStart = 12.dp,
                            bottomEnd = 24.dp
                        )
                    )
                    .background(c.surfaceVariant)
            ) {
                RotaryWheel(
                    count = data.values.size,
                    selected = safeSelected,
                    maxIndex = data.futureFrom - 1,
                    haptics = haptics,
                    onSelect = { index ->
                        if (index != selected) {
                            if (currentHapticsEnabled) haptics.rotaryStep()
                            selected = index
                        }
                    },
                    modifier = Modifier.fillMaxSize().padding(7.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------- graph

@Composable
private fun StatsGraph(
    values: FloatArray,
    selected: Int,
    futureFrom: Int,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val peak = values.maxOrNull()?.coerceAtLeast(0f) ?: 0f

    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        // HomeActivity.E1(): one column every two cells,
        // rows = clamp((height / (width / columns)).toInt(), 6, 30).
        val columns = max(1, values.size * 2 - 1)
        val cellWidth = size.width / columns
        val rows = (size.height / cellWidth).toInt().coerceIn(6, 30)
        val tile = floor(min(cellWidth, size.height / rows)).coerceAtLeast(1f)
        val gridWidth = tile * columns
        val left = (size.width - gridWidth) / 2f
        val top = size.height - tile * rows

        fun tileRect(column: Int, row: Int, color: Color) {
            drawRect(
                color = color,
                topLeft = Offset(left + column * 2 * tile, top + row * tile),
                // blockit gives every tile view one extra pixel so columns read solid
                size = Size(tile + 1f, tile + 1f)
            )
        }

        for (index in values.indices) {
            val future = index >= futureFrom
            val blocks = when {
                future -> 0
                values[index] <= 0f -> 1
                else -> ((values[index] / peak) * (rows - 2)).roundToInt() + 2
            }.coerceIn(0, rows)
            val color = if (index == selected) c.accent else c.cream
            if (blocks == 0) {
                // empty / future period: just the dim baseline square
                tileRect(index, rows - 1, color.copy(alpha = 0.22f))
            } else {
                for (level in 0 until blocks) {
                    tileRect(index, rows - 1 - level, color)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------- stepper

@Composable
private fun PeriodStepper(
    label: String,
    prevEnabled: Boolean,
    nextEnabled: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier
            .clip(shape)
            .border(1.dp, c.outline.copy(alpha = 0.55f), shape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(80.dp)
                .fillMaxHeight()
                .clickable(enabled = prevEnabled) { onPrev() },
            contentAlignment = Alignment.Center
        ) {
            Chevron(left = true, enabled = prevEnabled)
        }
        Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 0.dp).background(c.outline.copy(alpha = 0.5f)))
        Text(
            label,
            color = c.cream,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.1.em,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
        )
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.outline.copy(alpha = 0.5f)))
        Box(
            Modifier
                .width(80.dp)
                .fillMaxHeight()
                .clickable(enabled = nextEnabled) { onNext() },
            contentAlignment = Alignment.Center
        ) {
            Chevron(left = false, enabled = nextEnabled)
        }
    }
}

@Composable
private fun Chevron(left: Boolean, enabled: Boolean) {
    val c = LocalKaizenColors.current
    Canvas(Modifier.size(24.dp)) {
        val color = c.creamVariant.copy(alpha = if (enabled) 1f else 0.28f)
        val w = 8.dp.toPx()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val startX = if (left) cx + w / 2f else cx - w / 2f
        val endX = if (left) cx - w / 2f else cx + w / 2f
        drawLine(color, Offset(startX, cy - w), Offset(endX, cy), 2.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(endX, cy), Offset(startX, cy + w), 2.dp.toPx(), StrokeCap.Round)
    }
}

// ---------------------------------------------------------------------- rotary

@Composable
private fun RotaryWheel(
    count: Int,
    selected: Int,
    maxIndex: Int,
    haptics: KaizenHaptics,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val safeCount = max(1, count)
    var fraction by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(selected, safeCount, isDragging) {
        if (isDragging) return@LaunchedEffect
        val target = if (safeCount <= 1) 0f else selected.toFloat() / (safeCount - 1)
        androidx.compose.animation.core.animate(
            initialValue = fraction,
            targetValue = target,
            animationSpec = tween(280, easing = RotarySettleEasing)
        ) { value, _ -> fraction = value }
    }

    Canvas(
        modifier.pointerInput(safeCount, maxIndex) {
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val touchRadius = min(size.width, size.height) / 2f - 4.dp.toPx()
            val maxSelectable = min(maxIndex, safeCount - 1)

            fun inside(x: Float, y: Float): Boolean =
                hypot((x - centerX).toDouble(), (y - centerY).toDouble()) <= touchRadius

            fun angle(x: Float, y: Float): Float =
                Math.toDegrees(atan2((y - centerY).toDouble(), (x - centerX).toDouble())).toFloat()

            fun pick(x: Float, y: Float): Int {
                var degrees = angle(x, y) - 150f
                while (degrees < 0f) degrees += 360f
                while (degrees >= 360f) degrees -= 360f
                if (degrees > 240f) {
                    degrees = if (degrees - 240f < 360f - degrees) 240f else 0f
                }
                return min(maxSelectable, (degrees / 240f * (safeCount - 1)).roundToInt())
            }

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (!inside(down.position.x, down.position.y)) return@awaitEachGesture
                down.consume()

                var dragging = false
                var lastAngle = angle(down.position.x, down.position.y)
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            ?: break
                        if (!change.pressed) {
                            if (!dragging) onSelect(pick(change.position.x, change.position.y))
                            break
                        }

                        if (!dragging) {
                            val distance = hypot(
                                (change.position.x - down.position.x).toDouble(),
                                (change.position.y - down.position.y).toDouble()
                            )
                            if (distance > viewConfiguration.touchSlop) {
                                dragging = true
                                isDragging = true
                                lastAngle = angle(change.position.x, change.position.y)
                                change.consume()
                            }
                        } else {
                            val currentAngle = angle(change.position.x, change.position.y)
                            var delta = currentAngle - lastAngle
                            while (delta > 180f) delta -= 360f
                            while (delta < -180f) delta += 360f
                            lastAngle = currentAngle
                            val step = (delta / 240f) * (safeCount - 1) * ROTARY_DRAG_SENSITIVITY
                            val next = (fraction + step).coerceIn(0f, 1f)
                            fraction = next
                            val index = (next * (safeCount - 1)).roundToInt()
                                .coerceIn(0, maxSelectable)
                            onSelect(index)
                            change.consume()
                        }
                    }
                } finally {
                    if (dragging) isDragging = false
                }
            }
        }
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) / 2f - 10.dp.toPx()
        if (radius <= 0f) return@Canvas
        val inner = radius * 0.82f

        // ticks around 240 degrees, from 150 to 390
        for (i in 0 until safeCount) {
            val angle = Math.toRadians((150f + (i.toFloat() / (safeCount - 1).coerceAtLeast(1)) * 240f).toDouble())
            val dim = if (i > maxIndex) 12 else 55
            drawLine(
                color = c.creamVariant.copy(alpha = dim / 255f),
                start = Offset(
                    center.x + cos(angle).toFloat() * radius * 0.93f,
                    center.y + sin(angle).toFloat() * radius * 0.93f
                ),
                end = Offset(
                    center.x + cos(angle).toFloat() * radius,
                    center.y + sin(angle).toFloat() * radius
                ),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        drawCircle(color = c.background, radius = inner, center = center)
        drawCircle(
            color = c.cream.copy(alpha = 28f / 255f),
            radius = inner,
            center = center,
            style = Stroke(1.4.dp.toPx())
        )

        val markerAngle = Math.toRadians((150f + fraction * 240f).toDouble())
        drawCircle(
            color = c.accent,
            radius = inner * 0.09f,
            center = Offset(
                center.x + cos(markerAngle).toFloat() * inner * 0.66f,
                center.y + sin(markerAngle).toFloat() * inner * 0.66f
            )
        )
    }
}

// Equivalent to Blockit's DecelerateInterpolator(1.6f) used when the rotary settles.
private val RotarySettleEasing = Easing { fraction ->
    1f - (1f - fraction).pow(3.2f)
}

private const val ROTARY_DRAG_SENSITIVITY = 0.25f

// ---------------------------------------------------------------------- data

private data class StatsData(
    val values: FloatArray,
    val stepLabel: String,
    val futureFrom: Int,
    val prevEnabled: Boolean,
    val mode: Int,
    val offset: Int,
) {
    fun detailPrefix(index: Int): String {
        val calendar = Calendar.getInstance()
        return when (mode) {
            0 -> String.format(Locale.US, "%02d:00", index)
            1 -> {
                calendar.add(Calendar.MONTH, offset)
                calendar.set(Calendar.DAY_OF_MONTH, index + 1)
                SimpleDateFormat("EEEE d", Locale.getDefault())
                    .format(calendar.time)
                    .uppercase(Locale.getDefault())
            }
            else -> {
                calendar.set(Calendar.MONTH, index)
                SimpleDateFormat("MMM", Locale.getDefault())
                    .format(calendar.time)
                    .uppercase(Locale.getDefault())
            }
        }
    }
}

private fun defaultSelected(mode: Int, offset: Int): Int {
    val now = Calendar.getInstance()
    return when (mode) {
        0 -> if (offset == 0) now.get(Calendar.HOUR_OF_DAY) else 23
        1 -> if (offset == 0) now.get(Calendar.DAY_OF_MONTH) - 1 else {
            val cal = Calendar.getInstance()
            cal.add(Calendar.MONTH, offset)
            cal.getActualMaximum(Calendar.DAY_OF_MONTH) - 1
        }
        else -> if (offset == 0) now.get(Calendar.MONTH) else 11
    }
}

private fun buildStats(sessions: List<SessionEntity>, mode: Int, offset: Int): StatsData {
    val now = Calendar.getInstance()
    return when (mode) {
        0 -> {
            val target = (now.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = target.timeInMillis
            val end = start + 24L * 60 * 60 * 1000
            val values = FloatArray(24)
            for (session in sessions) {
                val from = max(session.startedAt, start)
                val to = min(session.endedAt, end)
                if (to <= from) continue
                var cursor = from
                while (cursor < to) {
                    val hourCal = Calendar.getInstance().apply { timeInMillis = cursor }
                    val hour = hourCal.get(Calendar.HOUR_OF_DAY)
                    val nextHour = (hourCal.clone() as Calendar).apply {
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                        add(Calendar.HOUR_OF_DAY, 1)
                    }.timeInMillis
                    val sliceEnd = min(to, nextHour)
                    values[hour] += (sliceEnd - cursor) / 60000f
                    cursor = sliceEnd
                }
            }
            val prevEnabled = (now.clone() as Calendar)
                .apply { add(Calendar.MONTH, offset - 1) }
                .get(Calendar.YEAR) >= 2023
            val label = when (offset) {
                0 -> "Today"
                -1 -> "Yesterday"
                else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(start))
            }
            StatsData(
                values = values,
                stepLabel = label,
                futureFrom = if (offset == 0) now.get(Calendar.HOUR_OF_DAY) + 1 else 24,
                prevEnabled = prevEnabled,
                mode = mode,
                offset = offset
            )
        }

        1 -> {
            val target = (now.clone() as Calendar).apply {
                add(Calendar.MONTH, offset)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val days = target.getActualMaximum(Calendar.DAY_OF_MONTH)
            val prefix = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(target.timeInMillis))
            val values = FloatArray(days)
            for (session in sessions) {
                if (!session.day.startsWith(prefix)) continue
                val day = session.day.substring(8).toIntOrNull() ?: continue
                if (day in 1..days) values[day - 1] += session.actualSeconds / 60f
            }
            val futureFrom = if (offset == 0) now.get(Calendar.DAY_OF_MONTH) else days
            StatsData(
                values = values,
                stepLabel = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(target.timeInMillis)),
                futureFrom = futureFrom,
                prevEnabled = (now.clone() as Calendar)
                    .apply { add(Calendar.MONTH, offset - 1) }
                    .get(Calendar.YEAR) >= 2023,
                mode = mode,
                offset = offset
            )
        }

        else -> {
            val year = now.get(Calendar.YEAR) + offset
            val values = FloatArray(12)
            for (session in sessions) {
                if (!session.day.startsWith(year.toString())) continue
                val month = session.day.substring(5, 7).toIntOrNull() ?: continue
                if (month in 1..12) values[month - 1] += session.actualSeconds / 60f
            }
            StatsData(
                values = values,
                stepLabel = year.toString(),
                futureFrom = if (offset == 0) now.get(Calendar.MONTH) + 1 else 12,
                prevEnabled = year - 1 >= 2023,
                mode = mode,
                offset = offset
            )
        }
    }
}
