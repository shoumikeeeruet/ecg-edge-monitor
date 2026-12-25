package com.rongon.ecgmonitor.transport.ble

import com.juul.kable.Advertisement
import com.juul.kable.ExperimentalKableApi
import com.juul.kable.Peripheral
import com.juul.kable.Scanner
import com.juul.kable.State
import com.juul.kable.WriteType
import com.juul.kable.characteristicOf
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.DeviceTarget
import com.rongon.ecgmonitor.domain.model.LinkStats
import com.rongon.ecgmonitor.transport.LineBasedTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.uuid.Uuid

/**
 * BLE link to the ESP32 using the Nordic UART Service (see docs/ESP32_CONTRACT.md).
 *
 * Flow: scan for the saved address -> connect -> discover services -> enable TX notifications.
 * Notifications are re-assembled into NDJSON lines by [LineBasedTransport].
 * If the link drops without the user asking, it reconnects with exponential backoff (1 s .. 30 s).
 * Windows negotiates the MTU by itself.
 */
class BleTransport : LineBasedTransport() {

    /** A problem that is shown to the user before the next try. */
    private class LinkProblem(message: String) : Exception(message)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var linkJob: Job? = null

    override suspend fun connect(target: DeviceTarget) {
        val ble = target as? DeviceTarget.Ble ?: run {
            state.value = ConnectionState.Error("Not a Bluetooth device")
            return
        }
        linkJob?.cancelAndJoin()
        stats.value = LinkStats()
        state.value = ConnectionState.Connecting
        linkJob = scope.launch { keepConnected(ble) }
    }

    override suspend fun disconnect() {
        linkJob?.cancelAndJoin()
        linkJob = null
        state.value = ConnectionState.Disconnected
    }

    private suspend fun keepConnected(ble: DeviceTarget.Ble) {
        var attempt = 0
        while (true) {
            state.value = ConnectionState.Connecting
            var next: ConnectionState = ConnectionState.Connecting
            try {
                runLink(ble, onConnected = { attempt = 0 })
            } catch (e: TimeoutCancellationException) {
                next = ConnectionState.Error("The device did not answer")
            } catch (e: CancellationException) {
                // Either the user pressed Stop (then this throws) or the link dropped while connecting.
                currentCoroutineContext().ensureActive()
            } catch (e: LinkProblem) {
                next = ConnectionState.Error(e.message.orEmpty())
            } catch (_: Exception) {
                // Dropped or refused by Windows: try again.
            } catch (e: LinkageError) {
                next = ConnectionState.Error("Bluetooth could not start on this PC")
            }
            state.value = next
            delay((1_000L shl attempt.coerceAtMost(5)).coerceAtMost(MAX_BACKOFF_MS))
            attempt++
        }
    }

    /** One connection from start to end. Returns when the link has dropped. */
    private suspend fun runLink(ble: DeviceTarget.Ble, onConnected: () -> Unit) {
        if (!BluetoothAdapter.isOn()) throw LinkProblem("Bluetooth is turned off")
        val advertisement = find(ble.address)
            ?: throw LinkProblem("${ble.name} not found. Check that it is on and near the PC")
        stats.update { it.copy(rssi = advertisement.rssi.takeIf(::isRealRssi)) }
        resetStream()

        val peripheral = Peripheral(advertisement)
        try {
            withTimeout(CONNECT_TIMEOUT_MS) { peripheral.connect() }
            val hasTx = peripheral.services.value.orEmpty()
                .firstOrNull { it.serviceUuid == NUS_SERVICE }
                ?.characteristics?.any { it.characteristicUuid == NUS_TX } == true
            if (!hasTx) throw LinkProblem("ECG service not found on this device")

            coroutineScope {
                val notifications = launch {
                    peripheral.observe(characteristicOf(NUS_SERVICE, NUS_TX)) {
                        onConnected()
                        state.value = ConnectionState.Connected(deviceName = ble.name.ifBlank { "ECG-Monitor" })
                    }.collect { onBytes(it) }
                }
                val details = launch { pollLinkDetails(peripheral) }
                peripheral.state.first { it is State.Disconnected }
                notifications.cancel()
                details.cancel()
            }
        } finally {
            withContext(NonCancellable) {
                withTimeoutOrNull(DISCONNECT_TIMEOUT_MS) {
                    try {
                        peripheral.disconnect()
                    } catch (_: Exception) {
                        // Already gone.
                    }
                }
                peripheral.close()
            }
        }
    }

    /** Windows can only connect to a device it has seen, so wait for its advertisement first. */
    private suspend fun find(address: String): Advertisement? = withTimeoutOrNull(FIND_TIMEOUT_MS) {
        Scanner().advertisements.first { it.identifier.toString().equals(address, ignoreCase = true) }
    }

    @OptIn(ExperimentalKableApi::class)
    private suspend fun pollLinkDetails(peripheral: Peripheral) = coroutineScope {
        while (isActive) {
            try {
                val mtu = peripheral.maximumWriteValueLengthForType(WriteType.WithoutResponse) + ATT_HEADER
                val rssi = peripheral.rssi().takeIf(::isRealRssi)
                stats.update { it.copy(mtu = mtu, rssi = rssi ?: it.rssi) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Only informative: try again later.
            }
            delay(LINK_DETAILS_MS)
        }
    }

    private fun isRealRssi(value: Int) = value in -127..20

    companion object {
        private const val FIND_TIMEOUT_MS = 20_000L
        private const val CONNECT_TIMEOUT_MS = 30_000L
        private const val DISCONNECT_TIMEOUT_MS = 5_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val LINK_DETAILS_MS = 10_000L
        private const val ATT_HEADER = 3
        val NUS_SERVICE: Uuid = Uuid.parse("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val NUS_TX: Uuid = Uuid.parse("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    }
}
