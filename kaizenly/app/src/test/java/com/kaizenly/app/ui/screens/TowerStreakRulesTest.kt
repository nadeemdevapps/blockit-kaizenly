package com.kaizenly.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TowerStreakRulesTest {
    @Test
    fun appliesTheOneMinuteLegacyAndFiveMinuteCurrentThresholds() {
        assertTrue(towerDayQualifies("2025-01-04", 1, "2025-01-05", repaired = false))
        assertFalse(towerDayQualifies("2025-01-04", 0, "2025-01-05", repaired = false))
        assertTrue(towerDayQualifies("2025-01-05", 5, "2025-01-05", repaired = false))
        assertFalse(towerDayQualifies("2025-01-05", 4, "2025-01-05", repaired = false))
    }

    @Test
    fun aRepairedDayQualifiesWithoutSessionMinutes() {
        assertTrue(towerDayQualifies("2025-01-05", 0, "2025-01-05", repaired = true))
    }

    @Test
    fun reserveCountStartsFullAndARepairConsumesOne() {
        assertEquals(3, calculateTowerReserves(emptySet(), emptySet(), "2025-01-05"))
        assertEquals(
            2,
            calculateTowerReserves(
                eligibleDates = setOf("2025-01-01", "2025-01-02", "2025-01-03"),
                repairedDates = setOf("2025-01-03"),
                today = "2025-01-03",
            ),
        )
    }

    @Test
    fun tenConsecutiveDaysRestoreAReserveAfterARepair() {
        val dates = (1..15).map { "2025-01-%02d".format(it) }.toSet()
        assertEquals(
            3,
            calculateTowerReserves(
                eligibleDates = dates,
                repairedDates = setOf("2025-01-05"),
                today = "2025-01-15",
            ),
        )
    }

    @Test
    fun dayShiftingHandlesMonthAndLeapYearBoundaries() {
        assertEquals("2024-02-29", shiftDayKey("2024-03-01", -1))
        assertEquals("2025-01-01", shiftDayKey("2024-12-31", 1))
    }

    @Test
    fun repairCandidatesRequireARecentGapAndAnEarlierRealBlock() {
        assertEquals(
            listOf("2025-01-03", "2025-01-02"),
            findTowerRepairCandidates(
                dayMinutes = mapOf("2025-01-01" to 5),
                repairedDates = emptySet(),
                fiveMinuteSince = "2025-01-01",
                today = "2025-01-04",
            ),
        )
        assertTrue(
            findTowerRepairCandidates(
                dayMinutes = emptyMap(),
                repairedDates = setOf("2025-01-01"),
                fiveMinuteSince = "2025-01-01",
                today = "2025-01-03",
            ).isEmpty()
        )
    }
}
