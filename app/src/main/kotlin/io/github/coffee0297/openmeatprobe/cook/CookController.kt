package io.github.coffee0297.openmeatprobe.cook

import io.github.coffee0297.openmeatprobe.ble.FrameSplitter
import io.github.coffee0297.openmeatprobe.ble.SimulatedThermometerLink
import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertEvent
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.AlertSettings
import io.github.coffee0297.openmeatprobe.core.CalibrationChange
import io.github.coffee0297.openmeatprobe.core.CookEngine
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.CookState
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.InFrame
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.RestMethod
import io.github.coffee0297.openmeatprobe.core.SetpointTracker
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.data.CalibrationDao
import io.github.coffee0297.openmeatprobe.data.CalibrationEntity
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
    /** The cook clock now (simulated clock for the simulated thermometer). */
    val nowMs: Long = 0,
    /** The alarm temperature being typed with -/+ before it is sent (debounced); null when none. */
    val draftTargetC: Int? = null,
    /** The base unit still showed its alarm after all silence attempts. */
    val silenceFailed: Boolean = false,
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
    private val calibrations: CalibrationDao? = null,
    private var alerts: AlertSettings = AlertSettings.ALL,
) {
    private var engine = CookEngine(plan, alerts)
    private val calibs = HashMap<Shape, Double>()
    private var persistedCalibration: CalibrationChange? = null
    private var draft: Int? = null
    private var draftJob: Job? = null
    private var silenceFailed = false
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

    /** Loads the stored per-shape calibration factors into the plan. Call once at start-up. */
    suspend fun loadCalibrations() {
        val dao = calibrations ?: return
        for (e in dao.all()) Shape.entries.firstOrNull { it.key == e.shape }?.let { calibs[it] = e.factor }
        setPlan(engine.currentPlan)
    }

    /** The alert switches from the settings screen. */
    fun setAlerts(a: AlertSettings) {
        alerts = a
        engine.alertSettings = a
    }

    /** Throws away the cook in progress and starts a clean one with the same plan. */
    fun newCook() {
        engine = CookEngine(engine.currentPlan, alerts)
        persistedCalibration = null
        silenceFailed = false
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
        syncJob?.cancel(); silenceJob?.cancel(); draftJob?.cancel()
        draft = null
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
            is InFrame.Base -> { gotBase = true; if (!m.alarm) silenceFailed = false; engine.onBase(m, now, otherLoopingAlarm = alarm?.loops == true) }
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

    /** Sets the plan; the calibration factor always comes from the stored per-shape factors. */
    fun setPlan(plan: CookPlan) {
        val now = nowMs()
        apply(engine.setPlan(plan.copy(calib = calibs[plan.shape]), now))
        engine.autoSendValue(now)?.let { sendSetpoint(it) }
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
        engine.state.calibration?.let { c ->
            calibs[c.shape] = c.previous
            persistedCalibration = null
            save(c.shape, c.previous)
        }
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

    /** Moves the alarm temperature shown by -/+ by [step] degrees; it is sent 700 ms after the last press. */
    fun nudgeSetpoint(step: Int) {
        val p = engine.state.probe ?: return
        draft = ((draft ?: p.targetC) + step).coerceIn(SetpointTracker.MIN, SetpointTracker.MAX)
        draftJob?.cancel()
        draftJob = scope.launch {
            delay(DRAFT_DEBOUNCE_MS)
            val v = draft
            draft = null
            if (v != null) sendSetpoint(v)
            publish()
        }
        publish()
    }

    /** Sets the thermometer's alarm to the rounded pull temperature. */
    fun usePullAsSetpoint() {
        val pull = engine.state.plan.pullC ?: return
        draftJob?.cancel(); draft = null
        sendSetpoint(Units.jsRound(pull).toInt())
    }

    /** `0F` with alarm and timer bits cleared, up to 6 times 300 ms apart, until the base shows no alarm. */
    fun silenceBase() {
        silenceJob?.cancel()
        silenceFailed = false
        silenceJob = scope.launch {
            repeat(SILENCE_TRIES) {
                val b = engine.state.base
                if (b == null || !b.alarm) { publish(); return@launch }
                send(Frames.buildBaseFrame(b.timerSec, b.unitF, b.sound, timerOn = false, alarm = false))
                delay(SILENCE_EVERY_MS)
            }
            silenceFailed = engine.state.base?.alarm == true
            publish()
        }
        publish()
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
            nowMs = now,
            draftTargetC = draft,
            silenceFailed = silenceFailed,
        )
    }

    private fun publish() {
        syncCalibration()
        _state.value = snapshot()
    }

    /** Stores the calibration the engine updated when a rest finished. */
    private fun syncCalibration() {
        val c = engine.state.calibration
        if (c == null || c == persistedCalibration) return
        persistedCalibration = c
        calibs[c.shape] = c.updated
        save(c.shape, c.updated)
    }

    private fun save(shape: Shape, factor: Double) {
        val dao = calibrations ?: return
        scope.launch { dao.upsert(CalibrationEntity(shape.key, factor)) }
    }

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
        const val DRAFT_DEBOUNCE_MS = 700L

        /** The web app's defaults, until the stored plan is loaded. */
        val DEFAULT_PLAN = CookPlan(
            ovenC = 180.0, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2, thicknessCm = 3.0, rest = RestMethod.UNCOVERED,
        )
    }
}
