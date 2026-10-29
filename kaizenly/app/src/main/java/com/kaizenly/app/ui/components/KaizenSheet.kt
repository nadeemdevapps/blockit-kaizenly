package com.kaizenly.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Permissions
import com.kaizenly.app.ui.theme.EaseFast
import com.kaizenly.app.ui.theme.LocalKaizenColors
import kotlinx.coroutines.launch

/**
 * Bottom sheet chrome copied from blockit's `sheet_bg` / `_sheet_section_intro.xml`:
 *  - `colorSurfaceSheet` card, 24 dp top corners only, no elevation shadow
 *  - `BottomSheetDragHandleView` at the top (32 x 4 dp, 12 dp top / 24 dp bottom)
 *  - 24 dp horizontal padding, 24 dp bottom padding
 *  - scrim = dialog window dim (50 %), tap outside dismisses
 *  - slide up 320 ms, slide down 220 ms
 *
 * Every dialog that also exists in blockit is rendered with this composable so the
 * whole app speaks the same sheet language.
 */
@Composable
fun KaizenBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return

    val c = LocalKaizenColors.current
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    val dismissThreshold = with(LocalDensity.current) { 96.dp.toPx() }

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220, easing = EaseFast)),
            exit = fadeOut(tween(180, easing = EaseFast))
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .pointerInput(Unit) {
                        detectTapGestures { onDismiss() }
                    }
            )
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(320, easing = EaseFast)) { it },
            exit = slideOutVertically(tween(220, easing = EaseFast)) { it }
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(c.sheet)
                    .navigationBarsPadding()
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
                        },
                        onDragStopped = { velocity ->
                            if (drag.value > dismissThreshold || velocity > 900f) {
                                onDismiss()
                            }
                            scope.launch {
                                drag.animateTo(0f, tween(220, easing = EaseFast))
                            }
                        }
                    )
                    .padding(bottom = drag.value.toInt().dp)
                    .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
            ) {
                SheetHandle()
                content()
            }
        }
    }
}

@Composable
private fun SheetHandle() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.width(32.dp).height(4.dp)) {
            drawRoundRect(
                color = Color(0xFF7C756D),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
            )
        }
    }
}

/** `_sheet_section_intro.xml`: 120 dp card with 12 dp inset demo art. */
@Composable
fun SheetArtCard(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = LocalKaizenColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.surfaceBright)
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/** Tile art: 5 x 5 pixel shield, the guardian mark used by the accessibility sheet. */
@Composable
fun GuardianTileArt(tint: Color, modifier: Modifier = Modifier) {
    val rows = remember {
        listOf(
            "11111",
            "11111",
            "11111",
            "01110",
            "00100"
        )
    }
    Canvas(modifier.size(60.dp)) {
        val cell = size.minDimension / 5f
        val gap = cell * 0.12f
        for (y in rows.indices) {
            val row = rows[y]
            for (x in row.indices) {
                if (row[x] == '1') {
                    drawRect(
                        color = tint,
                        topLeft = Offset(x * cell + gap, y * cell + gap),
                        size = androidx.compose.ui.geometry.Size(cell - gap * 2f, cell - gap * 2f)
                    )
                }
            }
        }
    }
}

/** `_sheet_section_intro.xml` typography: 19 sp bold title, 6 dp, 14 sp variant body. */
@Composable
fun SheetTitleBody(title: String, body: String) {
    val c = LocalKaizenColors.current
    Text(
        title,
        color = c.cream,
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
    )
    Spacer(Modifier.height(6.dp))
    Text(
        body,
        color = c.creamVariant,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

/** Filled pill button, blockit `Widget.Material3.Button` with 18 dp corners. */
@Composable
fun SheetPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalKaizenColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.cream)
            .pointerInput(Unit) { detectTapGestures { onClick() } },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = c.background, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

/** Blockit `sheetDecline`: text button, 6 dp above nothing else. */
@Composable
fun SheetSecondaryButton(text: String, onClick: () -> Unit) {
    val c = LocalKaizenColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(Unit) { detectTapGestures { onClick() } },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = c.creamVariant, fontSize = 14.sp)
    }
}

/**
 * Accessibility permission sheet mirroring blockit's `_sheet_permission.xml` + `z8.s2`:
 *  - 64x64 dp icon container with `GuardianTileArt` in accent
 *  - 24 sp bold title: "Accessibility"
 *  - 15 sp body copy explaining why Accessibility is required
 *  - 18 dp corner "Grant" primary button (opens Accessibility settings)
 *  - "Display over other apps" button if overlay permission is missing
 *  - "Cancel" secondary button
 */
@Composable
fun AccessibilityPermissionSheet(
    visible: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val c = LocalKaizenColors.current

    KaizenBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Box(
            Modifier
                .size(64.dp)
                .align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center
        ) {
            GuardianTileArt(tint = c.accent)
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "Accessibility",
            color = c.cream,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        Text(
            text = "During a block, if you open an app that isn't on your whitelist, " +
                "kaizenly brings you back to the block screen, so you can't use other apps " +
                "until it ends. It uses Android's Accessibility Service only for this. " +
                "It does not read any screen content or personal data. " +
                "Turn on \"kaizenly — Session block\" on the next screen.",
            color = c.creamVariant,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(24.dp))

        SheetPrimaryButton(
            text = "Grant",
            onClick = {
                onDismiss()
                try {
                    context.startActivity(Permissions.accessibilityIntent())
                } catch (_: Throwable) {
                }
            }
        )

        val hasOverlay = Permissions.hasOverlay(context)
        if (!hasOverlay) {
            Spacer(Modifier.height(10.dp))
            SheetPrimaryButton(
                text = "Display over other apps",
                onClick = {
                    try {
                        context.startActivity(Permissions.overlayIntent(context))
                    } catch (_: Throwable) {
                    }
                }
            )
        }

        Spacer(Modifier.height(6.dp))

        SheetSecondaryButton(
            text = "Cancel",
            onClick = onDismiss
        )
    }
}

