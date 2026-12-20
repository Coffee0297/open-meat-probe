package io.github.coffee0297.openmeatprobe.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class FoundDevice(val name: String, val address: String, val rssi: Int)

/** Scans for devices whose advertised name contains JOYBIBIQ. Needs the scan permission. */
@SuppressLint("MissingPermission")
class Scanner(private val context: Context) {
    fun isBluetoothOn(): Boolean = context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    /** Emits the growing list of devices found; collect it only while the Scan screen is shown. */
    fun scan(): Flow<List<FoundDevice>> = callbackFlow {
        val scanner = context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
        if (scanner == null) { close(); return@callbackFlow }
        val found = LinkedHashMap<String, FoundDevice>()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull()
                if (!NameFilter.isThermometer(name)) return
                found[result.device.address] = FoundDevice(name!!, result.device.address, result.rssi)
                trySend(found.values.toList())
            }
        }
        try {
            scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb)
        } catch (e: SecurityException) {
            close(); return@callbackFlow
        }
        awaitClose { try { scanner.stopScan(cb) } catch (e: SecurityException) { /* revoked */ } }
    }
}
