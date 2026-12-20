package io.github.coffee0297.openmeatprobe.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.core.LinkState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The real thermometer over Bluetooth LE: connectGatt with autoConnect=false on the LE transport,
 * one serialised [GattQueue], notifications on the data characteristic, writes (without response)
 * to the command characteristic only (see [WriteGuard]). Reconnects with [Backoff] after a loss.
 * Callers hold BLUETOOTH_CONNECT before calling [connect]; a missing permission ends in DISCONNECTED.
 */
@SuppressLint("MissingPermission")
class GattThermometerLink(
    private val context: Context,
    private val scope: CoroutineScope,
) : ThermometerLink {
    private val _state = MutableStateFlow(LinkState.DISCONNECTED)
    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    private val queue = GattQueue()

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var command: BluetoothGattCharacteristic? = null
    @Volatile private var userClosed = true
    private var address: String? = null
    private var retry = 0
    private var everConnected = false
    private var retryJob: Job? = null

    override val state: StateFlow<LinkState> = _state
    override val incoming: SharedFlow<ByteArray> = _incoming
    override val clock: Clock = Clock.System
    override val simulated = false

    override fun connect(address: String?) {
        if (address == null) return
        userClosed = false
        this.address = address
        retry = 0
        everConnected = false
        _state.value = LinkState.CONNECTING
        open()
    }

    private fun open() {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val addr = address
        if (adapter == null || !adapter.isEnabled || addr == null) { giveUp(); return }
        try {
            gatt?.close()
            val device = adapter.getRemoteDevice(addr)
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            giveUp()
        } catch (e: IllegalArgumentException) {
            giveUp()
        }
    }

    private fun giveUp() {
        userClosed = true
        _state.value = LinkState.DISCONNECTED
    }

    override fun disconnect() {
        userClosed = true
        retryJob?.cancel()
        queue.abort()
        command = null
        val g = gatt
        gatt = null
        try { g?.disconnect(); g?.close() } catch (e: SecurityException) { /* permission revoked */ }
        _state.value = LinkState.DISCONNECTED
    }

    private fun onLost() {
        command = null
        queue.abort()
        if (userClosed) return
        _state.value = if (everConnected) LinkState.RECONNECTING else LinkState.CONNECTING
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(Backoff.reconnectDelayMs(retry))
            retry++
            if (!userClosed) open()
        }
    }

    override suspend fun write(frame: ByteArray): Boolean {
        val g = gatt ?: return false
        val c = command ?: return false
        if (_state.value != LinkState.CONNECTED) return false
        if (!WriteGuard.allowsFrameWrite(c.service?.uuid, c.uuid, frame)) return false
        return queue.run { writeCommand(g, c, frame) } == BluetoothGatt.GATT_SUCCESS
    }

    private fun writeCommand(g: BluetoothGatt, c: BluetoothGattCharacteristic, frame: ByteArray): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, frame, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            run {
                c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                c.value = frame
                g.writeCharacteristic(c)
            }
        }

    private suspend fun enableNotifications(g: BluetoothGatt, data: BluetoothGattCharacteristic) {
        val cccd = data.getDescriptor(Uuids.CCCD)
        if (!WriteGuard.allowsNotifyEnable(data.service?.uuid, data.uuid) || cccd == null) { g.disconnect(); return }
        val status = queue.run {
            g.setCharacteristicNotification(data, true) && writeDescriptor(g, cccd)
        }
        if (status != BluetoothGatt.GATT_SUCCESS) { g.disconnect(); return }
        retry = 0
        everConnected = true
        _state.value = LinkState.CONNECTED
    }

    private fun writeDescriptor(g: BluetoothGatt, d: BluetoothGattDescriptor): Boolean {
        val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        return if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(d, enable) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            run { d.value = enable; g.writeDescriptor(d) }
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                if (g === gatt) g.discoverServices()
            } else {
                g.close()
                if (g === gatt) { gatt = null; onLost() }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val service = g.getService(Uuids.SERVICE)
            val cmd = service?.getCharacteristic(Uuids.COMMAND)
            val data = service?.getCharacteristic(Uuids.DATA)
            if (status != BluetoothGatt.GATT_SUCCESS || cmd == null || data == null) { g.disconnect(); return }
            command = cmd
            scope.launch { enableNotifications(g, data) }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = queue.complete(status)

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = queue.complete(status)

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (c.uuid == Uuids.DATA) _incoming.tryEmit(value.copyOf())
        }

        @Deprecated("Replaced by the overload with a value on API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33 && c.uuid == Uuids.DATA) {
                @Suppress("DEPRECATION")
                c.value?.let { _incoming.tryEmit(it.copyOf()) }
            }
        }
    }
}
