package com.kaizenly.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.BuildConfig
import com.kaizenly.app.ui.components.PressScale
import com.kaizenly.app.ui.components.TileWord
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.OnAccent

/**
 * Info / About screen, mirroring blockit's `_activity_about.xml` + `AboutActivity`.
 *
 * Own branding (no blockit assets copied):
 *  - KAIZENLY identity card instead of per-dev mono letters
 *  - Real credits only: developer + GitHub (no fake social links)
 *  - Version read from BuildConfig
 *
 * Geometry (dp) follows blockit's about layout:
 *  - 44 dp header, 20 dp side padding, 24 dp gap after header
 *  - identity card 56 dp tall with a surfaceVariant square + name
 *  - divider row of 6 dp tiles with 5 dp gaps
 *  - version text centred at the bottom
 */
@Composable
fun InfoScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current

    Box(modifier.fillMaxSize().background(c.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 20.dp)
        ) {
            // ---------------------------------------------------------- header
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(top = 4.dp)
            ) {
                PressScale(onClick = onClose) { m ->
                    Box(
                        m
                            .align(Alignment.CenterStart)
                            .size(44.dp)
                            .clip(RoundedCornerShape(22.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = c.cream,
                            modifier = Modifier.size(27.dp)
                        )
                    }
                }
                Text(
                    "CREDITS",
                    color = c.accent,
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    letterSpacing = 0.2.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Spacer(Modifier.height(24.dp))

            // ---------------------------------------------------------- app identity card
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceVariant)
                ) {
                    TileWord(
                        text = "K",
                        color = c.accent,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        "Kaizenly",
                        color = c.cream,
                        fontSize = 22.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Better every day.",
                        color = c.creamVariant,
                        fontSize = 13.sp,
                        maxLines = 2
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // ---------------------------------------------------------- credits card
            // Developer name + GitHub link only (no fake social links).
            CreditRow(
                label = "Developer",
                value = "Nadeem",
                onLink = null,
            )
            Spacer(Modifier.height(6.dp))
            CreditRow(
                label = "GitHub",
                value = "github.com/nadeemdevapps",
                onLink = { openUrl(context, "https://github.com/nadeemdevapps") },
            )

            Spacer(Modifier.height(16.dp))

            // ---------------------------------------------------------- divider row
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                repeat(8) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(c.outline.copy(alpha = 0.6f))
                    )
                    if (it < 7) Spacer(Modifier.width(5.dp))
                }
            }

            Spacer(Modifier.height(16.dp))

            // ---------------------------------------------------------- version
            Box(
                Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "kaizenly ${BuildConfig.VERSION_NAME}",
                    color = c.creamVariant,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun CreditRow(
    label: String,
    value: String,
    onLink: (() -> Unit)?,
) {
    val c = LocalKaizenColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(c.surfaceVariant)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onLink?.invoke() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = c.creamVariant,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = c.cream,
            fontSize = 14.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        )
        if (onLink != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = "→",
                color = c.accent,
                fontSize = 16.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
        }
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}
