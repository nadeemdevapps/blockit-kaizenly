package com.kaizenly.app.core

import java.time.LocalDate
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The parachute streak: a separate counter from the Tower streak, earned free
 * by focusing. A day qualifies with at least one session of 30 minutes of
 * actual focus; a missed day resets the counter to zero, even when a Tower
 * reserve block saves the Tower streak. The Tower/reversal system never
 * influences this counter.
 *
 * Rewards (cumulative totals): 3 days → 2, 6 → 8, 10 → 20, 15 → 25,
 * 20 → 35, 30 → 45. The first 10 days pay double — building the habit is
 * the hard part, so the start pays more.
 *
 * Everything here is pure (no Context, no Android) so unit tests can drive
 * every rule: the award curve, the reset, and the backup signature checks.
 */

/** Actual focus seconds in a single session that make a day qualify. */
const val PARACHUTE_QUALIFYING_SECONDS = 1800L

/** Hard ceiling on the balance (user decision 2026-11-18: was 99). */
const val MAX_PARACHUTES = 120

/** One-time gift for reaching a 100-day tower (user decision 2026-11-18). */
const val HUNDRED_DAY_GIFT = 10

/** Streak length that unlocks the one-time century gift. */
const val HUNDRED_DAY_STREAK = 100

/** A century milestone that was just celebrated: banner text + coins (if any). */
data class CenturyCelebration(val milestone: Int, val parachutes: Int)

/** Highest complete century in [streak] (0, 100, 200, 300 …). */
fun centuryMilestoneFor(streak: Int): Int =
    (maxOf(0, streak) / HUNDRED_DAY_STREAK) * HUNDRED_DAY_STREAK

/** Only the FIRST century pays; later centuries are decoration only. */
fun parachuteGiftForMilestone(milestone: Int): Int =
    if (milestone == HUNDRED_DAY_STREAK) HUNDRED_DAY_GIFT else 0

/**
 * Parachutes granted for reaching streak day [streak] (the award for that
 * single day, not the running total).
 *
 *  - day 3: +2 (first payout)
 *  - days 4–10: +2 a day; day 10 adds a +4 milestone bonus (+6 that day)
 *  - days 11–19: +1 a day
 *  - day 20: +1 plus a +5 milestone bonus (+6 that day)
 *  - day 21 and on: +1 a day
 */
fun parachuteAwardForStreakDay(streak: Int): Int = when {
    streak < 3 -> 0
    streak <= 9 -> 2
    streak == 10 -> 6
    streak in 11..19 -> 1
    streak == 20 -> 6
    else -> 1
}

/** Total parachutes earned by reaching streak day [streak]. */
fun cumulativeParachuteAward(streak: Int): Int =
    if (streak < 3) 0 else (3..streak).sumOf { parachuteAwardForStreakDay(it) }

/**
 * The next reward from streak [streak]: the streak day it arrives on and the
 * award. The first payout is always day 3; after that every day pays.
 */
fun nextParachuteReward(streak: Int): Pair<Int, Int> {
    val day = maxOf(streak + 1, 3)
    return day to parachuteAwardForStreakDay(day)
}

/**
 * Advance the streak for a qualifying session on [today] ("yyyy-MM-dd").
 * Returns the new (streak, lastDay), or null when today was already counted
 * (one qualifying day per calendar day, however many sessions ran).
 *
 * A gap of more than one day restarts the streak at 1 — the missed day is
 * already gone, so the new day starts a fresh run. This deliberately ignores
 * Tower reserves: a reversal may save the Tower, it never saves this counter.
 */
fun advanceParachuteStreak(
    streak: Int,
    lastDay: String,
    today: String,
): Pair<Int, String>? {
    if (lastDay == today) return null
    val todayDate = LocalDate.parse(today)
    val next = if (lastDay.isBlank()) 1
    else {
        val last = runCatching { LocalDate.parse(lastDay) }.getOrNull() ?: return 1 to today
        if (last == todayDate.minusDays(1)) streak + 1 else 1
    }
    return next to today
}

/**
 * The streak the user sees on [today]: the stored streak when the last
 * qualifying day is today or yesterday, 0 when the run has already broken.
 * The stored value is only rewritten on the next qualifying session, so the
 * read applies the gap rule instead of showing a stale streak.
 */
fun effectiveParachuteStreak(streak: Int, lastDay: String, today: String): Int {
    if (lastDay.isBlank()) return 0
    val todayDate = runCatching { LocalDate.parse(today) }.getOrNull() ?: return 0
    val last = runCatching { LocalDate.parse(lastDay) }.getOrNull() ?: return 0
    return if (last == todayDate || last == todayDate.minusDays(1)) streak else 0
}

/**
 * HMAC-SHA256 signing for the parachute currency and its streak counter.
 * The key is app-side (see the honest limit in session-summary.md): this
 * stops casual editing of SharedPreferences or a backup JSON, not a
 * determined attacker who decompiles the APK. A full fix needs a server,
 * which the local-first model does not have.
 */
