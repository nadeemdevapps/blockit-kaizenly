package com.kaizenly.app.ui.screens

import android.content.Intent
import com.kaizenly.app.core.ToastManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.ui.components.ChuteToken
import com.kaizenly.app.ui.components.PressScale
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.launch

// Restored 2026-11-10 (user correction): the Home profile icon stays —
// only unused rows inside this sheet were meant to go, not the icon.
// Removed rows, 2026-11-10: "Share App" (not possible right now) and the
// Premium + Add-on rows (PremiumScreen is parked with the Premium
// removal). They are commented out in the Rows section below — uncomment
// to restore (re-add the icon import, and the onOpenPremium param for
// the Premium/Add-on rows). "Settings and theme" was wrongly removed in
// the same pass and restored the same day — it is the main entry to
// Settings (DND, theme, haptics, backup, Info), so it stays.
/**
 * Top-anchored profile sheet, mirroring `_sheet_profile.xml`:
 * - gravity = TOP, MATCH_PARENT × WRAP_CONTENT
 * - 24 dp side padding, bottom 24 dp
 * - 24 dp **bottom** corners only (sheet_bg_top)
 * - **No scrim** (clearFlags FLAG_DIM_BEHIND)
 * - Bottom handle: 28 dp frame with 36 × 5 dp bar, α 0.5
 * - Content scrolls
 * - PASSENGER eyebrow, avatar + masked account (single `•  •  •  •  •  •` string)
 * - Rows: Settings and theme · Take the tour again · How to get parachutes
 * - Account block: signed in → Exit / Delete account (no sign-in button:
 *   the app has no account)
 * - Legal line
 * - Row press: 0.955/90ms → 1.0/240ms Overshoot(2.4)
 */
