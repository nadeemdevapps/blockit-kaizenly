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
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.Icons.Default
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.BuildConfig
import com.kaizenly.app.R
import com.kaizenly.app.ui.components.PressScale
import com.kaizenly.app.ui.components.TileWord
import com.kaizenly.app.ui.theme.LocalKaizenColors

/**
 * Info / About screen, mirroring Blockit's `_activity_about.xml` + `AboutActivity`.
 *
 * Geometry (dp) follows Blockit's about layout:
 *  - 44 dp header, 20 dp side padding, 24 dp gap after header
 *  - identity card 56 dp tall with a surfaceVariant square + name
 *  - social cards grid with rounded corners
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
                        stringResource(R.string.app_tagline),
                        color = c.creamVariant,
                        fontSize = 13.sp,
                        maxLines = 2
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // ---------------------------------------------------------- social cards row
            // Matches Blockit's fBlocks / mBlocks: 2x2 grid + Play Store card.
            val instagramLabel = stringResource(R.string.info_instagram)
            val instagramUrl = stringResource(R.string.info_instagram_url)
            val xLabel = stringResource(R.string.info_x)
            val xUrl = stringResource(R.string.info_x_url)
            val githubLabel = stringResource(R.string.info_github)
            val githubUrl = stringResource(R.string.info_github_url)
            val playStoreLabel = stringResource(R.string.info_play_store)
            val playStoreUrl = stringResource(R.string.info_play_store_url)

            Column(
                Modifier.fillMaxWidth()
            ) {
                // Top row: Instagram + X
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    InfoCard(
                        label = instagramLabel,
                        onLink = { openUrl(context, instagramUrl) },
                        corner = InfoCardCorner.TopLeft
                    )
                    InfoCard(
                        label = xLabel,
                        onLink = { openUrl(context, xUrl) },
                        corner = InfoCardCorner.TopRight
                    )
                }
                Spacer(Modifier.height(6.dp))
                // Bottom row: GitHub (full width)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    InfoCard(
                        label = githubLabel,
                        onLink = { openUrl(context, githubUrl) },
                        corner = InfoCardCorner.BottomFull
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Play Store card (accent-filled, full width below)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                InfoCard(
                    modifier = Modifier.width(200.dp),
                    label = playStoreLabel,
                    onLink = { openUrl(context, playStoreUrl) },
                    corner = InfoCardCorner.PlayStore,
                    isPlayStore = true
                )
            }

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

/** Corner style for social info cards. */
private enum class InfoCardCorner {
    TopLeft, TopRight, BottomFull, PlayStore
}

/**
 * A single social-media/info card matching Blockit's HapticCard style.
 * SurfaceVariant background with rounded corners; PlayStore variant uses
 * colorPrimaryContainer with an icon.
 */
@Composable
private fun InfoCard(
    modifier: Modifier = Modifier,
    label: String,
    onLink: (() -> Unit)?,
    corner: InfoCardCorner,
    isPlayStore: Boolean = false,
) {
    val c = LocalKaizenColors.current

    val radius = when (corner) {
        InfoCardCorner.TopLeft -> RoundedCornerShape(12.dp, 0.dp, 0.dp, 12.dp)
        InfoCardCorner.TopRight -> RoundedCornerShape(0.dp, 12.dp, 12.dp, 0.dp)
        InfoCardCorner.BottomFull -> RoundedCornerShape(12.dp)
        InfoCardCorner.PlayStore -> RoundedCornerShape(28.dp)
    }

    val bgColor = if (isPlayStore) c.accent else c.surfaceVariant

    Row(
        modifier
            .background(bgColor)
            .clip(radius)
            .clickable { onLink?.invoke() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isPlayStore) {
            Icon(
                painter = painterResource(R.drawable.ic_play),
                contentDescription = null,
                tint = c.cream,
                modifier = Modifier.size(24.dp)
            )
        } else {
            Text(
                text = label,
                color = c.cream,
                fontSize = 13.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                maxLines = 1
            )
        }
        if (onLink != null && !isPlayStore) {
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = c.creamVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}
