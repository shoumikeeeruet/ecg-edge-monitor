package com.rongon.ecgmonitor.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** One connection period. [endTime] is null while the session is running. */
@Entity(tableName = "sessions", indices = [Index("startTime")])
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    val endTime: Long? = null,
    val deviceName: String,
    val transportType: String,
)

/** One stored result frame. Labels are stored as enum names (e.g. "GOOD", "AF"). */
@Entity(
    tableName = "readings",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId"), Index("phoneTimestamp")],
)
data class ReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val phoneTimestamp: Long,
    val deviceUptimeMs: Long?,
    val seq: Long?,
    val leadOff: Boolean,
    val qualityLabel: String,
    val qualityConf: Float?,
    val rhythmLabel: String,
    val rhythmConf: Float?,
    val nCount: Int?,
    val sCount: Int?,
    val vCount: Int?,
    val hr: Int?,
    @ColumnInfo(defaultValue = "1") val version: Int = 1,
)

/** One raised alert. */
@Entity(
    tableName = "alerts",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class AlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val timestamp: Long,
    val type: String,
    val message: String,
)

/** Session row plus summary counts for the History list. */
data class SessionWithCounts(
    @Embedded val session: SessionEntity,
    val readingCount: Int,
    val afCount: Int,
    val badCount: Int,
)
