package io.github.coffee0297.openmeatprobe.cook

import io.github.coffee0297.openmeatprobe.core.AlertKind

/**
 * The alarms that are active at the same time. Only the highest is shown and sounded: PULL first, then the other looping
 * alarms, then notices; among equals the newest. Clearing or acknowledging one reveals the next. Pure, no Android.
 */
class AlarmStack {
    private val list = ArrayList<AlarmInfo>()

    /** The alarm to show and sound, or null. */
    val top: AlarmInfo? get() = list.maxWithOrNull(compareBy<AlarmInfo>({ priority(it.kind) }, { it.id }))

    val size: Int get() = list.size

    /** Another looping alarm than the base's own is sounding or waiting: a device alarm then waits for it. */
    fun hasLoopingOtherThanDevice(): Boolean = list.any { it.loops && it.kind != AlertKind.DEVICE_ALARM }

    /** A new raise replaces an older one of the same kind (same label for custom alerts) and gets its own id. */
    fun raise(a: AlarmInfo) {
        list.removeAll { it.kind == a.kind && (a.kind != AlertKind.CUSTOM || it.label == a.label) }
        list += a
    }

    fun clearKind(kind: AlertKind) { list.removeAll { it.kind == kind } }

    fun remove(id: Long) { list.removeAll { it.id == id } }

    fun clear() { list.clear() }

    /** The kinds that are active now. */
    fun kinds(): Set<AlertKind> = list.map { it.kind }.toSet()

    companion object {
        fun priority(kind: AlertKind): Int = when {
            kind == AlertKind.PULL -> 3
            kind.loops -> 2
            else -> 1
        }
    }
}
