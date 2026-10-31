package com.kaizenly.app.core

import com.kaizenly.app.core.BackupManager.InvalidBackup
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Backup file validation, driven through the pure [BackupManager.parse] path:
 * the same code an import runs before it mutates any state.
 */
class BackupParseTest {

    /** A minimal well-formed backup that every rejection test starts from. */
    private fun validBackup(): JSONObject {
        val root = JSONObject()
        root.put("format", BackupManager.FORMAT)
        root.put("version", BackupManager.VERSION)
        root.put("exportedAt", 1_730_000_000_000L)
        root.put("appVersion", "1.0.0")
        root.put(
            "sessions",
            JSONArray().put(
                JSONObject()
                    .put("startedAt", 1_730_000_000_000L)
                    .put("endedAt", 1_730_003_600_000L)
                    .put("plannedMinutes", 60)
                    .put("actualSeconds", 3600L)
                    .put("bag", 1)
                    .put("completed", true)
                    .put("usedParachute", false)
                    .put("day", "2025-10-27")
            )
        )
        root.put(
            "appUsage",
            JSONArray().put(
                JSONObject()
                    .put("day", "2025-10-27")
                    .put("packageName", "com.instagram.android")
                    .put("seconds", 900L)
            )
        )
        root.put(
            "prefs",
            JSONObject()
                .put("displayName", "Nadeem")
                .put("activeBag", 1)
                .put("bestStreak", 42)
                .put("streakSince", "2025-10-01")
        )
        return root
    }

    private fun rejection(json: String): InvalidBackup = try {
        BackupManager.parse(json)
        throw AssertionError("expected InvalidBackup for: ${json.take(60)}")
    } catch (e: InvalidBackup) {
        e
    }

    @Test
    fun parsesAWellFormedBackupIntoRowsAndSettings() {
        val parsed = BackupManager.parse(validBackup().toString())

        assertEquals(1, parsed.sessions.size)
        val session = parsed.sessions[0]
        assertEquals(1_730_000_000_000L, session.startedAt)
        assertEquals(1_730_003_600_000L, session.endedAt)
        assertEquals(60, session.plannedMinutes)
        assertEquals(3600L, session.actualSeconds)
        assertEquals(1, session.bag)
        assertTrue(session.completed)
        assertEquals("2025-10-27", session.day)

        assertEquals(1, parsed.usage.size)
        assertEquals("com.instagram.android", parsed.usage[0].packageName)
        assertEquals(900L, parsed.usage[0].seconds)

        assertEquals("Nadeem", parsed.prefs.optString("displayName"))
        assertEquals(42, parsed.prefs.optInt("bestStreak"))
    }

    @Test
    fun emptyOrMissingArraysAreAllowed() {
        val root = validBackup()
        root.remove("sessions")
        root.put("appUsage", JSONArray())
        val parsed = BackupManager.parse(root.toString())
        assertTrue(parsed.sessions.isEmpty())
        assertTrue(parsed.usage.isEmpty())
    }

    @Test
    fun randomTextIsRejectedAsNotABackup() {
        val e = rejection("hello, this is not json at all")
        assertTrue(e.message!!.contains("not a kaizenly backup"))
    }

    @Test
    fun jsonWithoutTheFormatMarkerIsRejected() {
        val root = validBackup()
        root.remove("format")
        val e = rejection(root.toString())
        assertTrue(e.message!!.contains("not a kaizenly backup"))
    }

    @Test
    fun aFutureBackupVersionIsRejected() {
        val root = validBackup()
        root.put("version", BackupManager.VERSION + 1)
        val e = rejection(root.toString())
        assertTrue(e.message!!.contains("newer version"))
    }

    @Test
    fun aMissingSettingsBlockIsRejected() {
        val root = validBackup()
        root.remove("prefs")
        val e = rejection(root.toString())
        assertTrue(e.message!!.contains("settings block"))
    }

    @Test
    fun malformedSessionRowsAreDroppedNotFatal() {
        val root = validBackup()
        root.put(
            "sessions",
            JSONArray()
                .put(JSONObject().put("startedAt", 0L).put("day", "2025-10-27")) // no start
                .put(JSONObject().put("startedAt", 1_730_000_000_000L).put("day", "")) // no day
                .put(
                    JSONObject() // valid
                        .put("startedAt", 1_730_000_000_000L)
                        .put("endedAt", 1_730_000_600_000L)
                        .put("plannedMinutes", 10)
                        .put("actualSeconds", 600L)
                        .put("bag", 0)
                        .put("completed", true)
                        .put("usedParachute", false)
                        .put("day", "2025-10-27")
                )
        )
        val parsed = BackupManager.parse(root.toString())
        assertEquals(1, parsed.sessions.size)
        assertEquals("2025-10-27", parsed.sessions[0].day)
    }

    @Test
    fun anOutOfRangeBagIsClampedToAKnownBag() {
        val root = validBackup()
        root.getJSONArray("sessions").getJSONObject(0).put("bag", 99)
        val parsed = BackupManager.parse(root.toString())
        assertEquals(2, parsed.sessions[0].bag) // Prefs.MAX_BAGS - 1
    }

    @Test
    fun negativeDurationsAreFlooredToZero() {
        val root = validBackup()
        val row = root.getJSONArray("sessions").getJSONObject(0)
        row.put("actualSeconds", -50L)
        val parsed = BackupManager.parse(root.toString())
        assertEquals(0L, parsed.sessions[0].actualSeconds)

        val usage = root.getJSONArray("appUsage").getJSONObject(0)
        usage.put("seconds", -10L)
        val parsedUsage = BackupManager.parse(root.toString())
        assertEquals(0L, parsedUsage.usage[0].seconds)
    }

    @Test
    fun aRoundTripThroughParseKeepsEveryField() {
        // Export-shaped JSON -> parse -> the exact values it went in with.
        val root = validBackup()
        root.put("sessions", JSONArray())
        val original = JSONObject()
            .put("startedAt", 1_700_000_000_000L)
            .put("endedAt", 1_700_000_300_000L)
            .put("plannedMinutes", 5)
            .put("actualSeconds", 300L)
            .put("bag", 2)
            .put("completed", false)
            .put("usedParachute", true)
            .put("day", "2024-03-15")
        root.getJSONArray("sessions").put(original)

        val parsed = BackupManager.parse(root.toString())
        val row = parsed.sessions[0]
        assertEquals(1_700_000_000_000L, row.startedAt)
        assertEquals(1_700_000_300_000L, row.endedAt)
        assertEquals(5, row.plannedMinutes)
        assertEquals(300L, row.actualSeconds)
        assertEquals(2, row.bag)
        assertEquals(false, row.completed)
        assertEquals(true, row.usedParachute)
        assertEquals("2024-03-15", row.day)
    }
}
