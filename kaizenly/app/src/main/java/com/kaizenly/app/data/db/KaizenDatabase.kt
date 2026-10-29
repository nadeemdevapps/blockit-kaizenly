package com.kaizenly.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SessionEntity::class, AppUsageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class KaizenDatabase : RoomDatabase() {

    abstract fun sessionDao(): SessionDao
    abstract fun appUsageDao(): AppUsageDao

    companion object {
        @Volatile
        private var instance: KaizenDatabase? = null

        fun get(context: Context): KaizenDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KaizenDatabase::class.java,
                    "kaizenly.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
