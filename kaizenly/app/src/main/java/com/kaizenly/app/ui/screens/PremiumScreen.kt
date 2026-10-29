package com.kaizenly.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.ui.components.BagGlyph
import com.kaizenly.app.ui.components.ChuteToken
import com.kaizenly.app.ui.components.LockGlyph
import com.kaizenly.app.ui.components.PixelWordmark
import com.kaizenly.app.ui.components.SlideToAction
import com.kaizenly.app.ui.components.kaizenClick
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.OnAccent
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Premium screen, mirroring `_activity_premium.xml` + `_premium_page_one.xml`:
 * falling squares, two tabs, three feature cards with demo tiles, the
 * slide-to-unlock footer and the restore link. The add-on tab holds the big
 * suitcase and the sound pack (both one-time, as in the shipped app).
 */
@Composable
fun PremiumScreen(
    prefs: Prefs,
    initialTab: Int = 0,
    onClose: () -> Unit,
    onChanged: () -> Unit,
) {
    val c = LocalKaizenColors.current
    var tab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var premium by remember { mutableIntStateOf(if (prefs.premium) 1 else 0) }
    var suitcase by remember { mutableIntStateOf(if (prefs.sixthSlotOwned) 1 else 0) }
    var sounds by remember { mutableIntStateOf(if (prefs.soundsOwned) 1 else 0) }

    Box(Modifier.fillMaxSize().background(c.background)) {
        FallingSquares(Modifier.fillMaxSize().alpha(0.5f))

        val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 1)) { 2 }
        val scope = rememberCoroutineScope()
        val page = pagerState.currentPage

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 4.dp)
                    .height(44.dp)
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .kaizenClick { onClose() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = c.cream,
                        modifier = Modifier.size(27.dp)
                    )
                }
                PixelWordmark(
                    modifier = Modifier.align(Alignment.Center).width(115.dp),
                    height = 20.dp,
                    color = c.cream,
                    accent = c.accent
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                PremiumTab("Premium", selected = page == 0, Modifier.weight(1f)) {
                    scope.launch { pagerState.animateScrollToPage(0) }
                }
                Spacer(Modifier.width(2.dp))
                PremiumTab("Add-on", selected = page == 1, Modifier.weight(1f)) {
                    scope.launch { pagerState.animateScrollToPage(1) }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Pages bleed to the screen edges (-16 dp margins in _activity_premium.xml);
            // each page re-applies the 16 dp side padding to its content.
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                pageSpacing = 0.dp
            ) { index ->
                Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    if (index == 0) {
                        PremiumPage(
                            premium = premium == 1,
                            onUnlock = {
                                prefs.premium = true
                                premium = 1
                                onChanged()
                            },
                            onOwnedClick = onClose,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AddonPage(
                            suitcase = suitcase == 1,
                            sounds = sounds == 1,
                            onSuitcase = {
                                prefs.sixthSlotOwned = true
                                suitcase = 1
                                onChanged()
                            },
                            onSounds = {
                                prefs.soundsOwned = true
                                sounds = 1
                                onChanged()
                            },
                            onOwnedClick = onClose,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            if (page == 0) {
                Text(
                    "RESTORE PURCHASES",
                    color = c.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.72.sp,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .kaizenClick { onChanged() }
                        .padding(10.dp)
                )
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun PremiumTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    // PremiumActivity: ArgbEvaluator + radius, 280 ms.
    val background = animateColorAsState(
        targetValue = if (selected) c.accent else c.surfaceVariant,
        animationSpec = tween(280),
        label = "tabBg"
    )
    val foreground = animateColorAsState(
        targetValue = if (selected) OnAccent else c.creamVariant,
        animationSpec = tween(280),
        label = "tabFg"
    )
    val radius = animateDpAsState(
        targetValue = if (selected) 22.dp else 4.dp,
        animationSpec = tween(280),
        label = "tabRadius"
    )
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(radius.value))
            .background(background.value)
            .kaizenClick { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = foreground.value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PremiumPage(
    premium: Boolean,
    onUnlock: () -> Unit,
    onOwnedClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    Column(modifier.fillMaxSize()) {
        FeatureCard(
            title = "Sessions beyond 3 hours",
            desc = "Up to 12 hours straight, well past the 3-hour limit, with at least one " +
                "parachute on board. And silence: Do Not Disturb on by itself while the block lasts.",
            locked = !premium,
            modifier = Modifier.weight(1f)
        ) {
            HoursDemo()
        }
        Spacer(Modifier.height(12.dp))
        FeatureCard(
            title = "Automatic routines",
            desc = "Up to 3 routines, each on the days you pick: the block starts on its own, " +
                "at the time you set. Needs at least one parachute on board.",
            locked = !premium,
            modifier = Modifier.weight(1f)
        ) {
            RoutineDemo()
        }
        Spacer(Modifier.height(12.dp))
        FeatureCard(
            title = "Two extra bags",
            desc = "Three bags instead of one: allowed apps for work, for study, for the evening.",
            locked = !premium,
            modifier = Modifier.weight(1f)
        ) {
            BagsDemo()
        }
        Spacer(Modifier.height(18.dp))

        if (premium) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.accent)
                    .kaizenClick { onOwnedClick() },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = OnAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "You're already Premium",
                        color = OnAccent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.45.sp
                    )
                }
            }
        } else {
            SlideToAction(
                label = "SLIDE TO UNLOCK",
                onComplete = onUnlock,
                icon = { LockGlyph(Modifier.size(22.dp), it) }
            )
        }
        Text(
            "Rs 1,450.00 · one-time",
            color = c.creamVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 16.dp)
        )
    }
}

