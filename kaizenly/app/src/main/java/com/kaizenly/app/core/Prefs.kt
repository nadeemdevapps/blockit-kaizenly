package com.kaizenly.app.core

import android.content.Context
import android.content.SharedPreferences

/**
 * Single source of truth for persisted user state.
 *
 * Deliberately simple (SharedPreferences) because the block engine must read state from
 * an AccessibilityService and a foreground Service, both of which can be killed and revived
 * at any moment.
 */
class Prefs private constructor(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- onboarding

    var onboardingDone: Boolean
        get() = sp.getBoolean(K_ONBOARDING, false)
        set(value) = sp.edit().putBoolean(K_ONBOARDING, value).apply()

    var displayName: String
        get() = sp.getString(K_NAME, "") ?: ""
        set(value) = sp.edit().putString(K_NAME, value).apply()

    // ---------------------------------------------------------------- bags

    /** 0..2. All three bags are free in the initial version. */
    var activeBag: Int
        get() {
            val bag = sp.getInt(K_ACTIVE_BAG, 0)
            if (bag < 0 || bag >= MAX_BAGS) return 0
            return bag
        }
        set(value) = sp.edit().putInt(K_ACTIVE_BAG, value.coerceIn(0, MAX_BAGS - 1)).apply()

    /**
     * Raw bag list, exactly 6 entries, empty strings preserved.
     * blockit stores this `#`-joined and allows only the first 3 entries on the free plan,
     * so slot positions matter — never compact this list.
     */
    fun slots(bag: Int): List<String> {
        val raw = sp.getString(keyWhitelist(bag), "") ?: ""
        val list = if (raw.isEmpty()) mutableListOf() else raw.split(SEP).toMutableList()
        while (list.size < SLOTS_PER_BAG) list.add("")
        return list.take(SLOTS_PER_BAG)
    }

    /** Non-empty bag entries in slot order (for UI lists and pickers). */
    fun whitelist(bag: Int): List<String> = slots(bag).filter { it.isNotBlank() }

    fun setWhitelist(bag: Int, packages: Collection<String>) {
        val padded = packages.take(SLOTS_PER_BAG).toMutableList()
        while (padded.size < SLOTS_PER_BAG) padded.add("")
        sp.edit().putString(keyWhitelist(bag), padded.joinToString(SEP)).apply()
    }

    fun setSlot(bag: Int, index: Int, pkg: String) {
        val list = slots(bag).toMutableList()
        if (index !in list.indices) return
        list[index] = pkg
        sp.edit().putString(keyWhitelist(bag), list.joinToString(SEP)).apply()
    }

    /** All 6 bag entries are free in the initial version. */
    fun allowedBagPackages(bag: Int = activeBag): List<String> =
        slots(bag).take(SLOTS_PER_BAG).filter { it.isNotBlank() }

    // ---------------------------------------------------------------- session

    var sessionEndAt: Long
        get() = sp.getLong(K_SESSION_END, 0L)
        set(value) = sp.edit().putLong(K_SESSION_END, value).apply()

    var sessionStartAt: Long
        get() = sp.getLong(K_SESSION_START, 0L)
        set(value) = sp.edit().putLong(K_SESSION_START, value).apply()

    var sessionPlannedMinutes: Int
        get() = sp.getInt(K_SESSION_MIN, 0)
        set(value) = sp.edit().putInt(K_SESSION_MIN, value).apply()

    /** The originally planned end of the current leg (blockit: LEG_END_IN_MILLIS). */
    var sessionLegEndAt: Long
        get() = sp.getLong(K_SESSION_LEG_END, 0L)
        set(value) = sp.edit().putLong(K_SESSION_LEG_END, value).apply()

    /** Remaining seconds as last written by the ticker (blockit: SECONDS_TO_END). */
    var sessionSecondsToEnd: Int
        get() = sp.getInt(K_SESSION_SECONDS, 0)
        set(value) = sp.edit().putInt(K_SESSION_SECONDS, value).apply()

    // ---------------------------------------------------------------- settings pass

    var settingsPassUntil: Long
        get() = sp.getLong(K_SETTINGS_UNTIL, 0L)
        set(value) = sp.edit().putLong(K_SETTINGS_UNTIL, value).apply()

    var settingsPassCount: Int
        get() = sp.getInt(K_SETTINGS_COUNT, 0)
        set(value) = sp.edit().putInt(K_SETTINGS_COUNT, value).apply()

    var settingsPassFor: Long
        get() = sp.getLong(K_SETTINGS_FOR, 0L)
        set(value) = sp.edit().putLong(K_SETTINGS_FOR, value).apply()

    var protectionBroke: Boolean
        get() = sp.getBoolean(K_PROTECTION_BROKE, false)
        set(value) = sp.edit().putBoolean(K_PROTECTION_BROKE, value).apply()

    /** true while a settings pass is valid for [sessionStart]. Verified: j9.a.k(). */
    fun hasSettingsPass(sessionStart: Long): Boolean =
        settingsPassFor == sessionStart && System.currentTimeMillis() < settingsPassUntil

    /** Remaining settings passes in this session. Verified: j9.a.g(). */
    fun settingsPassesLeft(sessionStart: Long): Int {
        val used = if (settingsPassFor == sessionStart) settingsPassCount else 0
        return (MAX_SETTINGS_PASSES - used).coerceAtLeast(0)
    }

    /** Consume one 60 s settings pass. Verified: j9.a.g(). */
    fun openSettingsPass(sessionStart: Long): Boolean {
        if (hasSettingsPass(sessionStart)) return true
        val left = settingsPassesLeft(sessionStart)
        if (left <= 0) return false
        settingsPassUntil = System.currentTimeMillis() + SETTINGS_PASS_MS
        settingsPassCount = MAX_SETTINGS_PASSES - left + 1
        settingsPassFor = sessionStart
        return true
    }

    /** True when the user left the session through a parachute instead of the clock. */
    var sessionUsedParachute: Boolean
        get() = sp.getBoolean(K_SESSION_PARACHUTE, false)
        set(value) = sp.edit().putBoolean(K_SESSION_PARACHUTE, value).apply()

    /** Epoch ms when the current 30-minute break ends (0 = the session is not paused). */
    var sessionBreakUntil: Long
        get() = sp.getLong(K_SESSION_BREAK_UNTIL, 0L)
        set(value) = sp.edit().putLong(K_SESSION_BREAK_UNTIL, value).apply()

    /** Remaining session millis frozen when the break started (manual sessions). */
    var sessionBreakRemainingMs: Long
        get() = sp.getLong(K_SESSION_BREAK_REMAINING, 0L)
        set(value) = sp.edit().putLong(K_SESSION_BREAK_REMAINING, value).apply()

    /** Total break millis used by the current session, so stats skip the paused time. */
    var sessionBreakTotalMs: Long
        get() = sp.getLong(K_SESSION_BREAK_TOTAL, 0L)
        set(value) = sp.edit().putLong(K_SESSION_BREAK_TOTAL, value).apply()

    /** Routine index that started the live session, -1 when the user started it from home. */
    var sessionRoutineBag: Int
        get() = sp.getInt(K_SESSION_ROUTINE, -1)
        set(value) = sp.edit().putInt(K_SESSION_ROUTINE, value).apply()

    // ---------------------------------------------------------------- premium
    // Retired 2026-11-10: Premium was removed (user decision) — DND and the
    // custom card are free for everyone now, so nothing gates on this flag
    // anymore. The stored value is kept only so old backups that carry it
    // still import cleanly.

    var premium: Boolean
        get() = sp.getBoolean(K_PREMIUM, false)
        set(value) = sp.edit().putBoolean(K_PREMIUM, value).apply()

    var soundsOwned: Boolean
        get() = sp.getBoolean(K_SOUNDS, false)
        set(value) = sp.edit().putBoolean(K_SOUNDS, value).apply()

    var sixthSlotOwned: Boolean
        get() = sp.getBoolean(K_SIXTH, false)
        set(value) = sp.edit().putBoolean(K_SIXTH, value).apply()

    // ---------------------------------------------------------------- parachutes

    /**
     * A brand-new install starts with [DEFAULT_PARACHUTES] on board so the very
     * first run can already cover a long session: a session over 3 hours needs
     * one parachute, and holding +15 for a second hour needs one on board too.
     * The starter grant is written once, on the first read, so it cannot be
     * collected twice; from then on the balance is earned (see [ParachuteStreak])
     * and spent.
     */
    var parachutes: Int
        get() {
            val count = sp.getInt(K_PARACHUTE_COUNT, DEFAULT_PARACHUTES)
            val sig = sp.getString(K_PARACHUTE_SIG, null) ?: return count.also { writeParachutes(it) }
            return if (ParachuteSigner.verifyParachutes(count, sig)) count else 0.also { writeParachutes(0) }
        }
        set(value) {
            val safe = value.coerceIn(0, MAX_PARACHUTES)
            writeParachutes(safe)
        }

    private fun writeParachutes(count: Int) {
        sp.edit()
            .putInt(K_PARACHUTE_COUNT, count)
            .putString(K_PARACHUTE_SIG, ParachuteSigner.signParachutes(count))
            .apply()
    }

    fun consumeParachute(): Boolean {
        val current = parachutes
        if (current <= 0) return false
        parachutes = current - 1
        return true
    }

    /** Current signature, for backup export. */
    fun parachuteSignature(): String = ParachuteSigner.signParachutes(parachutes)

    /**
     * Highest century already celebrated (0, 100, 200 …). The old boolean
     * `hundred_gift_given` is migrated to 100 on first read so the +10 gift
     * cannot be collected twice after an update.
     */
    var centuryMilestone: Int
        get() {
            val stored = sp.getInt(K_CENTURY_MILESTONE, -1)
            if (stored >= 0) return stored
            val migrated = if (sp.getBoolean(K_HUNDRED_GIFT_GIVEN, false)) {
                HUNDRED_DAY_STREAK
            } else 0
            sp.edit().putInt(K_CENTURY_MILESTONE, migrated).apply()
            return migrated
        }
        set(value) = sp.edit().putInt(K_CENTURY_MILESTONE, value.coerceAtLeast(0)).apply()

    /**
     * Celebrate the next complete century in [towerStreak]. Only the 100-day
     * milestone pays [HUNDRED_DAY_GIFT]; 200/300 are decoration only. Returns
     * null when this century was already celebrated.
     */
    fun celebrateCentury(towerStreak: Int): CenturyCelebration? {
        val milestone = centuryMilestoneFor(towerStreak)
        if (milestone < HUNDRED_DAY_STREAK || milestone <= centuryMilestone) return null
        centuryMilestone = milestone
        val gift = parachuteGiftForMilestone(milestone)
        if (gift > 0) parachutes = parachutes + gift
        return CenturyCelebration(milestone, gift)
    }

    // ------------------------------------------------- parachute streak (free rewards)

    /**
     * Consecutive qualifying days for the parachute reward. A qualifying day
     * has at least one session of [PARACHUTE_QUALIFYING_SECONDS] actual
     * focus. The read applies the gap rule: a run whose last qualifying day
     * is older than yesterday reads as 0, even though the stored value only
     * changes on the next qualifying session. Tower reserves never save it.
     */
    val parachuteStreak: Int
        get() {
            val (streak, lastDay) = parachuteStreakRaw
            return effectiveParachuteStreak(streak, lastDay, TimeUtils.dayKey())
        }

    /** Raw stored streak, for backup export only (may read stale after a miss). */
    val parachuteStreakStored: Int
        get() = parachuteStreakRaw.first

    /** Last qualifying day ("yyyy-MM-dd"), for backup export only. */
    val parachuteStreakLastDay: String
        get() = parachuteStreakRaw.second

    /** Current streak signature, for backup export. */
    fun parachuteStreakSignature(): String =
        ParachuteSigner.signStreak(parachuteStreakRaw.first, parachuteStreakRaw.second)

    private var parachuteStreakRaw: Pair<Int, String>
        get() {
            val streak = sp.getInt(K_PARACHUTE_STREAK, 0)
            val lastDay = sp.getString(K_PARACHUTE_STREAK_DAY, "") ?: ""
            val sig = sp.getString(K_PARACHUTE_STREAK_SIG, null)
                ?: return Pair(streak, lastDay).also { writeParachuteStreak(it) }
            return if (ParachuteSigner.verifyStreak(streak, lastDay, sig)) Pair(streak, lastDay)
            else Pair(0, "").also { writeParachuteStreak(Pair(0, "")) }
        }
        set(value) = writeParachuteStreak(value)

    private fun writeParachuteStreak(state: Pair<Int, String>) {
        val safe = state.first.coerceAtLeast(0)
        sp.edit()
            .putInt(K_PARACHUTE_STREAK, safe)
            .putString(K_PARACHUTE_STREAK_DAY, state.second)
            .putString(K_PARACHUTE_STREAK_SIG, ParachuteSigner.signStreak(safe, state.second))
            .apply()
    }

    /** Restore a verified streak state from a backup (already fail-closed). */
    fun importParachuteStreak(streak: Int, lastDay: String) {
        writeParachuteStreak(streak.coerceAtLeast(0) to lastDay)
    }

    /**
     * Record a finished session's actual focus seconds. Grants the parachute
     * award when the day qualifies. Returns the award granted (0 when the
     * session was too short or today was already counted).
     */
    fun recordParachuteSession(actualSeconds: Long, now: Long = System.currentTimeMillis()): Int {
        if (actualSeconds < PARACHUTE_QUALIFYING_SECONDS) return 0
        val today = TimeUtils.dayKey(now)
        val advanced = advanceParachuteStreak(
            parachuteStreakRaw.first,
            parachuteStreakRaw.second,
            today
        ) ?: return 0
        parachuteStreakRaw = advanced
        val award = parachuteAwardForStreakDay(advanced.first)
        if (award > 0) parachutes = parachutes + award
        return award
    }

    // ---------------------------------------------------------------- routines

    fun routineEnabled(bag: Int): Boolean = sp.getBoolean("routine_enabled_$bag", false)

    fun setRoutineEnabled(bag: Int, enabled: Boolean) =
        sp.edit().putBoolean("routine_enabled_$bag", enabled).apply()

    fun routineName(bag: Int): String = sp.getString("routine_name_$bag", "") ?: ""

    fun setRoutineName(bag: Int, name: String) =
        sp.edit().putString("routine_name_$bag", name).apply()

    /** Calendar day numbers 1..7 (Sunday..Saturday). An empty stored value means every day. */
    fun routineDays(bag: Int): Set<Int> {
        val raw = sp.getString("routine_days_$bag", "") ?: ""
        if (raw.isEmpty()) return setOf(1, 2, 3, 4, 5, 6, 7)
        return raw.split('#').mapNotNull { it.toIntOrNull() }.filter { it in 1..7 }.toSet()
    }

    fun setRoutineDays(bag: Int, days: Set<Int>) =
        sp.edit().putString("routine_days_$bag", days.sorted().joinToString("#")).apply()

    fun routineMinutes(bag: Int): Int = sp.getInt("routine_minutes_$bag", 60)

    fun setRoutineMinutes(bag: Int, minutes: Int) =
        sp.edit().putInt("routine_minutes_$bag", minutes.coerceIn(5, PREMIUM_MAX_MINUTES)).apply()

    fun routineHour(bag: Int): Int = sp.getInt("routine_hour_$bag", 0)

    fun routineMinute(bag: Int): Int = sp.getInt("routine_minute_$bag", 0)

    fun setRoutineTime(bag: Int, hour: Int, minute: Int) =
        sp.edit().putInt("routine_hour_$bag", hour).putInt("routine_minute_$bag", minute).apply()

    // ---------------------------------------------------------------- settings

    var dndDuringSession: Boolean
        get() = sp.getBoolean(K_DND, false)
        set(value) = sp.edit().putBoolean(K_DND, value).apply()

    /** Interruption filter in force before the block silenced the phone (-1 = none). */
    var dndPreviousFilter: Int
        get() = sp.getInt(K_DND_PREV, -1)
        set(value) = sp.edit().putInt(K_DND_PREV, value).apply()

    var haptics: Boolean
        get() = sp.getBoolean(K_HAPTICS, true)
        set(value) = sp.edit().putBoolean(K_HAPTICS, value).apply()

    var keepScreenOn: Boolean
        get() = sp.getBoolean(K_SCREEN_ON, true)
        set(value) = sp.edit().putBoolean(K_SCREEN_ON, value).apply()

    var lastSeenVersion: Int
        get() = sp.getInt(K_LAST_VERSION, 0)
        set(value) = sp.edit().putInt(K_LAST_VERSION, value).apply()

    /** 0 = follow system, 1 = light, 2 = dark. Verified ThemeSelector modes. */
    var themeMode: Int
        /** blockit defaults to light on a fresh install (`dark_mode == false` → 1). */
        get() = sp.getInt(K_THEME_MODE, 1)
        set(value) = sp.edit().putInt(K_THEME_MODE, value.coerceIn(0, 2)).apply()

    var streakReminders: Boolean
        get() = sp.getBoolean(K_STREAK_REMINDERS, true)
        set(value) = sp.edit().putBoolean(K_STREAK_REMINDERS, value).apply()

    /** Verified: blockit `first_block_invite_sent` — the first-block nudge fires once. */
    var streakInviteSent: Boolean
        get() = sp.getBoolean(K_STREAK_INVITE_SENT, false)
        set(value) = sp.edit().putBoolean(K_STREAK_INVITE_SENT, value).apply()

    /** Routine 1..3 each use their own bag when this setting is on (free). */
    var routineOwnBag: Boolean
        get() = sp.getBoolean(K_ROUTINE_OWN_BAG, false)
        set(value) = sp.edit().putBoolean(K_ROUTINE_OWN_BAG, value).apply()

    /** Verified `k4.e.c`: switches the bag for a routine, remembering the one in hand. */
    fun applyRoutineBag(routine: Int) {
        if (!routineOwnBag) return
        if (routine !in 0 until MAX_BAGS) return
        val current = activeBag.coerceIn(0, MAX_BAGS - 1)
        if (current == routine) return
        if (bagBeforeRoutine !in 0 until MAX_BAGS) bagBeforeRoutine = current
        activeBag = routine
    }

    /** Verified `k4.e.I`: the bag in hand comes back when the routine session ends. */
    fun restorePendingBag() {
        val previous = bagBeforeRoutine
        if (previous !in 0 until MAX_BAGS) return
        bagBeforeRoutine = -1
        activeBag = previous
    }

    var bagBeforeRoutine: Int
        get() = sp.getInt(K_BAG_BEFORE_ROUTINE, -1)
        set(value) = sp.edit().putInt(K_BAG_BEFORE_ROUTINE, value).apply()

    /** Last selected routine tab + bag, so the screen opens where the user left it. */
    var lastRoutineTab: Int
        get() = sp.getInt(K_ROUTINE_TAB, 0)
        set(value) = sp.edit().putInt(K_ROUTINE_TAB, value.coerceIn(0, 2)).apply()

    var celebrationPending: Boolean
        get() = sp.getBoolean(K_CELEBRATION, false)
        set(value) = sp.edit().putBoolean(K_CELEBRATION, value).apply()

    /** Minutes added with the +15 tile during the current session (0..60). */
    var extendedMinutes: Int
        get() = sp.getInt(K_EXTENDED, 0)
        set(value) = sp.edit().putInt(K_EXTENDED, value.coerceIn(0, 60)).apply()

    /** 0 rain, 1 waves, 2 white noise, 3 city — blockit's pager order. */
    var soundIndex: Int
        get() = sp.getInt(K_SOUND_INDEX, 0).coerceIn(0, 3)
        set(value) = sp.edit().putInt(K_SOUND_INDEX, value.coerceIn(0, 3)).apply()

    /** Verified `session_sound_on`: a new session starts silent until a sound is picked. */
    var soundOn: Boolean
        get() = sp.getBoolean(K_SOUND_ON, false)
        set(value) = sp.edit().putBoolean(K_SOUND_ON, value).apply()

    /** Snapshot for the celebration screen, written when a session closes. */
    var celebrationMinutes: Int
        get() = sp.getInt(K_CELEB_MINUTES, 0)
        set(value) = sp.edit().putInt(K_CELEB_MINUTES, value).apply()

    var celebrationSos: Boolean
        get() = sp.getBoolean(K_CELEB_SOS, false)
        set(value) = sp.edit().putBoolean(K_CELEB_SOS, value).apply()

    // ---------------------------------------------------------------- stats helpers

    var statsLoggedUntil: Long
        get() = sp.getLong(K_STATS_UNTIL, 0L)
        set(value) = sp.edit().putLong(K_STATS_UNTIL, value).apply()

    var streakSince: String
        get() = sp.getString(K_STREAK_SINCE, "") ?: ""
        set(value) = sp.edit().putString(K_STREAK_SINCE, value).apply()

    var bestStreak: Int
        get() = sp.getInt(K_BEST_STREAK, 0)
        set(value) = sp.edit().putInt(K_BEST_STREAK, value).apply()

    var streakFiveMinuteSince: String
        get() = sp.getString(K_STREAK_FIVE_MINUTE_SINCE, null) ?: TimeUtils.dayKey().also {
            sp.edit().putString(K_STREAK_FIVE_MINUTE_SINCE, it).commit()
        }
        set(value) = sp.edit().putString(K_STREAK_FIVE_MINUTE_SINCE, value).apply()

    var repairedStreakDays: Set<String>
        get() = (sp.getString(K_REPAIRED_STREAK_DAYS, "") ?: "")
            .split("#")
            .filter(String::isNotBlank)
            .toSet()
        set(value) = sp.edit()
            .putString(K_REPAIRED_STREAK_DAYS, value.sorted().joinToString("#"))
            .apply()

    companion object {
        private const val NAME = "kaizenly"
        private const val SEP = "\u001F"
        const val SLOTS_PER_BAG = 6
        const val MAX_BAGS = 3
        const val MAX_SETTINGS_PASSES = 3
        const val SETTINGS_PASS_MS = 60_000L
        const val FREE_MAX_MINUTES = 180
        /**
         * Longest session the app accepts: 15 hours. blockit 2.2.7 capped a
         * session at 12 h (720 min); Kaizenly lifts that to 15 h at the user's
         * request. The same ceiling backs the routine duration and the widget
         * preset wheel, so all three stay in step.
         */
        const val PREMIUM_MAX_MINUTES = 900

        /**
         * Parachutes a fresh install starts with. One is enough to unlock a
         * session longer than 3 hours; two leave a spare on board so a second
         * long session (or a +15 hold) does not need a session to be finished
         * first.
         */
        const val DEFAULT_PARACHUTES = 2

        private const val K_ONBOARDING = "onboarding_done"
        private const val K_NAME = "display_name"
        private const val K_ACTIVE_BAG = "active_bag"
        private const val K_SESSION_END = "session_end_at"
        private const val K_SESSION_START = "session_start_at"
        private const val K_SESSION_MIN = "session_planned_minutes"
        private const val K_SESSION_LEG_END = "session_leg_end_at"
        private const val K_SESSION_SECONDS = "session_seconds_to_end"
        private const val K_SESSION_PARACHUTE = "session_used_parachute"
        private const val K_SESSION_BREAK_UNTIL = "session_break_until"
        private const val K_SESSION_BREAK_REMAINING = "session_break_remaining_ms"
        private const val K_SESSION_BREAK_TOTAL = "session_break_total_ms"
        private const val K_SESSION_ROUTINE = "session_routine_bag"
        private const val K_SETTINGS_UNTIL = "settings_pass_until"
        private const val K_SETTINGS_COUNT = "settings_pass_count"
        private const val K_SETTINGS_FOR = "settings_pass_for"
        private const val K_PROTECTION_BROKE = "protection_broke"
        private const val K_PREMIUM = "premium"
        private const val K_SOUNDS = "sounds_owned"
        private const val K_SIXTH = "bag_six_owned"
        private const val K_PARACHUTE_COUNT = "parachute_count"
        private const val K_PARACHUTE_SIG = "parachute_sig"
        private const val K_PARACHUTE_STREAK = "parachute_streak"
        private const val K_PARACHUTE_STREAK_DAY = "parachute_streak_day"
        private const val K_PARACHUTE_STREAK_SIG = "parachute_streak_sig"
        private const val K_HUNDRED_GIFT_GIVEN = "hundred_gift_given"
        private const val K_CENTURY_MILESTONE = "century_milestone"
        private const val K_DND = "dnd_during_session"
        private const val K_DND_PREV = "dnd_previous_filter"
        private const val K_HAPTICS = "haptics"
        private const val K_SCREEN_ON = "keep_screen_on"
        private const val K_LAST_VERSION = "last_seen_version"
        private const val K_STATS_UNTIL = "stats_logged_until"
        private const val K_STREAK_SINCE = "streak_since"
        private const val K_BEST_STREAK = "best_streak"
        private const val K_STREAK_FIVE_MINUTE_SINCE = "streak5_since"
        private const val K_REPAIRED_STREAK_DAYS = "repaired_days"
        private const val K_THEME_MODE = "theme_mode"
        private const val K_STREAK_REMINDERS = "streak_reminders"
        private const val K_STREAK_INVITE_SENT = "streak_invite_sent"
        private const val K_ROUTINE_OWN_BAG = "routine_own_bag"
        private const val K_BAG_BEFORE_ROUTINE = "bag_before_routine"
        private const val K_ROUTINE_TAB = "routine_tab"
        private const val K_CELEBRATION = "celebration_pending"
        private const val K_EXTENDED = "extended_minutes"
        private const val K_SOUND_INDEX = "sound_index"
    private const val K_SOUND_ON = "sound_on"
        private const val K_CELEB_MINUTES = "celebration_minutes"
        private const val K_CELEB_SOS = "celebration_sos"

        private fun keyWhitelist(bag: Int) = "whitelist_$bag"

        @Volatile
        private var instance: Prefs? = null

        fun get(context: Context): Prefs =
            instance ?: synchronized(this) {
                instance ?: Prefs(context).also { instance = it }
            }
    }
}
