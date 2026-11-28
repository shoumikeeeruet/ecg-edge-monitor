package com.rongon.ecgmonitor.data.db

import com.rongon.ecgmonitor.domain.model.AlertType
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import com.rongon.ecgmonitor.domain.model.Session
import com.rongon.ecgmonitor.domain.model.StoredAlert
import com.rongon.ecgmonitor.domain.model.TransportType

fun EcgReading.toEntity(sessionId: Long) = ReadingEntity(
    sessionId = sessionId,
    phoneTimestamp = phoneTimestamp,
    deviceUptimeMs = deviceUptimeMs,
    seq = seq,
    leadOff = leadOff,
    qualityLabel = quality.name,
    qualityConf = qualityConf,
    rhythmLabel = rhythm.name,
    rhythmConf = rhythmConf,
    nCount = nCount,
    sCount = sCount,
    vCount = vCount,
    hr = hr,
    version = version,
)

fun ReadingEntity.toDomain() = EcgReading(
    phoneTimestamp = phoneTimestamp,
    version = version,
    seq = seq,
    deviceUptimeMs = deviceUptimeMs,
    leadOff = leadOff,
    quality = QualityLabel.entries.firstOrNull { it.name == qualityLabel } ?: QualityLabel.UNKNOWN,
    qualityConf = qualityConf,
    rhythm = RhythmLabel.entries.firstOrNull { it.name == rhythmLabel } ?: RhythmLabel.UNKNOWN,
    rhythmConf = rhythmConf,
    nCount = nCount,
    sCount = sCount,
    vCount = vCount,
    hr = hr,
)

fun SessionEntity.toDomain() = Session(
    id = id,
    startTime = startTime,
    endTime = endTime,
    deviceName = deviceName,
    transportType = TransportType.entries.firstOrNull { it.name == transportType } ?: TransportType.DEMO,
)

fun AlertEntity.toDomain() = StoredAlert(
    id = id,
    sessionId = sessionId,
    timestamp = timestamp,
    type = AlertType.entries.firstOrNull { it.name == type } ?: AlertType.CONNECTION_LOST,
    message = message,
)
