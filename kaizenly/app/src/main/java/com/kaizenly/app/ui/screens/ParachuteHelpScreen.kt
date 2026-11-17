package com.kaizenly.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.nextParachuteReward
import com.kaizenly.app.core.parachuteHelpDocument
import com.kaizenly.app.ui.components.ChuteToken
import com.kaizenly.app.ui.components.PressScale
import com.kaizenly.app.ui.components.SheetArtCard
import com.kaizenly.app.ui.components.SheetPrimaryButton
import com.kaizenly.app.ui.components.SheetTitleBody
import com.kaizenly.app.ui.theme.LocalKaizenColors
import kotlinx.coroutines.delay

/** Cumulative parachute totals by streak day, as shown to the user. */
private val REWARD_TABLE = listOf(
    3 to 2,
    6 to 8,
    10 to 20,
    15 to 25,
    20 to 35,
    30 to 45,
)

/**
 * "How to get parachutes" explainer as a dedicated full page (not a sheet).
 * Opened from the profile sheet and from the Bag tab's free-version sheet.
 * Written as documentation, not a blurb: what parachutes are, the full earn
 * rule, the reward table, how they are spent, and why the system is fair —
 * plus the live streak and the next reward. The copy button (top-right of
 * the art card) copies the whole document as plain text, so it can be pasted
 * into an AI chat and questioned from that text alone.
 *
 * The whole page scrolls; the "Got it" button stays pinned at the bottom.
 * System back closes the page (MainActivity's sheet BackHandler).
 */
@Composable
fun ParachuteHelpScreen(
    prefs: Prefs,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val streak = prefs.parachuteStreak
    val balance = prefs.parachutes
    val (nextDay, nextAward) = nextParachuteReward(streak)
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    Box(modifier.fillMaxSize().background(c.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            // Header: close button + centred eyebrow (InfoScreen pattern).
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                contentAlignment = Alignment.Center
            ) {
                PressScale(onClick = onClose) { m ->
                    Box(
                        m
                            .align(Alignment.CenterStart)
                            .size(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = c.cream,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Text(
                    "PARACHUTES",
                    color = c.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.2.sp,
                    maxLines = 1
                )
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(Modifier.height(8.dp))

                // Header art card with the copy button pinned to its top-right corner.
                Box(Modifier.fillMaxWidth()) {
                    SheetArtCard {
                        ChuteToken(
                            modifier = Modifier.size(56.dp),
                            background = c.cream,
                            glyph = c.background
                        )
                    }
                    Row(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(c.surfaceBright)
                            .clickable {
                                clipboard.setText(AnnotatedString(parachuteHelpDocument(streak, balance)))
                                copied = true
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = if (copied) "Copied" else "Copy",
                            tint = if (copied) c.accent else c.cream,
                            modifier = Modifier.size(18.dp)
                        )
                        if (copied) {
                            Spacer(Modifier.size(6.dp))
                            Text("Copied", color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                SheetTitleBody(
                    title = "How to get parachutes",
                    body = "Parachutes are never sold — you earn them free by focusing, " +
                        "30 minutes a day, every day in a row."
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    "Your streak: $streak day${if (streak == 1) "" else "s"} · $balance parachute${if (balance == 1) "" else "s"}",
                    color = c.cream,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Next reward: reach day $nextDay for +$nextAward parachute${if (nextAward == 1) "" else "s"}",
                    color = c.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                DocSection(
                    title = "What parachutes are",
                    body = "Parachutes are your emergency exits. Ending a focus session early " +
                        "is a deliberate choice, not a reflex — it costs parachutes. They " +
                        "are never bought or sold in this version: no price, no pack, no " +
                        "purchase. A new install starts with 2 on board, and after that you " +
                        "earn them by focusing."
                )

                DocSection(
                    title = "How to earn them",
                    body = "One session with at least 30 minutes of actual focus makes a day " +
                        "count. Shorter sessions do not count, and two 15-minute sessions " +
                        "do not add up to one qualifying day. Do it every day in a row and " +
                        "the streak grows. The first 10 days pay double — building the " +
                        "habit is the hardest part — and day 10 adds a 4-parachute bonus. " +
                        "After day 10 every day pays 1, and day 20 adds a 5-parachute " +
                        "bonus. Miss a day and the streak restarts from zero, even if a " +
                        "Tower reserve saves your Tower. Most you can hold is 99."
                )

                Spacer(Modifier.height(16.dp))

                for ((day, total) in REWARD_TABLE) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$day days",
                            color = c.creamVariant,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "+$total",
                            color = if (streak >= day) c.accent else c.cream,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                DocSection(
                    title = "How to spend them",
                    body = "•  30-minute break — 1 parachute. The clock freezes and the block " +
                        "comes back by itself.\n" +
                        "•  End a session early — 1 parachute plus 1 for every started hour " +
                        "left, minimum 2.\n" +
                        "•  Sessions over 3 hours — need at least 1 parachute on board.\n" +
                        "•  Hold to add 15 minutes — needs at least 1 parachute on board.\n" +
                        "•  Turn on a routine — needs at least 1 parachute on board."
                )

                DocSection(
                    title = "Why it is fair",
                    body = "Your balance and streak are signed on your device (HMAC-SHA256). " +
                        "If the backup file is edited by hand, the signature no longer " +
                        "matches and the balance resets to 0 on import — so nobody can mint " +
                        "parachutes by editing a file. Sessions, bags, routines and settings " +
                        "still import normally."
                )

                Spacer(Modifier.height(24.dp))
            }

            SheetPrimaryButton(text = "Got it", onClick = onClose)

            Spacer(Modifier.height(12.dp))
        }
    }
}

/** One documentation section on the page: bold heading, plain body. */
@Composable
private fun DocSection(title: String, body: String) {
    val c = LocalKaizenColors.current
    Text(
        title,
        color = c.cream,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
    )
    Spacer(Modifier.height(6.dp))
    Text(
        body,
        color = c.creamVariant,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        modifier = Modifier.fillMaxWidth()
    )
}
