package com.rongon.ecgmonitor.transport.demo

import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.DemoScenario
import com.rongon.ecgmonitor.domain.model.DeviceTarget
import com.rongon.ecgmonitor.domain.model.LinkStats
import com.rongon.ecgmonitor.transport.LineBasedTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Simulated device. Produces the same NDJSON bytes as the ESP32 every [intervalMs] and pushes
 * them through the normal parser, so the whole pipeline is exercised without hardware.
 */
@Singleton
class DemoTransport @Inject constructor() : LineBasedTransport() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    /** Report interval. The real device reports every 5 s. */
    var intervalMs: Long = 5_000

    override suspend fun connect(target: DeviceTarget) {
        val scenario = (target as? DeviceTarget.Demo)?.scenario ?: DemoScenario.FULL_TOUR
        job?.cancel()
        resetStream()
        stats.value = LinkStats(mtu = 247, rssi = -50)
        state.value = ConnectionState.Connecting
        job = scope.launch {
            delay(800)
            state.value = ConnectionState.Connected(deviceName = "Demo (${scenario.name})", isDemo = true)
            val script = DemoScript(scenario, seed = System.nanoTime().toInt())
            while (isActive) {
                onBytes((script.next() + "\n").toByteArray())
                delay(intervalMs)
            }
        }
    }

    override suspend fun disconnect() {
        job?.cancel()
        job = null
        state.value = ConnectionState.Disconnected
    }
}
