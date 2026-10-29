package com.kaizenly.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.TimeUtils
import com.kaizenly.app.data.SessionRepository
import com.kaizenly.app.ui.components.BlockCard
import com.kaizenly.app.ui.components.PixelWordmark
import com.kaizenly.app.ui.components.TileWord
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.theme.LocalKaizenColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min

// Verified celebration colours (`_include_session2.xml` celebMiddle + HomeActivity.u0).
private val CelebCard = Color(0xFF1E1C1A)
private val CelebLabel = Color(0xFF6E6862)
private val CelebAccent = Color(0xFFF55314)
private val CelebFuture = Color(0xFF2A2723)
private val CelebMissed = Color(0xFF3A3733)

// Week tile states, in the order `HomeActivity.u0` decides them.
private const val WEEK_EMPTY = 0
private const val WEEK_ACCENT = 1
private const val WEEK_WHITE = 2
private const val WEEK_STREAK = 3

/**
 * What the celebration needs, computed once from the stored sessions:
 * today's minutes (never below the session that just ended), the streak, and
 * the seven Monday-first tiles.
 */
private data class CelebData(
    val todayMinutes: Int = 0,
    val streak: Int = 0,
    val streakIncreased: Boolean = false,
    val week: List<Int> = List(7) { WEEK_EMPTY },
    val todayIndex: Int = -1,
)

/**
 * Post-session celebration, mirroring `celebMiddle` and `HomeActivity.u0`:
 * DONE / SOS drawn as tiles inside the timer glass, two stat cards, the streak
 * and week row, then a white done pill in place of the slide footer.
 */
