package com.kaizenly.app.core

import android.content.Context
import com.kaizenly.app.BuildConfig
import com.kaizenly.app.data.db.AppUsageEntity
import com.kaizenly.app.data.db.KaizenDatabase
import com.kaizenly.app.data.db.SessionEntity
import com.kaizenly.app.ui.screens.calculateTowerReserves
import com.kaizenly.app.ui.screens.findTowerRepairCandidates
import com.kaizenly.app.ui.screens.towerDayQualifies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local backup: export everything the user created to one JSON file and
 * import it back on the same or another device.
 *
 * What is included (user content, survives a phone change):
 *  - every focus session and app-usage row from `kaizenly.db`,
 *  - bags and their app whitelists, the active bag,
 *  - routines (enabled, name, days, minutes, time),
 *  - streak state (streakSince, bestStreak, streak5Since, repaired days),
 *  - purchases (premium, sounds, sixth slot, parachutes),
 *  - parachute streak (streak, last qualifying day),
 *  - settings (theme, haptics, screen-on, DND, streak reminders, routine bags, sound).
 *
 * Parachute currency and its streak are HMAC-signed (see [ParachuteSigner]):
 * the signature travels with the count in the backup, and import verifies it.
 * A tampered or unsigned count/streak resets to 0 (fail-closed); only the
 * currency and its streak reset — sessions, bags, routines and settings
 * still import normally.
 *
 * What is excluded and why:
 *  - active-session state (sessionEndAt, secondsToEnd, ...): a timer cannot
 *    survive an import; restoring a half-run block would corrupt the engine,
 *  - settings-pass / protection flags: transient anti-tamper state,
 *  - widget presets: they are keyed by AppWidget ID, which is unique per
 *    widget instance on each device, so they cannot transfer meaningfully.
 *
 * Import is destructive-and-exact: the database is cleared and rewritten from
 * the file, then the streak repair pass runs so reserves match the restored
 * history (the same repair the Tower screen and home resume perform).
 */
object BackupManager {

    const val FORMAT = "kaizenly-backup"
    const val VERSION = 1

    /** Thrown for any invalid file; the message is safe to show to the user. */
    class InvalidBackup(message: String) : Exception(message)

    /** What an import touched, so the caller can refresh the right UI. */
    data class ImportResult(
        val sessions: Int,
        val appUsage: Int,
        val bags: Int,
        val routines: Int,
    )

    // ------------------------------------------------------------------ export

