package com.kaizenly.app.ui.screens

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.engine.RoutineScheduler
import com.kaizenly.app.ui.components.KaizenHaptics
import com.kaizenly.app.ui.components.SledSwitch
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val RoutineEaseA = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val RoutineEaseB = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val RoutineEaseC = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

private class RoutineOverlap(val other: Int, val from: Int, val to: Int)

/**
 * Routines page, rebuilt from `_include_control.xml` and the verified live
 * bounds at 1080x2400 (density 3):
 *
 *   glass frame      608 px  (card 335..859)
 *   gap               36 px
 *   tab row          384 px  (top 931, tabs 246 px, sled 216 px)
 *   gap               18 px
 *   week card        743 px  (1333..2076)
 *
 * The page adds 22 dp of bottom padding inside the pager so the week card
 * ends at 2076, exactly like the reference.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutinesScreen(
    prefs: Prefs,
    revision: Int,
    onRevision: () -> Unit,
    onOpenPremium: () -> Unit,
    onOpenBags: () -> Unit,
    haptics: KaizenHaptics,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val windowMetrics = context.resources.displayMetrics
    val realMetrics = remember {
        DisplayMetrics().also { dm ->
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                .defaultDisplay.getRealMetrics(dm)
        }
    }
    val hapticsEnabled = LocalKaizenHaptics.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    revision // prefs is not observable; the shell bumps this when anything changes

    val selected = prefs.lastRoutineTab
    val unlocked = prefs.premium
    val enabled = prefs.routineEnabled(selected)
    val hour = prefs.routineHour(selected)
    val minute = prefs.routineMinute(selected)
    val duration = prefs.routineMinutes(selected)
    val days = prefs.routineDays(selected)
    val startTotal = hour * 60 + minute
    val endTotal = (startTotal + duration) % (24 * 60)

    var chipText by remember { mutableStateOf<String?>(null) }
    var overlap by remember { mutableStateOf<RoutineOverlap?>(null) }
    var sheetVisible by remember { mutableStateOf(false) }
    var pendingEnable by remember { mutableStateOf(false) }
    var rescheduleJob by remember { mutableStateOf<Job?>(null) }
    var renameIndex by remember { mutableStateOf<Int?>(null) }

    fun toDp(px: Float): Dp = (px / density.density).dp

    fun canScheduleExact(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        return manager?.canScheduleExactAlarms() ?: false
    }

    fun chip(text: String) {
        chipText = text
    }

    fun enableNow() {
        prefs.setRoutineEnabled(selected, true)
        RoutineScheduler.rescheduleAll(context)
        onRevision()
        chip(
            "Routine on · " + routineDurationLabel(duration) +
                " from " + startTotal / 60 + ":" + (startTotal % 60).toString().padStart(2, '0')
        )
    }

    fun disableNow() {
        rescheduleJob?.cancel()
        prefs.setRoutineEnabled(selected, false)
        RoutineScheduler.rescheduleAll(context)
        onRevision()
    }

    fun overlapFor(index: Int): RoutineOverlap? {
        val startA = prefs.routineHour(index) * 60 + prefs.routineMinute(index)
        val endA = (startA + prefs.routineMinutes(index)) % 1440
        val daysA = prefs.routineDays(index)
        for (other in 0 until 3) {
            if (other == index) continue
            if (!prefs.routineEnabled(other)) continue
            if (prefs.routineDays(other).intersect(daysA).isEmpty()) continue
            val startB = prefs.routineHour(other) * 60 + prefs.routineMinute(other)
            val durationB = prefs.routineMinutes(other)
            val endB = (startB + durationB) % 1440
            if (!windowsOverlap(startA, endA, duration, startB, endB, durationB)) continue
            val from = min(startA, startB)
            val span = min(720, max(absoluteEnd(startA, duration), absoluteEnd(startB, durationB)) - from)
            val to = (from + span) % 1440
            return RoutineOverlap(other, from, to)
        }
        return null
    }

    fun armRoutine() {
        if (!unlocked) {
            onOpenPremium()
            return
        }
        if (prefs.parachutes < 1) {
            Toast.makeText(context, "The routine requires at least one parachute", Toast.LENGTH_SHORT).show()
            return
        }
        val clash = overlapFor(selected)
        if (clash != null) {
            overlap = clash
            return
        }
        if (!canScheduleExact()) {
            sheetVisible = true
            return
        }
        enableNow()
    }

    fun requestExactPermission() {
        pendingEnable = true
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            .setData(Uri.parse("package:${context.packageName}"))
        try {
            context.startActivity(intent)
            sheetVisible = false
        } catch (_: Throwable) {
            pendingEnable = false
            sheetVisible = false
            chip("Without \"Alarms & reminders\" the routine stays off")
        }
    }

    DisposableEffect(lifecycleOwner, pendingEnable, selected) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingEnable) {
                if (canScheduleExact()) {
                    pendingEnable = false
                    enableNow()
                } else {
                    pendingEnable = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(chipText) {
        if (chipText != null) {
            delay(2600)
            chipText = null
        }
    }

    fun publishChange() {
        onRevision()
        rescheduleJob?.cancel()
        rescheduleJob = scope.launch {
            delay(500)
            if (prefs.routineEnabled(selected)) RoutineScheduler.rescheduleAll(context)
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .padding(bottom = 12.dp)
    ) {
        val availH = constraints.maxHeight.toFloat()
        val displayH = realMetrics.heightPixels.toFloat()
        val displayW = realMetrics.widthPixels.toFloat()
        val iZ = max(
            min(
                (0.255f * displayH).roundToInt().toFloat(),
                availH - max(
                    (0.46f * displayH).roundToInt().toFloat(),
                    (72f * density.density) + (0.86f * min(displayW, displayH)).roundToInt().toFloat() + (12f * density.density)
                )
            ),
            (0.2f * displayH).roundToInt().toFloat()
        ).coerceAtLeast(1f)

        val digitsH = (iZ * 0.26f).roundToInt().toFloat()
        val timelineH = (iZ * 0.075f).roundToInt().toFloat()
        val maxTile = (iZ * 0.045f).roundToInt().toFloat()
        val faderH = (iZ * 0.393f).roundToInt().toFloat()

        Column(Modifier.fillMaxSize()) {
            // ------------------------------------------------------------ glass
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(toDp(iZ))
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = 16.dp, bottom = 12.dp, start = 12.dp, end = 12.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(c.surfaceBright)
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(toDp(digitsH)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TileDigits(
                                text = "%02d:%02d".format(startTotal / 60, startTotal % 60),
                                color = if (enabled) c.accent else c.cream,
                                maxTilePx = maxTile,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .alpha(if (enabled) 1f else 0.45f)
                            )
                            Spacer(Modifier.width(48.dp))
                            TileDigits(
                                text = "%02d:%02d".format(endTotal / 60, endTotal % 60),
                                color = if (enabled) c.accent else c.cream,
                                maxTilePx = maxTile,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .alpha(if (enabled) 1f else 0.45f)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        ControlTimeline(
                            startMinute = startTotal,
                            endMinute = endTotal,
                            active = enabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(toDp(timelineH))
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // ------------------------------------------------------------ tabs
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(128.dp)
                    .padding(horizontal = 12.dp)
            ) {
                for (index in 0 until 3) {
                    RoutineTab(
                        index = index,
                        selected = index == selected,
                        enabled = prefs.routineEnabled(index),
                        hour = prefs.routineHour(index),
                        minute = prefs.routineMinute(index),
                        name = prefs.routineName(index),
                        onLongClick = {
                            if (hapticsEnabled) haptics.press()
                            renameIndex = index
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        if (hapticsEnabled) haptics.tap()
                        prefs.lastRoutineTab = index
                        onRevision()
                    }
                    if (index < 2) Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.width(6.dp))
                SledSwitch(
                    checked = enabled,
                    onCheckedChange = { next ->
                        if (!next) {
                            disableNow()
                            true
                        } else if (!unlocked) {
                            onOpenPremium()
                            false
                        } else if (prefs.parachutes < 1) {
                            Toast.makeText(
                                context,
                                "The routine requires at least one parachute",
                                Toast.LENGTH_SHORT
                            ).show()
                            false
                        } else {
                            val clash = overlapFor(selected)
                            if (clash != null) {
                                overlap = clash
                                false
                            } else if (!canScheduleExact()) {
                                sheetVisible = true
                                false
                            } else {
                                enableNow()
                                true
                            }
                        }
                    },
                    locked = !unlocked,
                    width = 72.dp,
                    height = 128.dp,
                    background = c.surfaceVariant,
                    haptics = haptics
                )
            }

            Spacer(Modifier.height(6.dp))

            // ------------------------------------------------------------ week card
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(
                        RoundedCornerShape(
                            topStart = 0.dp,
                            topEnd = 0.dp,
                            bottomStart = 16.dp,
                            bottomEnd = 16.dp
                        )
                    )
                    .background(c.surfaceVariant)
                    .padding(12.dp)
            ) {
                RoutineDayFaders(
                    days = days,
                    armed = enabled,
                    onDaysChanged = { next ->
                        prefs.setRoutineDays(selected, next)
                        if (next.isEmpty()) {
                            prefs.setRoutineEnabled(selected, false)
                            RoutineScheduler.rescheduleAll(context)
                            onRevision()
                        } else {
                            publishChange()
                        }
                    },
                    haptics = haptics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .height(toDp(faderH))
                )

                Spacer(Modifier.weight(1f))

                FactsRow(
                    enabled = enabled,
                    hour = hour,
                    minute = minute,
                    duration = duration,
                    days = days
                )

                Spacer(Modifier.height(12.dp))

                Row(Modifier.fillMaxWidth()) {
                    KnobCard(
                        minutes = startTotal,
                        active = enabled,
                        label = "START",
                        canChange = { value ->
                            val newDuration = ((endTotal - value) % 1440 + 1440) % 1440
                            newDuration in 5..720
                        },
                        onChange = { value ->
                            prefs.setRoutineTime(selected, value / 60, value % 60)
                            publishChange()
                        },
                        haptics = haptics,
                        heightPx = ((windowMetrics.heightPixels * 0.094f)
                            .coerceIn(56 * density.density, 104 * density.density)).roundToInt(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    KnobCard(
                        minutes = endTotal,
                        active = enabled,
                        label = "END",
                        canChange = { value ->
                            val newDuration = ((value - startTotal) % 1440 + 1440) % 1440
                            newDuration in 5..720
                        },
                        onChange = { value ->
                            val newDuration = ((value - startTotal) % 1440 + 1440) % 1440
                            prefs.setRoutineMinutes(selected, newDuration)
                            publishChange()
                        },
                        haptics = haptics,
                        heightPx = ((windowMetrics.heightPixels * 0.094f)
                            .coerceIn(56 * density.density, 104 * density.density)).roundToInt(),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(Modifier.fillMaxWidth()) {
                    Text(
                        "START",
                        color = c.creamVariant,
                        fontSize = 10.sp,
                        letterSpacing = 0.14.em,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    )
                    Text(
                        "END",
                        color = c.creamVariant,
                        fontSize = 10.sp,
                        letterSpacing = 0.14.em,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 6.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = chipText != null,
            enter = fadeIn(tween(240, easing = RoutineEaseB)) +
                slideInVertically(tween(240, easing = RoutineEaseB)) { it / 2 },
            exit = fadeOut(tween(220, easing = RoutineEaseC)) +
                slideOutVertically(tween(220, easing = RoutineEaseC)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        ) {
            Surface(
                color = c.cream,
                shape = RoundedCornerShape(19.dp),
                shadowElevation = 6.dp
            ) {
                Text(
                    chipText.orEmpty(),
                    color = c.background,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    // ---------------------------------------------------------------- dialogs
    renameIndex?.let { index ->
        RenameRoutineDialog(
            title = "Name this routine",
            hint = "Routine ${index + 1}",
            initial = prefs.routineName(index),
            haptics = haptics,
            hapticsEnabled = hapticsEnabled,
            onDismiss = { renameIndex = null },
            onConfirm = { value ->
                prefs.setRoutineName(index, value.trim().take(10))
                renameIndex = null
                onRevision()
            }
        )
    }

    overlap?.let { clash ->
        AlertDialog(
            onDismissRequest = { overlap = null },
            containerColor = c.sheet,
            titleContentColor = c.cream,
            textContentColor = c.creamVariant,
            title = { Text("These routines overlap") },
            text = {
                Text(
                    "Routine ${selected + 1} and routine ${clash.other + 1} overlap: " +
                        "you'll be locked from ${clock(clash.from)} to ${clock(clash.to)}."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    overlap = null
                    if (canScheduleExact()) {
                        enableNow()
                    } else {
                        sheetVisible = true
                    }
                }) {
                    Text("Turn on anyway", color = c.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { overlap = null }) {
                    Text("Not now", color = c.creamVariant)
                }
            }
        )
    }

    if (sheetVisible) {
        ModalBottomSheet(
            onDismissRequest = { sheetVisible = false },
            containerColor = c.sheet,
            contentColor = c.cream,
            dragHandle = { BottomSheetDefaults.DragHandle(color = c.outline) }
        ) {
            val spin = rememberInfiniteTransition(label = "alarm")
            val angle by spin.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
                label = "alarmAngle"
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Outlined.Alarm,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier
                        .size(56.dp)
                        .rotate(angle)
                )
                Spacer(Modifier.height(16.dp))
                Text("Automatic routine", color = c.cream, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text(
                    "The block will start on its own on the days you pick, at the time you set. " +
                        "To fire it precisely on time it needs the \"Alarms & reminders\" permission. " +
                        "We'll ask you to enable it on the next screen.",
                    color = c.creamVariant,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.cream)
                        .clickable { requestExactPermission() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Activate",
                        color = c.background,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                TextButton(onClick = { sheetVisible = false }) {
                    Text("Not now", color = c.creamVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoutineTab(
    index: Int,
    selected: Boolean,
    enabled: Boolean,
    hour: Int,
    minute: Int,
    name: String,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val t by animateFloatAsState(
        targetValue = if (selected) 0f else 1f,
        animationSpec = tween(280, easing = RoutineEaseA),
        label = "tabProgress"
    )
    val background by animateColorAsState(
        targetValue = c.surfaceVariant.copy(alpha = if (selected) 1f else 120f / 255f),
        animationSpec = tween(280, easing = RoutineEaseA),
        label = "tabBackground"
    )
    val lift by animateDpAsState(
        targetValue = if (selected) 0.dp else 12.dp,
        animationSpec = tween(280, easing = RoutineEaseA),
        label = "tabLift"
    )
    val corner = (10f * t).dp
    val shape = RoundedCornerShape(
        topStart = corner,
        topEnd = corner,
        bottomStart = 10.dp,
        bottomEnd = 10.dp
    )

    Column(
        modifier
            .offset(y = lift)
            .clip(shape)
            .background(background)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(top = 12.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            (if (name.isBlank()) "Routine ${index + 1}" else name).uppercase(Locale.getDefault()),
            color = c.creamVariant.copy(alpha = if (selected) 1f else 0.7f),
            fontSize = 10.sp,
            letterSpacing = 0.1.em,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "%02d:%02d".format(hour, minute),
                color = c.cream.copy(
                    alpha = when {
                        selected -> 1f
                        !enabled -> 0.45f
                        else -> 0.7f
                    }
                ),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
        RoutinePowerLine(
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        )
    }
}

@Composable
private fun RoutinePowerLine(enabled: Boolean, modifier: Modifier = Modifier) {
    val c = LocalKaizenColors.current
    Canvas(modifier) {
        val half = size.width * 0.24f
        drawLine(
            color = if (enabled) c.accent else c.creamVariant.copy(alpha = 45f / 255f),
            start = Offset(size.width / 2f - half, size.height / 2f),
            end = Offset(size.width / 2f + half, size.height / 2f),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun RenameRoutineDialog(
    title: String,
    hint: String,
    initial: String,
    haptics: KaizenHaptics,
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val c = LocalKaizenColors.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val shake = remember { Animatable(0f) }
    var value by remember { mutableStateOf(initial) }
    val maxLength = 10

    LaunchedEffect(Unit) {
        var node: View? = view
        while (node != null) {
            if (node is DialogWindowProvider) {
                node.window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                node.window.setDimAmount(0.4f)
                node.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
                break
            }
            node = node.parent as? View
        }
        delay(60)
        focusRequester.requestFocus()
        keyboard?.show()
    }

    fun dismiss() {
        keyboard?.hide()
        onDismiss()
    }

    fun confirm() {
        keyboard?.hide()
        onConfirm(value)
    }

    fun rejectOverflow() {
        if (hapticsEnabled) haptics.press()
        scope.launch {
            shake.snapTo(0f)
            val px = with(density) { 6.dp.toPx() }
            shake.animateTo(
                targetValue = 0.0001f,
                animationSpec = keyframes {
                    durationMillis = 240
                    px at 24
                    (-0.7f * px) at 72
                    (0.4f * px) at 132
                    0f at 239
                }
            )
            shake.snapTo(0f)
        }
    }

    Dialog(
        onDismissRequest = { dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.surfaceVariant)
                    .padding(24.dp)
            ) {
                Text(
                    title,
                    color = c.cream,
                    fontSize = 22.sp,
                    lineHeight = 28.sp
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(shake.value.roundToInt(), 0) }
                        .padding(top = 24.dp, bottom = 12.dp)
                ) {
                    if (value.isEmpty()) {
                        Text(
                            hint,
                            color = c.creamVariant,
                            fontSize = 22.sp,
                            lineHeight = 28.sp
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = { next ->
                            if (next.length <= maxLength) value = next else rejectOverflow()
                        },
                        textStyle = TextStyle(
                            color = c.cream,
                            fontSize = 22.sp,
                            lineHeight = 28.sp
                        ),
                        singleLine = true,
                        cursorBrush = SolidColor(Color.Transparent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }
                Row(Modifier.fillMaxWidth()) {
                    repeat(maxLength) { segment ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(7.dp)
                                .background(
                                    if (segment < value.length) c.accent
                                    else c.creamVariant.copy(alpha = 46f / 255f)
                                )
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { dismiss() }
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Cancel",
                            color = c.creamVariant,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(c.surfaceBright)
                            .clickable { confirm() }
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "OK",
                            color = c.cream,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FactsRow(
    enabled: Boolean,
    hour: Int,
    minute: Int,
    duration: Int,
    days: Set<Int>,
) {
    val c = LocalKaizenColors.current
    val alpha = if (enabled) 1f else 0.5f
    Row(
        Modifier
            .fillMaxWidth()
            .height(19.dp)
            .alpha(alpha),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            nextStartLabel(enabled, hour, minute, days),
            color = c.cream.copy(alpha = alpha),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            "·",
            color = c.creamVariant.copy(alpha = alpha),
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Text(
            routineDurationLabel(duration),
            color = c.accent.copy(alpha = alpha),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun KnobCard(
    minutes: Int,
    active: Boolean,
    label: String,
    canChange: (Int) -> Boolean,
    onChange: (Int) -> Unit,
    haptics: KaizenHaptics,
    heightPx: Int,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val density = LocalDensity.current
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height((heightPx / density.density).dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.background)
                .border(
                    1.dp,
                    c.creamVariant.copy(alpha = 60f / 255f),
                    RoundedCornerShape(12.dp)
                )
        ) {
            RombiKnob(
                minutes = minutes,
                active = active,
                canChange = canChange,
                onChange = onChange,
                haptics = haptics,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            color = c.creamVariant,
            fontSize = 10.sp,
            letterSpacing = 0.14.em,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ---------------------------------------------------------------------- maths

private fun absoluteEnd(start: Int, duration: Int): Int = start + duration

private fun windowsOverlap(
    startA: Int,
    endA: Int,
    durationA: Int,
    startB: Int,
    endB: Int,
    durationB: Int,
): Boolean {
    // Test every quarter hour against both circular windows; exact enough for a
    // 5 minute granularity and it handles windows that cross midnight.
    for (minute in 0 until 1440 step 5) {
        val inA = ((minute - startA) % 1440 + 1440) % 1440 < durationA
        val inB = ((minute - startB) % 1440 + 1440) % 1440 < durationB
        if (inA && inB) return true
    }
    return false
}

private fun clock(minutes: Int): String {
    val m = ((minutes % 1440) + 1440) % 1440
    return "%02d:%02d".format(m / 60, m % 60)
}

private fun nextStartLabel(enabled: Boolean, hour: Int, minute: Int, days: Set<Int>): String {
    if (!enabled) return "Off"
    val now = System.currentTimeMillis()
    val next = RoutineScheduler.nextOccurrence(hour, minute, days, now)
    if (next <= 0L) return "Off"
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val target = Calendar.getInstance().apply { timeInMillis = next }
    val diff = if (today.get(Calendar.YEAR) == target.get(Calendar.YEAR)) {
        target.get(Calendar.DAY_OF_YEAR) - today.get(Calendar.DAY_OF_YEAR)
    } else {
        2
    }
    return when (diff) {
        0 -> "Today"
        1 -> "Tomorrow"
        else -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(next))
    }
}
