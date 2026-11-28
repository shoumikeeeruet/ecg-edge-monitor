package com.rongon.ecgmonitor.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Query("UPDATE sessions SET endTime = :endTime WHERE id = :id")
    suspend fun setEnd(id: Long, endTime: Long)

    /** Closes sessions left open by a crash or a killed process. */
    @Query(
        "UPDATE sessions SET endTime = COALESCE((SELECT MAX(phoneTimestamp) FROM readings WHERE sessionId = sessions.id), startTime) " +
            "WHERE endTime IS NULL AND id != :exceptId",
    )
    suspend fun closeOrphans(exceptId: Long)

    @Query(
        "SELECT s.*, " +
            "(SELECT COUNT(*) FROM readings r WHERE r.sessionId = s.id) AS readingCount, " +
            "(SELECT COUNT(*) FROM readings r WHERE r.sessionId = s.id AND r.rhythmLabel = 'AF' " +
            "AND r.leadOff = 0 AND r.qualityLabel NOT IN ('BAD','UNKNOWN')) AS afCount, " +
            "(SELECT COUNT(*) FROM readings r WHERE r.sessionId = s.id AND r.qualityLabel = 'BAD' AND r.leadOff = 0) AS badCount " +
            "FROM sessions s WHERE s.startTime >= :from ORDER BY s.startTime DESC",
    )
    fun observeWithCounts(from: Long): Flow<List<SessionWithCounts>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observe(id: Long): Flow<SessionEntity?>

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()

    @Query("DELETE FROM sessions WHERE startTime < :cutoff AND endTime IS NOT NULL")
    suspend fun deleteOlderThan(cutoff: Long)
}

@Dao
interface ReadingDao {
    @Insert
    suspend fun insert(reading: ReadingEntity): Long

    @Insert
    suspend fun insertAll(readings: List<ReadingEntity>)

    @Query("SELECT * FROM readings WHERE sessionId = :sessionId ORDER BY phoneTimestamp")
    fun observeForSession(sessionId: Long): Flow<List<ReadingEntity>>

    @Query("SELECT * FROM readings WHERE sessionId = :sessionId ORDER BY phoneTimestamp")
    suspend fun getForSession(sessionId: Long): List<ReadingEntity>

    @Query("SELECT * FROM readings WHERE phoneTimestamp >= :from ORDER BY phoneTimestamp")
    fun observeSince(from: Long): Flow<List<ReadingEntity>>

    @Query("SELECT * FROM readings WHERE phoneTimestamp >= :from ORDER BY phoneTimestamp")
    suspend fun getSince(from: Long): List<ReadingEntity>
}

@Dao
interface AlertDao {
    @Insert
    suspend fun insert(alert: AlertEntity): Long

    @Query("SELECT * FROM alerts WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun observeForSession(sessionId: Long): Flow<List<AlertEntity>>
}