    /** Serialise the whole user state to a JSON string. */
    suspend fun export(context: Context): String = withContext(Dispatchers.IO) {
        val prefs = Prefs.get(context)
        val db = KaizenDatabase.get(context)

        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("appVersion", BuildConfig.VERSION_NAME)

        // ---------------------------------------------------------- database
        val sessions = JSONArray()
        for (row in db.sessionDao().allSessions()) {
            sessions.put(
                JSONObject()
                    .put("startedAt", row.startedAt)
                    .put("endedAt", row.endedAt)
                    .put("plannedMinutes", row.plannedMinutes)
                    .put("actualSeconds", row.actualSeconds)
                    .put("bag", row.bag)
                    .put("completed", row.completed)
                    .put("usedParachute", row.usedParachute)
                    .put("day", row.day)
            )
        }
        root.put("sessions", sessions)

        val usage = JSONArray()
        for (row in db.appUsageDao().allUsage()) {
            usage.put(
                JSONObject()
                    .put("day", row.day)
                    .put("packageName", row.packageName)
                    .put("seconds", row.seconds)
            )
        }
        root.put("appUsage", usage)

        // ---------------------------------------------------------- preferences
        val p = JSONObject()
        p.put("displayName", prefs.displayName)
        p.put("onboardingDone", prefs.onboardingDone)
        p.put("activeBag", prefs.activeBag)
        for (bag in 0 until Prefs.MAX_BAGS) {
            val slots = JSONArray()
            prefs.slots(bag).forEach { slots.put(it) }
            p.put("bag$bag", slots)
        }

        // Routines, bag 0..2 (blockit's three routine slots).
        for (bag in 0 until Prefs.MAX_BAGS) {
            val routine = JSONObject()
            routine.put("enabled", prefs.routineEnabled(bag))
            routine.put("name", prefs.routineName(bag))
            val days = JSONArray()
            prefs.routineDays(bag).sorted().forEach { days.put(it) }
            routine.put("days", days)
            routine.put("minutes", prefs.routineMinutes(bag))
            routine.put("hour", prefs.routineHour(bag))
            routine.put("minute", prefs.routineMinute(bag))
            p.put("routine$bag", routine)
        }

        // Streak.
        p.put("streakSince", prefs.streakSince)
        p.put("bestStreak", prefs.bestStreak)
        p.put("streakFiveMinuteSince", prefs.streakFiveMinuteSince)
        val repaired = JSONArray()
        prefs.repairedStreakDays.sorted().forEach { repaired.put(it) }
        p.put("repairedStreakDays", repaired)

        // Purchases.
        p.put("premium", prefs.premium)
        p.put("soundsOwned", prefs.soundsOwned)
        p.put("sixthSlotOwned", prefs.sixthSlotOwned)
        // Parachute currency is signed: the signature travels with the count so
        // an edited backup cannot mint parachutes on import.
        p.put("parachutes", prefs.parachutes)
        p.put("parachutesSig", prefs.parachuteSignature())
        p.put("parachuteStreak", prefs.parachuteStreakStored)
        p.put("parachuteStreakLastDay", prefs.parachuteStreakLastDay)
        p.put("parachuteStreakSig", prefs.parachuteStreakSignature())
        p.put("centuryMilestone", prefs.centuryMilestone)
        // Kept for readers of the older schema; the number above is authoritative.
        p.put("hundredGiftGiven", prefs.centuryMilestone >= HUNDRED_DAY_STREAK)

        // Settings.
        p.put("themeMode", prefs.themeMode)
        p.put("haptics", prefs.haptics)
        p.put("keepScreenOn", prefs.keepScreenOn)
        p.put("dndDuringSession", prefs.dndDuringSession)
        p.put("streakReminders", prefs.streakReminders)
        p.put("routineOwnBag", prefs.routineOwnBag)
        p.put("soundIndex", prefs.soundIndex)
        p.put("soundOn", prefs.soundOn)

        root.put("prefs", p)
        root.toString(2)
    }

    // ------------------------------------------------------------------ import

