package com.rongon.ecgmonitor.domain.alert

import com.rongon.ecgmonitor.domain.model.AlertEvent
import com.rongon.ecgmonitor.domain.model.AlertSettings
import com.rongon.ecgmonitor.domain.model.AlertType
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertEngineTest {

    private var now = 0L
    private fun engine(settings: AlertSettings = AlertSettings()) = AlertEngine(settings) { now }

    private fun reading(
        rhythm: RhythmLabel = RhythmLabel.NORMAL,
        quality: QualityLabel = QualityLabel.GOOD,
        leadOff: Boolean = false,
        v: Int = 0,
    ) = EcgReading(phoneTimestamp = now, leadOff = leadOff, quality = quality, rhythm = rhythm, vCount = v)

    /** Advances the fake clock by 5 s and feeds one reading. */
    private fun AlertEngine.step(r: () -> EcgReading): List<AlertEvent> {
        now += 5_000
        return onReading(r())
    }

    private fun List<AlertEvent>.raised(type: AlertType) = any { it is AlertEvent.Raised && it.type == type }
    private fun List<AlertEvent>.cleared(type: AlertType) = any { it is AlertEvent.Cleared && it.type == type }

    @Test
    fun afRaisedAfterThreeConsecutiveValidWindows() {
        val e = engine()
        assertTrue(e.step { reading(RhythmLabel.AF) }.isEmpty())
        assertTrue(e.step { reading(RhythmLabel.AF) }.isEmpty())
        assertTrue(e.step { reading(RhythmLabel.AF) }.raised(AlertType.AF_SUSPECTED))
        assertEquals(3, e.currentAfStreak)
    }

    @Test
    fun badReadingResetsAfStreak() {
        val e = engine()
        e.step { reading(RhythmLabel.AF) }
        e.step { reading(RhythmLabel.AF) }
        e.step { reading(RhythmLabel.AF, quality = QualityLabel.BAD) }
        assertEquals(0, e.currentAfStreak)
        assertTrue(e.step { reading(RhythmLabel.AF) }.isEmpty())
        assertTrue(e.step { reading(RhythmLabel.AF) }.isEmpty())
        assertTrue(e.step { reading(RhythmLabel.AF) }.raised(AlertType.AF_SUSPECTED))
    }

    @Test
    fun leadOffNeverCountsTowardAf() {
        val e = engine()
        repeat(10) {
            val ev = e.step { reading(RhythmLabel.AF, leadOff = true) }
            assertTrue(!ev.raised(AlertType.AF_SUSPECTED))
        }
        assertEquals(0, e.currentAfStreak)
    }

    @Test
    fun activeAlertIsDeduplicatedAndClears() {
        val e = engine()
        repeat(3) { e.step { reading(RhythmLabel.AF) } }
        repeat(5) { assertTrue(!e.step { reading(RhythmLabel.AF) }.raised(AlertType.AF_SUSPECTED)) }
        assertTrue(e.step { reading(RhythmLabel.NORMAL) }.cleared(AlertType.AF_SUSPECTED))
    }

    @Test
    fun cooldownSuppressesRepeatAlert() {
        val e = engine(AlertSettings(cooldownMinutes = 5))
        repeat(3) { e.step { reading(RhythmLabel.AF) } }
        e.step { reading(RhythmLabel.NORMAL) }
        // Second episode within 5 minutes: suppressed.
        val second = (1..3).flatMap { e.step { reading(RhythmLabel.AF) } }
        assertTrue(!second.raised(AlertType.AF_SUSPECTED))
        // Suppressed activation ends silently.
        assertTrue(!e.step { reading(RhythmLabel.NORMAL) }.cleared(AlertType.AF_SUSPECTED))
        // After the cooldown a new episode alerts again.
        now += 5 * 60_000L
        val third = (1..3).flatMap { e.step { reading(RhythmLabel.AF) } }
        assertTrue(third.raised(AlertType.AF_SUSPECTED))
    }

    @Test
    fun leadOffTooLong_usesClock() {
        val e = engine(AlertSettings(leadOffSeconds = 10))
        assertTrue(e.step { reading(leadOff = true) }.isEmpty()) // t=0 of lead-off
        assertTrue(e.step { reading(leadOff = true) }.isEmpty()) // 5 s
        assertTrue(e.step { reading(leadOff = true) }.isEmpty()) // 10 s (not more than 10)
        assertTrue(e.step { reading(leadOff = true) }.raised(AlertType.LEAD_OFF_TOO_LONG)) // 15 s
        assertTrue(e.step { reading() }.cleared(AlertType.LEAD_OFF_TOO_LONG))
    }

    @Test
    fun poorSignalTooLong() {
        val e = engine(AlertSettings(poorSignalSeconds = 60))
        var raised = false
        repeat(14) { if (e.step { reading(quality = QualityLabel.BAD) }.raised(AlertType.SIGNAL_POOR_TOO_LONG)) raised = true }
        assertTrue(raised)
    }

    @Test
    fun frequentVBeats_slidingWindow() {
        val e = engine(AlertSettings(vBeatsThreshold = 5, vBeatsWindowCount = 5))
        assertTrue(e.step { reading(v = 2) }.isEmpty())
        assertTrue(e.step { reading(v = 2) }.isEmpty())
        assertTrue(e.step { reading(v = 1) }.raised(AlertType.FREQUENT_V_BEATS))
        // Window slides: older beats drop out and the alert clears.
        var cleared = false
        repeat(5) { if (e.step { reading(v = 0) }.cleared(AlertType.FREQUENT_V_BEATS)) cleared = true }
        assertTrue(cleared)
    }

    @Test
    fun connectionLostAndRestored() {
        val e = engine()
        assertTrue(e.onConnectionLost().raised(AlertType.CONNECTION_LOST))
        assertTrue(e.onConnectionLost().isEmpty())
        assertTrue(e.onConnected().cleared(AlertType.CONNECTION_LOST))
    }

    @Test
    fun disabledRuleNeverFires() {
        val e = engine(AlertSettings(afEnabled = false))
        repeat(10) { assertTrue(!e.step { reading(RhythmLabel.AF) }.raised(AlertType.AF_SUSPECTED)) }
    }
}
