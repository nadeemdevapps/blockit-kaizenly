package com.kaizenly.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parachute streak rules (free rewards) and backup signature checks.
 * All pure: the award curve, the reset, and the fail-closed import.
 */
class ParachuteStreakTest {

    // ------------------------------------------------------------------ awards

    @Test
    fun awardForASingleStreakDay() {
        assertEquals(0, parachuteAwardForStreakDay(2))
        assertEquals(2, parachuteAwardForStreakDay(3))
        assertEquals(2, parachuteAwardForStreakDay(4))
        assertEquals(2, parachuteAwardForStreakDay(9))
        assertEquals(6, parachuteAwardForStreakDay(10)) // +2 daily, +4 milestone bonus
        assertEquals(1, parachuteAwardForStreakDay(11))
        assertEquals(1, parachuteAwardForStreakDay(19))
        assertEquals(6, parachuteAwardForStreakDay(20)) // +1 daily, +5 milestone bonus
        assertEquals(1, parachuteAwardForStreakDay(21))
        assertEquals(1, parachuteAwardForStreakDay(100))
    }

    @Test
    fun cumulativeTotalsMatchTheApprovedTable() {
        assertEquals(2, cumulativeParachuteAward(3))
        assertEquals(8, cumulativeParachuteAward(6))
        assertEquals(20, cumulativeParachuteAward(10))
        assertEquals(25, cumulativeParachuteAward(15))
        assertEquals(35, cumulativeParachuteAward(20))
        assertEquals(45, cumulativeParachuteAward(30))
    }

    @Test
    fun nextRewardPointsAtTheNextEarningDay() {
        assertEquals(3 to 2, nextParachuteReward(0))
        assertEquals(3 to 2, nextParachuteReward(2))
        assertEquals(4 to 2, nextParachuteReward(3))
        assertEquals(10 to 6, nextParachuteReward(9))
        assertEquals(20 to 6, nextParachuteReward(19))
        assertEquals(21 to 1, nextParachuteReward(20))
    }

    @Test
    fun qualifyingThresholdIsThirtyMinutesOfActualFocus() {
        assertEquals(1800L, PARACHUTE_QUALIFYING_SECONDS)
    }

    // ------------------------------------------------------------------ advancing

    @Test
    fun firstQualifyingDayStartsTheStreakAtOne() {
        assertEquals(1 to "2025-01-05", advanceParachuteStreak(0, "", "2025-01-05"))
    }

    @Test
    fun consecutiveDaysGrowTheStreak() {
        assertEquals(2 to "2025-01-06", advanceParachuteStreak(1, "2025-01-05", "2025-01-06"))
        assertEquals(6 to "2025-01-10", advanceParachuteStreak(5, "2025-01-09", "2025-01-10"))
    }

    @Test
    fun aSecondQualifyingSessionOnTheSameDayCountsOnce() {
        assertNull(advanceParachuteStreak(4, "2025-01-08", "2025-01-08"))
    }

    @Test
    fun aMissedDayRestartsTheStreakAtOne() {
        assertEquals(1 to "2025-01-07", advanceParachuteStreak(5, "2025-01-05", "2025-01-07"))
    }

    @Test
    fun aMissedDayResetsEvenWhenATowerReversalWouldSaveTheTower() {
        // The parachute counter takes no Tower input at all: a reversal may
        // repair the Tower streak, it never repairs this one.
        assertEquals(1 to "2025-01-07", advanceParachuteStreak(5, "2025-01-05", "2025-01-07"))
        assertEquals(0, effectiveParachuteStreak(5, "2025-01-05", "2025-01-07"))
    }

    @Test
    fun consecutiveDaysAcrossMonthAndLeapYearBoundaries() {
        assertEquals(2 to "2025-02-01", advanceParachuteStreak(1, "2025-01-31", "2025-02-01"))
        assertEquals(2 to "2024-02-29", advanceParachuteStreak(1, "2024-02-28", "2024-02-29"))
        assertEquals(1 to "2025-02-02", advanceParachuteStreak(1, "2025-01-31", "2025-02-02"))
    }

    // ------------------------------------------------------------------ effective streak

    @Test
    fun effectiveStreakHoldsThroughTodayAndYesterdayOnly() {
        assertEquals(5, effectiveParachuteStreak(5, "2025-01-05", "2025-01-05"))
        assertEquals(5, effectiveParachuteStreak(5, "2025-01-05", "2025-01-06"))
        assertEquals(0, effectiveParachuteStreak(5, "2025-01-05", "2025-01-07"))
        assertEquals(0, effectiveParachuteStreak(5, "", "2025-01-05"))
    }

    // ------------------------------------------------------------------ backup signatures

    @Test
    fun validBackupSignatureIsAccepted() {
        val sig = ParachuteSigner.signParachutes(7)
        assertEquals(7, resolveImportedParachutes(7, sig))
        val streakSig = ParachuteSigner.signStreak(4, "2025-01-08")
        assertEquals(4 to "2025-01-08", resolveImportedStreak(4, "2025-01-08", streakSig))
    }

    @Test
    fun balanceIsCappedAt120WithValidSignature() {
        assertEquals(120, MAX_PARACHUTES)
        val sig = ParachuteSigner.signParachutes(150)
        assertEquals(120, resolveImportedParachutes(150, sig))
        assertEquals(118, resolveImportedParachutes(118, ParachuteSigner.signParachutes(118)))
    }

    @Test
    fun centuryGiftIsConstantTen() {
        assertEquals(10, HUNDRED_DAY_GIFT)
        assertEquals(100, HUNDRED_DAY_STREAK)
    }

    @Test
    fun onlyTheFirstCenturyPaysParachutes() {
        assertEquals(0, centuryMilestoneFor(99))
        assertEquals(100, centuryMilestoneFor(100))
        assertEquals(100, centuryMilestoneFor(199))
        assertEquals(200, centuryMilestoneFor(200))
        assertEquals(300, centuryMilestoneFor(366))
        assertEquals(10, parachuteGiftForMilestone(100))
        assertEquals(0, parachuteGiftForMilestone(200))
        assertEquals(0, parachuteGiftForMilestone(300))
    }

    @Test
    fun tamperedBackupCountResetsToZero() {
        // A signature made for 7 does not cover an edited 99.
        val sig = ParachuteSigner.signParachutes(7)
        assertEquals(0, resolveImportedParachutes(99, sig))
        assertEquals(0, resolveImportedParachutes(7, "deadbeef"))
        val streakSig = ParachuteSigner.signStreak(4, "2025-01-08")
        assertEquals(0 to "", resolveImportedStreak(9, "2025-01-08", streakSig))
        assertEquals(0 to "", resolveImportedStreak(4, "2025-01-09", streakSig))
    }

    @Test
    fun missingBackupSignatureResetsToZero() {
        assertEquals(0, resolveImportedParachutes(7, null))
        assertEquals(0 to "", resolveImportedStreak(4, "2025-01-08", null))
    }

    @Test
    fun signingIsStableAcrossCalls() {
        assertTrue(
            ParachuteSigner.verifyParachutes(12, ParachuteSigner.signParachutes(12))
        )
        assertTrue(
            ParachuteSigner.verifyStreak(3, "2025-01-03", ParachuteSigner.signStreak(3, "2025-01-03"))
        )
    }
}
