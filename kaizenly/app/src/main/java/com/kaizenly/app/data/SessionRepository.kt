package com.kaizenly.app.data

import android.content.Context
import com.kaizenly.app.core.Prefs
import com.kaizenly.app.core.TimeUtils
import com.kaizenly.app.data.db.KaizenDatabase
import com.kaizenly.app.data.db.SessionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

class SessionRepository(context: Context) {

    private val prefs = Prefs.get(context)
    private val dao = KaizenDatabase.get(context).sessionDao()

    fun recent() = dao.observeRecent()

    suspend fun allSessions() = dao.allSessions()

    fun totalSeconds(): Flow<Long> = dao.observeTotalSeconds()

    fun sessionCount(): Flow<Int> = dao.observeSessionCount()

    fun dailyTotals(days: Int = 30): Flow<List<DailyTotal>> {
        val from = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days.toLong())
        return dao.observeDailyTotals(from).map { rows ->
            rows.map { DailyTotal(it.day, it.seconds, it.sessions) }
        }
    }

    suspend fun record(
        startedAt: Long,
        endedAt: Long,
        plannedMinutes: Int,
        bag: Int,
        completed: Boolean,
        usedParachute: Boolean,
        /** Paused (break) seconds are not part of the session. */
        breakSeconds: Long = 0L
    ) {
        val seconds = (((endedAt - startedAt) / 1000L) - breakSeconds).coerceAtLeast(0L)
        if (seconds < 5) return
        dao.insert(
            SessionEntity(
                startedAt = startedAt,
                endedAt = endedAt,
                plannedMinutes = plannedMinutes,
                actualSeconds = seconds,
                bag = bag,
                completed = completed,
                usedParachute = usedParachute,
                day = TimeUtils.dayKey(endedAt)
            )
        )
        prefs.statsLoggedUntil = endedAt
    }

    suspend fun secondsToday(): Long = dao.secondsForDay(TimeUtils.dayKey())

    suspend fun currentStreak(): Int {
        val sessions = dao.sessionsSince(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(400))
        if (sessions.isEmpty()) return 0
        val days = sessions.map { it.day }.sortedDescending().toSet()
        var streak = 0
        var cursor = System.currentTimeMillis()
        while (true) {
            val key = TimeUtils.dayKey(cursor)
            if (days.contains(key)) {
                streak++
                cursor -= TimeUnit.DAYS.toMillis(1)
            } else if (streak == 0 && key == TimeUtils.dayKey()) {
                // no session today yet: allow the streak to still count from yesterday
                cursor -= TimeUnit.DAYS.toMillis(1)
                val yesterday = TimeUtils.dayKey(cursor)
                if (!days.contains(yesterday)) return 0
            } else {
                return streak
            }
            if (streak > 400) return streak
        }
    }

    suspend fun clearAll() = dao.clear()
}

data class DailyTotal(val day: String, val seconds: Long, val sessions: Int)
