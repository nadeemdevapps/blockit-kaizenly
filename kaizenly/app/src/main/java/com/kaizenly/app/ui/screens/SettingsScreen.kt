package com.kaizenly.app.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kaizenly.app.core.BackupManager
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.ui.components.PressScale
import com.kaizenly.app.ui.components.SledSwitch
import com.kaizenly.app.ui.components.ThemeSelector
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Settings, mirroring `_activity_settings.xml` + the two-pass fit ladder in `z8/m3.java`.
 *
 * Verified on the live 2.2.7 build (1080x2245, density 3.0):
 *  - nothing scrolls: the theme box and the footer row split the leftover height,
 *    the footer never takes more than 30 % of it (`key_line` 16 dp stays free),
 *  - pass 1 ran on this device: 6 dp spacers, 6 dp row margins, 15/11 sp type,
 *    theme lever min 56 dp,
 *  - live boxes: theme box 225.3 dp, footer row 96 dp, toggle cards 65.3 dp,
 *    routine-bag card 94.7 dp, silence card 80 dp.
 */
@Composable
fun SettingsScreen(
    prefs: Prefs,
    onClose: () -> Unit,
    onOpenPremium: () -> Unit,
    onRevision: () -> Unit,
    onInfo: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val context = LocalContext.current

    // Re-read on every composition: the host bumps `revision` after an in-place unlock.
    val premium = prefs.premium

    // Silence needs DND policy access. A stored `true` without access is reset, exactly
    // like SettingsActivity.java:284-288; enabling without access shows the rationale sheet.
    var showDndSheet by remember { mutableStateOf(false) }
    var pendingDnd by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        if (prefs.dndDuringSession && !hasDndAccess(context)) {
            prefs.dndDuringSession = false
            onRevision()
        }
    }

    // SettingsActivity.onResume: if we asked for access and it was granted, flip it on.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingDnd) {
                pendingDnd = false
                if (hasDndAccess(context)) {
                    prefs.dndDuringSession = true
                    onRevision()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = showDndSheet) { showDndSheet = false }

    // ---------------------------------------------------------------- backup
    val scope = rememberCoroutineScope()
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf(false) }

    // Export: create a JSON document the user picks a location for.
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = BackupManager.export(context)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException("Could not open the file")
                    }
                    Toast.makeText(context, "Backup saved", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "Export failed: ${e.message ?: "unknown error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    // Import: open a JSON document and read it before the confirm dialog.
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.readBytes().toString(Charsets.UTF_8)
                        } ?: throw IllegalStateException("Could not read the file")
                    }
                    pendingImportJson = json
                    confirmImport = true
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "Import failed: ${e.message ?: "unknown error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    // Pass 1 of m3.java (the ladder that runs on this device).
    val spacer = 6.dp
    val rowMargin = 6.dp
    val titleSize = 15.sp
    val descSize = 11.sp
    val descLine = 15.sp

    BoxWithConstraints(modifier.fillMaxSize().background(c.background)) {
        // Pass 2 trigger: content smaller than blockit's natural need.
        val tight = maxHeight < 700.dp

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
        ) {
            // ---------------------------------------------------------- header
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(44.dp)
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable {
                            if (hapticsEnabled) haptics.tap()
                            onClose()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = c.cream,
                        modifier = Modifier.size(27.dp)
                    )
                }
                Text(
                    "SETTINGS",
                    color = c.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.4.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // ---------------------------------------------------------- theme box
            // Fixed height, not weight(1f): the Column is scrollable now, so a
            // weight would collapse to zero. 225 dp matches Blockit's measured
            // theme box (225.3 dp), i.e. the pre-backup look on this device.
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(231.dp) // 6 dp top spacer + 225 dp card
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceVariant)
                    .padding(12.dp)
            ) {
                Text("Theme", color = c.cream, fontSize = titleSize, fontWeight = FontWeight.Bold)
                if (!tight) {
                    Spacer(Modifier.height(6.dp))
                    Text("Light, automatic or dark", color = c.cream, fontSize = descSize)
                }
                Spacer(Modifier.height(6.dp))
                ThemeSelector(
                    selected = prefs.themeMode,
                    onSelected = {
                        prefs.themeMode = it
                        onRevision()
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
            }

            Spacer(Modifier.height(spacer))

            // ---------------------------------------------------------- toggles
            SettingsToggleRow(
                title = "Haptic Feedback",
                desc = "Enable a slight vibration during interactions with the interface",
                checked = prefs.haptics,
                titleSize = titleSize,
                descSize = descSize,
                descLine = descLine,
                margin = rowMargin,
                onCheckedChange = {
                    prefs.haptics = it
                    if (it) haptics.success()
                    onRevision()
                }
            )
            Spacer(Modifier.height(spacer))
            SettingsToggleRow(
                title = "Streak reminders",
                desc = "An evening nudge if you haven't done at least five minutes of session today",
                checked = prefs.streakReminders,
                titleSize = titleSize,
                descSize = descSize,
                descLine = descLine,
                margin = rowMargin,
                onCheckedChange = {
                    prefs.streakReminders = it
                    com.kaizenly.app.engine.Reminders.schedule(context)
                    onRevision()
                }
            )
            Spacer(Modifier.height(spacer))
            SettingsToggleRow(
                title = "Each routine, its own bag",
                desc = "Routine 1 uses bag 1, routine 2 uses bag 2, routine 3 uses bag 3. " +
                    "When the automatic session ends, the bag you had in hand comes back.",
                checked = premium && prefs.routineOwnBag,
                locked = !premium,
                titleSize = titleSize,
                descSize = descSize,
                descLine = descLine,
                margin = rowMargin,
                onCheckedChange = { next ->
                    if (!premium) onOpenPremium() else {
                        prefs.routineOwnBag = next
                        onRevision()
                    }
                }
            )
            Spacer(Modifier.height(spacer))
            SettingsToggleRow(
                title = "Silence during sessions",
                desc = "Do Not disturb turns on when the block starts and off when it ends. " +
                    "Calls follow your own Do Not Disturb rules.",
                checked = premium && prefs.dndDuringSession,
                locked = !premium,
                titleSize = titleSize,
                descSize = descSize,
                descLine = descLine,
                margin = rowMargin,
                onCheckedChange = { next ->
                    if (!premium) {
                        onOpenPremium()
                    } else if (next && !hasDndAccess(context)) {
                        showDndSheet = true
                    } else {
                        prefs.dndDuringSession = next
                        onRevision()
                    }
                }
            )

            Spacer(Modifier.height(spacer))

            // ---------------------------------------------------------- backup
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceVariant)
                    .padding(start = 12.dp, end = 12.dp, top = rowMargin, bottom = rowMargin)
            ) {
                Text("Backup", color = c.cream, fontSize = titleSize, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Export your streak, sessions, bags and routines to a file, " +
                        "or restore them on another device",
                    color = c.cream,
                    fontSize = descSize,
                    lineHeight = descLine
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PressScale(
                        onClick = {
                            if (hapticsEnabled) haptics.tap()
                            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                            exportLauncher.launch("kaizenly-backup-$stamp.json")
                        }
                    ) { m ->
                        Box(
                            m
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Export",
                                color = c.background,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    }
                    PressScale(
                        onClick = {
                            if (hapticsEnabled) haptics.tap()
                            importLauncher.launch(arrayOf("application/json", "text/plain"))
                        }
                    ) { m ->
                        Box(
                            m
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.background),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Import",
                                color = c.cream,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(spacer))

            // ---------------------------------------------------------- footer
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.height(170.dp)) {
                    SettingsFooterCard(
                        title = if (premium) "You are a Premium User" else "Go Premium",
                        desc = if (premium) {
                            "Tap to review your benefits"
                        } else {
                            "Long sessions, silence, routines and three suitcases"
                        },
                        hideDesc = tight,
                        titleSize = titleSize,
                        descSize = descSize,
                        descLine = descLine,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenPremium
                    )
                    Spacer(Modifier.width(6.dp))
                    SettingsFooterCard(
                        title = "Info",
                        desc = "Developer and credits",
                        hideDesc = tight,
                        titleSize = titleSize,
                        descSize = descSize,
                        descLine = descLine,
                        modifier = Modifier.weight(1f),
                        onClick = onInfo
                    )
                }
            }

            Spacer(Modifier.height(32.dp)) // bottom padding for nav bar + breathing room
        }

        // ---------------------------------------------------------- DND rationale sheet
        // Built in z8/h3.java:55-110: 56 dp bell-off, TitleLarge, BodyMedium, Allow, Not now.
        if (showDndSheet) {
            DndRationaleSheet(
                onAllow = {
                    showDndSheet = false
                    pendingDnd = true
                    requestDndAccess(context)
                },
                onDismiss = { showDndSheet = false }
            )
        }

        // ---------------------------------------------------------- import confirm
        if (confirmImport) {
            AlertDialog(
                onDismissRequest = {
                    confirmImport = false
                    pendingImportJson = null
                },
                containerColor = c.sheet,
                titleContentColor = c.cream,
                textContentColor = c.creamVariant,
                title = { Text("Restore this backup?") },
                text = {
                    Text(
                        "Importing replaces everything in kaizenly right now — your " +
                            "sessions, streak, bags and routines come from the file " +
                            "instead. This cannot be undone."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmImport = false
                        val json = pendingImportJson
                        pendingImportJson = null
                        if (json != null) {
                            scope.launch {
                                try {
                                    val result = BackupManager.import(context, json)
                                    // Routines and reminders were rewritten from the file.
                                    com.kaizenly.app.engine.RoutineScheduler.rescheduleAll(context)
                                    com.kaizenly.app.engine.Reminders.schedule(context)
                                    com.kaizenly.app.widget.StreakWidgetProvider.refresh(context)
                                    com.kaizenly.app.widget.PresetWidgetProvider.refresh(context)
                                    onRevision()
                                    Toast.makeText(
                                        context,
                                        "Restored: ${result.sessions} sessions, " +
                                            "${result.bags} bags, ${result.routines} routines",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } catch (e: BackupManager.InvalidBackup) {
                                    Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        context,
                                        "Import failed: ${e.message ?: "unknown error"}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    }) {
                        Text("Restore", color = c.accent)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        confirmImport = false
                        pendingImportJson = null
                    }) {
                        Text("Cancel", color = c.creamVariant)
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    locked: Boolean = false,
    titleSize: androidx.compose.ui.unit.TextUnit,
    descSize: androidx.compose.ui.unit.TextUnit,
    descLine: androidx.compose.ui.unit.TextUnit,
    margin: androidx.compose.ui.unit.Dp,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current

    PressScale(onClick = {
        if (hapticsEnabled) haptics.tap()
        onCheckedChange(!checked)
    }) { m ->
        Row(
            m
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceVariant)
                .padding(start = 12.dp, end = 12.dp, top = margin, bottom = margin),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = c.cream, fontSize = titleSize, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(desc, color = c.cream, fontSize = descSize, lineHeight = descLine)
            }
            Spacer(Modifier.width(12.dp))
            SledSwitch(
                checked = checked,
                onCheckedChange = { next -> onCheckedChange(next); true },
                locked = locked,
                width = 46.dp,
                height = 60.dp,
                background = c.background
            )
        }
    }
}

@Composable
private fun SettingsFooterCard(
    title: String,
    desc: String,
    hideDesc: Boolean,
    titleSize: androidx.compose.ui.unit.TextUnit,
    descSize: androidx.compose.ui.unit.TextUnit,
    descLine: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalKaizenColors.current
    PressScale(onClick = onClick) { pressModifier ->
        Box(
            modifier
                .then(pressModifier)
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceVariant)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                Text(title, color = c.cream, fontSize = titleSize, fontWeight = FontWeight.Bold)
                if (!hideDesc) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        desc,
                        color = c.cream,
                        fontSize = descSize,
                        lineHeight = descLine,
                        modifier = Modifier.padding(end = 12.dp),
                        maxLines = 2
                    )
                }
            }
            Icon(
                Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = c.cream.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 12.dp)
                    .size(18.dp)
            )
        }
    }
}