    /**
     * Replace the current state with the file's contents.
     *
     * @throws InvalidBackup for a malformed or foreign file; the current state
     *         is left untouched until the file has been fully validated.
     */
    suspend fun import(context: Context, json: String): ImportResult =
        withContext(Dispatchers.IO) {
            // ---------------------------------------------- parse before writing
            // Nothing is mutated until the whole file is understood, so a bad
            // file can never leave the app half-restored.
            val parsed = parse(json)

            val prefs = Prefs.get(context)
            val db = KaizenDatabase.get(context)

            // ---------------------------------------------- write the database
            db.sessionDao().clear()
            db.appUsageDao().clear()
            for (row in parsed.sessions) db.sessionDao().insert(row)
            if (parsed.usage.isNotEmpty()) db.appUsageDao().insertAll(parsed.usage)

            val p = parsed.prefs

            // ---------------------------------------------- write preferences
            prefs.displayName = p.optString("displayName", prefs.displayName)
            prefs.onboardingDone = p.optBoolean("onboardingDone", prefs.onboardingDone)
            prefs.activeBag = p.optInt("activeBag", prefs.activeBag)
            for (bag in 0 until Prefs.MAX_BAGS) {
                val slots = p.optJSONArray("bag$bag") ?: continue
                val list = (0 until slots.length()).map { slots.optString(it, "") }
                if (list.isNotEmpty()) prefs.setWhitelist(bag, list)
            }

            for (bag in 0 until Prefs.MAX_BAGS) {
                val routine = p.optJSONObject("routine$bag") ?: continue
                prefs.setRoutineEnabled(bag, routine.optBoolean("enabled", false))
                prefs.setRoutineName(bag, routine.optString("name", ""))
                val daysArr = routine.optJSONArray("days")
                if (daysArr != null && daysArr.length() > 0) {
                    prefs.setRoutineDays(
                        bag,
                        (0 until daysArr.length()).mapNotNull { daysArr.optInt(it, 0).takeIf { d -> d in 1..7 } }.toSet()
                    )
                }
                prefs.setRoutineMinutes(bag, routine.optInt("minutes", 60))
                prefs.setRoutineTime(bag, routine.optInt("hour", 0), routine.optInt("minute", 0))
            }

            prefs.streakSince = p.optString("streakSince", prefs.streakSince)
            prefs.bestStreak = p.optInt("bestStreak", prefs.bestStreak)
            if (p.has("streakFiveMinuteSince")) {
                prefs.streakFiveMinuteSince = p.optString("streakFiveMinuteSince")
            }
            val repairedArr = p.optJSONArray("repairedStreakDays")
            if (repairedArr != null) {
                prefs.repairedStreakDays =
                    (0 until repairedArr.length()).mapNotNull { repairedArr.optString(it).takeIf(String::isNotBlank) }.toSet()
            }

            prefs.premium = p.optBoolean("premium", prefs.premium)
            prefs.soundsOwned = p.optBoolean("soundsOwned", prefs.soundsOwned)
            prefs.sixthSlotOwned = p.optBoolean("sixthSlotOwned", prefs.sixthSlotOwned)
            // Parachute currency is signed. A count without a matching signature
            // is treated as tampered and resets to 0 (fail-closed); only the
            // currency and its streak reset — sessions, bags, routines and
            // settings still import normally. A backup with no parachute key
            // at all keeps the current balance.
            if (p.has("parachutes")) {
                prefs.parachutes = resolveImportedParachutes(
                    p.optInt("parachutes", 0),
                    p.optString("parachutesSig", null)
                )
            }
            if (p.has("parachuteStreak")) {
                val (streak, lastDay) = resolveImportedStreak(
                    p.optInt("parachuteStreak", 0),
                    p.optString("parachuteStreakLastDay", ""),
                    p.optString("parachuteStreakSig", null)
                )
                prefs.importParachuteStreak(streak, lastDay)
            }
            // Century milestones travel in backups so a re-import cannot replay
            // a celebration or re-mint the +10 gift. Old boolean-only backups
            // migrate: true means the 100-day gift was already collected.
            if (p.has("centuryMilestone")) {
                prefs.centuryMilestone = p.optInt("centuryMilestone", 0)
            } else if (p.has("hundredGiftGiven") && p.optBoolean("hundredGiftGiven", false)) {
                prefs.centuryMilestone = HUNDRED_DAY_STREAK
            }

            prefs.themeMode = p.optInt("themeMode", prefs.themeMode)
            prefs.haptics = p.optBoolean("haptics", prefs.haptics)
            prefs.keepScreenOn = p.optBoolean("keepScreenOn", prefs.keepScreenOn)
            prefs.dndDuringSession = p.optBoolean("dndDuringSession", prefs.dndDuringSession)
            prefs.streakReminders = p.optBoolean("streakReminders", prefs.streakReminders)
            prefs.routineOwnBag = p.optBoolean("routineOwnBag", prefs.routineOwnBag)
            prefs.soundIndex = p.optInt("soundIndex", prefs.soundIndex)
            prefs.soundOn = p.optBoolean("soundOn", prefs.soundOn)

            // A restored timer would fight the lock engine; a stale celebration
            // would pop on the next launch. Neither belongs to the user.
            prefs.sessionStartAt = 0L
            prefs.sessionEndAt = 0L
            prefs.sessionLegEndAt = 0L
            prefs.sessionSecondsToEnd = 0
            prefs.sessionPlannedMinutes = 0
            prefs.sessionUsedParachute = false
            prefs.sessionBreakUntil = 0L
            prefs.sessionBreakRemainingMs = 0L
            prefs.sessionBreakTotalMs = 0L
            prefs.sessionRoutineBag = -1
            prefs.celebrationPending = false
            prefs.extendedMinutes = 0

            // ---------------------------------------------- repair the streak
            runRepair(prefs, db)
            ImportResult(
                sessions = parsed.sessions.size,
                appUsage = parsed.usage.size,
                bags = (0 until Prefs.MAX_BAGS).count { prefs.whitelist(it).isNotEmpty() },
                routines = (0 until Prefs.MAX_BAGS).count { prefs.routineEnabled(it) },
            )
        }

