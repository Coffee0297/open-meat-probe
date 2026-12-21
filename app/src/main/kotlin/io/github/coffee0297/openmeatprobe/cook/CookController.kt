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
import io.github.coffee0297.openmeatprobe.data.CookDao
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.data.NoteEntity
import io.github.coffee0297.openmeatprobe.data.ReadingEntity
import io.github.coffee0297.openmeatprobe.core.CookNote
import io.github.coffee0297.openmeatprobe.core.CookResult
import io.github.coffee0297.openmeatprobe.core.CsvCook
import io.github.coffee0297.openmeatprobe.core.PullInfo
import io.github.coffee0297.openmeatprobe.core.Sample
import kotlinx.coroutines.channels.Channel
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
    /** Notes pinned to the cook in progress (kept in memory for simulated cooks). */
    val notes: List<CookNote> = emptyList(),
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
    private val cooks: CookDao? = null,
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
    private var notes: List<CookNote> = emptyList()
    private var cookSimulated = false
    private var cookRef: CookRef? = null
    private var persistedSamples = 0
    private var persistedLast: Sample? = null
    private var persistedRow: CookEntity? = null
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    /** The database id of the cook being stored, known once the first write ran. */
    private class CookRef { @Volatile var id: Long? = null }

    init {
        if (cooks != null) scope.launch { for (w in writes) try { w() } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e } }
    }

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
        if (cookSimulated) newCook()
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
        cookSimulated = true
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
        endStoredCook()
        engine = CookEngine(engine.currentPlan, alerts)
        notes = emptyList()
        cookSimulated = false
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

    // ---- cook history, notes, resume ----

    /** The cook in progress as CSV input (real or simulated), or null while there is no reading. */
    fun csvCook(): CsvCook? {
        val c = engine.state
        val start = c.startMs ?: return null
        if (c.samples.isEmpty()) return null
        return CsvCook(start, c.samples, c.pull?.t, notes)
    }

    /** Pins a note to the current time of the cook; false when the cook has no reading yet. */
    fun addNote(text: String, photoPath: String? = null): Boolean {
        val start = engine.state.startMs ?: return false
        val last = engine.state.samples.lastOrNull() ?: return false
        val t = maxOf(last.t, Units.jsRound((nowMs() - start) / 1000.0).toDouble())
        val note = CookNote(t, text.trim(), photoPath)
        notes = notes + note
        if (!cookSimulated && cooks != null) {
            persist() // makes sure the cook row exists before the note
            val ref = cookRef
            if (ref != null) writes.trySend { ref.id?.let { id -> cooks.insertNote(NoteEntity(cookId = id, t = t, text = note.text, photoPath = photoPath)) } }
        }
        publish()
        return true
    }

    /**
     * Puts back the unfinished real cook if its last reading is less than 8 hours old (the web app's init).
     * Returns true when one was restored. Call once at start-up, before any connection.
     */
    suspend fun resume(): Boolean {
        val dao = cooks ?: return false
        if (link != null || engine.state.samples.isNotEmpty()) return false
        val row = dao.openCook() ?: return false
        val readings = dao.readings(row.id)
        val last = readings.lastOrNull() ?: return false
        val now = wallClock.nowMs()
        if (now - (row.startMs + Units.jsRound(last.t * 1000)) >= RESUME_MAX_AGE_MS) return false
        val samples = readings.map { Sample(it.t, it.c) }
        val phase = Phase.entries.firstOrNull { it.name == row.phase } ?: Phase.COOKING
        val pull = if (row.pullT != null && row.pullC != null) PullInfo(row.pullT, row.pullC, row.pullRise ?: 0.0) else null
        val result = if (row.peakC != null && row.riseC != null) CookResult(row.peakC, row.riseC, row.pullRise ?: 0.0) else null
        engine.restore(row.startMs, samples, phase, pull, result, now)
        notes = dao.notes(row.id).map { CookNote(it.t, it.text, it.photoPath, it.id) }
        cookSimulated = false
        cookRef = CookRef().also { it.id = row.id }
        persistedSamples = samples.size; persistedLast = samples.last(); persistedRow = rowOf(row.id)
        publish()
        return true
    }

    private fun rowOf(id: Long?): CookEntity {
        val c = engine.state; val p = engine.currentPlan
        return CookEntity(
            id = id ?: 0, startMs = c.startMs ?: 0, simulated = false,
            ovenC = p.ovenC, goalC = p.goalC, shape = p.shape.name, weightKg = p.weightKg, thicknessCm = p.thicknessCm, rest = p.rest?.name,
            phase = c.phase.name, pullT = c.pull?.t, pullC = c.pull?.c, pullRise = c.pull?.rise,
            peakC = c.result?.peakC, riseC = c.result?.riseC,
        )
    }

    /** Queues the new readings and any change of the cook row, in order, for a real cook. */
    private fun persist() {
        val dao = cooks ?: return
        val c = engine.state
        if (cookSimulated || link?.simulated == true || c.samples.isEmpty() || c.startMs == null) return
        var ref = cookRef
        if (ref == null) {
            ref = CookRef(); cookRef = ref
            persistedSamples = 0; persistedLast = null; persistedRow = null
            writes.trySend { dao.endOpenCooks() }
        }
        val row = rowOf(ref.id)
        if (persistedRow == null || row.copy(id = 0) != persistedRow!!.copy(id = 0)) {
            persistedRow = row
            val r = ref
            writes.trySend {
                val id = r.id
                if (id == null) r.id = dao.insertCook(row.copy(id = 0)) else dao.updateCook(row.copy(id = id))
            }
        }
        // Samples are appended, or the last one is overwritten (same second); rewrite the last stored one if it changed.
        val n = c.samples.size
        val from = if (persistedSamples in 1..n && persistedLast == c.samples[persistedSamples - 1]) persistedSamples else maxOf(0, persistedSamples - 1)
        if (from < n) {
            val batch = c.samples.subList(from, n).toList()
            persistedSamples = n; persistedLast = c.samples.last()
            val r = ref
            writes.trySend { r.id?.let { id -> dao.insertReadings(batch.map { ReadingEntity(cookId = id, t = it.t, c = it.c) }) } }
        }
    }

    /** The stored cook stays in history but is not resumed. */
    private fun endStoredCook() {
        val dao = cooks ?: return
        if (cookRef != null) writes.trySend { dao.endOpenCooks() }
        cookRef = null; persistedSamples = 0; persistedLast = null; persistedRow = null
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
            notes = notes,
        )
    }

    private fun publish() {
        syncCalibration()
        persist()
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
        const val RESUME_MAX_AGE_MS = 8 * 3600 * 1000L

        /** The web app's defaults, until the stored plan is loaded. */
        val DEFAULT_PLAN = CookPlan(
            ovenC = 180.0, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2, thicknessCm = 3.0, rest = RestMethod.UNCOVERED,
        )
    }
}
