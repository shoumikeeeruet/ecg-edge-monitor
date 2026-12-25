package com.rongon.ecgmonitor.di

import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.DemoScenario
import com.rongon.ecgmonitor.domain.model.TransportType
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Runs the real app objects (database, settings, demo device) without a window. */
class AppGraphTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun demoSession_isShownStoredAndExported() = runBlocking {
        withTimeout(30_000) {
            val graph = AppGraph(folder.newFolder())
            graph.settings.update { it.copy(transport = TransportType.DEMO, demoScenario = DemoScenario.NORMAL) }

            graph.monitor.start()
            assertTrue(graph.monitor.waveform.first().samples.isNotEmpty())
            val reading = graph.monitor.latest.filterNotNull().first()
            assertTrue(reading.isValid)
            val stored = graph.history.sessions(from = 0).first { it.singleOrNull()?.readingCount == 1 }.single()
            graph.monitor.stop()

            assertEquals(ConnectionState.Disconnected, graph.monitor.connectionState.first { it == ConnectionState.Disconnected })
            assertNotNull(graph.history.session(stored.session.id).first()?.endTime)
            assertEquals(2, graph.history.csvForSession(stored.session.id).trim().lines().size)

            graph.history.deleteAll()
            assertTrue(graph.history.sessions(from = 0).first().isEmpty())
        }
    }

    @Test
    fun crashedSession_isClosedOnNextStart() = runBlocking {
        withTimeout(30_000) {
            val graph = AppGraph(folder.newFolder())
            graph.monitor.start()
            graph.cleanUp() // what the next start does
            assertNotNull(graph.history.sessions(from = 0).first().single().session.endTime)
            graph.monitor.stop()
        }
    }

    @Test
    fun bluetoothWithoutAdapter_reportsProblemInsteadOfCrashing() = runBlocking {
        withTimeout(60_000) {
            val graph = AppGraph(folder.newFolder())
            graph.settings.update {
                it.copy(transport = TransportType.BLE, lastDeviceAddress = "AA:BB:CC:DD:EE:FF", lastDeviceName = "ECG-Monitor")
            }
            graph.monitor.start()
            graph.monitor.connectionState.first { it is ConnectionState.Error }
            graph.monitor.stop()
        }
    }
}
