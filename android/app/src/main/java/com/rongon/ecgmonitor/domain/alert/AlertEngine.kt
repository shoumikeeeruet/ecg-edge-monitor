package com.rongon.ecgmonitor.domain.alert

import com.rongon.ecgmonitor.domain.model.AlertEvent
import com.rongon.ecgmonitor.domain.model.AlertSettings
import com.rongon.ecgmonitor.domain.model.AlertType
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel

/**
 * Pure alert logic (no Android dependencies).
 *
 * Rules:
 * - [AlertType.AF_SUSPECTED]: N consecutive *valid* readings labelled AF. A Bad-quality or
 *   lead-off reading never counts and resets the streak.
 * - [AlertType.FREQUENT_V_BEATS]: sum of V beats over the last K valid readings >= threshold.
 * - [AlertType.LEAD_OFF_TOO_LONG]: lead off for longer than the configured seconds.
 * - [AlertType.SIGNAL_POOR_TOO_LONG]: Bad quality (lead on) for longer than the configured seconds.
 * - [AlertType.CONNECTION_LOST]: reported by the transport through [onConnectionLost].
 *
 * Each rule raises once per activation (de-duplication), respects a per-type cooldown, and
 * emits [AlertEvent.Cleared] when a raised condition ends.
 *
 * @param clock injectable time source in milliseconds (for tests).
 */
class AlertEngine(
    settings: AlertSettings = AlertSettings(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    var settings: AlertSettings = settings
        private set

    private var afStreak = 0
    private val vWindow = ArrayDeque<Int>()
    private var leadOffSince: Long? = null
    private var poorSince: Long? = null

    private val active = mutableSetOf<AlertType>()
    private val raisedForActivation = mutableSetOf<AlertType>()
    private val lastRaised = mutableMapOf<AlertType, Long>()

    /** Current AF streak (exposed for UI/debug and tests). */
    val currentAfStreak: Int get() = afStreak

    /** Replaces the rules. Active states are re-evaluated on the next reading. */
    fun updateSettings(newSettings: AlertSettings) {
        settings = newSettings
        while (vWindow.size > newSettings.vBeatsWindowCount.coerceAtLeast(1)) vWindow.removeFirst()
    }

    /** Processes one reading and returns the alert events it caused (often none). */
    fun onReading(reading: EcgReading): List<AlertEvent> {
        val now = clock()
        val events = mutableListOf<AlertEvent>()

        // Any reading means the link is alive.
        update(AlertType.CONNECTION_LOST, false, now, events)

        // AF streak: only valid readings count; invalid ones reset the streak.
        afStreak = if (reading.isValid && reading.rhythm == RhythmLabel.AF) afStreak + 1 else 0
        update(
            AlertType.AF_SUSPECTED,
            settings.afEnabled && afStreak >= settings.afConsecutiveWindows.coerceAtLeast(1),
            now,
            events,
        )

        // Frequent V beats over a sliding window of valid readings.
        if (reading.isValid) {
            vWindow.addLast(reading.vCount ?: 0)
            while (vWindow.size > settings.vBeatsWindowCount.coerceAtLeast(1)) vWindow.removeFirst()
        }
        update(
            AlertType.FREQUENT_V_BEATS,
            settings.vBeatsEnabled && vWindow.sum() >= settings.vBeatsThreshold.coerceAtLeast(1),
            now,
            events,
        )

        // Lead off for too long.
        leadOffSince = if (reading.leadOff) leadOffSince ?: now else null
        val leadOffMs = leadOffSince?.let { now - it } ?: -1
        update(
            AlertType.LEAD_OFF_TOO_LONG,
            settings.leadOffEnabled && leadOffMs > settings.leadOffSeconds * 1000L,
            now,
            events,
        )

        // Poor signal for too long (lead on, quality Bad).
        val poor = !reading.leadOff && reading.quality == QualityLabel.BAD
        poorSince = if (poor) poorSince ?: now else null
        val poorMs = poorSince?.let { now - it } ?: -1
        update(
            AlertType.SIGNAL_POOR_TOO_LONG,
            settings.poorSignalEnabled && poorMs > settings.poorSignalSeconds * 1000L,
            now,
            events,
        )
        return events
    }

    /** Call when the transport lost an established connection. */
    fun onConnectionLost(): List<AlertEvent> {
        val events = mutableListOf<AlertEvent>()
        resetSignalState()
        update(AlertType.CONNECTION_LOST, settings.connectionLostEnabled, clock(), events)
        return events
    }

    /** Call when a connection is (re-)established. */
    fun onConnected(): List<AlertEvent> {
        val events = mutableListOf<AlertEvent>()
        update(AlertType.CONNECTION_LOST, false, clock(), events)
        return events
    }

    /** Forgets all state (new session). Cooldowns are kept so a reconnect does not spam alerts. */
    fun reset() {
        resetSignalState()
        active.clear()
        raisedForActivation.clear()
    }

    private fun resetSignalState() {
        afStreak = 0
        vWindow.clear()
        leadOffSince = null
        poorSince = null
    }

    private fun update(type: AlertType, condition: Boolean, now: Long, out: MutableList<AlertEvent>) {
        val wasActive = type in active
        when {
            condition && !wasActive -> {
                active += type
                val last = lastRaised[type]
                val cooldownMs = settings.cooldownMinutes.coerceAtLeast(0) * 60_000L
                if (last == null || now - last >= cooldownMs) {
                    lastRaised[type] = now
                    raisedForActivation += type
                    out += AlertEvent.Raised(type, now)
                }
            }
            !condition && wasActive -> {
                active -= type
                if (raisedForActivation.remove(type)) out += AlertEvent.Cleared(type, now)
            }
        }
    }
}
