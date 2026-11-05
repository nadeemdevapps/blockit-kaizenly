package com.kaizenly.app.core

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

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

    /** 0..2. Free users are pinned to bag 0 (verified: d8.h.d()). */
    var activeBag: Int
        get() {
            val bag = sp.getInt(K_ACTIVE_BAG, 0)
            if (bag < 0 || bag >= MAX_BAGS) return 0
            return if (bag > 0 && !premium) 0 else bag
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

    /** Verified free/premium split: first 3 bag entries free, all 6 with bag_six_owned. */
    fun allowedBagPackages(bag: Int = activeBag): List<String> =
        slots(bag).take(if (sixthSlotOwned) SLOTS_PER_BAG else FREE_SLOTS).filter { it.isNotBlank() }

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

    var parachutes: Int
        get() {
            val count = sp.getInt(K_PARACHUTE_COUNT, 0)
            val sig = sp.getString(K_PARACHUTE_SIG, null) ?: return count.also { writeParachutes(it) }
            return if (sig == signParachutes(count)) count else 0.also { writeParachutes(0) }
        }
        set(value) {
            val safe = value.coerceIn(0, 99)
            writeParachutes(safe)
        }

    private fun writeParachutes(count: Int) {
        sp.edit()
            .putInt(K_PARACHUTE_COUNT, count)
            .putString(K_PARACHUTE_SIG, signParachutes(count))
            .apply()
    }

    fun consumeParachute(): Boolean {
        val current = parachutes
        if (current <= 0) return false
        parachutes = current - 1
        return true
    }

    private fun signParachutes(count: Int): String = try {
        val key = ByteArray(KEY_A.size) { i -> (KEY_A[i].toInt() xor KEY_B[i % KEY_B.size].toInt()).toByte() }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        mac.doFinal("parachute:$count".toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format(Locale.US, "%02x", it) }
    } catch (_: Exception) {
        "unsupported"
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
        sp.edit().putInt("routine_minutes_$bag", minutes.coerceIn(5, 720)).apply()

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

    /** Routine 1..3 each use their own bag when this setting is on (premium). */
    var routineOwnBag: Boolean
        get() = sp.getBoolean(K_ROUTINE_OWN_BAG, false)
        set(value) = sp.edit().putBoolean(K_ROUTINE_OWN_BAG, value).apply()

    /** Verified `k4.e.c`: switches the bag for a routine, remembering the one in hand. */
    fun applyRoutineBag(routine: Int) {
        if (!routineOwnBag || !premium) return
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
        const val FREE_SLOTS = 3
        const val MAX_BAGS = 3
        const val MAX_SETTINGS_PASSES = 3
        const val SETTINGS_PASS_MS = 60_000L
        const val FREE_MAX_MINUTES = 180
        const val PREMIUM_MAX_MINUTES = 720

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

        // Not a security boundary: tamper resistance only, same idea as a checksum.
        private val KEY_A = "kaizenly.parachute".toByteArray(Charsets.UTF_8)
        private val KEY_B = byteArrayOf(19, 7, 42, 91, 3, 55, 12, 77, 34, 9, 61, 25, 88, 14, 6, 70, 31)

        @Volatile
        private var instance: Prefs? = null

        fun get(context: Context): Prefs =
            instance ?: synchronized(this) {
                instance ?: Prefs(context).also { instance = it }
            }
    }
}
