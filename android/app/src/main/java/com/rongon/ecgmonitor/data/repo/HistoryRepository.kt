package com.rongon.ecgmonitor.data.repo

import com.rongon.ecgmonitor.data.db.AlertDao
import com.rongon.ecgmonitor.data.db.ReadingDao
import com.rongon.ecgmonitor.data.db.SessionDao
import com.rongon.ecgmonitor.data.db.SessionWithCounts
import com.rongon.ecgmonitor.data.db.toDomain
import com.rongon.ecgmonitor.data.export.CsvExporter
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.Session
import com.rongon.ecgmonitor.domain.model.StoredAlert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Read/delete/export access to stored sessions. */
@Singleton
class HistoryRepository @Inject constructor(
    private val sessionDao: SessionDao,
    private val readingDao: ReadingDao,
    private val alertDao: AlertDao,
) {
    fun sessions(from: Long): Flow<List<SessionWithCounts>> = sessionDao.observeWithCounts(from)

    fun session(id: Long): Flow<Session?> = sessionDao.observe(id).map { it?.toDomain() }

    fun readingsForSession(id: Long): Flow<List<EcgReading>> =
        readingDao.observeForSession(id).map { list -> list.map { it.toDomain() } }

    fun readingsSince(from: Long): Flow<List<EcgReading>> =
        readingDao.observeSince(from).map { list -> list.map { it.toDomain() } }

    fun alertsForSession(id: Long): Flow<List<StoredAlert>> =
        alertDao.observeForSession(id).map { list -> list.map { it.toDomain() } }

    suspend fun csvForSession(id: Long): String =
        CsvExporter.build(readingDao.getForSession(id).map { id to it.toDomain() })

    suspend fun csvSince(from: Long, hideBad: Boolean): String =
        CsvExporter.build(
            readingDao.getSince(from)
                .map { it.sessionId to it.toDomain() }
                .filter { !hideBad || it.second.isValid },
        )

    suspend fun deleteSession(id: Long) = sessionDao.delete(id)

    suspend fun deleteAll() = sessionDao.deleteAll()

    /** Removes finished sessions older than [days]. */
    suspend fun purgeOlderThan(days: Int) {
        sessionDao.deleteOlderThan(System.currentTimeMillis() - days * 24L * 3_600_000L)
    }
}