@Composable
private fun AddonPage(
    suitcase: Boolean,
    sounds: Boolean,
    onSuitcase: () -> Unit,
    onSounds: () -> Unit,
    onOwnedClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        AddonCard(
            eyebrow = "ADD-ON",
            title = "The big suitcase",
            desc = "Six apps instead of three, in every suitcase.",
            owned = suitcase,
            ownedText = "You have the big suitcase",
            points = listOf(
                "Yours forever, like Premium: paid once, it stays.",
                "It takes nothing away from Premium: if you have it, you keep everything and get six apps too."
            ),
            art = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "+3",
                        color = c.accent,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 42.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(3) {
                            BagGlyph(Modifier.size(40.dp), c.accent, c.accent)
                        }
                    }
                }
            },
            onUnlock = onSuitcase,
            onOwnedClick = onOwnedClick
        )
        Spacer(Modifier.height(12.dp))
        AddonCard(
            eyebrow = "ADD-ON",
            title = "The sounds",
            desc = "Waves, white noise and a distant city, generated live, that thin out on their own as the session ends.",
            owned = sounds,
            ownedText = "You have the sounds",
            points = listOf("Rain is free for everyone, even without the pack."),
            art = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val heights = listOf(18, 34, 52, 28, 44, 60, 24, 40, 16)
                    heights.forEach { h ->
                        Box(
                            Modifier
                                .width(7.dp)
                                .height(h.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(c.accent)
                        )
                    }
                }
            },
            onUnlock = onSounds,
            onOwnedClick = onOwnedClick
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AddonCard(
    eyebrow: String,
    title: String,
    desc: String,
    owned: Boolean,
    ownedText: String,
    points: List<String>,
    art: @Composable () -> Unit,
    onUnlock: () -> Unit,
    onOwnedClick: () -> Unit = {},
) {
    val c = LocalKaizenColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(c.surfaceVariant)
            .padding(20.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp),
            contentAlignment = Alignment.Center
        ) { art() }
        Spacer(Modifier.height(14.dp))
        Text(
            eyebrow,
            color = c.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.42.sp
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                color = c.cream,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (!owned) LockGlyph(Modifier.size(20.dp), c.accent)
        }
        Spacer(Modifier.height(6.dp))
        Text(desc, color = c.creamVariant, fontSize = 14.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(14.dp))
        points.forEach { point ->
            Row(Modifier.padding(bottom = 8.dp)) {
                Box(
                    Modifier
                        .padding(top = 5.dp)
                        .size(9.dp)
                        .background(c.accent)
                )
                Spacer(Modifier.width(10.dp))
                Text(point, color = c.cream, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        if (owned) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.accent)
                    .kaizenClick { onOwnedClick() },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = OnAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        ownedText,
                        color = OnAccent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.45.sp
                    )
                }
            }
        } else {
            SlideToAction(
                label = "SLIDE TO UNLOCK",
                onComplete = onUnlock,
                icon = { LockGlyph(Modifier.size(22.dp), it) }
            )
        }
        Text(
            "Rs 1,450.00 · one-time",
            color = c.creamVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
        )
    }
}

