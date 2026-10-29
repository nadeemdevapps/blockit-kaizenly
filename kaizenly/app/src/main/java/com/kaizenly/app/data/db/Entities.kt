package com.kaizenly.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long,
    val plannedMinutes: Int,
    val actualSeconds: Long,
    val bag: Int,
    val completed: Boolean,
    val usedParachute: Boolean,
    val day: String
)

@Entity(tableName = "app_usage")
data class AppUsageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: String,
    val packageName: String,
    val seconds: Long
)
