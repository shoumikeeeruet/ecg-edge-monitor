package com.rongon.ecgmonitor.transport.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.rongon.ecgmonitor.domain.model.ScannedDevice
import com.rongon.ecgmonitor.util.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Thrown into the scan flow when scanning cannot start. */
class ScanException(message: String) : Exception(message)

/**
 * Scans for the ESP32. The 128-bit service UUID may be in the scan response rather than the
 * advertisement, so filtering is done in the app: a device matches if it advertises the
 * Nordic UART Service or its name starts with "ECG". [showAll] lists every BLE device.
 */
@SuppressLint("MissingPermission")
@Singleton
class BleScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun isBluetoothAvailable(): Boolean = adapter != null

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    /** Emits the growing list of matching devices until the collector cancels. */
    fun scan(showAll: Boolean): Flow<List<ScannedDevice>> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null || !isBluetoothEnabled()) {
            close(ScanException("Bluetooth is turned off"))
            return@callbackFlow
        }
        if (!Permissions.hasBluetooth(context)) {
            close(ScanException("Bluetooth permission is missing"))
            return@callbackFlow
        }
        val found = linkedMapOf<String, ScannedDevice>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val uuids = result.scanRecord?.serviceUuids.orEmpty().map { it.uuid }
                val name = result.scanRecord?.deviceName ?: try {
                    result.device.name
                } catch (_: SecurityException) {
                    null
                }
                val matches = BleTransport.NUS_SERVICE in uuids || name?.startsWith("ECG", ignoreCase = true) == true
                if (showAll || matches) {
                    found[result.device.address] = ScannedDevice(
                        address = result.device.address,
                        name = name ?: "Unknown",
                        rssi = result.rssi,
                    )
                    trySend(found.values.sortedByDescending { it.rssi })
                }
            }

            override fun onScanFailed(errorCode: Int) {
                close(ScanException("Scan failed (code $errorCode)"))
            }
        }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(null, settings, callback)
        } catch (e: SecurityException) {
            close(ScanException("Bluetooth permission is missing"))
            return@callbackFlow
        }
        trySend(emptyList())
        awaitClose {
            try {
                scanner.stopScan(callback)
            } catch (_: Exception) {
            }
        }
    }
}
