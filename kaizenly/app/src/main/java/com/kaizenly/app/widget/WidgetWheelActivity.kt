package com.kaizenly.app.widget

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.ui.components.MinuteWheel
import com.kaizenly.app.ui.components.PixelNumber
import com.kaizenly.app.ui.components.KaizenHaptics
import com.kaizenly.app.ui.components.PressScale
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.theme.EaseFast
import com.kaizenly.app.ui.theme.KaizenlyTheme
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import com.kaizenly.app.ui.theme.OnAccent
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * Widget preset editor, mirroring `WidgetWheelActivity` + `_widget_wheel_activity.xml`:
 * a bottom card (24 dp margins, 24 dp corners) with an 88 dp header (delete on the
 * left side of the confirm button) and an accent inner card holding the hour/minute
 * digits plus the 96 x 284 dp wheel.
 */
class WidgetWheelActivity : ComponentActivity() {

    companion object {
        const val EXTRA_WIDGET_ID = "com.kaizenly.app.widgets.EXTRA_WIDGET_ID"
        const val EXTRA_EDIT_INDEX = "com.kaizenly.app.widgets.EXTRA_EDIT_INDEX"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = Prefs.get(this)
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, 0)
        val editIndex = intent.getIntExtra(EXTRA_EDIT_INDEX, -1)
        setContent {
            KaizenlyTheme(themeMode = prefs.themeMode) {
                WidgetWheelPanel(
                    widgetId = widgetId,
                    editIndex = editIndex,
                    onClose = {
                        finish()
                        @Suppress("DEPRECATION")
                        overridePendingTransition(0, 0)
                    }
                )
            }
        }
    }
}

@Composable
private fun WidgetWheelPanel(widgetId: Int, editIndex: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Prefs.get(context) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val c = LocalKaizenColors.current

    val presets = remember { WidgetPrefs.presets(context, widgetId).toMutableList() }
    val editing = editIndex in presets.indices
    // Premium removed 2026-11-10: the 12-hour cap is free for everyone now.
    val maxMinutes = WidgetPrefs.MAX_MINUTES
    var minutes by remember {
        mutableIntStateOf(
            when {
                editing -> presets[editIndex].coerceAtLeast(1)
                else -> 15
            }
        )
    }

    val scrimAlpha = remember { Animatable(0f) }
    val cardOffset = remember { Animatable(1f) }
    var closing by remember { mutableStateOf(false) }

    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            scrimAlpha.animateTo(0f, tween(200, delayMillis = 120))
            cardOffset.animateTo(1f, tween(300))
            onClose()
        }
    }

    LaunchedEffect(Unit) {
        scrimAlpha.animateTo(1f, tween(220))
        cardOffset.animateTo(0f, tween(280))
    }

    fun commit(newMinutes: Int) {
        if (newMinutes <= 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            return
        }
        if (editing) {
            presets[editIndex] = newMinutes
        } else if (presets.size < WidgetPrefs.MAX_PRESETS) {
            presets.add(newMinutes)
            WidgetPrefs.setSelected(context, widgetId, presets.size - 1)
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            return
        }
        WidgetPrefs.savePresets(context, widgetId, presets)
        PresetWidgetProvider.refresh(context)
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        close()
    }

    fun deleteCurrent() {
        if (!editing) return
        if (presets.size <= 1) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            return
        }
        presets.removeAt(editIndex)
        WidgetPrefs.savePresets(context, widgetId, presets)
        WidgetPrefs.setSelected(context, widgetId, 0)
        PresetWidgetProvider.refresh(context)
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        close()
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = scrimAlpha.value }
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { close() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .graphicsLayer { translationY = cardOffset.value * 900f }
                .padding(24.dp)
                .navigationBarsPadding()
                .background(c.sheet, RoundedCornerShape(24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* card swallows taps */ }
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .padding(start = 24.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                if (editing) {
                    val haptics = rememberKaizenHaptics()
                    val hapticsEnabled = LocalKaizenHaptics.current
                    val deleteScale = remember { Animatable(1f) }
                    val deleteScope = rememberCoroutineScope()
                    Box(
                        Modifier
                            .size(48.dp)
                            .scale(deleteScale.value)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        if (hapticsEnabled) haptics.tap() // 10ms
                                        deleteScope.launch { deleteScale.animateTo(0.88f, tween(110, easing = EaseFast)) }
                                        // Release: scale back + 6ms tick (Blockit vibrate(6)).
                                        tryAwaitRelease()
                                        if (hapticsEnabled) haptics.tick() // 6ms
                                        deleteScope.launch { deleteScale.animateTo(1f, tween(160, easing = EaseFast)) }
                                    },
                                    onTap = { deleteCurrent() }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Delete preset",
                            tint = c.cream,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                PressScale(onClick = { commit(minutes) }) { pressModifier ->
                    Box(
                        pressModifier
                            .size(56.dp)
                            .background(c.accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Save preset",
                            tint = OnAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .background(c.accent, RoundedCornerShape(12.dp))
                    .height(316.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .padding(32.dp)
                ) {
                    PixelNumber(
                        text = twoDigits(minutes / 60),
                        height = 100.dp,
                        color = OnAccent,
                        modifier = Modifier.width(120.dp)
                    )
                    Spacer(Modifier.height(24.dp))
                    Box(Modifier.graphicsLayer { alpha = 0.7f }) {
                        PixelNumber(
                            text = twoDigits(minutes % 60),
                            height = 100.dp,
                            color = OnAccent,
                            modifier = Modifier.width(120.dp)
                        )
                    }
                }
                Box(Modifier.padding(16.dp)) {
                    MinuteWheel(
                        minutes = minutes,
                        onMinutes = { value -> minutes = value.coerceIn(1, maxMinutes) },
                        min = 1,
                        max = maxMinutes,
                        modifier = Modifier
                            .width(96.dp)
                            .height(284.dp)
                    )
                }
            }
        }
    }
}

private fun twoDigits(value: Int): String {
    val safe = max(0, min(99, value))
    return if (safe < 10) "0$safe" else safe.toString()
}
