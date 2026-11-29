package com.rongon.ecgmonitor.transport.demo

import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.DemoScenario
import com.rongon.ecgmonitor.domain.model.DeviceTarget
import com.rongon.ecgmonitor.domain.model.LinkStats
import com.rongon.ecgmonitor.domain.model.WAVEFORM_SAMPLE_RATE_HZ
import com.rongon.ecgmonitor.transport.LineBasedTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.exp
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
            launch { streamDemoWaveform() }
            while (isActive) {
                onBytes((script.next() + "\n").toByteArray())
                delay(intervalMs)
            }
        }
    }

    /** Synthetic ECG (~72 bpm) as `W,` lines: 25 samples at 125 Hz every 200 ms. */
    private suspend fun streamDemoWaveform() {
        var seq = 0
        var n = 0L
        val sb = StringBuilder()
        while (true) { // stops when the job is cancelled (delay throws)
            sb.setLength(0)
            sb.append("W,").append(seq and 0xFFFF)
            repeat(DEMO_BATCH) {
                val t = (n++ % DEMO_BEAT_SAMPLES) / WAVEFORM_SAMPLE_RATE_HZ.toDouble()
                sb.append(',').append(syntheticEcg(t).toInt())
            }
            sb.append('\n')
            onBytes(sb.toString().toByteArray())
            seq++
            delay(DEMO_BATCH * 1000L / WAVEFORM_SAMPLE_RATE_HZ)
        }
    }

    private fun syntheticEcg(t: Double): Double {
        fun g(a: Double, mu: Double, s: Double) = a * exp(-((t - mu) * (t - mu)) / (2 * s * s))
        return g(60.0, 0.20, 0.025) - g(80.0, 0.33, 0.010) + g(900.0, 0.36, 0.012) -
            g(180.0, 0.39, 0.010) + g(180.0, 0.60, 0.040)
    }

    private companion object {
        const val DEMO_BATCH = 25
        const val DEMO_BEAT_SAMPLES = 104 // 0.83 s per beat ~ 72 bpm
    }

    override suspend fun disconnect() {
        job?.cancel()
        job = null
        state.value = ConnectionState.Disconnected
    }
}
