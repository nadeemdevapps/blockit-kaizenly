package com.kaizenly.app.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.nextParachuteReward
import com.kaizenly.app.ui.components.ChuteToken
import com.kaizenly.app.ui.components.KaizenBottomSheet
import com.kaizenly.app.ui.components.SheetArtCard
import com.kaizenly.app.ui.components.SheetPrimaryButton
import com.kaizenly.app.ui.components.SheetTitleBody
import com.kaizenly.app.ui.theme.LocalKaizenColors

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
 * "How to get parachutes" explainer, in the app's bottom-sheet style.
 * Opened from the profile sheet and from the Bag tab's free-version sheet.
 * Shows the rule in plain words, the reward table, the current parachute
 * streak and the next reward.
 */
@Composable
fun ParachuteHelpSheet(
    prefs: Prefs,
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val streak = prefs.parachuteStreak
    val (nextDay, nextAward) = nextParachuteReward(streak)

    KaizenBottomSheet(visible = visible, onDismiss = onDismiss) {
        SheetArtCard {
            ChuteToken(
                modifier = Modifier.size(56.dp),
                background = c.cream,
                glyph = c.background
            )
        }

        SheetTitleBody(
            title = "How to get parachutes",
            body = "Focus at least 30 minutes a day. Every day in a row adds to your " +
                "parachute streak — miss a day and it starts over from zero. The " +
                "Tower's reserve blocks don't save this streak.\n\n" +
                "Pehle 10 din double — aadat banana mushkil hota hai, is liye " +
                "shuru mein zyada."
        )

        Spacer(Modifier.height(16.dp))

        Text(
            "Your streak: $streak day${if (streak == 1) "" else "s"}",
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

        Spacer(Modifier.height(24.dp))

        SheetPrimaryButton(text = "Got it", onClick = onDismiss)
    }
}
