package com.kaizenly.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.R
import com.kaizenly.app.core.CenturyCelebration
import com.kaizenly.app.core.HUNDRED_DAY_STREAK
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.TimeUtils
import com.kaizenly.app.data.SessionRepository
import com.kaizenly.app.ui.components.KaizenBottomSheet
import com.kaizenly.app.ui.components.PixelFont
import com.kaizenly.app.ui.components.SheetArtCard
import com.kaizenly.app.ui.components.SheetPrimaryButton
import com.kaizenly.app.ui.components.SheetTitleBody
import com.kaizenly.app.ui.components.rememberKaizenHaptics
import com.kaizenly.app.ui.theme.LocalKaizenColors
import com.kaizenly.app.ui.theme.LocalKaizenHaptics
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class TowerData(
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val totalMinutes: Int = 0,
    val totalDays: Int = 0,
    val avgMinutesPerDay: Int = 0,
    val bestDayMinutes: Int = 0,
    val reserves: Int = 0,
    val days: List<TowerDay> = emptyList(),
    val bestDayDate: String? = null,
    val todayMet: Boolean = false,
)

data class TowerDay(
    val date: String,
    val sessions: Int,
    val minutes: Int,
    val repaired: Boolean,
    val isFirstBlock: Boolean,
)

/**
 * The Tower screen rebuilt from blockit's `_activity_tower.xml` + `it.mirko.widget.n2`:
 *  - Fullscreen `colorSurface` container
 *  - Top bar (height 68 dp): `towerRecordPill` (40 dp radius) with back arrow, optional scrolled count,
 *    and reserve blocks; plus 46x68 dp `?` help button (opens "The Tower" explainer sheet)
 *  - Header:
 *      - If streak == 0: 24x24 dp accent square (`towerEmptyDot`) + "Place your first block" (16 sp)
 *      - If streak > 0: Large tile count + "DAYS IN A ROW" (11 sp bold letterSpacing 0.2)
 *  - Visual floors (`towerFloors`): 7 blocks per floor (1 floor = 1 week), bottom to top
 *  - 2x2 stats grid footer:
 *      - BEST DAY: 84 dp card, 24 sp bold time, "BEST DAY" (9 sp letterSpacing 0.14)
 *      - TOTAL TIME: 84 dp card, 24 sp bold time, "TOTAL TIME" (9 sp)
 *      - AVG MIN/DAY: 84 dp card, 24 sp bold time, "AVG MIN/DAY" (9 sp)
 *      - TALLEST TOWER: 84 dp card, 24 sp bold streak, "TALLEST TOWER" (9 sp)
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun TowerScreen(
    visible: Boolean,
    transitionProgress: Float,
    morphSourceBounds: Rect?,
    morphStreak: Int,
    onTargetPillBounds: (Rect) -> Unit,
    onBack: () -> Unit,
    onGiftGranted: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val c = LocalKaizenColors.current
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    val context = LocalContext.current
    val prefs = remember { Prefs.get(context) }
    val repo = remember { SessionRepository(context) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // Seed with the morph streak so the opening frame (and the century-gift
    // shower) never flashes a misleading empty "0" while the 366 days load.
    var data by remember { mutableStateOf(TowerData(streak = morphStreak)) }
    var showHelp by remember { mutableStateOf(false) }
    var showReserves by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf<TowerDay?>(null) }
    var bestDayScrollOffset by remember { mutableIntStateOf(0) }
    var targetPillBounds by remember { mutableStateOf<Rect?>(null) }
    var celebration by remember { mutableStateOf<CenturyCelebration?>(null) }
    var showGift by remember { mutableStateOf(false) }
    val rainAnim = remember { Animatable(0f) }
    val rain by snapshotFlow { rainAnim.value }.collectAsState(initial = 0f)

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        val all = repo.allSessions()
        val dayGroups = all.groupBy { it.day }
        val dayMinutes = dayGroups.mapValues { (_, sessions) ->
            (sessions.sumOf { it.actualSeconds } / 60).toInt()
        }
        val todayKey = TimeUtils.dayKey()
        val fiveMinuteSince = prefs.streakFiveMinuteSince
        var repairedDays = prefs.repairedStreakDays
        fun eligibleDayKeys(repaired: Set<String>) =
            (dayMinutes.keys.filter { day ->
                towerDayQualifies(
                    date = day,
                    minutes = dayMinutes[day] ?: 0,
                    fiveMinuteSince = fiveMinuteSince,
                    repaired = day in repaired,
                )
            } + repaired).toSet()

        val repairCandidates = findTowerRepairCandidates(
            dayMinutes = dayMinutes,
            repairedDates = repairedDays,
            fiveMinuteSince = fiveMinuteSince,
            today = todayKey,
        )
        val availableReserves = calculateTowerReserves(
            eligibleDayKeys(repairedDays),
            repairedDays,
            todayKey,
        )
        if (repairCandidates.isNotEmpty() && repairCandidates.size - availableReserves <= 1) {
            val updatedRepairs = repairedDays.toMutableSet()
            for (day in repairCandidates.asReversed()) {
                val remaining = calculateTowerReserves(
                    eligibleDayKeys(updatedRepairs),
                    updatedRepairs,
                    todayKey,
                )
                if (remaining <= 0) break
                updatedRepairs.add(day)
            }
            if (updatedRepairs != repairedDays) {
                prefs.repairedStreakDays = updatedRepairs
                repairedDays = updatedRepairs
            }
        }

        fun dayQualifies(day: String): Boolean {
            return towerDayQualifies(
                date = day,
                minutes = dayMinutes[day] ?: 0,
                fiveMinuteSince = fiveMinuteSince,
                repaired = day in repairedDays,
            )
        }

        fun dayQualifiesFromSessions(day: String): Boolean =
            towerDayQualifies(
                date = day,
                minutes = dayMinutes[day] ?: 0,
                fiveMinuteSince = fiveMinuteSince,
                repaired = false,
            )

        val todayMet = dayQualifies(todayKey)
        val yesterdayKey = shiftDayKey(todayKey, -1)
        val lastStreakDate = when {
            todayMet -> todayKey
            yesterdayKey?.let(::dayQualifies) == true -> yesterdayKey
            else -> null
        }
        val streakDates = mutableListOf<String>()
        var cursor = lastStreakDate
        while (cursor != null && dayQualifies(cursor)) {
            streakDates.add(0, cursor)
            cursor = shiftDayKey(cursor, -1)
        }
        while (streakDates.isNotEmpty() && !dayQualifiesFromSessions(streakDates.first())) {
            streakDates.removeAt(0)
        }
        val currentStreak = streakDates.size

        // Century milestones: the 100-day Tower pays +10 once; 200/300 are
        // decoration only (rain + banner). Stored as a milestone number so a
        // re-import cannot replay a celebration (2026-11-18).
        val event = prefs.celebrateCentury(currentStreak)
        if (event != null) {
            celebration = event
            showGift = true
            onGiftGranted()
            delay(900)
            val showerMs = 2600 + (event.milestone / HUNDRED_DAY_STREAK - 1) * 400L
            rainAnim.animateTo(1f, tween(showerMs.toInt(), easing = LinearEasing))
            rainAnim.snapTo(0f)
            showGift = false
        }

        val towerDays = streakDates.mapIndexed { index, day ->
            val daySessions = dayGroups[day].orEmpty()
            TowerDay(
                date = day,
                sessions = daySessions.size,
                minutes = dayMinutes[day] ?: 0,
                repaired = day in repairedDays && !dayQualifiesFromSessions(day),
                isFirstBlock = index == 0,
            )
        }
        val recordedTowerDays = towerDays.filter { it.sessions > 0 }
        val totalMinutes = towerDays.sumOf { it.minutes }
        val totalDays = recordedTowerDays.size
        val avgMin = if (totalDays > 0) totalMinutes / totalDays else 0
        val bestDay = recordedTowerDays.maxByOrNull { it.minutes }
        val bestDayMin = bestDay?.minutes ?: 0
        val eligibleDates = (dayMinutes.keys.filter(::dayQualifies) + repairedDays).toSet()
        val reserves = calculateTowerReserves(eligibleDates, repairedDays, todayKey)

        val savedBestStreak = prefs.bestStreak
        val bestStreak = maxOf(savedBestStreak, currentStreak)
        if (bestStreak > savedBestStreak) {
            prefs.bestStreak = bestStreak
        }

        data = TowerData(
            streak = currentStreak,
            bestStreak = bestStreak,
            totalMinutes = totalMinutes,
            totalDays = totalDays,
            avgMinutesPerDay = avgMin,
            bestDayMinutes = bestDayMin,
            reserves = reserves,
            days = towerDays,
            bestDayDate = bestDay?.date,
            todayMet = todayMet,
        )
    }

    BackHandler(enabled = visible) {
        if (selectedDay != null) {
            selectedDay = null
        } else if (showReserves) {
            showReserves = false
        } else if (showHelp) {
            showHelp = false
        } else {
            onBack()
        }
    }

    val transitionInteraction = remember { MutableInteractionSource() }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(c.background.copy(alpha = transitionProgress.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = transitionInteraction,
                indication = null,
                onClick = {},
            )
    ) {
            val scrollState = rememberScrollState()

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .then(TowerFillViewportModifier(maxHeight))
                    .padding(top = 120.dp, bottom = 40.dp)
                    .graphicsLayer {
                        alpha = ((transitionProgress - 0.12f) / 0.88f).coerceIn(0f, 1f)
                        translationY = 90.dp.toPx() * (1f - transitionProgress)
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top total / empty badge
                if (data.streak <= 0) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .background(c.accent, RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = "Place your first block",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.01.sp,
                        color = c.cream,
                        textAlign = TextAlign.Center
                    )
                } else {
                    TowerDigitDisplay(
                        text = data.streak.toString(),
                        height = 130.dp,
                        maxCellSize = 24.dp,
                        color = if (data.todayMet) c.accent else c.cream,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 48.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "DAYS IN A ROW",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                        color = c.creamVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(28.dp))

                // Tower Floors (7 blocks per row)
                if (data.streak > 0) {
                    val floors = maxOf(1, (data.streak + 6) / 7)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        for (floor in (floors - 1) downTo 0) {
                            val bestDayIndex = data.days.indexOfFirst { it.date == data.bestDayDate }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .padding(vertical = 3.dp)
                                    .onGloballyPositioned { coordinates ->
                                        if (bestDayIndex >= 0 && floor == bestDayIndex / 7) {
                                            bestDayScrollOffset =
                                                (coordinates.positionInParent().y + scrollState.value -
                                                    with(density) { 110.dp.toPx() }).roundToInt()
                                        }
                                    }
                            ) {
                                // Floor label for every 6th floor (blockit: `(floor + 1) * 7`)
                                val floorNumber = (floor + 1) * 7
                                if ((floor + 1) % 6 == 0) {
                                    Text(
                                        text = floorNumber.toString(),
                                        fontSize = 10.sp,
                                        color = c.creamVariant,
                                        modifier = Modifier.width(32.dp),
                                        textAlign = TextAlign.Center
                                    )
                                } else {
                                    Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                                        Box(
                                            Modifier
                                                .size(width = 8.dp, height = 2.dp)
                                                .background(c.surfaceVariant)
                                        )
                                    }
                                }

                                Spacer(Modifier.width(8.dp))

                                for (col in 0 until 7) {
                                    val blockIndex = floor * 7 + col
                                    val day = data.days.getOrNull(blockIndex)
                                    val isToday = day?.date == TimeUtils.dayKey()
                                    val tileModifier = Modifier
                                        .padding(3.dp)
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(
                                            when {
                                                isToday -> c.accent
                                                day != null -> c.cream
                                                else -> c.surfaceVariant.copy(alpha = 0.4f)
                                            }
                                        )
                                    val accessibleTile = if (day == null) {
                                        tileModifier
                                    } else {
                                        tileModifier
                                            .combinedClickable(
                                                onClick = {
                                                    if (hapticsEnabled) haptics.tap()
                                                },
                                                onLongClick = {
                                                    if (hapticsEnabled) haptics.tap()
                                                    selectedDay = day
                                                }
                                            )
                                            .semantics {
                                                contentDescription = buildString {
                                                    append(formatTowerDate(day.date))
                                                    if (day.repaired) {
                                                        append(", repaired day")
                                                    } else {
                                                        append(", ${day.sessions} sessions, ${day.minutes} minutes")
                                                    }
                                                }
                                            }
                                    }

                                    Box(accessibleTile)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(28.dp))

                // User-requested divider above the stat cards. The decompiled
                // `_activity_tower.xml` has no divider element here (see session-summary), so this
                // is a visual addition matching the supplied Blockit screenshot, not source-backed.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(1.dp)
                        .background(c.cream.copy(alpha = 0.12f))
                )

                Spacer(Modifier.height(20.dp))

                // 2x2 Stats Grid Footer (_activity_tower.xml `towerStatsFooter`)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    // Row 1: BEST DAY & TOTAL TIME
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TowerStatCard(
                            value = formatTowerMinutes(data.bestDayMinutes),
                            label = "BEST DAY",
                            valueColor = c.cream,
                            modifier = Modifier.weight(1f),
                            onClick = data.bestDayDate?.let {
                                {
                                    if (hapticsEnabled) haptics.tap()
                                    scope.launch {
                                        scrollState.animateScrollTo(
                                            bestDayScrollOffset.coerceIn(0, scrollState.maxValue)
                                        )
                                    }
                                }
                            }
                        )
                        TowerStatCard(
                            value = formatTowerMinutes(data.totalMinutes),
                            label = "TOTAL TIME",
                            valueColor = c.cream,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Row 2: AVG MIN/DAY & TALLEST TOWER
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TowerStatCard(
                            value = data.avgMinutesPerDay.toString(),
                            label = "AVG MIN/DAY",
                            valueColor = c.cream,
                            modifier = Modifier.weight(1f)
                        )
                        TowerStatCard(
                            value = data.bestStreak.toString(),
                            label = "TALLEST TOWER",
                            valueColor = c.accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

            }

            if (data.days.size > 7 && scrollState.maxValue > 0) {
                TowerScrollScrubber(
                    scrollState = scrollState,
                    floorCount = (data.days.size + 6) / 7,
                )
            }

            // Shared badge→pill morph layer — port of Blockit `HomeActivity.b2(float f)`
            // (f: 0 = home badge, 1 = settled pill). The home streak badge itself is the morph
            // element: its rect lerps badge→pill, radius = height/2, it stays fully opaque, sits
            // BEHIND the pill content (m0 case 1 inserts it at `towerTopBar`'s index), and is
            // removed at f >= 0.999. Badge content (dot + number) fades out with 1 - 1.8f.
            val srcBounds = morphSourceBounds
            val dstBounds = targetPillBounds
            if (srcBounds != null && dstBounds != null && transitionProgress < 0.999f) {
                val f = transitionProgress.coerceIn(0f, 1f)
                val morphLeft = srcBounds.left + (dstBounds.left - srcBounds.left) * f
                val morphTop = srcBounds.top + (dstBounds.top - srcBounds.top) * f
                val morphWidth = srcBounds.width + (dstBounds.width - srcBounds.width) * f
                val morphHeight = srcBounds.height + (dstBounds.height - srcBounds.height) * f
                Box(
                    Modifier
                        .offset { IntOffset(morphLeft.roundToInt(), morphTop.roundToInt()) }
                        .requiredSize(
                            width = with(density) { morphWidth.toDp() },
                            height = with(density) { morphHeight.toDp() },
                        )
                        .clip(RoundedCornerShape(percent = 50))
                        .background(c.surfaceBright),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        Modifier
                            .padding(horizontal = 12.dp)
                            .graphicsLayer {
                                alpha = (1f - 1.8f * f).coerceIn(0f, 1f)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(c.cream.copy(alpha = 0.6f))
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = morphStreak.toString(),
                            color = c.cream,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Top Bar (Float above scroll view, padding 16 dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(68.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Record Pill (40 dp radius). Port of Blockit `HomeActivity.b2(f)`: while the
                // shared badge→pill morph runs (f < 0.999) the real pill background stays
                // transparent and only the growing badge is visible; the pill content fades in
                // with (f - 0.72) / 0.28. At f >= 0.999 the pill paints its own surface.
                val pillContentAlpha = ((transitionProgress - 0.72f) / 0.28f).coerceIn(0f, 1f)
                Row(
                    Modifier
                        .weight(1f)
                        .height(68.dp)
                        .clip(RoundedCornerShape(40.dp))
                        .background(
                            if (transitionProgress >= 0.999f) c.surfaceBright
                            else Color.Transparent
                        )
                        .onGloballyPositioned {
                            targetPillBounds = it.boundsInRoot()
                            onTargetPillBounds(it.boundsInRoot())
                        }
                        .padding(start = 6.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Back button
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .graphicsLayer { alpha = pillContentAlpha }
                            .clickable {
                                if (hapticsEnabled) haptics.tap()
                                onBack()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_left),
                            contentDescription = "Back",
                            tint = c.cream,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    // Pill streak digit. Blockit (`n2.b()`) always populates `towerBarNumber`
                    // (setAlpha 1.0f) — the digit is always present in the pill regardless of
                    // scroll; only the morph fade (pillContentAlpha) gates it during the open
                    // transition. Kaizenly's earlier scroll-gated crossfade hid it at scroll 0.
                    TowerDigitDisplay(
                        text = data.streak.toString(),
                        height = 36.dp,
                        maxCellSize = 7.dp,
                        color = c.cream,
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .padding(vertical = 1.dp)
                            .graphicsLayer { alpha = pillContentAlpha }
                    )

                    // Reserve blocks box — matches Blockit `_activity_tower.xml` `towerReserve`:
                    // `reserve_box_bg` (24dp radius, #1f000000), padding 10/7dp, end margin 12dp;
                    // leading `ic_reserve` 16dp (6dp gap); three 12dp `f2` two-tone blocks with 4dp
                    // start margins (filled alpha 1.0, empty alpha 0.4).
                    Row(
                        Modifier
                            .padding(end = 12.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .graphicsLayer { alpha = pillContentAlpha }
                            .background(Color(0x1F000000))
                            .clickable {
                                if (hapticsEnabled) haptics.tap()
                                showReserves = true
                            }
                            .semantics {
                                contentDescription = "${data.reserves} reserve blocks available. Show reserve details."
                            }
                            .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_reserve),
                            contentDescription = null,
                            tint = c.creamVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        for (i in 0 until 3) {
                            TowerReserveBlock(
                                filled = i < data.reserves,
                                accent = c.accent,
                                variant = c.creamVariant,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .size(12.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))

                // Help Button '?'
                Box(
                    Modifier
                        .size(width = 46.dp, height = 68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .graphicsLayer {
                            alpha = ((transitionProgress - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        }
                        .background(c.surfaceBright)
                        .clickable {
                            if (hapticsEnabled) haptics.tap()
                            showHelp = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "?",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.creamVariant
                    )
                }
            }

            // Century celebration — original Kaizenly art: a light rain shower
            // over the Tower plus a short banner. The 100-day milestone also
            // grants +10 parachutes (already credited when data loaded); later
            // centuries are decoration only.
            if (showGift) {
                val miles = celebration?.milestone ?: HUNDRED_DAY_STREAK
                val coins = celebration?.parachutes ?: 0
                val century = miles / HUNDRED_DAY_STREAK
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val drops = 60 + century * 12
                        for (i in 0 until drops) {
                            val seed = ((i * 47) % 101) / 101f
                            val x = ((seed * 1.3f + 0.1f) % 1f) * w
                            val speed = 0.55f + (((i * 13) % 9) / 20f)
                            val y = ((rain * speed + seed) % 1f) * h
                            val len = 14f + ((i * 7) % 10).toFloat()
                            drawLine(
                                color = c.cream.copy(alpha = 0.32f * (0.35f + 0.65f * rain)),
                                start = Offset(x, y),
                                end = Offset(x - 5f, y + len),
                                strokeWidth = 1.4f
                            )
                        }
                    }
                    Column(
                        Modifier
                            .graphicsLayer { alpha = (1f - rain * 0.75f).coerceIn(0f, 1f) }
                            .clip(RoundedCornerShape(24.dp))
                            .background(c.surfaceVariant.copy(alpha = 0.94f))
                            .padding(horizontal = 28.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "$miles DAYS",
                            color = c.accent,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (coins > 0) "+$coins parachutes" else "Another century complete",
                            color = c.cream,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Tower Info Bottom Sheet
            TowerHelpSheet(
                visible = showHelp,
                onDismiss = { showHelp = false }
            )
            TowerReserveSheet(
                visible = showReserves,
                reserves = data.reserves,
                onDismiss = { showReserves = false }
            )
            TowerDaySheet(
                day = selectedDay,
                onDismiss = { selectedDay = null }
            )
    }
}

private class TowerFillViewportModifier(
    private val viewportHeight: Dp,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val content = measurable.measure(
            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        )
        val topSpace = (viewportHeight.roundToPx() - content.height).coerceAtLeast(0)
        val height = content.height + topSpace

        return layout(constraints.maxWidth, height) {
            content.placeRelative(0, topSpace)
        }
    }
}

@Composable
private fun TowerReserveBlock(
    filled: Boolean,
    accent: Color,
    variant: Color,
    modifier: Modifier = Modifier,
) {
    // Port of Blockit `it.mirko.widget.f2`: a square-in-square (0 corner radius). Filled draws a
    // white outer square with an accent inner square inset 30% per side; empty draws the variant
    // colour blended 62%/30% toward white for outer/inner. Caller applies 1.0/0.4 view alpha.
    val outer = if (filled) Color.White else variant.blendTowardWhite(0.62f)
    val inner = if (filled) accent else variant.blendTowardWhite(0.30f)
    Box(modifier.graphicsLayer { alpha = if (filled) 1f else 0.4f }) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = size.minDimension * 0.3f
            drawRect(color = outer)
            drawRect(
                color = inner,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2f, size.height - inset * 2f),
            )
        }
    }
}

private fun Color.blendTowardWhite(fraction: Float): Color = Color(
    red = red + (1f - red) * fraction,
    green = green + (1f - green) * fraction,
    blue = blue + (1f - blue) * fraction,
    alpha = alpha,
)

@Composable
private fun TowerStatCard(
    value: String,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val c = LocalKaizenColors.current
    Box(
        modifier
            .height(84.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.surfaceBright)
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = value,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.14.sp,
                color = c.creamVariant
            )
        }
    }
}

@Composable
private fun TowerScrollScrubber(
    scrollState: ScrollState,
    floorCount: Int,
) {
    val haptics = rememberKaizenHaptics()
    val hapticsEnabled = LocalKaizenHaptics.current
    var activeSide by remember { mutableIntStateOf(0) }
    var activeLevel by remember { mutableIntStateOf(1) }
    var showLevel by remember { mutableStateOf(false) }

    fun scrubTo(y: Float, height: Float, side: Int) {
        val fraction = (y / height).coerceIn(0f, 1f)
        val target = (fraction * scrollState.maxValue).roundToInt()
        val level = (floorCount - (fraction * (floorCount - 1)).roundToInt()).coerceIn(1, floorCount)
        if (level != activeLevel && hapticsEnabled) haptics.tap()
        activeLevel = level
        activeSide = side
        showLevel = true
        scrollState.dispatchRawDelta((target - scrollState.value).toFloat())
    }

    Box(Modifier.fillMaxSize()) {
        listOf(Alignment.CenterStart, Alignment.CenterEnd).forEachIndexed { index, alignment ->
            Box(
                Modifier
                    .align(alignment)
                    .padding(top = 100.dp, bottom = 80.dp)
                    .width(40.dp)
                    .fillMaxHeight()
                    .pointerInput(scrollState.maxValue, floorCount) {
                        detectVerticalDragGestures(
                            onDragStart = { position ->
                                scrubTo(position.y, size.height.toFloat(), index)
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                scrubTo(change.position.y, size.height.toFloat(), index)
                            },
                            onDragEnd = { showLevel = false },
                            onDragCancel = { showLevel = false },
                        )
                    }
            )
        }

        if (showLevel) {
            Box(
                Modifier
                    .align(if (activeSide == 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LocalKaizenColors.current.surfaceBright)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = activeLevel.toString(),
                    color = LocalKaizenColors.current.cream,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TowerHelpSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val c = LocalKaizenColors.current

    KaizenBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        // Decorative bricks card
        SheetArtCard {
            Canvas(Modifier.size(width = 120.dp, height = 70.dp)) {
                val blockW = size.width / 5f
                val blockH = size.height / 3f
                val gap = 3.dp.toPx()
                for (r in 0 until 3) {
                    for (col in 0 until 4) {
                        val isAccent = (r + col) % 3 == 0
                        drawRoundRect(
                            color = if (isAccent) c.accent else c.cream.copy(alpha = 0.7f),
                            topLeft = Offset(col * blockW + (if (r % 2 == 1) blockW / 2f else 0f), r * blockH),
                            size = Size(blockW - gap, blockH - gap),
                            cornerRadius = CornerRadius(2.dp.toPx())
                        )
                    }
                }
            }
        }

        SheetTitleBody(
            title = "The Tower",
            body = "Every day with at least five minutes of session lays a block. Seven blocks make a floor, and the floors become your tower. If you skip a day the tower falls: a reserve block can save it.\n\nReach day one hundred and you will find a surprise."
        )

        Spacer(Modifier.height(24.dp))

        SheetPrimaryButton(
            text = "Got it",
            onClick = onDismiss
        )
    }
}

@Composable
private fun TowerReserveSheet(
    visible: Boolean,
    reserves: Int,
    onDismiss: () -> Unit,
) {
    val c = LocalKaizenColors.current

    KaizenBottomSheet(visible = visible, onDismiss = onDismiss) {
        SheetArtCard {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) { index ->
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (index < reserves) c.accent else c.creamVariant.copy(alpha = 0.25f)
                            )
                    )
                }
            }
        }
        SheetTitleBody(
            title = "Reserve blocks",
            body = "Every 10 days in a row you earn a reserve block (up to 3). If you miss a day, a reserve block repairs the tower on its own and your streak survives. When they run out, only a parachute can save the fall. If the tower falls completely, your reserves start over from zero."
        )
        Spacer(Modifier.height(24.dp))
        SheetPrimaryButton(text = "Got it", onClick = onDismiss)
    }
}

@Composable
private fun TowerDaySheet(
    day: TowerDay?,
    onDismiss: () -> Unit,
) {
    if (day == null) return
    KaizenBottomSheet(visible = true, onDismiss = onDismiss) {
        SheetTitleBody(
            title = formatTowerDate(day.date),
            body = buildString {
                append(
                    if (day.repaired) {
                        "Repaired day · the tower held up"
                    } else {
                        "${day.sessions} sessions · ${day.minutes} minutes"
                    }
                )
                if (day.isFirstBlock) append("\n\n« This is where it all began »")
            }
        )
        Spacer(Modifier.height(24.dp))
        SheetPrimaryButton(text = "Done", onClick = onDismiss)
    }
}

@Composable
private fun TowerDigitDisplay(
    text: String,
    height: Dp,
    maxCellSize: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val maxCellPx = with(LocalDensity.current) { maxCellSize.toPx() }
    Canvas(modifier.height(height)) {
        val columns = text.length * 4 - 1
        if (columns <= 0) return@Canvas
        val cell = minOf(maxCellPx, size.height / 5f, size.width / columns)
        val glyphWidth = columns * cell
        // Left-aligned inside its allocated pill space (Blockit renders the number at the
        // left side of the pill, cells edge-to-edge with no intra-cell gaps).
        val left = 0f
        val top = (size.height - 5f * cell) / 2f
        text.forEachIndexed { index, character ->
            val glyph = PixelFont.glyphs[character] ?: return@forEachIndexed
            glyph.forEachIndexed { row, pattern ->
                pattern.forEachIndexed { column, bit ->
                    if (bit == '1') {
                        drawRect(
                            color = color,
                            topLeft = Offset(
                                left + (index * 4 + column) * cell,
                                top + row * cell,
                            ),
                            size = Size(cell, cell)
                        )
                    }
                }
            }
        }
    }
}

internal fun towerDayQualifies(
    date: String,
    minutes: Int,
    fiveMinuteSince: String,
    repaired: Boolean,
): Boolean {
    if (repaired) return true
    val requiredMinutes = if (date >= fiveMinuteSince) 5 else 1
    return minutes >= requiredMinutes
}

internal fun shiftDayKey(day: String, amount: Int): String? {
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day) ?: return null
    val calendar = Calendar.getInstance().apply {
        time = date
        add(Calendar.DAY_OF_YEAR, amount)
    }
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
}

internal fun calculateTowerReserves(
    eligibleDates: Set<String>,
    repairedDates: Set<String>,
    today: String,
): Int {
    if (eligibleDates.isEmpty()) return 3
    var reserves = 3
    var consecutiveDays = 0
    val lastEligibleDate = eligibleDates.maxOrNull() ?: return reserves
    var cursor = eligibleDates.minOrNull() ?: return reserves
    var count = 0
    while (cursor <= today && count < 36_600) {
        if (cursor in eligibleDates) {
            consecutiveDays++
            if (consecutiveDays % 10 == 0) reserves = minOf(3, reserves + 1)
            if (cursor in repairedDates && reserves > 0) {
                reserves--
                consecutiveDays = 0
            }
        } else if (cursor < lastEligibleDate) {
            reserves = 3
            consecutiveDays = 0
        }
        cursor = shiftDayKey(cursor, 1) ?: break
        count++
    }
    return reserves
}

internal fun findTowerRepairCandidates(
    dayMinutes: Map<String, Int>,
    repairedDates: Set<String>,
    fiveMinuteSince: String,
    today: String,
): List<String> {
    val missedDates = mutableListOf<String>()
    var cursor = shiftDayKey(today, -1) ?: return emptyList()
    var foundPriorDay = false
    for (index in 0 until 5) {
        if (
            towerDayQualifies(
                cursor,
                dayMinutes[cursor] ?: 0,
                fiveMinuteSince,
                cursor in repairedDates,
            )
        ) {
            foundPriorDay = true
            break
        }
        missedDates.add(cursor)
        cursor = shiftDayKey(cursor, -1) ?: return emptyList()
    }
    if (missedDates.isEmpty() || !foundPriorDay) return emptyList()

    repeat(3_660) {
        val qualifies = towerDayQualifies(
            cursor,
            dayMinutes[cursor] ?: 0,
            fiveMinuteSince,
            cursor in repairedDates,
        )
        if (!qualifies) return emptyList()
        if (
            towerDayQualifies(
                cursor,
                dayMinutes[cursor] ?: 0,
                fiveMinuteSince,
                repaired = false,
            )
        ) {
            return missedDates
        }
        cursor = shiftDayKey(cursor, -1) ?: return emptyList()
    }
    return emptyList()
}

private fun formatTowerDate(day: String): String {
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day) ?: return day
    return SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(date)
}

private fun formatTowerMinutes(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (h <= 0) "${m}m" else "${h}h ${m}m"
}