    /**
     * Validate and decode a backup file without touching any app state.
     *
     * Pure (no Context), so unit tests can drive every rejection path. Throws
     * [InvalidBackup] with a user-safe message for anything unreadable.
     */
    internal fun parse(json: String): ParsedBackup {
        val root = try {
            JSONObject(json)
        } catch (_: Exception) {
            throw InvalidBackup("This file is not a kaizenly backup.")
        }

        if (root.optString("format") != FORMAT) {
            throw InvalidBackup("This file is not a kaizenly backup.")
        }
        val version = root.optInt("version", 0)
        if (version < 1 || version > VERSION) {
            throw InvalidBackup("This backup was made by a newer version of kaizenly.")
        }

        val prefsBlock = root.optJSONObject("prefs")
            ?: throw InvalidBackup("The backup is missing its settings block.")

        return ParsedBackup(
            sessions = parseSessions(root.optJSONArray("sessions")),
            usage = parseUsage(root.optJSONArray("appUsage")),
            prefs = prefsBlock,
        )
    }

    /** A fully validated backup, ready to write. */
    internal data class ParsedBackup(
        val sessions: List<SessionEntity>,
        val usage: List<AppUsageEntity>,
        val prefs: JSONObject,
    )

    /**
     * Same reserve-repair pass the Tower screen and home resume run, so a
     * restored history gets its reserves recalculated instead of trusting
     * whatever the file said.
     */
    private suspend fun runRepair(prefs: Prefs, db: KaizenDatabase) {
        val all = db.sessionDao().allSessions()
        val dayMinutes = all.groupBy { it.day }
            .mapValues { (_, rows) -> (rows.sumOf { it.actualSeconds } / 60).toInt() }

        val todayKey = TimeUtils.dayKey()
        val fiveMinuteSince = prefs.streakFiveMinuteSince
        var repairedDays = prefs.repairedStreakDays

        val candidates = findTowerRepairCandidates(
            dayMinutes = dayMinutes,
            repairedDates = repairedDays,
            fiveMinuteSince = fiveMinuteSince,
            today = todayKey,
        )
        if (candidates.isEmpty()) return

        val reserves = calculateTowerReserves(
            (dayMinutes.keys.filter { day ->
                towerDayQualifies(day, dayMinutes[day] ?: 0, fiveMinuteSince, day in repairedDays)
            } + repairedDays).toSet(),
            repairedDays,
            todayKey,
        )
        if (candidates.size - reserves > 1) return

        val updated = repairedDays.toMutableSet()
        for (day in candidates.asReversed()) {
            val remaining = calculateTowerReserves(
                (dayMinutes.keys.filter { d ->
                    towerDayQualifies(d, dayMinutes[d] ?: 0, fiveMinuteSince, d in updated)
                } + updated).toSet(),
                updated,
                todayKey,
            )
            if (remaining <= 0) break
            updated.add(day)
        }
        if (updated != repairedDays) prefs.repairedStreakDays = updated
    }

    // ------------------------------------------------------------------ parsing

    private fun parseSessions(arr: JSONArray?): List<SessionEntity> {
        if (arr == null) return emptyList()
        val rows = ArrayList<SessionEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val day = o.optString("day", "")
            val startedAt = o.optLong("startedAt", 0L)
            if (day.isBlank() || startedAt <= 0L) continue
            rows += SessionEntity(
                startedAt = startedAt,
                endedAt = o.optLong("endedAt", startedAt),
                plannedMinutes = o.optInt("plannedMinutes", 0),
                actualSeconds = o.optLong("actualSeconds", 0L).coerceAtLeast(0L),
                bag = o.optInt("bag", 0).coerceIn(0, Prefs.MAX_BAGS - 1),
                completed = o.optBoolean("completed", false),
                usedParachute = o.optBoolean("usedParachute", false),
                day = day,
            )
        }
        return rows
    }

    private fun parseUsage(arr: JSONArray?): List<AppUsageEntity> {
        if (arr == null) return emptyList()
        val rows = ArrayList<AppUsageEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val day = o.optString("day", "")
            val pkg = o.optString("packageName", "")
            if (day.isBlank() || pkg.isBlank()) continue
            rows += AppUsageEntity(
                day = day,
                packageName = pkg,
                seconds = o.optLong("seconds", 0L).coerceAtLeast(0L),
            )
        }
        return rows
    }
}
