package io.github.coffee0297.openmeatprobe.ble

import java.util.UUID

/**
 * The only door to the thermometer for writes. Anything that is not a 10-byte phone-to-thermometer
 * frame (header CC AA 0A) to the command characteristic of the thermometer service is refused, and
 * the firmware update service and the unknown command type FD are refused explicitly.
 */
object WriteGuard {
    private val APP_TYPES = setOf(0x01, 0x02, 0x0f, 0xbb)

    fun allowsFrameWrite(service: UUID?, characteristic: UUID?, frame: ByteArray): Boolean {
        if (service == Uuids.FIRMWARE_UPDATE_SERVICE) return false
        if (service != Uuids.SERVICE || characteristic != Uuids.COMMAND) return false
        if (frame.size != 10) return false
        if ((frame[0].toInt() and 0xff) != 0xcc || (frame[1].toInt() and 0xff) != 0xaa || frame[2].toInt() != 0x0a) return false
        val type = frame[3].toInt() and 0xff
        if (type == 0xfd) return false
        // only the frame types the app itself sends: probe (01), sync (02), base (0F) and the keep-alive (BB)
        return type in APP_TYPES
    }

    /** Enabling notifications (a write to the CCCD) is allowed on the data characteristic only. */
    fun allowsNotifyEnable(service: UUID?, characteristic: UUID?): Boolean =
        service == Uuids.SERVICE && characteristic == Uuids.DATA
}