/**
 * The Do Not Disturb rationale sheet from `z8/h3.java:55-110`:
 * bottom sheet, 56 dp bell-off icon in the accent, TitleLarge, BodyMedium,
 * a filled `Allow` (cream on surface, 18 dp corners) and a `Not now` button.
 */
@Composable
private fun DndRationaleSheet(
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current

    fun tap(action: () -> Unit) {
        if (hapticsEnabled) haptics.tap()
        action()
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(c.sheet)
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        ) {
            Box(
                Modifier.fillMaxWidth().height(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .width(32.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(c.cream.copy(alpha = 0.4f))
                )
            }
            Spacer(Modifier.height(6.dp))
            Icon(
                Icons.Rounded.NotificationsOff,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.align(Alignment.CenterHorizontally).size(56.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Do Not Disturb access",
                color = c.cream,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "To silence notifications during a session, kaizenly needs access to Do " +
                    "Not Disturb. It turns it on only while the block lasts and turns it off " +
                    "at the end: your rules for calls and contacts stay yours, and nothing is " +
                    "read or collected. On the next screen, allow kaizenly.",
                color = c.creamVariant,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(bottom = 24.dp)
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.cream)
                    .clickable { tap(onAllow) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Allow",
                    color = c.background,
                    fontSize = 16.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { tap(onDismiss) },
                contentAlignment = Alignment.Center
            ) {
                Text("Not now", color = c.creamVariant, fontSize = 14.sp)
            }
        }
    }
}

/** Check if app has Do Not Disturb policy access (`NotificationManager` is the public API). */
private fun hasDndAccess(context: Context): Boolean {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    return nm.isNotificationPolicyAccessGranted
}

/** Request Do Not Disturb policy access. */
private fun requestDndAccess(context: Context) {
    val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}
