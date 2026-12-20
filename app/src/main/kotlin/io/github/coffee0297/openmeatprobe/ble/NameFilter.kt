package io.github.coffee0297.openmeatprobe.ble

object NameFilter {
    fun isThermometer(name: String?): Boolean = name != null && name.contains(Uuids.NAME_MARKER)
}
