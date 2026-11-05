package com.kaizenly.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rules agreed with the user for the 30-minute session break:
 *  - full exit costs 1 + ceil(remaining hours) parachutes (1 h → 2, 2 h → 3, 4 h → 5),
 *  - a break freezes the remaining time,
 *  - the break is only offered above the 30-minute threshold.
 */
class SessionBreakTest {

    private val minute = 60_000L

    @Test
    fun fullExitCost_followsUserTiers() {
        // 31–60 min remaining → 2 parachutes (the sheet only appears above 30 min).
        assertEquals(2, LockManager.fullExitCost(31 * minute))
        assertEquals(2, LockManager.fullExitCost(60 * minute))
        // 61–120 → 3, 3 h → 4, 4 h → 5 (the user's own examples).
        assertEquals(3, LockManager.fullExitCost(61 * minute))
        assertEquals(3, LockManager.fullExitCost(120 * minute))
        assertEquals(4, LockManager.fullExitCost(180 * minute))
        assertEquals(5, LockManager.fullExitCost(240 * minute))
        // Never below two chutes, never below one hour of rounding.
        assertEquals(2, LockManager.fullExitCost(1 * minute))
        assertEquals(13, LockManager.fullExitCost(720 * minute))
    }

    @Test
    fun breakFreezesRemainingTime() {
        val now = 1_000_000L
        val state = LockState(
            active = true,
            startedAt = now - 60 * minute,
            endAt = now + 240 * minute,
            plannedMinutes = 300,
            breakUntil = now + LockManager.BREAK_MS,
            breakRemainingMs = 240 * minute
        )
        assertTrue(state.onBreak(now))
        // Halfway through the break the session still has its full remainder.
        assertEquals(
            240 * 60,
            state.remainingSeconds(now + LockManager.BREAK_MS / 2)
        )
        // The break itself counts down separately.
        assertEquals(
            LockManager.BREAK_MS / 2 / 1000,
            state.breakSecondsLeft(now + LockManager.BREAK_MS / 2)
        )
    }

    @Test
    fun breakIsOverOnceUntilPasses() {
        val now = 5_000_000L
        val state = LockState(
            active = true,
            startedAt = now - 10 * minute,
            endAt = now + 60 * minute,
            plannedMinutes = 70,
            breakUntil = now + LockManager.BREAK_MS,
            breakRemainingMs = 60 * minute
        )
        assertFalse(state.onBreak(now + LockManager.BREAK_MS + 1))
        assertEquals(0L, state.breakSecondsLeft(now + LockManager.BREAK_MS + 1))
    }

    @Test
    fun inactiveSessionIsNeverOnBreak() {
        assertFalse(LockState().onBreak())
        assertEquals(0L, LockState().remainingSeconds())
    }
}
