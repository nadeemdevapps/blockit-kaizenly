package com.kaizenly.app.core

import java.time.LocalDate

/**
 * Which streak nudge to post. Ported from blockit's
 * `it.mirko.timer.StreakReminderReceiver.a()` audience check, with Kaizenly's own copy
 * resolved later in `engine/Reminders.kt`.
 */
enum class StreakAudience {
    /** Nothing to say. */
    NONE,

    /** No session ever, installed at least a day ago, invite never sent. */
    FIRST_BLOCK,

    /** The tower fell: the last qualifying day is older than a week. */
    RESTART,

    /** A normal evening nudge. */
    NORMAL,
}

const val DAY_MS = 86_400_000L

/** The evening nudge only counts sessions of at least this many minutes. */
const val REMINDER_QUALIFYING_MINUTES = 5

/**
 * Verified: blockit looks at the newest day with a >= 5 minute session.
 *
 *  - that day is within the last 7 days -> NORMAL, or RESTART when the streak is empty
 *  - no session at all + installed >= 24 h ago + the invite was never sent -> FIRST_BLOCK
 *  - otherwise -> NONE (a lapsed user is not nudged)
 *
 * [lastFiveMinuteDay] is the newest day with at least five minutes, `null` when there
 * is none. All dates are "yyyy-MM-dd".
 */
fun streakReminderVariant(
    lastFiveMinuteDay: String?,
    hasAnySession: Boolean,
    today: String,
    installAgeMs: Long,
    inviteSent: Boolean,
    streakDays: Int,
): StreakAudience {
    if (lastFiveMinuteDay != null && lastFiveMinuteDay >= daysBefore(today, 7)) {
        return if (streakDays > 0) StreakAudience.NORMAL else StreakAudience.RESTART
    }
    if (!hasAnySession && installAgeMs >= DAY_MS && !inviteSent) return StreakAudience.FIRST_BLOCK
    return StreakAudience.NONE
}

/**
 * Verified: blockit reads the reserve count (`a.k()`) to pick the last-chance copy.
 * With no reserve block left, a missed day drops the tower with nothing to catch it.
 */
fun dangerIsLastChance(reserves: Int): Boolean = reserves <= 0

/** `today` shifted by [days], "yyyy-MM-dd"; the input when it cannot be parsed. */
internal fun daysBefore(today: String, days: Int): String = runCatching {
    LocalDate.parse(today).minusDays(days.toLong()).toString()
}.getOrDefault(today)
