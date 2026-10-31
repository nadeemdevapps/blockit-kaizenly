package com.kaizenly.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class DayTotal(val day: String, val seconds: Long, val sessions: Int)

@Dao
interface SessionDao {

    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<SessionEntity>>

    @Query(
        """
        SELECT day AS day, SUM(actualSeconds) AS seconds, COUNT(*) AS sessions
        FROM sessions
        WHERE startedAt >= :from
        GROUP BY day
        ORDER BY day ASC
        """
    )
    fun observeDailyTotals(from: Long): Flow<List<DayTotal>>

    @Query("SELECT COALESCE(SUM(actualSeconds), 0) FROM sessions WHERE day = :day")
    suspend fun secondsForDay(day: String): Long

    @Query("SELECT COALESCE(SUM(actualSeconds), 0) FROM sessions")
    fun observeTotalSeconds(): Flow<Long>

    @Query("SELECT COUNT(*) FROM sessions")
    fun observeSessionCount(): Flow<Int>

    @Query("SELECT * FROM sessions WHERE startedAt >= :from ORDER BY startedAt DESC")
    suspend fun sessionsSince(from: Long): List<SessionEntity>

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    suspend fun allSessions(): List<SessionEntity>

    @Query("DELETE FROM sessions")
    suspend fun clear()
}

@Dao
interface AppUsageDao {
    @Insert
    suspend fun insertAll(rows: List<AppUsageEntity>)

    @Query("SELECT packageName, SUM(seconds) AS seconds FROM app_usage WHERE day = :day GROUP BY packageName ORDER BY seconds DESC")
    suspend fun forDay(day: String): List<AppUsageRow>

    /** All rows, for backup export. */
    @Query("SELECT * FROM app_usage")
    suspend fun allUsage(): List<AppUsageEntity>

    /** Wipe before a backup import so the restore is exact. */
    @Query("DELETE FROM app_usage")
    suspend fun clear()
}

data class AppUsageRow(val packageName: String, val seconds: Long)