@Composable
private fun FeatureCard(
    title: String,
    desc: String,
    locked: Boolean,
    modifier: Modifier = Modifier,
    art: @Composable () -> Unit,
) {
    val c = LocalKaizenColors.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(c.surfaceVariant)
            .padding(16.dp)
    ) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    title,
                    color = c.cream,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 23.sp,
                    modifier = Modifier.weight(1f)
                )
                if (locked) {
                    Spacer(Modifier.width(8.dp))
                    LockGlyph(Modifier.size(20.dp), c.accent)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(desc, color = c.creamVariant, fontSize = 14.sp, lineHeight = 20.sp)
        }
        Spacer(Modifier.width(14.dp))
        Box(
            Modifier
                .width(108.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(12.dp))
                .background(c.background),
            contentAlignment = Alignment.Center
        ) { art() }
    }
}

// ------------------------------------------------------------------ demo art

@Composable
private fun HoursDemo() {
    val c = LocalKaizenColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "05:31",
            color = c.accent,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 0 until 6) {
                Box(
                    Modifier
                        .width(if (i == 3) 34.dp else 28.dp)
                        .height(3.dp)
                        .background(if (i == 3) c.accent else c.cream.copy(alpha = 0.55f))
                )
            }
        }
    }
}

@Composable
private fun RoutineDemo() {
    val c = LocalKaizenColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until 20) {
            val on = i < 4 || i > 15
            Box(
                Modifier
                    .size(width = 4.dp, height = 12.dp)
                    .background(if (on) c.accent else c.cream.copy(alpha = 0.28f))
            )
        }
    }
}

@Composable
private fun BagsDemo() {
    val c = LocalKaizenColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "+2",
            color = c.accent,
            fontSize = 40.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 42.sp
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { index ->
                if (index == 1) {
                    BagGlyph(Modifier.size(40.dp), c.accent, c.accent)
                } else {
                    BagGlyph(Modifier.size(32.dp), c.accent)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ falling squares

@Composable
internal fun FallingSquares(modifier: Modifier = Modifier) {
    val c = LocalKaizenColors.current
    val transition = rememberInfiniteTransition(label = "squares")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(22_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fall"
    )
    Canvas(modifier) {
        val cell = max(9.dp.toPx(), size.minDimension / 34f)
        val columnCount = (size.width / (cell * 3.2f)).toInt().coerceAtLeast(1)
        val rowCount = (size.height / (cell * 2.4f)).toInt() + 4
        for (index in 0 until columnCount * 2) {
            val column = index % columnCount
            val lane = index / columnCount
            val speed = 0.55f + (lane * 0.17f)
            val phase = ((index * 37) % 1000) / 1000f
            val y = ((phase + progress * speed) % 1.2f - 0.1f) * size.height
            val x = (column + 0.5f) * (size.width / columnCount) + ((index * 13) % 7 - 3) * cell * 0.35f
            val alpha = 0.05f + ((index * 7) % 5) * 0.012f
            drawRect(
                color = if ((index + lane) % 9 == 0) c.accent.copy(alpha = alpha * 1.8f)
                else c.cream.copy(alpha = alpha),
                topLeft = Offset(x, y),
                size = Size(cell, cell)
            )
        }
    }
}
