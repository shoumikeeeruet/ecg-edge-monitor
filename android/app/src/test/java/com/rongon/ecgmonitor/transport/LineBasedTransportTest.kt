package com.rongon.ecgmonitor.transport

import app.cash.turbine.test
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.DeviceTarget
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Fake transport that lets the test push raw bytes like a BLE notification would. */
private class FakeTransport : LineBasedTransport() {
    fun push(text: String) = onBytes(text.toByteArray())
    override suspend fun connect(target: DeviceTarget) {
        state.value = ConnectionState.Connected("Fake")
    }
    override suspend fun disconnect() {
        state.value = ConnectionState.Disconnected
    }
}

class LineBasedTransportTest {

    private fun line(seq: Int, rhythm: String) =
        "{\"seq\":$seq,\"lead_off\":false,\"quality\":{\"label\":\"Good\"},\"rhythm\":{\"label\":\"$rhythm\"}}\n"

    @Test
    fun splitChunksAndGarbage_produceReadingsAndCounters() = runTest {
        val t = FakeTransport()
        t.readings.test {
            val full = line(1, "Normal") + "not json\n" + line(2, "AF") + line(4, "Other")
            // Deliver in awkward 7-byte chunks, like small BLE packets.
            full.chunked(7).forEach { t.push(it) }
            assertEquals(RhythmLabel.NORMAL, awaitItem().rhythm)
            assertEquals(RhythmLabel.AF, awaitItem().rhythm)
            assertEquals(RhythmLabel.OTHER, awaitItem().rhythm)
            cancelAndIgnoreRemainingEvents()
        }
        val stats = t.linkStats.value
        assertEquals(3L, stats.frames)
        assertEquals(1L, stats.parseErrors)
        assertEquals(1L, stats.seqGaps) // seq 2 -> 4
    }

    @Test
    fun connectionStateFollowsTransport() = runTest {
        val t = FakeTransport()
        t.connectionState.test {
            assertEquals(ConnectionState.Disconnected, awaitItem())
            t.connect(DeviceTarget.Demo(com.rongon.ecgmonitor.domain.model.DemoScenario.NORMAL))
            assertEquals(ConnectionState.Connected("Fake"), awaitItem())
            t.disconnect()
            assertEquals(ConnectionState.Disconnected, awaitItem())
        }
    }

    @Test
    fun waveformLines_goToWaveformFlow_notCountedAsErrors() = runTest {
        val t = FakeTransport()
        t.waveform.test {
            (line(1, "Normal") + "W,5,1,2,3\n").chunked(9).forEach { t.push(it) }
            assertEquals(5, awaitItem().seq)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1L, t.linkStats.value.frames)
        assertEquals(0L, t.linkStats.value.parseErrors)
    }
}
