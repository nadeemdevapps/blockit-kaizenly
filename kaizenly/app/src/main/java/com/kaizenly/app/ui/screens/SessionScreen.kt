package com.kaizenly.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.ui.components.BlockCard
import com.kaizenly.app.ui.components.KaizenHaptics
import com.kaizenly.app.ui.components.LockGlyph
import com.kaizenly.app.ui.components.MinuteWheel
import com.kaizenly.app.ui.components.PlayGlyph
import com.kaizenly.app.ui.components.SlideToAction
import com.kaizenly.app.ui.components.SquareTimer
import com.kaizenly.app.ui.components.StepChevrons
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import com.kaizenly.app.ui.theme.OnAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val OuterCorner = 24.dp
private val InnerCorner = 12.dp

/**
 * Session tab. Geometry mirrors the live screen: 12 dp side margins, a flexible
 * timer glass, a square block (0.86 x width) holding a 4:5 preset grid, a 96 dp
 * wheel column and the 72 dp slide footer.
 */
@Composable
fun SessionScreen(
    minutes: Int,
    onMinutesChange: (Int) -> Unit,
    onPresetMinutesChange: (Int) -> Unit,
    customEditor: Boolean,
    onOpenCustom: () -> Unit,
    premium: Boolean,
    accessibilityReady: Boolean,
    onNeedPermission: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val scope = rememberCoroutineScope()
    var starting by remember { mutableStateOf(false) }

    // Custom mode (`HomeActivity.f4061x0`) is a wheel range, not a separate screen:
    // the preset grid and the slide footer stay, the wheel is clamped to 180..900.
    val wheelMin = if (customEditor) 180 else 1
    val wheelMax = Prefs.PREMIUM_MAX_MINUTES
    val shownMinutes = minutes

    BoxWithConstraints(modifier.fillMaxSize()) {
        val middleHeight = maxWidth * 0.86f
        Column(Modifier.fillMaxSize()) {
            // ---------------------------------------------------------- timer glass
            BlockCard(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
                color = c.surfaceBright,
                radius = OuterCorner
            ) {
                // `timerGlass` 12dp inner margin + `timerContainer` 12dp margins.
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val timerColor = lerp(
                        c.cream,
                        c.accent,
                        (shownMinutes.coerceIn(0, 180)) / 180f
                    )
                    SquareTimer(
                        minutes = shownMinutes,
                        color = timerColor,
                        separatorColor = timerColor.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ---------------------------------------------------------- middle block
            Box(Modifier.fillMaxWidth().height(middleHeight)) {
                // `sessionMiddle`: Space 12 | preset weight 1 | Space 12 | 96dp wheel | Space 12.
                Row(Modifier.fillMaxSize()) {
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        PresetGrid(
                            minutes = minutes,
                            customEditor = customEditor,
                            premium = premium,
                            onPresetMinutesChange = onPresetMinutesChange,
                            onOpenCustom = onOpenCustom
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(
                        Modifier
                            .width(96.dp)
                            .fillMaxSize()
                    ) {
                        WheelCard(
                            value = minutes,
                            min = wheelMin,
                            max = wheelMax,
                            accentPulse = customEditor,
                            onValue = onMinutesChange,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.height(6.dp))
                        // `ShapeAppearanceSlider.Down`: 12dp top / 24dp bottom, outlined card.
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(92.dp)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 24.dp, bottomEnd = 24.dp))
                                .background(c.background)
                                .border(
                                    1.dp,
                                    c.outline,
                                    RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                                )
                        ) {
                            StepChevrons(
                                onUp = { onMinutesChange((minutes + 1).coerceAtMost(wheelMax)) },
                                onDown = {
                                    onMinutesChange((minutes - 1).coerceAtLeast(wheelMin))
                                },
                                modifier = Modifier.fillMaxSize(),
                                upEnabled = minutes < wheelMax,
                                downEnabled = minutes > wheelMin
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                }
            }

            // ---------------------------------------------------------- footer
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 0.dp)
                    .height(72.dp)
            ) {
                SlideToAction(
                    label = "SLIDE TO START",
                    enabled = true,
                    onComplete = {
                        if (!accessibilityReady) {
                            onNeedPermission()
                        } else {
                            scope.launch {
                                starting = true
                                if (hapticsEnabled) haptics.heavy()
                                delay(1050)
                                onStart()
                                starting = false
                            }
                        }
                    },
                    haptics = haptics
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        AnimatedVisibility(
            visible = starting,
            enter = fadeIn() + slideInVertically { it / 10 },
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(c.background.copy(alpha = 0.97f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(c.accent)
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "YOUR SESSION",
                        color = c.creamVariant.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "is about to begin",
                        color = c.cream,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "$shownMinutes minutes · Bag 1",
                        color = c.muted,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ presets
//
// `_view_preset_layout.xml`: the card centres an 80dp column with 8dp margins,
// number weight 5 / label weight 2, number auto-sized up to 38sp, label up to
// 13sp at alpha 0.8.
//
// `HomeActivity.V1` paints every card by distance from the wheel value:
//   fMax = 15->1.0, 30->1.95, 60->1.965, 120->3.5, 180->5.5, else max(1, p/33)
//   dist = min(|minutes - p|, p / fMax)
//   frac = 1 - dist * fMax / p                 (clamped to 0..1)
//   bg   = lerp(colorSurfaceVariant, colorOnSurface, frac)
//   text = the candidate with the higher WCAG contrast against bg
// so the highlight slides with the wheel instead of snapping on/off.

private fun presetFraction(minutes: Int, preset: Int): Float {
    val fMax = when (preset) {
        15 -> 1.0f
        30 -> 1.95f
        60 -> 1.965f
        120 -> 3.5f
        180 -> 5.5f
        else -> maxOf(1f, preset / 33f)
    }
    val p = preset.toFloat()
    val dist = minOf(kotlin.math.abs(minutes - preset).toFloat(), p / fMax)
    return (1f - dist * fMax / p).coerceIn(0f, 1f)
}

private fun relativeLuminance(color: Color): Double {
    fun channel(v: Float): Double {
        val c = v.toDouble()
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * channel(color.red) +
        0.7152 * channel(color.green) +
        0.0722 * channel(color.blue)
}

private fun contrastRatio(a: Color, b: Color): Double {
    val la = relativeLuminance(a) + 0.05
    val lb = relativeLuminance(b) + 0.05
    return if (la > lb) la / lb else lb / la
}

/** `d0.a.c(color3, bg) < d0.a.c(color4, bg)` -> use the second candidate. */
private fun bestTextColor(bg: Color, first: Color, second: Color): Color =
    if (contrastRatio(first, bg) < contrastRatio(second, bg)) second else first

@Composable
private fun PresetGrid(
    minutes: Int,
    customEditor: Boolean,
    premium: Boolean,
    onPresetMinutesChange: (Int) -> Unit,
    onOpenCustom: () -> Unit,
) {
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current

    fun pick(value: Int) {
        if (hapticsEnabled) haptics.tap()
        onPresetMinutesChange(value)
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().weight(2f)) {
            PresetCard(
                value = "15",
                label = "Minutes",
                preset = 15,
                minutes = minutes,
                shape = RoundedCornerShape(topStart = OuterCorner, topEnd = InnerCorner, bottomStart = InnerCorner, bottomEnd = InnerCorner),
                modifier = Modifier.weight(4f).fillMaxSize(),
                onClick = { pick(15) }
            )
            Spacer(Modifier.width(6.dp))
            PresetCard(
                value = "45",
                label = "Minutes",
                preset = 45,
                minutes = minutes,
                shape = RoundedCornerShape(topStart = InnerCorner, topEnd = OuterCorner, bottomStart = InnerCorner, bottomEnd = InnerCorner),
                modifier = Modifier.weight(5f).fillMaxSize(),
                onClick = { pick(45) }
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().weight(5f)) {
            PresetCard(
                value = "3",
                label = "Hours",
                preset = 180,
                minutes = minutes,
                shape = RoundedCornerShape(topStart = InnerCorner, topEnd = InnerCorner, bottomStart = OuterCorner, bottomEnd = InnerCorner),
                modifier = Modifier.weight(4f).fillMaxSize(),
                onClick = { pick(180) }
            )
            Spacer(Modifier.width(6.dp))
            CustomCard(
                minutes = minutes,
                armed = customEditor,
                premium = premium,
                shape = RoundedCornerShape(topStart = InnerCorner, topEnd = InnerCorner, bottomStart = InnerCorner, bottomEnd = OuterCorner),
                modifier = Modifier.weight(5f).fillMaxSize(),
                onClick = {
                    if (hapticsEnabled) haptics.tap()
                    onOpenCustom()
                }
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PresetCard(
    value: String,
    label: String,
    preset: Int,
    minutes: Int,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val frac = presetFraction(minutes, preset)
    val bg by animateColorAsState(
        targetValue = lerp(c.surfaceVariant, c.cream, frac),
        animationSpec = tween(180),
        label = "presetBg"
    )
    val fg by animateColorAsState(
        targetValue = bestTextColor(bg, c.creamVariant, c.presetSelectedText),
        animationSpec = tween(180),
        label = "presetFg"
    )
    Box(
        modifier
            .clip(shape)
            .background(bg)
            .pointerInput(Unit) {
                detectTapGestures {
                    if (hapticsEnabled) haptics.tap()
                    onClick()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        PresetText(value = value, label = label, color = fg)
    }
}

@Composable
private fun CustomCard(
    minutes: Int,
    armed: Boolean,
    premium: Boolean,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current

    // `D1()`: max(180, custom_preset_minutes) - blockit never writes that pref,
    // so the card reads the ceiling and custom mode starts there: 12:00 in
    // blockit (720), 15:00 in Kaizenly (900).
    val target = maxOf(180, Prefs.PREMIUM_MAX_MINUTES)
    val frac = presetFraction(minutes, target)
    val bg by animateColorAsState(
        targetValue = if (armed) c.accent else lerp(c.surfaceVariant, c.cream, frac),
        animationSpec = tween(if (armed) 260 else 320),
        label = "customBg"
    )
    val fg by animateColorAsState(
        targetValue = if (armed) OnAccent else bestTextColor(bg, c.creamVariant, c.presetSelectedText),
        animationSpec = tween(if (armed) 260 else 320),
        label = "customFg"
    )
    // `B2(true)`: starInfo fades in after 120 ms over 200 ms; out in 220 ms.
    val infoAlpha by animateFloatAsState(
        targetValue = if (armed) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (armed) 200 else 220,
            delayMillis = if (armed) 120 else 0
        ),
        label = "starInfo"
    )

    Box(
        modifier
            .clip(shape)
            .background(bg.copy(alpha = if (premium) 1f else 0.5f))
            .pointerInput(Unit) {
                detectTapGestures {
                    if (hapticsEnabled) haptics.tap()
                    onClick()
                }
            }
    ) {
        if (!premium) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .size(16.dp)
            ) {
                LockGlyph(Modifier.fillMaxSize(), c.accent)
            }
        }
        PresetText(
            value = "%02d:%02d".format(target / 60, target % 60),
            label = "Custom",
            color = fg
        )
        if (infoAlpha > 0f) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x331C2D28).copy(alpha = 0.2f * infoAlpha)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "i",
                    color = OnAccent.copy(alpha = infoAlpha),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** The 80dp / 8dp column shared by every card (`_view_preset_layout.xml`). */
@Composable
private fun PresetText(value: String, label: String, color: Color) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val inner = if (maxHeight > 96.dp) 80.dp else maxHeight - 16.dp
        Column(
            Modifier
                .height(inner)
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.weight(5f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    value,
                    color = color,
                    fontSize = presetNumberSize(value),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    lineHeight = 40.sp,
                    textAlign = TextAlign.Center
                )
            }
            Box(Modifier.weight(2f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    label,
                    color = color.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** Auto-size caps at 38sp; the value shrinks only when it would not fit. */
private fun presetNumberSize(value: String) = when {
    value.length <= 2 -> 38.sp
    value.length <= 4 -> 30.sp
    else -> 26.sp
}

// ------------------------------------------------------------------ wheel + chrome

@Composable
private fun WheelCard(
    value: Int,
    min: Int,
    max: Int,
    accentPulse: Boolean,
    onValue: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    // `ShapeAppearanceSlider.Up`: 24dp top / 12dp bottom, outlined card.
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.background)
            .border(1.dp, c.outline, shape)
    ) {
        MinuteWheel(
            minutes = value,
            onMinutes = onValue,
            min = min,
            max = max,
            modifier = Modifier.fillMaxSize(),
            accentPulse = accentPulse
        )
    }
}

@Composable
private fun ConfirmButton(onClick: () -> Unit) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(c.cream)
            .pointerInput(Unit) {
                detectTapGestures { haptics.tap(); onClick() }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            "CONFIRM DURATION",
            color = c.background,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
    }
}
