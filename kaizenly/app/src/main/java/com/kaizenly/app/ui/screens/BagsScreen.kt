package com.kaizenly.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.ui.AppPicker
import com.kaizenly.app.ui.components.BagGlyph
import com.kaizenly.app.ui.components.BlockCard
import com.kaizenly.app.ui.components.ChuteToken
import com.kaizenly.app.ui.components.KaizenBottomSheet
import com.kaizenly.app.ui.components.SheetPrimaryButton
import com.kaizenly.app.ui.components.SheetSecondaryButton
import com.kaizenly.app.ui.components.SheetTitleBody
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.graphics.AppIconLoader
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import com.kaizenly.app.ui.theme.EaseFast
import com.kaizenly.app.ui.theme.Overshoot30

@Composable
fun BagsScreen(
    prefs: Prefs,
    revision: Int,
    onRevision: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val context = LocalContext.current
    var pickerOpen by remember { mutableStateOf(false) }
    var freeSheet by remember { mutableStateOf(false) }
    var helpSheet by remember { mutableStateOf(false) }

    val bag = prefs.activeBag
    val slots = remember(revision, bag) { prefs.slots(bag) }

    // Blockit HomeActivity.u(int): controlChuteCount pops to 1.35x (130ms f168b) when the
    // count increases, then back to 1.0 (240ms Overshoot(3.0)); controlChuteBadge (8dp) scales
    // 0<->1 over 200ms when the count hits 0.
    val chuteCountScale = remember { Animatable(1f) }
    val chuteBadgeScale = remember { Animatable(if (prefs.parachutes == 0) 1f else 0f) }
    var prevParachutes by remember { mutableIntStateOf(prefs.parachutes) }
    LaunchedEffect(prefs.parachutes) {
        if (prefs.parachutes > prevParachutes) {
            chuteCountScale.snapTo(1f)
            chuteCountScale.animateTo(1.35f, tween(130, easing = EaseFast))
            chuteCountScale.animateTo(1f, tween(240, easing = Overshoot30))
        }
        prevParachutes = prefs.parachutes
        chuteBadgeScale.animateTo(if (prefs.parachutes == 0) 1f else 0f, tween(200))
    }
    val limit = 6
    val selectedPackages = remember(revision, bag) { prefs.whitelist(bag) }

    Column(modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(6.dp))

        // ---------------------------------------------------------- suitcase glass
        BlockCard(
            Modifier.fillMaxWidth().height(174.dp),
            color = c.surfaceBright,
            radius = 24.dp
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (index in 0 until 3) {
                    val active = index == bag
                    val color by animateColorAsState(
                        if (active) c.accent else c.creamVariant,
                        tween(220),
                        label = "bagColor"
                    )
                    val dotAlpha by animateFloatAsState(
                        if (active) 1f else 0.55f,
                        tween(220),
                        label = "bagDot"
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable {
                                if (hapticsEnabled) haptics.tap()
                                prefs.activeBag = index
                                onRevision()
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BagGlyph(
                            Modifier.size(80.dp),
                            color = color
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            repeat(3) {
                                Box(
                                    Modifier
                                        .size(5.dp)
                                        .clip(RoundedCornerShape(1.5.dp))
                                        .background(color.copy(alpha = dotAlpha))
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // ---------------------------------------------------------- bag body
        Column(
            Modifier
                .fillMaxWidth()
                .height(187.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(c.surfaceVariant)
                .padding(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().height(40.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (index in 0 until 3) {
                    val active = index == bag
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (active) c.accent else c.background)
                            .clickable {
                                if (hapticsEnabled) haptics.tap()
                                prefs.activeBag = index
                                onRevision()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Bag ${index + 1}",
                            color = if (active) c.creamVariant else c.muted,
                            fontSize = 14.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // slots: six, all free
            for (row in 0 until 2) {
                Row(
                    Modifier.fillMaxWidth().height(55.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (col in 0 until 3) {
                        val index = row * 3 + col
                        val pkg = slots.getOrNull(index).orEmpty()
                        Slot(
                            packageName = pkg,
                            modifier = Modifier.weight(1f).fillMaxSize(),
                            onClick = {
                                if (hapticsEnabled) haptics.tap()
                                pickerOpen = true
                            }
                        )
                    }
                }
                if (row == 0) Spacer(Modifier.height(6.dp))
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---------------------------------------------------------- supply
        Row(
            Modifier.fillMaxWidth().height(183.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                Modifier
                    .width(81.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, c.cream.copy(alpha = 0.28f), RoundedCornerShape(24.dp))
                    .clickable { freeSheet = true },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 12.dp)
                        .size(8.dp)
                        .scale(chuteBadgeScale.value)
                        .clip(RoundedCornerShape(2.dp))
                        .background(c.accent)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ChuteToken(
                        modifier = Modifier.size(52.dp),
                        background = c.cream,
                        glyph = c.background
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        prefs.parachutes.toString(),
                        color = c.cream,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 32.sp,
                        modifier = Modifier.scale(chuteCountScale.value)
                    )
                }
            }

            Column(Modifier.weight(121f).fillMaxSize()) {
                BuyTile(
                    count = 1,
                    price = 460,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onClick = { freeSheet = true }
                )
                Spacer(Modifier.height(6.dp))
                BuyTile(
                    count = 3,
                    price = 920,
                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onClick = { freeSheet = true }
                )
            }

            BuyTile(
                count = 10,
                price = 2200,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(122f).fillMaxSize(),
                onClick = { freeSheet = true }
            )
        }
        Spacer(Modifier.height(12.dp))
    }

    if (pickerOpen) {
        AppPicker(
            title = "Pack your bag",
            limit = limit,
            initial = selectedPackages,
            onDismiss = { pickerOpen = false },
            onSave = { packages ->
                prefs.setWhitelist(bag, packages)
                pickerOpen = false
                onRevision()
            }
        )
    }

    // Packs are never sold in the free initial version: tapping one opens the
    // free-version sheet instead of the old simulated purchase dialog.
    KaizenBottomSheet(visible = freeSheet, onDismiss = { freeSheet = false }) {
        SheetTitleBody(
            title = "Totally free",
            body = "This is the free initial version — parachutes are never sold here. " +
                "Earn them free by focusing: 30 minutes a day, every day in a row, " +
                "and your parachute streak pays you back."
        )
        Spacer(Modifier.height(24.dp))
        SheetPrimaryButton(
            text = "How to get parachutes",
            onClick = {
                freeSheet = false
                helpSheet = true
            }
        )
        Spacer(Modifier.height(6.dp))
        SheetSecondaryButton(text = "Got it", onClick = { freeSheet = false })
    }

    ParachuteHelpSheet(prefs = prefs, visible = helpSheet, onDismiss = { helpSheet = false })
}

@Composable
private fun Slot(
    packageName: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current
    val icon = remember(packageName) {
        if (packageName.isBlank()) null else AppIconLoader.load(context, packageName)
    }
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(c.background)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        when {
            packageName.isBlank() -> Box(
                Modifier
                    .size(12.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(c.cream.copy(alpha = 0.25f))
            )
            icon != null -> Image(
                bitmap = icon,
                contentDescription = packageName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(9.dp))
            )
            else -> Text(
                packageName.substringAfterLast('.').take(8),
                color = c.creamVariant,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun BuyTile(
    count: Int,
    price: Int,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    Column(
        modifier
            .clip(shape)
            .background(c.surfaceVariant)
            .clickable { onClick() },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "+$count",
            color = c.cream,
            fontSize = 36.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 40.sp
        )
        Text(
            "Rs ${"%,.2f".format(price.toDouble())}",
            color = c.muted,
            fontSize = 14.sp
        )
    }
}
