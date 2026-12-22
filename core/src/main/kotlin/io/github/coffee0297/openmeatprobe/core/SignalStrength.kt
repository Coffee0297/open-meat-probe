package io.github.coffee0297.openmeatprobe.core

/** What a Bluetooth signal level in dBm means for a person: strong, medium or weak. */
enum class SignalStrength {
    STRONG, MEDIUM, WEAK;

    companion object {
        fun of(rssi: Int): SignalStrength = when {
            rssi >= -65 -> STRONG
            rssi >= -80 -> MEDIUM
            else -> WEAK
        }
    }
}