@Composable
fun CelebrationScreen(
    prefs: Prefs,
    sessionMinutes: Int,
    onDone: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current
    var data by remember { mutableStateOf(CelebData()) }
    var middleBounds by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(Unit) {
        // The session row is written just before the celebration opens.
        delay(120)
        data = withContext(Dispatchers.IO) { buildCelebData(context, sessionMinutes) }
    }

    val sos = prefs.celebrationSos

    // `glassEmergency` is hidden until 330 ms after the celebration lands, then
    // its tiles pop in (`s1` case 6 -> TileDisplay.c()).
    val wordAppear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(330)
        wordAppear.animateTo(1f, tween(250, easing = LinearEasing))
    }

    // Today's tile flashes on a new streak (440 ms + 1100 ms) or on an SOS
    // (430 ms + 1600 ms); the streak case ends on the white / accent ring.
    val flash = remember { Animatable(0f) }
    var ringed by remember { mutableStateOf(false) }
    LaunchedEffect(data.streakIncreased, sos, data.todayIndex) {
        if (data.todayIndex < 0) return@LaunchedEffect
        when {
            data.streakIncreased -> {
                delay(440)
                flash.snapTo(0f)
                flash.animateTo(1f, tween(1100, easing = LinearEasing))
                ringed = true
            }
            sos -> {
                delay(430)
                flash.snapTo(0f)
                flash.animateTo(1f, tween(1600, easing = LinearEasing))
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val gridHeight = maxWidth * 0.86f

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Spacer(Modifier.height(30.dp))
            PixelWordmark(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(114.dp),
                height = 20.dp,
                color = Color.White,
                accent = Color.White,
                letterGapCells = 0.9f
            )
            Spacer(Modifier.height(31.dp))

            // DONE / SOS live inside the timer glass, exactly like `glassEmergency`.
            BlockCard(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                color = CelebCard,
                radius = 24.dp
            ) {
                TileWord(
                    text = if (sos) "SOS" else "DONE",
                    color = if (sos) c.accentDeep else Color.White,
                    appear = wordAppear.value,
                    modifier = Modifier.fillMaxSize().padding(24.dp)
                )
            }

            Spacer(Modifier.height(25.dp))

            Column(
                Modifier
                    .fillMaxWidth()
                    .height(gridHeight)
                    .padding(horizontal = 12.dp)
                    .onGloballyPositioned { middleBounds = it.boundsInWindow() }
            ) {
                Row(Modifier.weight(5f).fillMaxWidth()) {
                    CelebrationStat(
                        value = sessionMinutes,
                        label = "MIN · SESSION",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    Spacer(Modifier.width(6.dp))
                    CelebrationStat(
                        value = data.todayMinutes,
                        label = "MIN · TODAY",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Spacer(Modifier.height(6.dp))
                WeekCard(
                    data = data,
                    flash = flash.value,
                    ringed = ringed,
                    modifier = Modifier.fillMaxWidth().weight(3f)
                )
            }

            DonePill(onDone = onDone)
            Spacer(Modifier.height(20.dp))
            Box(
                Modifier.fillMaxWidth().height(64.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!sos) {
                    ShareFab(bounds = middleBounds)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ data

private suspend fun buildCelebData(context: android.content.Context, sessionMinutes: Int): CelebData {
    val repo = SessionRepository(context)
    val sessions = repo.allSessions()

    val perDay = HashMap<String, Long>()
    for (session in sessions) {
        perDay[session.day] = (perDay[session.day] ?: 0L) + session.actualSeconds
    }

    val todayKey = TimeUtils.dayKey()
    val dbTodayMinutes = ((perDay[todayKey] ?: 0L) / 60L).toInt()
    val minutesSinceMidnight =
        ((System.currentTimeMillis() - TimeUtils.startOfDay()) / 60_000L).toInt()
    // `HomeActivity.u0`: max(stored today, min(session minutes, minutes since midnight)).
    val todayMinutes = maxOf(dbTodayMinutes, min(sessionMinutes, minutesSinceMidnight))
    perDay[todayKey] = maxOf(perDay[todayKey] ?: 0L, todayMinutes * 60L)

    val firstDay = sessions.minOfOrNull { it.day } ?: todayKey
    fun target(day: String): Long = (if (day == firstDay) 5 else 1) * 60L
    fun done(day: String): Boolean = (perDay[day] ?: 0L) >= target(day)

    val todayDone = done(todayKey)
    val streakIncreased = todayMinutes >= (target(todayKey) / 60L).toInt() &&
        dbTodayMinutes < (target(todayKey) / 60L).toInt()

    // Walk back from today (or yesterday when today is not complete yet).
    val streakDays = HashSet<String>()
    val cursor = Calendar.getInstance()
    if (!todayDone) cursor.add(Calendar.DAY_OF_YEAR, -1)
    while (streakDays.size <= 400) {
        val key = TimeUtils.dayKey(cursor.timeInMillis)
        if (!done(key)) break
        streakDays.add(key)
        cursor.add(Calendar.DAY_OF_YEAR, -1)
    }

    // A week that always starts on Monday, like `calendar2.setFirstDayOfWeek(2)`.
    val start = Calendar.getInstance()
    while (start.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
        start.add(Calendar.DAY_OF_YEAR, -1)
    }
    start.set(Calendar.HOUR_OF_DAY, 12)
    val week = ArrayList<Int>(7)
    var todayIndex = -1
    for (i in 0 until 7) {
        val key = TimeUtils.dayKey(start.timeInMillis)
        val isToday = key == todayKey
        if (isToday) todayIndex = i
        week.add(
            when {
                streakDays.contains(key) -> WEEK_STREAK
                isToday -> WEEK_WHITE
                key > todayKey -> WEEK_EMPTY
                done(key) -> WEEK_ACCENT
                else -> WEEK_EMPTY
            }
        )
        start.add(Calendar.DAY_OF_YEAR, 1)
    }

    return CelebData(
        todayMinutes = todayMinutes,
        streak = streakDays.size,
        streakIncreased = streakIncreased,
        week = week,
        todayIndex = todayIndex
    )
}

// ------------------------------------------------------------------ pieces

/** Auto-sized stat number: 60 sp for one or two digits, smaller when it grows. */
@Composable
private fun CelebrationStat(
    value: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    val text = value.toString()
    val size = when {
        text.length <= 2 -> 60.sp
        text.length == 3 -> 44.sp
        else -> 32.sp
    }
    BlockCard(modifier, color = CelebCard, radius = 24.dp) {
        Column(
            Modifier.fillMaxSize().padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text,
                color = Color.White,
                fontSize = size,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                color = CelebLabel,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.8.sp,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * `celebWeekBox`: streak on the left, seven 20 dp squares with the narrow day
 * letter below. Streak days are white with the accent inset by 30 %, past days
 * that hit the target are accent, today is white and future days stay dark.
 */
@Composable
private fun WeekCard(
    data: CelebData,
    flash: Float,
    ringed: Boolean,
    modifier: Modifier = Modifier,
) {
    BlockCard(modifier, color = CelebCard, radius = 24.dp) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.weight(1f).padding(end = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val streakText = data.streak.toString()
                Text(
                    streakText,
                    color = CelebAccent,
                    fontSize = if (streakText.length <= 2) 60.sp else 40.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    lineHeight = 64.sp
                )
                Text(
                    "DAY STREAK",
                    color = CelebLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.66.sp,
                    maxLines = 1
                )
            }
            val labels = TimeUtils.dayLabels()
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                labels.forEachIndexed { index, label ->
                    val state = data.week.getOrElse(index) { WEEK_EMPTY }
                    val isFlashing = index == data.todayIndex && flash > 0f && !ringed
                    val square = when {
                        isFlashing -> lerp(CelebMissed, CelebAccent, flashCurve(flash, data.streakIncreased))
                        state == WEEK_STREAK -> Color.White
                        state == WEEK_ACCENT -> CelebAccent
                        state == WEEK_WHITE -> Color.White
                        else -> CelebFuture
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .background(square),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state == WEEK_STREAK || (ringed && index == data.todayIndex)) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(6.dp)
                                        .background(CelebAccent)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            label,
                            color = if (index == data.todayIndex) Color.White else CelebLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** The two flicker curves from `HomeActivity.u0` (z8.i0 cases 0 and 1). */
private fun flashCurve(t: Float, streak: Boolean): Float {
    val f = t.coerceIn(0f, 1f)
    return if (streak) {
        val p = (f / 0.62f).coerceAtMost(1f)
        if (f < 0.62f) 0.5f - cos(p * Math.PI * 5.0).toFloat() * 0.5f else 1f
    } else {
        0.5f - cos(f * Math.PI * 6.0).toFloat() * 0.5f
    }
}

/** The footer in its celebration form: the slide track grows into a full white pill. */
@Composable
private fun DonePill(onDone: () -> Unit) {
    val haptics = rememberKaizenHaptics()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        // `ValueAnimator` 0..1, 340 ms, AccelerateDecelerate.
        progress.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
    }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(72.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(lerp(CelebCard, Color.White, progress.value))
            .pointerInput(onDone) {
                detectTapGestures {
                    haptics.tap()
                    onDone()
                }
            }
            .padding(6.dp)
    ) {
        val p = progress.value
        val handleWidth = 76.dp + (maxWidth - 76.dp) * p
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(handleWidth)
                .height(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "Done",
                tint = CelebCard,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

// ------------------------------------------------------------------ share

/**
 * `celebShareFab`: a 56 dp surfaceBright circle with the share glyph nudged
 * 1.5 dp to the left. It fades and lifts in 220 ms after the middle lands, and
 * it is not shown for an SOS.
 */
@Composable
private fun ShareFab(bounds: Rect?) {
    val c = LocalKaizenColors.current
    val view = LocalView.current
    val context = LocalContext.current
    val haptics = rememberKaizenHaptics()
    val scope = rememberCoroutineScope()
    val appear = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        delay(220)
        appear.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
    }

    Box(
        Modifier
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 60.dp.toPx()
            }
            .size(56.dp)
            .clip(CircleShape)
            .background(c.surfaceBright)
            .pointerInput(bounds) {
                detectTapGestures {
                    haptics.tap()
                    val area = bounds ?: return@detectTapGestures
                    scope.launch {
                        val file = shareCelebration(context, view, area) ?: return@launch
                        launchShareSheet(context, file)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Share,
            contentDescription = "Share",
            tint = c.cream,
            modifier = Modifier.size(24.dp).offset(x = (-1.5).dp)
        )
    }
}

/** Pixels of the window, cropped to [area] (the celebration middle), as a PNG. */
private suspend fun shareCelebration(
    context: Context,
    view: View,
    area: Rect,
): File? = withContext(Dispatchers.IO) {
    try {
        val window = (view.context.findActivity() ?: context.findActivity())?.window
            ?: return@withContext null
        val left = area.left.toInt().coerceAtLeast(0)
        val top = area.top.toInt().coerceAtLeast(0)
        val width = area.width.toInt().coerceAtLeast(1)
        val height = area.height.toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val result = CompletableDeferred<Int>()
        val handler = Handler(Looper.getMainLooper())
        PixelCopy.request(
            window,
            android.graphics.Rect(left, top, left + width, top + height),
            bitmap,
            { copyResult -> result.complete(copyResult) },
            handler
        )
        if (result.await() != PixelCopy.SUCCESS) return@withContext null
        val dir = File(context.cacheDir, "celebration").apply { mkdirs() }
        val file = File(dir, "kaizenly-${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        file
    } catch (_: Throwable) {
        null
    }
}

private fun launchShareSheet(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share"))
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
