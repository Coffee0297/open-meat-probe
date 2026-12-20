package io.github.coffee0297.openmeatprobe.ble

import java.util.UUID

object Uuids {
    val SERVICE: UUID = UUID.fromString("01020304-0506-1000-8000-00805f9b34fb")
    val COMMAND: UUID = UUID.fromString("000084cf-f7e3-55b4-6c4c-9fd140100a16")
    val DATA: UUID = UUID.fromString("000084cf-f7e3-55b4-6c4c-9fd140100a17")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /** Firmware update service of the thermometer. Named here only so the guard can refuse it. */
    val FIRMWARE_UPDATE_SERVICE: UUID = UUID.fromString("f000ffc0-0451-4000-b000-000000000000")

    const val NAME_MARKER = "JOYBIBIQ"
}
