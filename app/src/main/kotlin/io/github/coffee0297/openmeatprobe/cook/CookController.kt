package io.github.coffee0297.openmeatprobe.cook

import io.github.coffee0297.openmeatprobe.ble.FrameSplitter
import io.github.coffee0297.openmeatprobe.ble.SimulatedThermometerLink
import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertEvent
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.AlertSettings
import io.github.coffee0297.openmeatprobe.core.CookEngine
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.CookState
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.InFrame
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.RestMethod
import io.github.coffee0297.openmeatprobe.core.Shape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

interface LinkFactory {
    fun gatt(): ThermometerLink
    fun simulated(): ThermometerLink
}

/** Remembers the last thermometer so the app can reconnect to it. */
interface DeviceStore {
    suspend fun lastDevice(): String?
    suspend fun setLastDevice(address: String?)
}

data class AlarmInfo(val kind: AlertKind, val tempC: Int?, val riseC: Double?) {
    val loops: Boolean get() = kind.loops
}

data class ControllerState(
    val link: LinkState = LinkState.DISCONNECTED,
    val simulated: Boolean = false,
    val cook: CookState = CookState(),
    val plan: CookPlan = CookController.DEFAULT_PLAN,
    val alarm: AlarmInfo? = null,
    /** Seconds until the pull temperature, from the last estimate; null when there is none. */
    val remainingSec: Double? = null,
    val syncing: Boolean = false,
) {
    val active: Boolean get() = link != LinkState.DISCONNECTED
}

/**
 * Owns the active [ThermometerLink] and the [CookEngine]: decodes frames, runs the sync loop,
 * writes setpoints and silence commands, keeps the raw frame log, and turns engine events into
 * the current alarm. Not thread safe: call it and run [scope] on one thread (Main.immediate).
 */
