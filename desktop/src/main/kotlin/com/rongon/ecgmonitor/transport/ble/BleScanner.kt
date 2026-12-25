package com.rongon.ecgmonitor.transport.ble

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.juul.kable.Scanner
import com.juul.kable.btleplug.ffi.isAdapterOn
import com.juul.kable.btleplug.ffi.isSupported
import com.rongon.ecgmonitor.domain.model.ScannedDevice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/** Thrown into the scan flow when scanning cannot start. */
class ScanException(message: String) : Exception(message)

/** Asks Windows about the Bluetooth adapter. Never throws: a missing driver counts as "no". */
internal object BluetoothAdapter {
    suspend fun isPresent(): Boolean = safe { isSupported() }
    suspend fun isOn(): Boolean = safe { isAdapterOn() }

    private suspend fun safe(query: suspend () -> Boolean): Boolean = try {
        query()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) { // includes UnsatisfiedLinkError from the native library
        false
    }
}

/**
 * Scans for the ESP32. A device matches if it advertises the Nordic UART Service or its name
 * starts with "ECG" (same rule as on Android). `showAll` lists every BLE device.
 */
class BleScanner(scope: CoroutineScope) {

    // Compose state: the Device screen updates by itself when Bluetooth is switched on or off.
    private var available by mutableStateOf(true)
    private var enabled by mutableStateOf(true)

    init {
        scope.launch(Dispatchers.IO) {
            while (true) {
                available = BluetoothAdapter.isPresent()
                enabled = available && BluetoothAdapter.isOn()
                delay(ADAPTER_POLL_MS)
            }
        }
    }

    fun isBluetoothAvailable(): Boolean = available

    fun isBluetoothEnabled(): Boolean = enabled

    /** Emits the growing list of matching devices until the collector cancels. */
    fun scan(showAll: Boolean): Flow<List<ScannedDevice>> = flow {
        if (!BluetoothAdapter.isOn()) throw ScanException("Bluetooth is turned off")
        emit(emptyList())
        val found = linkedMapOf<String, ScannedDevice>()
        Scanner().advertisements
            .catch { e -> throw ScanException("Scan failed (${e.message})") }
            .collect { adv ->
                val address = adv.identifier.toString()
                val name = adv.name ?: found[address]?.name
                val matches = BleTransport.NUS_SERVICE in adv.uuids || name?.startsWith("ECG", ignoreCase = true) == true
                if (showAll || matches || address in found) {
                    found[address] = ScannedDevice(address = address, name = name ?: "Unknown", rssi = adv.rssi)
                    emit(found.values.sortedByDescending { it.rssi })
                }
            }
    }.flowOn(Dispatchers.IO)

    private companion object {
        const val ADAPTER_POLL_MS = 3_000L
    }
}