@Composable
fun ProfileSheet(
    prefs: Prefs,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTour: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val context = LocalContext.current
    var drag by remember { mutableFloatStateOf(0f) }
    var parachuteHelp by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val isSignedIn = remember { prefs.displayName.trim().isNotEmpty() }

    // "Share App" row removed 2026-11-10 (not possible right now) — this
    // stays so the row can come back with one uncomment in the Rows section.
    fun share() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Kaizenly — thoda behtar, har din. Focus sessions that actually hold."
            )
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share App"))
        } catch (_: Throwable) {
            ToastManager.show("Nothing to share with")
        }
    }

    // Top-anchored sheet, no scrim (blockit clears FLAG_DIM_BEHIND)
    Box(Modifier.fillMaxSize()) {
        // Tap outside dismisses, exactly like the dialog's cancel-on-touch-outside.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
        )
        Column(
            Modifier
                .fillMaxWidth()
                .offset(y = drag.dp)
                .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                .background(c.sheet)
                .statusBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp)
                .verticalScroll(scrollState)
        ) {
            // PASSENGER eyebrow
            Text(
                "PASSENGER",
                color = c.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.6.sp,
                modifier = Modifier.padding(start = 6.dp)
            )
            Spacer(Modifier.height(12.dp))

            // Avatar + name/email or mask
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(c.cream),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Person,
                        contentDescription = null,
                        tint = c.background,
                        modifier = Modifier.size(42.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                val name = prefs.displayName.trim()
                if (name.isEmpty()) {
                    // Single 6-dot mask string (blockit uses one TextView with "•  •  •  •  •  •")
                    Text(
                        "•  •  •  •  •  •",
                        color = c.creamVariant,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp
                    )
                } else {
                    Column {
                        Text(
                            name,
                            color = c.cream,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        // No "Guest passenger" line - blockit hides email when empty
                    }
                }
            }
            Spacer(Modifier.height(24.dp))

            // Rows — removed 2026-11-10 (user decision): "Share App" (not
            // possible right now) and the Premium + Add-on rows
            // (PremiumScreen is parked with the Premium removal). To restore
            // a row, uncomment it below + re-add its icon import (and the
            // onOpenPremium param for the Premium/Add-on rows).
            ProfileRow("Settings and theme", Icons.Rounded.Settings, onOpenSettings)
            Spacer(Modifier.height(6.dp))
            // ProfileRow("Share App", Icons.Rounded.Share, ::share)
            // Spacer(Modifier.height(6.dp))
            ProfileRow("Take the tour again", Icons.Rounded.Timeline, onOpenTour)
            Spacer(Modifier.height(6.dp))
            ProfileChuteRow("How to get parachutes") { parachuteHelp = true }
            // if (!premium) {
            //     ProfileRow("Premium", Icons.Rounded.WorkspacePremium) { onOpenPremium(0) }
            //     Spacer(Modifier.height(6.dp))
            // }
            // ProfileRow("Add-on", Icons.Rounded.GridView) { onOpenPremium(1) }

            Spacer(Modifier.height(24.dp))

            // Account block: signed in → Exit / Delete account. There is no
            // sign-in button — the app has no account.
            if (isSignedIn) {
                // Signed in: Exit + Delete account (18dp radius, 12dp apart)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Exit - outlined, ic_exit
                    PressScale(onClick = {
                        prefs.displayName = ""
                        onDismiss()
                    }) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(c.surfaceVariant)
                                .border(1.5.dp, c.cream.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.ExitToApp,
                                    contentDescription = null,
                                    tint = c.cream,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Exit",
                                    color = c.cream,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    // Delete account - error outline
                    PressScale(onClick = {
                        // TODO: show confirmation dialog
                        ToastManager.show("Delete account confirmation needed")
                    }) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(c.surfaceVariant)
                                .border(1.5.dp, Color.Red.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteForever,
                                    contentDescription = null,
                                    tint = Color.Red,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Delete account",
                                    color = Color.Red,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Legal line - Privacy Policy · Terms of Service
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PressScale(onClick = {
                    // TODO: open real privacy policy
                    ToastManager.show("Privacy Policy opens in browser")
                }) {
                    Text(
                        "Privacy Policy",
                        color = c.creamVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(6.dp)
                    )
                }
                Text("·", color = c.creamVariant, fontSize = 12.sp)
                PressScale(onClick = {
                    // TODO: open real terms
                    ToastManager.show("Terms of Service opens in browser")
                }) {
                    Text(
                        "Terms of Service",
                        color = c.creamVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(6.dp)
                    )
                }
            }

            // Bottom handle (appended by z8/s.java): 28 dp frame, 36 × 5 dp bar, α 0.5.
            // Only this bar drags the sheet; the content above scrolls.
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .draggable(
                        state = rememberDraggableState { delta ->
                            drag = (drag + delta).coerceAtLeast(0f)
                        },
                        orientation = Orientation.Vertical,
                        onDragStopped = {
                            if (drag > 90f) onDismiss() else drag = 0f
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .width(36.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(2.5.dp))
                        .background(c.cream.copy(alpha = 0.5f))
                )
            }

            Spacer(Modifier.navigationBarsPadding())
        }

        ParachuteHelpSheet(
            prefs = prefs,
            visible = parachuteHelp,
            onDismiss = { parachuteHelp = false }
        )
    }
}

@Composable
private fun ProfileRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current

    // Whole row press scale: 0.955/90ms → 1.0/240ms Overshoot(2.4)
    PressScale(onClick = {
        if (hapticsEnabled) haptics.tap()
        onClick()
    }) { m ->
        Box(
            m
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceVariant)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = c.cream, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(16.dp))
                Text(label, color = c.cream, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Same row chrome, with the app's own parachute glyph instead of an icon. */
@Composable
private fun ProfileChuteRow(
    label: String,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current

    PressScale(onClick = {
        if (hapticsEnabled) haptics.tap()
        onClick()
    }) { m ->
        Box(
            m
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceVariant)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChuteToken(
                    modifier = Modifier.size(22.dp),
                    background = c.cream,
                    glyph = c.background
                )
                Spacer(Modifier.width(16.dp))
                Text(label, color = c.cream, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
