package com.kaizenly.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The copyable "How to get parachutes" document must state the rule exactly
 * as implemented. The expected figures here are literals (the approved
 * table), not computed from the rule functions — so if the rule changes and
 * the document is not updated, these fail.
 */
class ParachuteHelpDocTest {

    @Test
    fun documentStatesTheApprovedRewardTable() {
        val doc = parachuteHelpDocument(streak = 0, balance = 0)
        assertTrue(doc.contains("3 days → 2"))
        assertTrue(doc.contains("6 days → 8"))
        assertTrue(doc.contains("10 days → 20"))
        assertTrue(doc.contains("15 days → 25"))
        assertTrue(doc.contains("20 days → 35"))
        assertTrue(doc.contains("30 days → 45"))
    }

    @Test
    fun documentStatesTheRule() {
        val doc = parachuteHelpDocument(streak = 7, balance = 12)
        assertTrue(doc.contains("30 minutes"))
        assertTrue(doc.contains("two 15-minute sessions do not add up"))
        assertTrue(doc.contains("double"))
        assertTrue(doc.contains("4-parachute milestone bonus"))
        assertTrue(doc.contains("5-parachute milestone bonus"))
        assertTrue(doc.contains("120 parachutes"))
        assertTrue(doc.contains("one-time gift of 10 parachutes"))
        assertTrue(doc.contains("new install starts with 2 on board"))
        assertTrue(doc.contains("minimum 2"))
        assertTrue(doc.contains("31–60 minutes left costs 2"))
        assertTrue(doc.contains("Tower reserve block saves your Tower streak"))
        assertTrue(doc.contains("HMAC-SHA256"))
        assertTrue(doc.contains("resets to 0"))
        assertFalse(doc.contains("Rs "))
    }

    @Test
    fun documentCarriesTheLiveStreakAndBalance() {
        val doc = parachuteHelpDocument(streak = 7, balance = 12)
        assertTrue(doc.contains("Your streak right now: 7 days."))
        assertTrue(doc.contains("Your balance right now: 12 parachutes."))
    }
}
