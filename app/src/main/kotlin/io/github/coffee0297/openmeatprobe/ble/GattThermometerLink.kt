package io.github.coffee0297.openmeatprobe.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
 * Callers hold BLUETOOTH_CONNECT before calling [connect]. Only [disconnect] ends the session: with Bluetooth off the
 * state is WAITING_FOR_BLUETOOTH and the link reconnects when the adapter turns on; a failed or hung attempt
 * (no callback within [ConnectWatchdog.DEFAULT_MS], connectGatt returning null) and a timed-out GATT operation
 * close the gatt and retry with back-off.
 */
@SuppressLint("MissingPermission")
class GattThermometerLink(
    private val context: Context,
    private val scope: CoroutineScope,
) : ThermometerLink {
    private val _state = MutableStateFlow(LinkState.DISCONNECTED)
    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    private val queue = GattQueue(onTimeout = { resetLink() })
    private val watchdog = ConnectWatchdog(scope) { resetLink() }

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var command: BluetoothGattCharacteristic? = null
    @Volatile private var userClosed = true
    private var address: String? = null
    private var retry = 0
    private var everConnected = false
    private var retryJob: Job? = null
    private var receiverRegistered = false

    private val adapterReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (userClosed) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> waitForBluetooth()
                BluetoothAdapter.STATE_ON -> if (_state.value == LinkState.WAITING_FOR_BLUETOOTH) { retry = 0; open() }
            }
        }
    }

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
        registerReceiver()
        open()
    }

    private fun registerReceiver() {
        if (receiverRegistered) return
        context.registerReceiver(adapterReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        receiverRegistered = true
    }

    private fun unregisterReceiver() {
        if (!receiverRegistered) return
        receiverRegistered = false
        try { context.unregisterReceiver(adapterReceiver) } catch (e: IllegalArgumentException) { /* not registered */ }
    }

    private fun open() {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val addr = address
        when (OpenPlan.decide(adapter != null, adapter?.isEnabled == true, addr != null)) {
            OpenAction.GIVE_UP -> { giveUp(); return }
            OpenAction.WAIT_FOR_BLUETOOTH -> { waitForBluetooth(); return }
            OpenAction.CONNECT -> Unit
        }
        try {
            gatt?.close()
            gatt = null
            val g = adapter!!.getRemoteDevice(addr!!).connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            if (g == null) { onLost(); return }   // the stack refused: a failed attempt, retry with back-off
            gatt = g
            watchdog.start()
        } catch (e: SecurityException) {
            onLost()   // permission revoked or not yet effective: keep trying, the cook goes on
        } catch (e: IllegalArgumentException) {
            giveUp()   // not a Bluetooth address: nothing to retry
        }
    }

    /** Bluetooth is off (or restarting): stay in a lost state, keep the session, reconnect when the adapter is on. */
    private fun waitForBluetooth() {
        if (userClosed) return
        retryJob?.cancel()
        watchdog.cancel()
        command = null
        queue.abort()
        val g = gatt
        gatt = null
        try { g?.close() } catch (e: SecurityException) { /* permission revoked */ }
        _state.value = LinkState.WAITING_FOR_BLUETOOTH
    }

    private fun giveUp() {
        userClosed = true
        watchdog.cancel()
        unregisterReceiver()
        _state.value = LinkState.DISCONNECTED
    }

    /** A hung attempt or GATT operation: drop this gatt and go through the normal lost path (back-off, retry). */
    private fun resetLink() {
        if (userClosed) return
        val g = gatt
        gatt = null
        try { g?.disconnect(); g?.close() } catch (e: SecurityException) { /* permission revoked */ }
        onLost()
    }

    override fun disconnect() {
        userClosed = true
        retryJob?.cancel()
        watchdog.cancel()
        unregisterReceiver()
        queue.abort()
        command = null
        val g = gatt
        gatt = null
        try { g?.disconnect(); g?.close() } catch (e: SecurityException) { /* permission revoked */ }
        _state.value = LinkState.DISCONNECTED
    }

    private fun onLost() {
        command = null
        watchdog.cancel()
        queue.abort()
        if (userClosed) return
        if (context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == false) { waitForBluetooth(); return }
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
        return queue.run(GattQueue.Op(GattQueue.Kind.WRITE_CHARACTERISTIC, c.uuid)) { writeCommand(g, c, frame) } == BluetoothGatt.GATT_SUCCESS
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
        val status = queue.run(GattQueue.Op(GattQueue.Kind.WRITE_DESCRIPTOR, cccd.uuid)) {
            g.setCharacteristicNotification(data, true) && writeDescriptor(g, cccd)
        }
        if (g !== gatt) return   // the link was reset or closed meanwhile
        if (status != BluetoothGatt.GATT_SUCCESS) { g.disconnect(); return }
        watchdog.cancel()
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

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (g === gatt) queue.complete(GattQueue.Op(GattQueue.Kind.WRITE_DESCRIPTOR, d.uuid), status)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (g === gatt) queue.complete(GattQueue.Op(GattQueue.Kind.WRITE_CHARACTERISTIC, c.uuid), status)
        }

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