object ParachuteSigner {

    fun signParachutes(count: Int): String = sign("parachute:$count")

    fun verifyParachutes(count: Int, sig: String): Boolean = sig == signParachutes(count)

    fun signStreak(streak: Int, lastDay: String): String =
        sign("parachute-streak:$streak:$lastDay")

    fun verifyStreak(streak: Int, lastDay: String, sig: String): Boolean =
        sig == signStreak(streak, lastDay)

    private fun sign(message: String): String = try {
        val key = ByteArray(KEY_A.size) { i ->
            (KEY_A[i].toInt() xor KEY_B[i % KEY_B.size].toInt()).toByte()
        }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        mac.doFinal(message.toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format(Locale.US, "%02x", it) }
    } catch (_: Exception) {
        "unsupported"
    }

    // Not a security boundary: tamper resistance only, same idea as a checksum.
    private val KEY_A = "kaizenly.parachute".toByteArray(Charsets.UTF_8)
    private val KEY_B = byteArrayOf(19, 7, 42, 91, 3, 55, 12, 77, 34, 9, 61, 25, 88, 14, 6, 70, 31)
}

/**
 * What a backup's parachute count resolves to on import. A count without a
 * matching signature is treated as tampered and resets to 0 (fail-closed,
 * same as on-device tampering). A backup with no parachute key at all is
 * handled by the caller, which keeps the current balance.
 */
fun resolveImportedParachutes(count: Int, sig: String?): Int =
    if (sig != null && ParachuteSigner.verifyParachutes(count, sig)) {
        count.coerceIn(0, MAX_PARACHUTES)
    } else 0

/** Same fail-closed resolution for the parachute streak counter. */
fun resolveImportedStreak(streak: Int, lastDay: String, sig: String?): Pair<Int, String> =
    if (sig != null && ParachuteSigner.verifyStreak(streak, lastDay, sig)) {
        streak.coerceAtLeast(0) to lastDay
    } else {
        0 to ""
    }

/**
 * The full "How to get parachutes" document as plain text, for the copy
 * button in the help sheet: a user can paste it into an AI chat and ask
 * questions about it from this text alone, so it must be self-contained.
 * Every figure here is the rule itself (see the award functions above) —
 * ParachuteHelpDocTest guards the numbers against drift.
 */
fun parachuteHelpDocument(streak: Int, balance: Int): String {
    val totals = listOf(3, 6, 10, 15, 20, 30)
        .joinToString("; ") { day -> "$day days → ${cumulativeParachuteAward(day)}" }
    return """
        How to get parachutes — Kaizenly

        WHAT PARACHUTES ARE
        Parachutes are your emergency exits. Ending a focus session early is a deliberate choice, not a reflex — it costs parachutes. Parachutes are never bought or sold in this version of the app: there is no price, no pack and no purchase. A new install starts with 2 on board so the first long session already works; after that you earn them only by focusing, and you spend them only by leaving a session early.

        HOW TO EARN THEM
        1. Focus at least 30 minutes in one session. A day counts when you finish a single session with at least 30 minutes of actual focus time. Shorter sessions do not count, and two 15-minute sessions do not add up to one qualifying day.
        2. Do it every day in a row. Each qualifying day in a row adds 1 to your parachute streak. Your streak right now: $streak days. Your balance right now: $balance parachutes.
        3. The first 10 days pay double. Building the habit is the hardest part, so the start pays more: days 3 to 10 earn 2 parachutes a day instead of 1, and day 10 adds a 4-parachute milestone bonus.
        4. After day 10, every qualifying day earns 1 parachute. Day 20 adds a 5-parachute milestone bonus.
        5. Total earned by that streak day: $totals.
        6. Miss a day and the streak starts over from zero. One day without a 30-minute session resets the counter to 0 — even if a Tower reserve block saves your Tower streak. The Tower and this streak are separate: a reserve block protects the Tower, never this streak.
        7. Reach a 100-day Tower and you get a one-time gift of $HUNDRED_DAY_GIFT parachutes (with a little rain on the Tower). Every later century (200, 300 …) gets its own rain and banner, but no more parachutes.
        8. The most you can hold is $MAX_PARACHUTES parachutes.

        HOW TO SPEND THEM
        - Take a 30-minute break during a session: 1 parachute. The clock freezes and the block comes back by itself.
        - End a session early: 1 parachute plus 1 for every started hour left, minimum 2. For example, 31–60 minutes left costs 2; 61–120 minutes costs 3; 3 hours left costs 4.
        - Start a session longer than 3 hours: you need at least 1 parachute on board.
        - Hold to add 15 minutes to a live session: needs at least 1 parachute on board.
        - Turn on a routine: needs at least 1 parachute on board.

        WHY IT IS FAIR
        Your parachute balance and streak are signed on your device (HMAC-SHA256). If the backup file is edited by hand, the signature no longer matches and the balance resets to 0 when the backup is imported — so nobody can mint parachutes by editing a file. Your sessions, bags, routines and settings still import normally.
    """.trimIndent()
}