class CookController(
    private val scope: CoroutineScope,
    private val store: DeviceStore,
    private val factory: LinkFactory,
    private val wallClock: Clock = Clock.System,
    plan: CookPlan = DEFAULT_PLAN,
    private val alerts: AlertSettings = AlertSettings.ALL,
) {
    private var engine = CookEngine(plan, alerts)
    private var link: ThermometerLink? = null
    private val jobs = ArrayList<Job>()
    private var syncJob: Job? = null
    private var silenceJob: Job? = null
    private var lastHeardMs: Long? = null
    private var gotVersion = false
    private var gotBase = false
    private var gotProbe = false
    private var alarm: AlarmInfo? = null
    private var logId = 0L

    private val _state = MutableStateFlow(snapshot())
    val state: StateFlow<ControllerState> = _state

    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())

    /** Raw frame log, oldest first, at most [LOG_SIZE] entries. */
    val log: StateFlow<List<LogEntry>> = _log

    /** The clock the cook currently runs on. */
    fun nowMs(): Long = link?.clock?.nowMs() ?: wallClock.nowMs()

    // ---- connection ----

    fun connect(address: String) {
        scope.launch { store.setLastDevice(address) }
        attach(factory.gatt())
        link!!.connect(address)
        publish()
    }

    /** Reconnects to the remembered thermometer, if any and if nothing is connected. */
    suspend fun autoReconnect(): Boolean {
        if (link != null) return false
        val address = store.lastDevice() ?: return false
        connect(address)
        return true
    }

    fun startSimulated() {
        detach()
        newCook()
        attach(factory.simulated())
        link!!.connect(null)
        publish()
    }

    fun disconnect() {
        val wasSimulated = link?.simulated == true
        detach()
        alarm = null
        if (wasSimulated) newCook()
        note("disconnected")
        publish()
    }

    /** Throws away the cook in progress and starts a clean one with the same plan. */
    fun newCook() {
        engine = CookEngine(engine.currentPlan, alerts)
        alarm = null
        publish()
    }

    private fun attach(l: ThermometerLink) {
        detach()
        link = l
        gotVersion = false; gotBase = false; gotProbe = false
        lastHeardMs = null
        jobs += scope.launch { l.state.collect { onLinkState(it) } }
        jobs += scope.launch { l.incoming.collect { onBytes(it) } }
        jobs += scope.launch { while (true) { delay(1000); tick() } }
        publish()
    }

    private fun detach() {
        jobs.forEach { it.cancel() }
        jobs.clear()
        syncJob?.cancel(); silenceJob?.cancel()
        link?.disconnect()
        link = null
    }

    private fun onLinkState(s: LinkState) {
        note("link $s")
        if (s == LinkState.CONNECTED || s == LinkState.SIMULATED) lastHeardMs = nowMs()
        if (s == LinkState.CONNECTED) startSync() else syncJob?.cancel()
        publish()
    }

    private fun startSync() {
        syncJob?.cancel()
        syncJob = scope.launch {
            var tries = 0
            while (true) {
                delay(SYNC_EVERY_MS)
                if ((gotVersion && gotBase && gotProbe) || tries++ >= MAX_SYNC_TRIES) break
                send(Frames.buildSyncFrame())
                publish()
            }
            publish()
        }
    }

    // ---- incoming ----

    private fun onBytes(bytes: ByteArray) {
        val frames = FrameSplitter.split(bytes)
        if (frames == null) { entry(LogDirection.IN, Frames.hex(bytes), "unexpected length ${bytes.size}"); return }
        frames.forEach(::onFrame)
    }

    private fun onFrame(f: ByteArray) {
        val m = Frames.parseFrame(f)
        entry(LogDirection.IN, Frames.hex(f), FrameDescriber.describe(m))
        if (m == null) return
        val now = nowMs()
        lastHeardMs = now
        val events = when (m) {
            is InFrame.Probe -> { if (m.probe == 1) gotProbe = true; engine.onProbe(m, now) }
            is InFrame.Base -> { gotBase = true; engine.onBase(m, now, otherLoopingAlarm = alarm?.loops == true) }
            is InFrame.Version -> { gotVersion = true; emptyList() }
            is InFrame.Unknown -> emptyList()
        }
        apply(events)
        if (m is InFrame.Probe) engine.autoSendValue(now)?.let { sendSetpoint(it) }
        publish()
    }

    private fun tick() {
        apply(engine.tick(nowMs(), lastHeardMs, link?.state?.value ?: LinkState.DISCONNECTED))
        publish()
    }

    private fun apply(events: List<AlertEvent>) {
        for (e in events) {
            if (e.cleared) { if (alarm?.kind == e.kind) alarm = null }
            else alarm = AlarmInfo(e.kind, e.tempC, e.riseC)
        }
    }

    // ---- user actions ----

    fun setPlan(plan: CookPlan) {
        apply(engine.setPlan(plan, nowMs()))
        publish()
    }

    fun markPulled() {
        val now = nowMs()
        engine.markPulled(now)
        if (engine.state.phase != Phase.COOKING) {
            alarm = null
            engine.state.pull?.let { (link as? SimulatedThermometerLink)?.onPulled(it.c) }
        }
        publish()
    }

    fun undoPull() {
        apply(engine.undoPull(nowMs()))
        (link as? SimulatedThermometerLink)?.onUnpulled()
        publish()
    }

    /** Stops the sounding alarm; when the base unit itself is alarming, silences it too. */
    fun stopAlarm() {
        val deviceAlarm = engine.state.base?.alarm == true
        alarm = null
        if (deviceAlarm && link != null) silenceBase()
        publish()
    }

    /** Sets the probe's alarm temperature. The thermometer's echo confirms it (see state.cook.pendingSetpoint). */
    fun sendSetpoint(valueC: Int) {
        val p = engine.state.probe ?: return
        if (link == null) return
        val v = engine.sendSetpoint(valueC, nowMs()).value
        scope.launch { send(Frames.buildProbeFrame(1, p.tempRaw, p.battRaw, p.food, v.toDouble(), p.status shr 4)) }
        publish()
    }

    /** `0F` with alarm and timer bits cleared, up to 6 times 300 ms apart, until the base shows no alarm. */
    private fun silenceBase() {
        silenceJob?.cancel()
        silenceJob = scope.launch {
            repeat(SILENCE_TRIES) {
                val b = engine.state.base
                if (b == null || !b.alarm) return@launch
                send(Frames.buildBaseFrame(b.timerSec, b.unitF, b.sound, timerOn = false, alarm = false))
                delay(SILENCE_EVERY_MS)
            }
        }
    }

    private suspend fun send(frame: ByteArray): Boolean {
        entry(LogDirection.OUT, Frames.hex(frame), FrameDescriber.describeOut(frame))
        val ok = link?.write(frame) ?: false
        if (!ok) note("write was refused or failed")
        return ok
    }

    // ---- state and log ----

    private fun snapshot(): ControllerState {
        val now = nowMs()
        val l = link
        return ControllerState(
            link = l?.state?.value ?: LinkState.DISCONNECTED,
            simulated = l?.simulated == true,
            cook = engine.state,
            plan = engine.currentPlan,
            alarm = alarm,
            remainingSec = engine.remainingSec(now),
            syncing = syncJob?.isActive == true,
        )
    }

    private fun publish() { _state.value = snapshot() }

    private fun entry(dir: LogDirection, hex: String, text: String) {
        val list = _log.value
        val next = if (list.size >= LOG_SIZE) list.drop(list.size - LOG_SIZE + 1) else list
        _log.value = next + LogEntry(logId++, nowMs(), dir, hex, text)
    }

    private fun note(text: String) = entry(LogDirection.NOTE, "", text)

    companion object {
        const val LOG_SIZE = 200
        const val SYNC_EVERY_MS = 3000L
        const val MAX_SYNC_TRIES = 10
        const val SILENCE_TRIES = 6
        const val SILENCE_EVERY_MS = 300L

        /** The web app's defaults, until the plan screen (a later milestone) sets them. */
        val DEFAULT_PLAN = CookPlan(
            ovenC = 180.0, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2, thicknessCm = 3.0, rest = RestMethod.UNCOVERED,
        )
    }
}
