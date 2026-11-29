package com.rongon.ecgmonitor.transport.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.util.Log
import com.rongon.ecgmonitor.BuildConfig
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.DeviceTarget
import com.rongon.ecgmonitor.domain.model.LinkStats
import com.rongon.ecgmonitor.transport.LineBasedTransport
import com.rongon.ecgmonitor.util.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.update
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * BLE link to the ESP32 using the Nordic UART Service (see docs/ESP32_CONTRACT.md).
 *
 * Flow: connectGatt -> request MTU 247 -> discover services -> enable TX notifications.
 * Notifications are re-assembled into NDJSON lines by [LineBasedTransport].
 * If the link drops without the user asking, it reconnects with exponential backoff (1 s .. 30 s).
 *
 * All Bluetooth calls are guarded by a runtime permission check, so the class-level
 * MissingPermission suppression is safe.
 */
@SuppressLint("MissingPermission")
@Singleton
class BleTransport @Inject constructor(
    @ApplicationContext private val context: Context,
) : LineBasedTransport() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val bluetoothManager = context.getSystemService(BluetoothManager::class.java)

    private var gatt: BluetoothGatt? = null
    private var target: DeviceTarget.Ble? = null
    private var userDisconnect = false
    private var reconnectJob: Job? = null
    private var rssiJob: Job? = null
    private var attempt = 0

    override suspend fun connect(target: DeviceTarget) {
        val ble = target as? DeviceTarget.Ble ?: run {
            state.value = ConnectionState.Error("Not a Bluetooth device")
            return
        }
        this.target = ble
        userDisconnect = false
        attempt = 0
        reconnectJob?.cancel()
        stats.value = LinkStats()
        openGatt(ble)
    }

    override suspend fun disconnect() {
        userDisconnect = true
        reconnectJob?.cancel()
        rssiJob?.cancel()
        closeGatt()
        state.value = ConnectionState.Disconnected
    }

    private fun openGatt(ble: DeviceTarget.Ble) {
        val adapter = bluetoothManager?.adapter
        when {
            adapter == null -> {
                state.value = ConnectionState.Error("Bluetooth is not available on this phone")
                return
            }
            !Permissions.hasBluetooth(context) -> {
                state.value = ConnectionState.Error("Bluetooth permission is missing")
                return
            }
            !adapter.isEnabled -> {
                state.value = ConnectionState.Error("Bluetooth is turned off")
                scheduleReconnect()
                return
            }
        }
        closeGatt()
        resetStream()
        state.value = ConnectionState.Connecting
        val device: BluetoothDevice = try {
            adapter!!.getRemoteDevice(ble.address)
        } catch (e: IllegalArgumentException) {
            state.value = ConnectionState.Error("Invalid device address")
            return
        }
        gatt = try {
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            state.value = ConnectionState.Error("Bluetooth permission is missing")
            null
        }
    }

    private fun closeGatt() {
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: SecurityException) {
        }
        gatt = null
    }

    private fun scheduleReconnect() {
        val ble = target ?: return
        if (userDisconnect) return
        reconnectJob?.cancel()
        val delayMs = (1_000L shl attempt.coerceAtMost(5)).coerceAtMost(30_000L)
        attempt++
        log("Reconnecting in $delayMs ms (attempt $attempt)")
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!userDisconnect) openGatt(ble)
        }
    }

    private fun startRssiPolling(g: BluetoothGatt) {
        rssiJob?.cancel()
        rssiJob = scope.launch {
            while (isActive) {
                try {
                    g.readRemoteRssi()
                } catch (_: SecurityException) {
                }
                delay(10_000)
            }
        }
    }

    private val callback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            log("Connection state $newState status $status")
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                if (!g.requestMtu(DESIRED_MTU)) g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                rssiJob?.cancel()
                try {
                    g.close()
                } catch (_: SecurityException) {
                }
                if (gatt == g) gatt = null
                if (userDisconnect) {
                    state.value = ConnectionState.Disconnected
                } else {
                    state.value = ConnectionState.Connecting
                    scheduleReconnect()
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            stats.update { it.copy(mtu = mtu) }
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val tx = g.getService(NUS_SERVICE)?.getCharacteristic(NUS_TX)
            if (status != BluetoothGatt.GATT_SUCCESS || tx == null) {
                state.value = ConnectionState.Error("ECG service not found on this device")
                g.disconnect()
                return
            }
            g.setCharacteristicNotification(tx, true)
            val cccd = tx.getDescriptor(CCCD) ?: run {
                markConnected(g)
                return
            }
            val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(cccd, value)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = value
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (descriptor.uuid == CCCD) {
                if (status == BluetoothGatt.GATT_SUCCESS) markConnected(g)
                else state.value = ConnectionState.Error("Could not enable notifications")
            }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (c.uuid == NUS_TX) onBytes(value)
        }

        @Deprecated("Used on Android 12 and older")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && c.uuid == NUS_TX) {
                c.value?.let { onBytes(it) }
            }
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) stats.update { it.copy(rssi = rssi) }
        }
    }

    private fun markConnected(g: BluetoothGatt) {
        attempt = 0
        // Faster connection interval for the live waveform stream.
        try {
            g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
        } catch (_: SecurityException) {
        }
        val name = target?.name?.ifBlank { null } ?: "ECG-Monitor"
        state.value = ConnectionState.Connected(deviceName = name)
        startRssiPolling(g)
    }

    private fun log(msg: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, msg)
    }

    companion object {
        private const val TAG = "BleTransport"
        private const val DESIRED_MTU = 247
        val NUS_SERVICE: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        val NUS_RX: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
        val NUS_TX: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
