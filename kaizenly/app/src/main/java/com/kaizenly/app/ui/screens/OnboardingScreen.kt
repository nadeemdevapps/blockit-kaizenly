package com.kaizenly.app.ui.screens

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kaizenly.app.core.Permissions
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.engine.BlockAccessibilityService
import com.kaizenly.app.ui.components.DottedLine
import com.kaizenly.app.ui.components.PixelNumber
import com.kaizenly.app.ui.components.PixelWordmark
import com.kaizenly.app.ui.components.kaizenClick
import com.kaizenly.app.ui.theme.LocalKaizenColors
import java.util.Locale

private val Paper = Color(0xFFFBECE1)
private val Ink = Color(0xFF201D1A)
private val InkSoft = Color(0xFF6E6862)

private data class BoardingStep(
    val name: String,
    val description: String,
    val icon: ImageVector,
)

private val steps = listOf(
    BoardingStep(
        name = "ACCESSIBILITY",
        description = "Turns the screen off when you leave for an app that isn't in your bag. " +
            "It never reads what is on screen.",
        icon = Icons.Rounded.Accessibility
    ),
    BoardingStep(
        name = "OVERLAY",
        description = "Brings the session back in front of you and keeps the countdown " +
            "above the apps you allowed.",
        icon = Icons.Rounded.Layers
    ),
    BoardingStep(
        name = "NOTIFICATIONS",
        description = "The countdown in your notification shade, and one last nudge " +
            "before a day is lost.",
        icon = Icons.Rounded.NotificationsActive
    ),
    BoardingStep(
        name = "ADMIN",
        description = "A backup lock: if the accessibility service stops, the screen can " +
            "still go dark on its own.",
        icon = Icons.Rounded.AdminPanelSettings
    ),
)

/**
 * Boarding-pass onboarding, recreated from `_activity_onboarding.xml`:
 * a 70/30 ticket with passenger, counter, permission step and emergency stub,
 * torn along the dashed line. Four steps, one system page each.
 */
@Composable
fun OnboardingScreen(
    prefs: Prefs,
    isTour: Boolean = false,
    onFinish: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current
    val haptics = com.kaizenly.app.ui.components.rememberKaizenHaptics()
    var step by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var drag by remember { mutableFloatStateOf(0f) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { tick++ }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val granted = remember(step, tick) { isGranted(context, step) }
    val safeStep = step.coerceIn(0, steps.lastIndex)
    val current = steps[safeStep]

    fun grant() {
        when (safeStep) {
            0 -> context.startActivity(Permissions.accessibilityIntent())
            1 -> context.startActivity(Permissions.overlayIntent(context))
            2 -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !Permissions.hasNotificationPermission(context)
                ) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.startActivity(Permissions.notificationSettingsIntent(context))
                }
            }
            else -> context.startActivity(Permissions.deviceAdminIntent(context))
        }
    }

    fun advance() {
        if (safeStep < steps.lastIndex) {
            step = safeStep + 1
        } else {
            onFinish()
        }
    }

    Box(Modifier.fillMaxSize().background(c.background)) {
        FallingSquares(Modifier.fillMaxSize().padding(0.dp))
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(22.dp))
            PixelWordmark(
                modifier = Modifier.width(132.dp),
                height = 20.dp,
                color = c.cream,
                accent = c.accent
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "thoda behtar, har din",
                color = c.accent,
                fontSize = 11.sp,
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.height(22.dp))

            // ------------------------------------------------------------ ticket
            Box(
                Modifier
                    .fillMaxWidth(0.9f)
                    .widthIn(max = 300.dp)
                    .height(418.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Paper)
            ) {
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(0.72f)
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            Column {
                                Text(
                                    "PASSENGER",
                                    color = InkSoft,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 1.1.sp
                                )
                                Text(
                                    "GUEST",
                                    color = Ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                String.format(Locale.US, "%02d / %02d", safeStep + 1, steps.size),
                                color = c.accentDeep,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.8.sp
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        Column(
                            Modifier.fillMaxWidth().weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, Ink.copy(alpha = 0.16f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    current.icon,
                                    contentDescription = null,
                                    tint = if (granted) c.accentDeep else Ink,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                current.name,
                                color = Ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 2.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                current.description,
                                color = InkSoft,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                Modifier.height(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (granted) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = c.accentDeep,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "GRANTED",
                                        color = c.accentDeep,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 1.4.sp
                                    )
                                }
                            }
                        }

                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (granted) Ink.copy(alpha = 0.08f) else Ink)
                                .kaizenClick(haptics) {
                                    if (granted) advance() else grant()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                when {
                                    !granted && safeStep == 2 -> "ALLOW NOTIFICATIONS"
                                    !granted -> "GRANT"
                                    safeStep < steps.lastIndex -> "NEXT STEP"
                                    else -> "BOARD"
                                },
                                color = if (granted) Ink else Paper,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp
                            )
                        }
                    }

                    // -------------------------------------------------- tear line
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .padding(horizontal = 12.dp)
                            .pointerInput(safeStep) {
                                detectHorizontalDragGestures(
                                    onDragStart = { drag = 0f },
                                    onHorizontalDrag = { change, amount ->
                                        change.consume()
                                        drag += amount
                                    },
                                    onDragEnd = {
                                        if (drag > 52.dp.toPx()) advance()
                                        drag = 0f
                                    },
                                    onDragCancel = { drag = 0f }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        DottedLine(
                            Modifier.fillMaxWidth(),
                            color = if (drag > 0f) c.accentDeep else Ink.copy(alpha = 0.26f),
                            dotSize = 3.dp,
                            gap = 5.dp
                        )
                    }

                    // --------------------------------------------------------- stub
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(0.28f)
                            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "EMERGENCY",
                            color = InkSoft,
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 2.2.sp
                        )
                        Row(
                            Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            com.kaizenly.app.ui.components.ParachuteGlyph(
                                Modifier.size(40.dp),
                                Ink
                            )
                            Spacer(Modifier.width(14.dp))
                            PixelNumber(
                                text = prefs.parachutes.toString(),
                                height = 26.dp,
                                color = Ink,
                                modifier = Modifier.widthIn(min = 26.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(steps.size) { index ->
                                Box(
                                    Modifier
                                        .size(if (index == safeStep) 7.dp else 5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                index < safeStep -> c.accentDeep
                                                index == safeStep -> Ink
                                                else -> Ink.copy(alpha = 0.22f)
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                if (isTour) {
                    "Slide along the dashed line to close the tour"
                } else {
                    "Slide along the dashed line to tear the ticket and board"
                },
                color = c.creamVariant,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                if (isTour) "CLOSE TOUR" else "SKIP FOR NOW",
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                modifier = Modifier
                    .kaizenClick(haptics) { onFinish() }
                    .padding(10.dp)
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}

private fun isGranted(context: Context, step: Int): Boolean = when (step) {
    0 -> Permissions.isAccessibilityEnabled(context, BlockAccessibilityService::class.java)
    1 -> Permissions.hasOverlay(context)
    2 -> Permissions.hasNotificationPermission(context)
    else -> Permissions.isDeviceAdminActive(context)
}
