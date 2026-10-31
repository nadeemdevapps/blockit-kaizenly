package com.kaizenly.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
 * Geometry verified against Blockit's layout (dimens.xml, styles.xml):
 *  - root side padding 20 dp, 44 dp close button, "CREDITS" eyebrow 12 sp / 0.2 ls
 *  - 24 dp gap after the header, identity row (monogram card + name + role)
 *  - 6 dp gap, then the link-card grid: each card's outer corner is
 *    `large_corner` (24 dp) and the inner corners are `small_corner` (12 dp),
 *    separated by 6 dp spaces — the puzzle-piece look of Blockit's HapticCards
 *  - 16 dp margin above and below the 9-tile divider (6 dp tiles)
 *  - version text 12 sp centred at the bottom
 *
 * Blockit splits the screen between two developers with layout weights; Kaizenly
 * has one developer, so the single block is centred between two flexible spacers
 * instead of leaving the lower half of the screen empty.
 */
@Composable
fun InfoScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current

    val instagramLabel = stringResource(R.string.info_instagram)
    val instagramUrl = stringResource(R.string.info_instagram_url)
    val xLabel = stringResource(R.string.info_x)
    val xUrl = stringResource(R.string.info_x_url)
    val githubLabel = stringResource(R.string.info_github)
    val githubUrl = stringResource(R.string.info_github_url)
    val websiteLabel = stringResource(R.string.info_website)
    val websiteUrl = stringResource(R.string.info_website_url)
    val tagline = stringResource(R.string.app_tagline)

    Box(modifier.fillMaxSize().background(c.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            // ---------------------------------------------------------- header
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
                    "CREDITS",
                    color = c.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.2.sp,
                    maxLines = 1
                )
            }

            // balances the block vertically — one developer, two flex spacers
            Spacer(Modifier.weight(1f))

            // ---------------------------------------------------------- identity row
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(96.dp)
                        .background(c.surfaceVariant, RoundedCornerShape(12.dp))
                ) {
                    TileWord(
                        text = "K",
                        color = c.accent,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.fillMaxHeight()) {
                    Text(
                        "Kaizenly",
                        color = c.cream,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        tagline,
                        color = c.muted,
                        fontSize = 13.sp,
                        maxLines = 2
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // ---------------------------------------------------------- link cards
            // Blockit's grid: outer corners 24 dp, inner corners 12 dp, 6 dp gaps.
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().height(120.dp)) {
                    InfoCard(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        label = instagramLabel,
                        corner = InfoCardCorner.TopLeft,
                        onOpen = { openUrl(context, instagramUrl) }
                    )
                    Spacer(Modifier.width(6.dp))
                    InfoCard(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        label = xLabel,
                        corner = InfoCardCorner.TopRight,
                        onOpen = { openUrl(context, xUrl) }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().height(120.dp)) {
                    InfoCard(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        label = githubLabel,
                        corner = InfoCardCorner.BottomLeft,
                        onOpen = { openUrl(context, githubUrl) }
                    )
                    Spacer(Modifier.width(6.dp))
                    InfoCard(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        label = websiteLabel,
                        corner = InfoCardCorner.BottomRight,
                        onOpen = { openUrl(context, websiteUrl) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // ---------------------------------------------------------- divider
            // Blockit's AboutDividerTile: 6 dp squares, 9 of them, centred.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(9) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(c.outline.copy(alpha = 0.55f))
                    )
                    if (it < 8) Spacer(Modifier.width(5.dp))
                }
            }

            // keeps "kaizenly <version>" at the very bottom, like Blockit
            Spacer(Modifier.weight(1f))

            // ---------------------------------------------------------- version
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "kaizenly ${BuildConfig.VERSION_NAME}",
                    color = c.muted,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }
}

/** Corner style for a link card, from Blockit's `ShapeAppearance.Corner.*` styles. */
private enum class InfoCardCorner {
    TopLeft, TopRight, BottomLeft, BottomRight
}

/**
 * A single link card in Blockit's HapticCard style: surfaceVariant fill, the
 * outer corner at `large_corner` (24 dp) and the inner corners at
 * `small_corner` (12 dp), with the label centred in Google-Sans-Bold.
 */
@Composable
private fun InfoCard(
    corner: InfoCardCorner,
    label: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current

    val large = 24.dp
    val small = 12.dp
    val shape = when (corner) {
        InfoCardCorner.TopLeft -> RoundedCornerShape(large, small, small, small)
        InfoCardCorner.TopRight -> RoundedCornerShape(small, large, small, small)
        InfoCardCorner.BottomLeft -> RoundedCornerShape(small, small, small, large)
        InfoCardCorner.BottomRight -> RoundedCornerShape(small, small, large, small)
    }

    PressScale(onClick = onOpen) { m ->
        Box(
            modifier
                .then(m)
                .background(c.surfaceVariant, shape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = c.cream,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}
