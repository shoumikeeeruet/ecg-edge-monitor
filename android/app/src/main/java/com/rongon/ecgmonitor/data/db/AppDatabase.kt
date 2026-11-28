package com.rongon.ecgmonitor.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Local history database. Version 1; the schema is exported to `app/schemas/` so future
 * versions can add proper migrations.
 */
@Database(
    entities = [SessionEntity::class, ReadingEntity::class, AlertEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun readingDao(): ReadingDao
    abstract fun alertDao(): AlertDao

    companion object {
        const val NAME = "ecg_monitor.db"
    }
}
