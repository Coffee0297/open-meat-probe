package io.github.coffee0297.openmeatprobe.cook

import io.github.coffee0297.openmeatprobe.ble.FrameSplitter
import io.github.coffee0297.openmeatprobe.ble.SimulatedThermometerLink
import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertEvent
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.AlertSettings
import io.github.coffee0297.openmeatprobe.core.ContactPolicy
import io.github.coffee0297.openmeatprobe.core.CalibrationChange
import io.github.coffee0297.openmeatprobe.core.BaseControl
import io.github.coffee0297.openmeatprobe.core.CookEngine
import io.github.coffee0297.openmeatprobe.core.CustomAlert
import io.github.coffee0297.openmeatprobe.core.PendingSetpoint
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.CookState
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.InFrame
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.RestMethod
import io.github.coffee0297.openmeatprobe.core.SetpointState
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import io.github.coffee0297.openmeatprobe.core.ProbeGate

interface LinkFactory {
    fun gatt(): ThermometerLink
    fun simulated(): ThermometerLink
}

/** Remembers the last thermometer so the app can reconnect to it. */
interface DeviceStore {
    suspend fun lastDevice(): String?
    suspend fun setLastDevice(address: String?)
}

/** [id] is unique per raise, so a repeated alert is a new alarm even when its text is the same. */
data class AlarmInfo(val id: Long, val kind: AlertKind, val tempC: Int?, val riseC: Double?, val label: String? = null) {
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
    /** Probe 2: the latest frame (null until one arrives), its logged readings and its alarm temperature write. */
    val probe2: InFrame.Probe? = null,
    val samples2: List<Sample> = emptyList(),
    val pendingSetpoint2: PendingSetpoint? = null,
    val draftTarget2C: Int? = null,
    /** The shown reading is old (reconnecting, Bluetooth off, or nothing heard for over 90 s): never show it as current. */
    val stale: Boolean = false,
    /** A fresh reading is arriving (simulated, or connected and heard recently). The big temperature is only "live" then. */
    val live: Boolean = false,
    /** Cook clock time of the last frame heard from the thermometer; null when none yet on this connection. */
    val lastFrameMs: Long? = null,
    /** Cook clock time of the last probe 1 reading with signal that was accepted; the time shown for "last reading". */
    val lastReadingMs: Long? = null,
    /** Probe 1 has sent nothing for a long time while the base is still heard: the probe signal counts as lost. */
    val probeQuiet: Boolean = false,
    /** Cook clock time of the last sign of life (frame or connect); the 90 s staleness is counted from it. */
    val lastHeardMs: Long? = null,
    /** The controller gave up looking for a thermometer during a cook (the cook is saved). One notification is posted. */
    val stoppedLooking: Boolean = false,
    /** The base vanished before the cook counted as in progress; one notification is posted. */
    val lostEarly: Boolean = false,
    /** The alarm temperature the thermometer reported on this connection; null while it has not been heard. */
    val baseTargetC: Int? = null,
    /** Following was turned off by a change made with the thermometer's buttons; told until following is on again. */
    val changedOnBase: Boolean = false,
    /** The kept cook is old (last reading over 30 minutes ago): a new cook runs and the user is offered to join it onto the old one. */
    val oldCookChoice: Boolean = false,
    /** A database write failed (the last one that ran); cleared by the next one that succeeds. */
    val storageError: Boolean = false,
    /** The database id of the cook being stored, null before the first write or for a simulated cook. */
    val cookId: Long? = null,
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
    /** Hold the first probe frame of each connection until it is confirmed ([ProbeGate]); tests that do not care switch it off. */
    private val holdFirstFrame: Boolean = true,
) {
    private var engine = CookEngine(plan, alerts)
    private val calibs = HashMap<Shape, Double>()
    private var persistedCalibration: CalibrationChange? = null
    private var draft: Int? = null
    private var draftJob: Job? = null
    private var silenceFailed = false
    private var customAlerts: List<CustomAlert> = emptyList()
    private val setpoint2 = SetpointTracker()
    private var probe2: InFrame.Probe? = null
    private val samples2 = ArrayList<Sample>()
    private var draft2: Int? = null
    private var draftJob2: Job? = null
    private var persistedSamples2 = 0
    private var persistedLast2: Sample? = null
    private var link: ThermometerLink? = null
    private val jobs = ArrayList<Job>()
    private var syncJob: Job? = null
    private var silenceJob: Job? = null
    private var lastHeardMs: Long? = null
    private var lastFrameMs: Long? = null
    private var lastReadingMs: Long? = null
    private var lastProbeFrameMs: Long? = null
    private var backgroundSinceMs: Long? = null
    /** The saved cook the user is asked about while the new cook runs: "continue" joins the new cook onto it. Kept in memory only. */
    private var oldCook: OldCook? = null
    private var stoppedLooking = false
    private var lostEarly = false
    private var changedOnBase = false
    /** A probe reading with signal arrived in this session. */
    private var sessionReading = false
    /** Waits for the last of several quick plan changes before the thermometer is written. */
    private var planJob: Job? = null
    private var gotVersion = false
    private var gotBase = false
    private var gotProbe = false
    private val alarms = AlarmStack()
    private var nextAlarmId = 1L
    private val gate1 = ProbeGate()
    private val gate2 = ProbeGate()
    private var prevLink = LinkState.DISCONNECTED
    /** A probe frame was accepted on this connection: only then is the temperature "live". */
    private var liveProbe = false
    private var sessionStartMs: Long? = null
    private var autoSession = false
    @Volatile private var storageError = false
    private val restoreMutex = Mutex()
    private var restoreTried = false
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

    /** The saved cook (it was still cooking) that a new cook may be joined onto; [inProgress]: it counted as a cook in progress. */
    private class OldCook(
        val id: Long?, val startMs: Long, val samples: List<Sample>, val samples2: List<Sample>, val notes: List<CookNote>,
        val inProgress: Boolean, val lastReadingMs: Long?,
    )

    /** A join whose database write failed or could not run: retried with the next publish, after everything was rewritten to the old cook. */
    private class PendingJoin(val oldId: Long, val temp: CookRef, val shiftSec: Double)
    private var pendingJoin: PendingJoin? = null
    private var joinQueued = false

    init {
        if (cooks != null) scope.launch {
            for (w in writes) {
                try {
                    w()
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    storageError = true
                    note("database write failed: ${e.javaClass.simpleName}")
                    _state.value = snapshot() // not publish(): that would queue the same failing write again at once
                }
            }
        }
    }

    /** A write reached the database: an earlier failure is over. */
    private fun wrote() { if (storageError) { storageError = false; _state.value = snapshot() } }

    private val _state = MutableStateFlow(snapshot())
    val state: StateFlow<ControllerState> = _state

    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())

    /** Raw frame log, oldest first, at most [LOG_SIZE] entries. */
    val log: StateFlow<List<LogEntry>> = _log

    /** The clock the cook currently runs on. */
    fun nowMs(): Long = link?.clock?.nowMs() ?: wallClock.nowMs()

    /** The controller changed the plan itself (following turned off): the app stores it. */
    var onPlanChanged: ((CookPlan) -> Unit)? = null

    /**
     * The plan page's button: [plan] is taken into use and written once, now (a thermometer not heard yet gets it with its first
     * good frame). A finished cook is followed by a new one with this plan.
     */
    fun applyPlan(plan: CookPlan) {
        val finished = engine.state.phase == Phase.DONE
        cancelPlanJob()
        changedOnBase = false
        apply(engine.setPlan(plan.copy(calib = calibs[plan.shape]), nowMs()))
        if (finished) {
            val old = engine
            newCook()
            engine.adoptConnection(old)
        }
        val want = engine.wantedSetpoint()
        val heard = engine.heardTargetC()
        val p = engine.state.pendingSetpoint
        if (heard == null) engine.forgetSetpoint()
        else if (want != null && !(p?.value == want && p.state == SetpointState.SENT) && // already on its way: a second tap
            (heard != want || (p != null && p.value != want && p.state == SetpointState.SENT))
        ) write(want, retry = false)
        publish()
    }

    private fun autoSend() {
        if (planJob == null) engine.autoSendValue(nowMs())?.let { write(it, retry = true) }
    }

    private fun cancelPlanJob() { planJob?.cancel(); planJob = null }

    // ---- connection ----

    fun connect(address: String) = start(address, auto = false)

    private fun start(address: String, auto: Boolean) {
        scope.launch { store.setLastDevice(address) }
        if (cookSimulated) newCook()
        // New meat: a finished cook is never continued; the old one stays in history.
        else if (engine.state.phase == Phase.DONE && engine.state.samples.isNotEmpty()) newCook()
        else if (oldCook == null && isOldCook()) {
            // an old cook that was resting is over: it stays in history as it is and nothing is asked
            if (engine.state.phase == Phase.COOKING) startNewCookBesideOld() else newCook()
        }
        attach(factory.gatt())
        autoSession = auto
        link!!.connect(address)
        publish()
    }

    /** A kept cook in progress whose last reading is more than [OLD_COOK_MS] old. */
    private fun isOldCook(): Boolean {
        val c = engine.state
        val start = c.startMs ?: return false
        val last = c.samples.lastOrNull() ?: return false
        return c.phase != Phase.DONE && nowMs() - (start + Units.jsRound(last.t * 1000)) > OLD_COOK_MS
    }

    /**
     * The saved cook is old: a normal new cook with the same plan starts at once (stored, with every alarm), and the user is asked
     * whether it is the same food. The saved cook stays open in the database until the new cook's first reading is stored.
     */
    private fun startNewCookBesideOld() {
        val c = engine.state
        val id = cookRef?.id
        if (cooks != null && id == null) { newCook(); return } // never stored: nothing to join onto
        val old = OldCook(
            id, c.startMs ?: return, c.samples, samples2.toList(), notes,
            ContactPolicy.cookInProgress(c.phase, c.samples), lastReadingMs,
        )
        resetCook(markEnded = false)
        oldCook = old
        engine.alsoInProgress = old.inProgress
    }

    /** "New cook" in the question: only closes it. The saved cook stays in history as it was. */
    fun keepAsNewCook() {
        dropOldCook()
        // with no reading yet nothing has ended the saved cook in the database: do it, so it is not offered again
        val dao = cooks
        if (dao != null && engine.state.samples.isEmpty()) writes.trySend { dao.endOpenCooks(); wrote() }
        publish()
    }

    private fun dropOldCook() { oldCook = null; engine.alsoInProgress = false }

    /** The saved cook was deleted from history: there is nothing to join any more. */
    fun cookDeleted(id: Long) { if (cookRef?.id == id) newCook() else if (oldCook?.id == id) keepAsNewCook() }

    /**
     * "Continue": the new cook joins the saved one (readings of both probes, notes, take-out) in one database transaction and the
     * temporary cook is removed. No alarm is replayed, see [CookEngine.join].
     */
    fun continueCook() { joinOldCook(); publish() }

    private fun joinOldCook() {
        val old = oldCook ?: return
        val now = nowMs()
        val mine = engine.state
        // whole seconds, like every other sample time
        val shift = mine.startMs?.let { Units.jsRound((it - old.startMs) / 1000.0).toDouble() } ?: 0.0
        val temp = cookRef
        dropOldCook()
        apply(engine.join(old.startMs, old.samples, shift, now))
        if (engine.state.phase != Phase.COOKING) afterTakeOut()
        val merged2 = old.samples2 + samples2.map { Sample(it.t + shift, it.c) }
        samples2.clear(); samples2.addAll(merged2)
        notes = old.notes + notes.map { it.copy(t = it.t + shift) }
        if (mine.samples.isEmpty()) lastReadingMs = old.lastReadingMs
        val oldId = old.id ?: return // no database: memory only
        cookRef = CookRef().also { it.id = oldId }
        resyncStored()
        pendingJoin = temp?.let { PendingJoin(oldId, it, shift) }
    }

    /** What the database holds is no longer known to match memory: everything is written again to the cook being stored (replace makes that safe). */
    private fun resyncStored() {
        persistedSamples = 0; persistedLast = null; persistedSamples2 = 0; persistedLast2 = null; persistedRow = null
    }

    /** Moves the temporary cook onto the saved one in the database; on failure everything is written again and the move is retried. */
    private fun queueJoin(dao: CookDao, pj: PendingJoin) {
        joinQueued = true
        val row = rowOf(pj.oldId) // now: a new cook may have started when the write runs
        writes.trySend {
            val tempId = pj.temp.id
            try {
                if (tempId != null) dao.joinCook(row, tempId, pj.shiftSec)
                else resyncStored() // the temporary cook never reached the database: its readings are written to the saved cook from memory
                if (pendingJoin === pj) pendingJoin = null
                joinQueued = false
                wrote()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                resyncStored(); joinQueued = false // the next publish writes everything again and queues the move again
                throw e
            }
        }
    }

    /** The app is open (true) or in the background (false): a hand-started connection that never heard anything is only given up in the background. */
    fun setForeground(foreground: Boolean) {
        backgroundSinceMs = if (foreground) null else nowMs()
    }

    /**
     * Restores the saved cook first, then reconnects to the remembered thermometer, if any and if nothing is connected.
     * The order is certain: the first probe frame must find the restored cook, or it would end it.
     */
    suspend fun autoReconnect(): Boolean {
        resume()
        if (link != null) return false
        val address = store.lastDevice() ?: return false
        start(address, auto = true)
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

    /** The user ends monitoring. The cook stays stored; nothing is posted afterwards. */
    fun disconnect() {
        stoppedLooking = false
        lostEarly = false
        endLink()
    }

    private fun endLink() {
        val wasSimulated = link?.simulated == true
        detach()
        // no reading ever arrived for the new cook: the saved cook is simply the cook again; otherwise the new cook is its own cook
        if (engine.state.samples.isEmpty()) joinOldCook() else dropOldCook()
        // alarms nobody acknowledged must sound again in the next session if their condition still holds
        engine.rearm(alarms.kinds())
        alarms.clear()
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

    /** The custom alerts (from the database). A condition that already holds when an alert appears does not fire. */
    fun setCustomAlerts(list: List<CustomAlert>) {
        customAlerts = list
        engine.setCustomAlerts(list, nowMs())
        publish()
    }

    /** The current probe 2 frame, its draft and its pending write; the readings already logged for the cook stay. */
    private fun clearProbe2Frame() {
        probe2 = null; draft2 = null; draftJob2?.cancel(); setpoint2.clear()
    }

    private fun resetProbe2() {
        clearProbe2Frame(); samples2.clear(); persistedSamples2 = 0; persistedLast2 = null
    }

    /** The alert switches from the settings screen. */
    fun setAlerts(a: AlertSettings) {
        alerts = a
        engine.alertSettings = a
    }

    /** Throws away the cook in progress and starts a clean one with the same plan. */
    fun newCook() = resetCook(markEnded = true)

    private fun resetCook(markEnded: Boolean) {
        cancelPlanJob()
        endStoredCook(markEnded)
        oldCook = null
        pendingJoin = null // a join that keeps failing belongs to the cook that ends here: retried later it would write the new cook onto the old row
        engine = CookEngine(engine.currentPlan, alerts)
        engine.setCustomAlerts(customAlerts, nowMs())
        resetProbe2()
        notes = emptyList()
        cookSimulated = false
        persistedCalibration = null
        silenceFailed = false
        alarms.clear()
        lastReadingMs = null
        publish()
    }

    private fun attach(l: ThermometerLink) {
        detach()
        link = l
        gotVersion = false; gotBase = false; gotProbe = false
        lastHeardMs = null; lastFrameMs = null; lastProbeFrameMs = null; stoppedLooking = false; lostEarly = false; sessionReading = false
        liveProbe = false; prevLink = LinkState.DISCONNECTED
        gate1.reset(); gate2.reset()
        clearProbe2Frame() // the frame of an earlier session is not this one's; the readings logged for the cook stay
        engine.newConnection()
        sessionStartMs = nowMs()
        jobs += scope.launch { l.state.collect { onLinkState(it) } }
        jobs += scope.launch { l.incoming.collect { onBytes(it) } }
        jobs += scope.launch { while (true) { delay(1000); tick() } }
        publish()
    }

    private fun detach() {
        jobs.forEach { it.cancel() }
        jobs.clear()
        syncJob?.cancel(); silenceJob?.cancel(); draftJob?.cancel(); draftJob2?.cancel()
        draft = null; draft2 = null
        cancelPlanJob()
        link?.disconnect()
        link = null
    }

    private fun onLinkState(s: LinkState) {
        note("link $s")
        if (s == LinkState.CONNECTED || s == LinkState.SIMULATED) lastHeardMs = nowMs()
        // Every (re)connect starts over: the first probe frame is held again and nothing old counts as live.
        if (s != prevLink && (s == LinkState.CONNECTED || prevLink == LinkState.CONNECTED)) { gate1.reset(); gate2.reset(); liveProbe = false; lastProbeFrameMs = if (s == LinkState.CONNECTED) nowMs() else null; engine.newConnection() }
        prevLink = s
        if (s == LinkState.CONNECTED) startSync() else syncJob?.cancel()
        // Loss is judged right here, not only at the next tick: the tick can be late when the phone sleeps.
        evaluateContact(nowMs())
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
        lastHeardMs = now; lastFrameMs = now
        if (m is InFrame.Probe && m.probe == 1) lastProbeFrameMs = now
        val events = when (m) {
            is InFrame.Probe -> if (m.probe == 2) {
                for (g in pass(gate2, m, now)) onProbe2(g, now)
                emptyList()
            } else {
                pass(gate1, m, now).flatMap { acceptProbe(it, now) }
            }
            is InFrame.Base -> { gotBase = true; if (!m.alarm) silenceFailed = false; engine.onBase(m, now, otherLoopingAlarm = alarms.hasLoopingOtherThanDevice()) }
            is InFrame.Version -> { gotVersion = true; emptyList() }
            is InFrame.Unknown -> emptyList()
        }
        apply(events)
        if (m is InFrame.Probe) autoSend()
        publish()
    }

    private fun pass(gate: ProbeGate, f: InFrame.Probe, now: Long): List<InFrame.Probe> =
        if (holdFirstFrame && link?.simulated != true) gate.onFrame(f, now) else listOf(f)

    private fun acceptProbe(f: InFrame.Probe, now: Long): List<AlertEvent> {
        gotProbe = true
        if (!f.noSignal) { liveProbe = true; lastReadingMs = now; sessionReading = true }
        val followed = engine.currentPlan.autoSend
        val events = engine.onProbe(f, now)
        if (followed && !engine.currentPlan.autoSend) {
            changedOnBase = true
            stoppedFollowing("set on the thermometer")
        }
        return events
    }

    /** The user chose another alarm temperature by hand: the plan no longer writes it. */
    private fun stoppedFollowing(why: String) {
        cancelPlanJob()
        note("stopped following the plan: $why")
        onPlanChanged?.invoke(engine.currentPlan)
    }

    private fun tick() {
        val now = nowMs()
        setpoint2.update(now)
        // a held first frame whose partner did not come within 3 s is genuine
        val events = gate1.poll(now).flatMap { acceptProbe(it, now) }
        gate2.poll(now).forEach { onProbe2(it, now) }
        apply(events)
        evaluateContact(now)
        publish()
        giveUpIfQuiet()
    }

    /** Connection loss, judged from the link state and the silence; called on every tick and on every link state change. */
    private fun evaluateContact(now: Long) {
        val st = link?.state?.value ?: LinkState.DISCONNECTED
        val unreachable = ContactPolicy.unreachable(st, engine.inProgress(), now, sessionStartMs)
        apply(engine.tick(now, lastHeardMs, st, unreachable, probeQuiet(st, now)))
    }

    /** Probe 1 sent nothing for [ContactPolicy.PROBE_QUIET_MS] although the base is still heard. */
    private fun probeQuiet(st: LinkState, now: Long): Boolean {
        if (st != LinkState.CONNECTED) return false // counted from the later of the last probe 1 frame and the moment of this connection
        val p = lastProbeFrameMs ?: return false
        val h = lastHeardMs ?: return false
        return now - p > ContactPolicy.PROBE_QUIET_MS && now - h <= ContactPolicy.PROBE_QUIET_MS
    }

    /** Stops looking for a real thermometer that has been silent for too long, see [ContactPolicy]. The cook stays stored. */
    private fun giveUpIfQuiet() {
        val l = link ?: return
        if (l.simulated) return
        if (lastFrameMs == null && ContactPolicy.giveUpWithoutFrame(nowMs(), backgroundSinceMs, autoSession)) {
            note("gave up: no frame since the app went to the background")
            stoppedLooking = engine.inProgress()
            endLink()
            return
        }
        val g = ContactPolicy.giveUp(nowMs(), ContactPolicy.giveUpReference(lastFrameMs, sessionStartMs, autoSession), engine.inProgress())
        if (g == ContactPolicy.GiveUp.NONE) return
        note("gave up: no frame for a long time")
        stoppedLooking = g == ContactPolicy.GiveUp.NOTIFY
        // not yet a cook in progress, but food with a goal was in: the take-out alarm is lost, so it is said too
        // never for someone who has not touched the plan
        val plan = engine.currentPlan
        lostEarly = g == ContactPolicy.GiveUp.QUIET && sessionReading && engine.state.phase == Phase.COOKING && plan.goalC != null &&
            (plan.autoSend || plan.copy(calib = null) != DEFAULT_PLAN)
        endLink()
    }

    private fun apply(events: List<AlertEvent>) {
        for (e in events) {
            if (e.cleared) alarms.clearKind(e.kind)
            else {
                // the "5 minutes before" notice is overtaken by the pull itself: it must not come back after the pull alarm
                if (e.kind == AlertKind.PULL) alarms.clearKind(AlertKind.FIVE_MINUTES)
                alarms.raise(AlarmInfo(nextAlarmId++, e.kind, e.tempC, e.riseC, e.label))
            }
        }
    }

    /** Probe 2 frames: kept apart from the engine (ETA and plan stay on probe 1); logged like probe 1 once the cook runs. */
    private fun onProbe2(f: InFrame.Probe, now: Long) {
        probe2 = f
        setpoint2.onProbeTarget(f.targetC)
        val start = engine.state.startMs ?: return
        if (f.noSignal) return
        val t = Units.jsRound((now - start) / 1000.0).toDouble()
        val last = samples2.lastOrNull()
        if (last == null || t - last.t >= CookEngine.SAMPLE_EVERY_S || f.tempC.toDouble() != last.c) {
            if (last != null && last.t == t) samples2[samples2.size - 1] = Sample(t, f.tempC.toDouble()) else samples2.add(Sample(t, f.tempC.toDouble()))
        }
    }

    /** Sets probe 2's alarm temperature; the thermometer's echo confirms it (state.pendingSetpoint2). */
    fun sendSetpoint2(valueC: Int) {
        val p = probe2 ?: return
        if (link == null) return
        val v = setpoint2.send(valueC, nowMs()).value
        scope.launch { send(Frames.buildProbeFrame(2, p.tempRaw, p.battRaw, p.food, v.toDouble(), p.status shr 4)) }
        publish()
    }

    fun nudgeSetpoint2(step: Int) {
        val p = probe2 ?: return
        draft2 = ((draft2 ?: p.targetC) + step).coerceIn(SetpointTracker.MIN, SetpointTracker.MAX)
        draftJob2?.cancel()
        draftJob2 = scope.launch {
            delay(DRAFT_DEBOUNCE_MS)
            val v = draft2
            draft2 = null
            if (v != null) sendSetpoint2(v)
            publish()
        }
        publish()
    }

    /**
     * Changes one base-unit setting with a `0F` frame built from the base's CURRENT status (the other fields,
     * including the alarm bit, stay as the base last reported them). The next base frames confirm it
     * (state.cook.pendingBase). Does nothing until a base frame has arrived. Never sends type FD.
     */
    fun setBaseControl(control: BaseControl, value: Int) {
        val b = engine.state.base ?: return
        if (link == null) return
        var unitF = b.unitF; var sound = b.sound
        when (control) {
            BaseControl.SOUND -> sound = value == 1
            BaseControl.UNIT_F -> unitF = value == 1
        }
        engine.sendBase(control, value, nowMs())
        scope.launch { send(Frames.buildBaseFrame(b.timerSec, unitF, sound, b.timerOn, b.alarm)) }
        publish()
    }

    // ---- user actions ----

    /** Sets the plan; the calibration factor always comes from the stored per-shape factors. */
    fun setPlan(plan: CookPlan) {
        val before = engine.wantedSetpoint()
        apply(engine.setPlan(plan.copy(calib = calibs[plan.shape]), nowMs()))
        val after = engine.wantedSetpoint()
        if (plan.autoSend) changedOnBase = false
        if (before != null && after != null) {
            // changed again while following: one write after the last of several quick presses (retries follow the frames)
            if (before != after) {
                planJob?.cancel()
                planJob = scope.launch { delay(DRAFT_DEBOUNCE_MS); planJob = null; autoSend(); publish() }
            }
        } else {
            if (after == null) cancelPlanJob()
            autoSend()
        }
        publish()
    }

    fun markPulled() {
        val now = nowMs()
        engine.markPulled(now)
        if (engine.state.phase != Phase.COOKING) {
            afterTakeOut()
            engine.state.pull?.let { (link as? SimulatedThermometerLink)?.onPulled(it.c) }
        }
        publish()
    }

    /** The cook is resting: the take-out alarm and the "5 minutes" notice are over, and a sounding base is silenced. */
    private fun afterTakeOut() {
        alarms.clearKind(AlertKind.PULL)
        alarms.clearKind(AlertKind.FIVE_MINUTES)
        silenceBaseIfSounding()
    }

    fun undoPull() {
        engine.state.calibration?.let { c ->
            calibs[c.shape] = c.previous
            persistedCalibration = null
            save(c.shape, c.previous)
        }
        apply(engine.undoPull(nowMs()))
        alarms.clearKind(AlertKind.REST_PEAK) // the rest is no longer over
        (link as? SimulatedThermometerLink)?.onUnpulled()
        publish()
    }

    /**
     * Stops the alarm that is shown; the next one, if any, is shown then. When the shown alarm is the pull or the base's own
     * and the base is sounding, the base is silenced too and may not start the phone alarm again.
     */
    fun stopAlarm() {
        val top = alarms.top
        if (top != null) alarms.remove(top.id)
        if (top?.kind == AlertKind.PULL || top?.kind == AlertKind.DEVICE_ALARM) silenceBaseIfSounding()
        publish()
    }

    /** The user swiped the alarm notification away: that alarm stops sounding. A stale id (already replaced) does nothing. */
    fun dismissAlarm(id: Long) {
        if (alarms.top?.id == id) stopAlarm() else { alarms.remove(id); publish() }
    }

    private fun silenceBaseIfSounding() {
        if (engine.state.base?.alarm != true) return
        engine.acknowledgeDeviceAlarm()
        alarms.clearKind(AlertKind.DEVICE_ALARM)
        if (link != null) silenceBase()
    }

    /** Sets the probe's alarm temperature. The thermometer's echo confirms it (see state.cook.pendingSetpoint). */
    fun sendSetpoint(valueC: Int) = write(valueC, retry = false)

    private fun write(valueC: Int, retry: Boolean) {
        val p = engine.state.probe?.takeIf { !it.noSignal } ?: return // never written from a frame without signal
        if (link == null) return
        val v = engine.sendSetpoint(valueC, nowMs(), retry).value
        scope.launch { send(Frames.buildProbeFrame(1, p.tempRaw, p.battRaw, p.food, v.toDouble(), p.status shr 4)) }
        publish()
    }

    /** Moves the alarm temperature shown by -/+ by [step] degrees; it is sent 700 ms after the last press. */
    fun nudgeSetpoint(step: Int) {
        val p = engine.state.probe?.takeIf { !it.noSignal } ?: return
        if (engine.currentPlan.autoSend) {
            apply(engine.setPlan(engine.currentPlan.copy(autoSend = false), nowMs()))
            stoppedFollowing("- / + on the phone")
        }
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
            if (ref != null) writes.trySend { ref.id?.let { id -> cooks.insertNote(NoteEntity(cookId = id, t = t, text = note.text, photoPath = photoPath)); wrote() } }
        }
        publish()
        return true
    }

    /**
     * Puts back the unfinished real cook if its last reading is less than 8 hours old (the web app's init).
     * Returns true when one was restored. Call once at start-up, before any connection.
     */
    suspend fun resume(): Boolean = restoreMutex.withLock {
        if (restoreTried) return@withLock false
        restoreTried = true
        doResume()
    }

    private suspend fun doResume(): Boolean {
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
        val calibChange = row.calibPrev?.let { prev ->
            val shape = Shape.entries.firstOrNull { it.name == row.shape } ?: Shape.ROUND
            CalibrationChange(shape, prev, calibs[shape] ?: prev)
        }
        engine.restore(row.startMs, samples, phase, pull, result, now, calibChange)
        persistedCalibration = calibChange
        resetProbe2()
        samples2.addAll(dao.readings2(row.id).map { Sample(it.t, it.c) })
        persistedSamples2 = samples2.size; persistedLast2 = samples2.lastOrNull()
        notes = dao.notes(row.id).map { CookNote(it.t, it.text, it.photoPath, it.id) }
        cookSimulated = false
        cookRef = CookRef().also { it.id = row.id }
        persistedSamples = samples.size; persistedLast = samples.last(); persistedRow = rowOf(row.id)
        lastReadingMs = row.startMs + Units.jsRound(last.t * 1000)
        publish()
        return true
    }

    private fun rowOf(id: Long?): CookEntity {
        val c = engine.state; val p = engine.currentPlan
        return CookEntity(
            id = id ?: 0, startMs = c.startMs ?: 0, simulated = false,
            ovenC = p.ovenC, goalC = p.goalC, shape = p.shape.name, weightKg = p.weightKg, thicknessCm = p.thicknessCm, rest = p.rest?.name,
            category = p.category.name, foodId = p.foodId,
            phase = c.phase.name, pullT = c.pull?.t, pullC = c.pull?.c, pullRise = c.pull?.rise,
            peakC = c.result?.peakC, riseC = c.result?.riseC,
            calibPrev = c.calibration?.previous,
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
            persistedSamples2 = 0; persistedLast2 = null
            writes.trySend { dao.endOpenCooks(); wrote() }
        }
        pendingJoin?.let { if (!joinQueued) queueJoin(dao, it) }
        val row = rowOf(ref.id)
        // A finished cook keeps the plan it was finished with: editing the plan afterwards must not rewrite it.
        val frozen = persistedRow?.phase == Phase.DONE.name && c.phase == Phase.DONE
        if (!frozen && (persistedRow == null || row.copy(id = 0) != persistedRow!!.copy(id = 0))) {
            persistedRow = row
            val r = ref
            writes.trySend {
                val id = r.id
                try {
                    if (id == null) r.id = dao.insertCook(row.copy(id = 0)) else dao.updateCook(row.copy(id = id))
                } catch (e: Exception) { persistedRow = null; throw e } // the next publish writes the row again
                wrote(); _state.value = snapshot() // the cook id is known now
            }
        }
        // Samples are appended, or the last one is overwritten (same second); rewrite the last stored one if it changed.
        val n = c.samples.size
        val from = if (persistedSamples in 1..n && persistedLast == c.samples[persistedSamples - 1]) persistedSamples else maxOf(0, persistedSamples - 1)
        if (from < n) {
            val batch = c.samples.subList(from, n).toList()
            persistedSamples = n; persistedLast = c.samples.last()
            val r = ref
            writes.trySend {
                r.id?.let { id ->
                    try { dao.insertReadings(batch.map { ReadingEntity(cookId = id, t = it.t, c = it.c) }) }
                    catch (e: Exception) { persistedSamples = 0; persistedLast = null; throw e } // everything is sent again; replace makes that safe
                    wrote()
                }
            }
        }
        val n2 = samples2.size
        val from2 = if (persistedSamples2 in 1..n2 && persistedLast2 == samples2[persistedSamples2 - 1]) persistedSamples2 else maxOf(0, persistedSamples2 - 1)
        if (from2 < n2) {
            val batch2 = samples2.subList(from2, n2).toList()
            persistedSamples2 = n2; persistedLast2 = samples2.last()
            val r = ref
            writes.trySend {
                r.id?.let { id ->
                    try { dao.insertReadings(batch2.map { ReadingEntity(cookId = id, t = it.t, c = it.c, probe = 2) }) }
                    catch (e: Exception) { persistedSamples2 = 0; persistedLast2 = null; throw e }
                    wrote()
                }
            }
        }
    }

    /** The database id of the cook being stored, or null. */
    fun currentCookId(): Long? = cookRef?.id

    /** Completes when every write queued so far has run (used before deleting a cook, so no write hits a missing row). */
    suspend fun flushWrites() {
        if (cooks == null) return
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        writes.send { done.complete(Unit) }
        done.await()
    }

    /** The stored cook stays in history but is not resumed. */
    private fun endStoredCook(markEnded: Boolean = true) {
        val dao = cooks ?: return
        if (markEnded && cookRef != null) writes.trySend { dao.endOpenCooks(); wrote() }
        cookRef = null; persistedSamples = 0; persistedLast = null; persistedRow = null
        persistedSamples2 = 0; persistedLast2 = null
    }

    // ---- state and log ----

    private fun snapshot(): ControllerState {
        val now = nowMs()
        val l = link
        val st = l?.state?.value ?: LinkState.DISCONNECTED
        return ControllerState(
            link = st,
            simulated = l?.simulated == true,
            cook = engine.state,
            plan = engine.currentPlan,
            alarm = alarms.top,
            // an old estimate is never shown as current: nothing counts down until a reading of this connection arrived
            remainingSec = if ((liveProbe || l?.simulated == true)) engine.remainingSec(now) else null,
            syncing = syncJob?.isActive == true,
            nowMs = now,
            draftTargetC = draft,
            silenceFailed = silenceFailed,
            notes = notes,
            probe2 = probe2,
            samples2 = samples2.toList(),
            pendingSetpoint2 = setpoint2.pending,
            draftTarget2C = draft2,
            stale = ContactPolicy.stale(st, now, lastHeardMs),
            live = st == LinkState.SIMULATED || (st == LinkState.CONNECTED && liveProbe && !ContactPolicy.stale(st, now, lastHeardMs) && !probeQuiet(st, now)),
            lastFrameMs = lastFrameMs,
            lastReadingMs = lastReadingMs,
            probeQuiet = probeQuiet(st, now),
            lastHeardMs = lastHeardMs,
            stoppedLooking = stoppedLooking,
            lostEarly = lostEarly,
            changedOnBase = changedOnBase,
            baseTargetC = if (st == LinkState.SIMULATED || (st == LinkState.CONNECTED && !ContactPolicy.stale(st, now, lastHeardMs))) engine.heardTargetC() else null,
            oldCookChoice = oldCook != null,
            storageError = storageError,
            cookId = cookRef?.id,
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
        const val OLD_COOK_MS = 30 * 60 * 1000L

        /** The web app's defaults, until the stored plan is loaded. */
        val DEFAULT_PLAN = CookPlan(
            ovenC = 180.0, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2, thicknessCm = 3.0, rest = RestMethod.UNCOVERED,
        )
    }
}
