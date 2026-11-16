package com.kaizenly.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reminder audience rules, matching blockit `it.mirko.timer.StreakReminderReceiver.a()`:
 * only a recent five-minute day earns a nudge, a brand new install gets the first-block
 * invite once, and a lapsed user is left alone.
 */
class NotificationCopyTest {

    private val today = "2025-03-20"

    private fun variant(
        lastFiveMinuteDay: String? = null,
        hasAnySession: Boolean = false,
        installAgeMs: Long = DAY_MS * 3,
        inviteSent: Boolean = false,
        streakDays: Int = 0,
    ) = streakReminderVariant(
        lastFiveMinuteDay = lastFiveMinuteDay,
        hasAnySession = hasAnySession,
        today = today,
        installAgeMs = installAgeMs,
        inviteSent = inviteSent,
        streakDays = streakDays,
    )

    @Test
    fun aFiveMinuteDayInsideTheWeekGetsTheEveningNudge() {
        assertEquals(StreakAudience.NORMAL, variant(lastFiveMinuteDay = "2025-03-19", streakDays = 4))
    }

    @Test
    fun aDayExactlySevenDaysOldStillCounts() {
        assertEquals(StreakAudience.NORMAL, variant(lastFiveMinuteDay = "2025-03-13", streakDays = 7))
    }

    @Test
    fun anOlderFiveMinuteDayPostsNothing() {
        assertEquals(StreakAudience.NONE, variant(lastFiveMinuteDay = "2025-03-12", hasAnySession = true))
    }

    @Test
    fun anEmptyStreakUsesTheRestartCopy() {
        assertEquals(StreakAudience.RESTART, variant(lastFiveMinuteDay = "2025-03-18", streakDays = 0))
    }

    @Test
    fun aFirstInstallGetsTheInviteOnce() {
        assertEquals(StreakAudience.FIRST_BLOCK, variant(hasAnySession = false, inviteSent = false))
        assertEquals(StreakAudience.NONE, variant(hasAnySession = false, inviteSent = true))
    }

    @Test
    fun theInviteWaitsTwentyFourHours() {
        assertEquals(StreakAudience.NONE, variant(hasAnySession = false, installAgeMs = DAY_MS / 2))
    }

    @Test
    fun someoneWhoTriedThenStoppedIsNotNudged() {
        assertEquals(
            StreakAudience.NONE,
            variant(hasAnySession = true, installAgeMs = DAY_MS * 30, inviteSent = false),
        )
    }

    @Test
    fun lastChanceCopyNeedsAnEmptyReserve() {
        assertTrue(dangerIsLastChance(0))
        assertFalse(dangerIsLastChance(1))
        assertFalse(dangerIsLastChance(3))
    }
}
