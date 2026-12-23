package io.github.coffee0297.openmeatprobe.core

enum class Phase { COOKING, RESTING, DONE }

/**
 * [WAITING_FOR_BLUETOOTH]: the adapter is off (or was restarted); the link waits for it and reconnects by itself.
 * Only [DISCONNECTED] means the user ended the session.
 */
enum class LinkState { DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING, WAITING_FOR_BLUETOOTH, SIMULATED }

enum class AlertKind(val loops: Boolean) {
    PULL(true), FIVE_MINUTES(false), SIGNAL_LOST(true), CONNECTION_LOST(true),
    LOW_BATTERY(false), DEVICE_ALARM(true), REST_PEAK(false), CUSTOM(false),
}

/**
 * An alert raised ([cleared] false) or cleared by an engine call. [tempC] is the core temperature
 * for PULL, [riseC] the expected carry-over rise for PULL, or the measured rise for REST_PEAK.
 */
data class AlertEvent(
    val kind: AlertKind,
    val cleared: Boolean = false,
    val tempC: Int? = null,
    val riseC: Double? = null,
    /** The user's label for a CUSTOM alert. */
    val label: String? = null,
)

/** Which alert kinds may raise events. Kinds not in [enabled] are tracked but stay silent. */
data class AlertSettings(val enabled: Set<AlertKind> = AlertKind.entries.toSet()) {
    fun isEnabled(k: AlertKind) = k in enabled
    companion object { val ALL = AlertSettings() }
}

/** What is being cooked, and the per-cook switches. [calib] is the user's correction for [shape]. */
data class CookPlan(
    val ovenC: Double? = null,
    val goalC: Double? = null,
    val shape: Shape = Shape.ROUND,
    val weightKg: Double? = null,
    val thicknessCm: Double? = null,
    val rest: RestMethod? = null,
    val calib: Double? = null,
    val autoSend: Boolean = false,
    /** Which food-safety table the pasteurisation card uses; OFF hides the card. */
    val category: PasteurCategory = PasteurCategory.OFF,
    /** The preset cut this plan came from (stable id); null for a plan typed by hand. A food without an estimate shows only the target. */
    val foodId: String? = null,
)

data class PlanResult(val k: Double?, val pullC: Double?, val riseC: Double)
data class PullInfo(val t: Double, val c: Double, val rise: Double)
data class CookResult(val peakC: Double, val riseC: Double, val predicted: Double)
data class CalibrationChange(val shape: Shape, val previous: Double, val updated: Double)

data class CookState(
    val phase: Phase = Phase.COOKING,
    val startMs: Long? = null,
    val samples: List<Sample> = emptyList(),
    val plan: PlanResult = PlanResult(null, null, 0.0),
    val prediction: EtaPrediction = EtaPrediction(EtaState.NEED_DATA),
    val predictionAtMs: Long? = null,
    val pull: PullInfo? = null,
    val rest: RestPeak? = null,
    val result: CookResult? = null,
    val calibration: CalibrationChange? = null,
    val probe: InFrame.Probe? = null,
    val base: InFrame.Base? = null,
    val pendingSetpoint: PendingSetpoint? = null,
    val pendingBase: Map<BaseControl, PendingBase> = emptyMap(),
)

/**
 * The cook state machine, ported from the web app's onProbe / recompute / checkAlerts / markPulled /
 * undoPull / finishRest / tick. Pure: time is passed in as [nowMs] and is only compared with itself.
 * Not thread safe; the caller serialises calls.
 */
class CookEngine(plan: CookPlan, alerts: AlertSettings = AlertSettings.ALL) {
    var currentPlan: CookPlan = plan
        private set
    var alertSettings: AlertSettings = alerts
    var state: CookState = CookState()
        private set

    private val setpoint = SetpointTracker()
    private val baseTracker = BaseControlTracker()
    private val customEval = CustomAlertEvaluator()
    private var customAlerts: List<CustomAlert> = emptyList()
    private val samples = ArrayList<Sample>()
    private var phase = Phase.COOKING
    private var startMs: Long? = null
    private var planResult = computePlan()
    private var prediction = EtaPrediction(EtaState.NEED_DATA)
    private var predictionAt: Long? = null
    private var pull: PullInfo? = null
    private var rest: RestPeak? = null
    private var result: CookResult? = null
    private var calibration: CalibrationChange? = null
    private var probe: InFrame.Probe? = null
    /** The latest probe frame that had a signal: the only one whose temperature feeds the pull check. */
    private var validProbe: InFrame.Probe? = null
    private var base: InFrame.Base? = null

    private var firedPull = false
    /** The take-out temperature (whole degrees) the reading was at or above when the pull fired or was last seen above it; a higher one re-arms. */
    private var firedPullAt: Int? = null
    /** The probe has sent no frame for a long time while other frames arrive: counts as signal lost. */
    private var probeQuiet = false
    private var firedFive = false
    private var firedLost = false
    private var firedLowProbe = false
    private var firedLowBase = false
    private var firedDevice = false
    private var firedConnection = false
    /**
     * A probe frame was accepted on this connection ([newConnection] clears it). PULL, FIVE_MINUTES and a "no signal" reading are judged
     * only then: before it, the only reading there is is an old one, and an old reading must not sound an alarm.
     */
    private var heard = false
    /** The alarm temperature the thermometer held on this connection that matched ours: a later, other one was set on the thermometer. */
    private var agreedC: Int? = null
    /** Recent writes (value to time): a frame still showing one of them is not a button press. */
    private val written = ArrayList<Pair<Int, Long>>()
    /** Another cook that counts as in progress while this one is (the saved cook the user is asked about). */
    var alsoInProgress = false

    init { publish() }

    // ---- inputs ----

    fun setPlan(plan: CookPlan, nowMs: Long): List<AlertEvent> {
        currentPlan = plan
        val out = ArrayList<AlertEvent>()
        recompute(nowMs, out)
        checkAlerts(nowMs, out)
        // the thermometer may hold the plan's value already: that counts as agreed without a write
        if (currentPlan.autoSend) heardTargetC()?.let { if (it == pullSetpoint()) agreedC = it } else agreedC = null
        publish()
        return out
    }

    fun onProbe(f: InFrame.Probe, nowMs: Long): List<AlertEvent> {
        val out = ArrayList<AlertEvent>()
        if (f.probe != 1) return out
        probe = f
        heard = true
        probeQuiet = false // the probe just spoke
        setpoint.onProbeTarget(f.targetC)
        if (!f.noSignal) noticeChangeOnBase(f.targetC, nowMs)
        if (f.noSignal) {
            signalLostCheck(out)
            publish(); return out
        }
        validProbe = f
        signalLostCheck(out)
        if ((f.lowBatt || Frames.battLevel(BattKind.PROBE, f.battRaw) == 0) && !firedLowProbe) {
            firedLowProbe = true; raise(out, AlertKind.LOW_BATTERY)
        }
        val start = startMs ?: nowMs.also { startMs = it }
        val last = samples.lastOrNull()
        // a clock that went backwards must not reorder the readings
        val t = maxOf(Units.jsRound((nowMs - start) / 1000.0).toDouble(), last?.t ?: 0.0)
        if (last == null || t - last.t >= SAMPLE_EVERY_S || f.tempC.toDouble() != last.c) {
            if (last != null && last.t == t) samples[samples.size - 1] = Sample(t, f.tempC.toDouble())
            else samples.add(Sample(t, f.tempC.toDouble()))
        }
        recompute(nowMs, out); checkAlerts(nowMs, out)
        checkCustom(nowMs, out)
        publish()
        return out
    }

    /** [otherLoopingAlarm]: another looping alarm is sounding, so a device alarm waits for it to stop. */
    fun onBase(f: InFrame.Base, nowMs: Long, otherLoopingAlarm: Boolean = false): List<AlertEvent> {
        val out = ArrayList<AlertEvent>()
        base = f
        baseTracker.onBase(f)
        if (Frames.battLevel(BattKind.BASE, f.battRaw) == 0 && !firedLowBase) { firedLowBase = true; raise(out, AlertKind.LOW_BATTERY) }
        if (!f.alarm) {
            if (firedDevice) out += AlertEvent(AlertKind.DEVICE_ALARM, cleared = true)
            firedDevice = false
        } else if (!firedDevice && !otherLoopingAlarm) { firedDevice = true; raise(out, AlertKind.DEVICE_ALARM) }
        publish()
        return out
    }

    /**
     * Once a second. [lastHeardMs] is when the last frame arrived (null: never), on the same clock
     * as [nowMs].
     */
    fun tick(nowMs: Long, lastHeardMs: Long?, link: LinkState, unreachable: Boolean = false, probeQuiet: Boolean = false): List<AlertEvent> {
        val out = ArrayList<AlertEvent>()
        this.probeQuiet = probeQuiet
        val connected = link == LinkState.CONNECTED || link == LinkState.SIMULATED
        val silent = connected && lastHeardMs != null && nowMs - lastHeardMs > SILENCE_MS
        val lost = silent || unreachable || link == LinkState.RECONNECTING || link == LinkState.WAITING_FOR_BLUETOOTH
        // Nothing cooking, or a finished cook: losing the base only shows as status, it never sounds the looping alarm.
        val want = lost && inProgress()
        if (want && !firedConnection) { firedConnection = true; raise(out, AlertKind.CONNECTION_LOST) }
        else if (!want && firedConnection) { firedConnection = false; out += AlertEvent(AlertKind.CONNECTION_LOST, cleared = true) }
        signalLostCheck(out)
        setpoint.update(nowMs)
        baseTracker.update(nowMs)
        if (samples.isNotEmpty()) checkAlerts(nowMs, out)
        checkCustom(nowMs, out)
        publish()
        return out
    }

    fun markPulled(nowMs: Long): List<AlertEvent> {
        if (phase != Phase.COOKING || samples.isEmpty()) return emptyList()
        val last = samples.last()
        val k = planResult.k; val oven = currentPlan.ovenC
        val rise = if (k != null && oven != null && oven > last.c) k * (oven - last.c) else 0.0
        phase = Phase.RESTING; pull = PullInfo(last.t, last.c, rise); rest = null
        publish()
        return emptyList()
    }

    fun undoPull(nowMs: Long): List<AlertEvent> {
        if (phase == Phase.COOKING) return emptyList()
        val out = ArrayList<AlertEvent>()
        calibration?.let { currentPlan = currentPlan.copy(calib = it.previous) }
        calibration = null
        phase = Phase.COOKING; pull = null; result = null; rest = null
        recompute(nowMs, out)
        // the reading may already be at or above the take-out temperature: then the user knows; below it the alarm is armed again
        val at = planResult.pullC?.let { Units.jsRound(it).toInt() }
        val c = samples.lastOrNull()?.c
        firedPull = at != null && c != null && c >= at
        firedPullAt = if (firedPull) at else null
        publish()
        return out
    }

    /**
     * Puts back a stored cook (app restart, like the web app's init): the samples, the phase and, when resting or
     * done, the pull and result. A restored cook does not re-raise the pull alert and never re-updates the calibration.
     */
    fun restore(
        startMs: Long, stored: List<Sample>, phase: Phase, pull: PullInfo?, result: CookResult?, nowMs: Long,
        calibration: CalibrationChange? = null,
    ) {
        // a clock that is behind the stored cook must not give negative or reordered times: move the start back
        this.startMs = minOf(startMs, nowMs - Units.jsRound((stored.lastOrNull()?.t ?: 0.0) * 1000))
        samples.clear(); samples.addAll(stored)
        this.phase = if (phase != Phase.COOKING && pull == null) Phase.COOKING else phase
        this.pull = if (this.phase == Phase.COOKING) null else pull
        this.result = if (this.phase == Phase.DONE) result else null
        rest = null
        // the calibration this cook taught is kept so that Undo still works after a restart
        this.calibration = if (this.phase == Phase.DONE) calibration else null
        firedPull = this.phase != Phase.COOKING
        recompute(nowMs, ArrayList(), finishRest = false) // a restored rest never turns DONE silently: the next reading decides, with its alert
        // Custom alerts whose condition already holds count as met: a resume does not raise them again.
        customEval.seed(customAlerts, samples.lastOrNull()?.c, elapsedSec(nowMs))
        publish()
    }

    /**
     * A new connection starts: nothing heard on it yet, so the reading kept from before ([validProbe]) counts for no alarm, and
     * an old "no signal" reading raises nothing ([heard]).
     */
    fun newConnection() {
        heard = false; validProbe = null
        // what was written or echoed before says nothing about the thermometer now: it gets the plan's value again
        setpoint.clear(); agreedC = null; written.clear()
        publish()
    }

    /**
     * Joins this cook onto an older cook that was still cooking (the user said it is the same meat): the old readings go first,
     * this cook's readings, take-out and clock are moved by [shiftSec] onto the old cook's clock, and the old cook's start is kept.
     * Nothing is replayed: the live reading and the "already raised" flags stay, so an alarm the user stopped stays stopped, and
     * the alarms are judged once against the latest reading. A take-out pressed meanwhile keeps its own time and temperature.
     */
    fun join(oldStartMs: Long, oldSamples: List<Sample>, shiftSec: Double, nowMs: Long): List<AlertEvent> {
        val mine = samples.map { Sample(it.t + shiftSec, it.c) }
        samples.clear(); samples.addAll(oldSamples); samples.addAll(mine)
        startMs = oldStartMs
        pull = pull?.let { it.copy(t = it.t + shiftSec) }
        val out = ArrayList<AlertEvent>()
        recompute(nowMs, out); checkAlerts(nowMs, out)
        customEval.seed(customAlerts, samples.lastOrNull()?.c, elapsedSec(nowMs))
        publish()
        return out
    }

    /** The custom alerts to watch. An alert whose condition already holds when it is added does not fire. */
    fun setCustomAlerts(list: List<CustomAlert>, nowMs: Long) {
        customAlerts = list
        customEval.seed(list, currentTemp(), elapsedSec(nowMs))
    }

    /**
     * The alarms of these kinds were still unacknowledged when the session ended: the next session must raise them again if
     * their condition still holds, so their "already raised" flags are reset. Acknowledged alarms keep theirs.
     */
    fun rearm(kinds: Set<AlertKind>) {
        for (k in kinds) when (k) {
            AlertKind.PULL -> { firedPull = false; firedPullAt = null }
            AlertKind.FIVE_MINUTES -> firedFive = false
            AlertKind.SIGNAL_LOST -> firedLost = false
            AlertKind.CONNECTION_LOST -> firedConnection = false
            AlertKind.LOW_BATTERY -> { firedLowProbe = false; firedLowBase = false }
            AlertKind.DEVICE_ALARM -> firedDevice = false
            AlertKind.REST_PEAK, AlertKind.CUSTOM -> {}
        }
    }

    /** The base's own alarm is sounding and the user dealt with it (Stop, meat out): it must not start the phone alarm. */
    fun acknowledgeDeviceAlarm() { if (base?.alarm == true) firedDevice = true }

    /** Records a base-unit write so a later base frame can confirm it. Sends nothing itself. */
    fun sendBase(control: BaseControl, value: Int, nowMs: Long): PendingBase = baseTracker.send(control, value, nowMs).also { publish() }

    /** Sends nothing itself: records the write so the echo can confirm it. */
    fun sendSetpoint(value: Int, nowMs: Long, retry: Boolean = false): PendingSetpoint = setpoint.send(value, nowMs, retry).also {
        written.removeAll { w -> nowMs - w.second >= SetpointTracker.TIMEOUT_MS }
        written.add(it.value to nowMs)
        publish()
    }

    /** The alarm temperature the thermometer should have according to the plan; null when the app does not follow the plan now. */
    fun wantedSetpoint(): Int? = if (currentPlan.autoSend && phase == Phase.COOKING) pullSetpoint() else null

    /** The alarm temperature the thermometer reported on this connection; null while it has not been heard or the probe has no signal. */
    fun heardTargetC(): Int? = probe?.takeIf { heard && !it.noSignal }?.targetC

    private fun pullSetpoint(): Int? = planResult.pullC?.let { Units.jsRound(it).toInt().coerceIn(SetpointTracker.MIN, SetpointTracker.MAX) }

    /** A change made with the thermometer's own buttons is not fought: following the plan is turned off. */
    private fun noticeChangeOnBase(targetC: Int, nowMs: Long) {
        if (!currentPlan.autoSend) { agreedC = null; return }
        val p = setpoint.pending
        if (targetC == pullSetpoint() || (p?.value == targetC && p.state == SetpointState.CONFIRMED)) { agreedC = targetC; return }
        val agreed = agreedC ?: return
        // only a confirmed write can be changed by a press: before the echo the frame may be older, without one it was not accepted
        if (p != null && p.state != SetpointState.CONFIRMED) return
        if (targetC == agreed || targetC == p?.value) return
        if (written.any { it.first == targetC && nowMs - it.second < SetpointTracker.TIMEOUT_MS }) return
        currentPlan = currentPlan.copy(autoSend = false)
        agreedC = null
    }

    /** The setpoint to send now when auto-send is on and the probe's alarm differs from the pull temp. */
    fun autoSendValue(nowMs: Long): Int? {
        val pr = probe?.takeIf { heard && !it.noSignal } ?: return null
        val want = wantedSetpoint() ?: return null
        val p = setpoint.pending
        // another value still on its way would overwrite what the thermometer shows now
        val otherOnItsWay = p != null && p.value != want && p.state == SetpointState.SENT
        if (want == pr.targetC && !otherOnItsWay) return null
        // not accepted: stop until the value changes, the user asks again or the thermometer reconnects
        if (p != null && p.value == want && p.state != SetpointState.CONFIRMED && p.tries >= MAX_TRIES) return null
        // a new value goes at once; the same one is retried at the interval
        return if (p == null || p.value != want || nowMs - p.atMs >= AUTO_RESEND_MS) want else null
    }

    /** The user asked again: an earlier value that was not accepted may be tried anew. */
    fun forgetSetpoint() { setpoint.clear(); publish() }

    /** A new cook on the connection of [from]: what the thermometer last reported still holds; no reading is taken over. */
    fun adoptConnection(from: CookEngine) {
        probe = from.probe; base = from.base; heard = from.heard
        if (currentPlan.autoSend) heardTargetC()?.let { if (it == pullSetpoint()) agreedC = it }
        publish()
    }

    fun remainingSec(nowMs: Long): Double? {
        val at = predictionAt ?: return null
        return if (prediction.state == EtaState.OK) prediction.etaSec - (nowMs - at) / 1000.0 else null
    }

    // ---- internals ----

    private fun computePlan(): PlanResult {
        val p = currentPlan
        val k = CarryOver.carryOverK(CarryInput(p.shape, p.weightKg, p.thicknessCm, p.rest, p.calib))
        val goal = p.goalC ?: return PlanResult(k, null, 0.0)
        if (!p.estimates) return PlanResult(null, goal, 0.0) // target only: no carry-over, the alarm is at the goal
        val r = CarryOver.pullTemp(goal, p.ovenC, k)
        return PlanResult(k, r.pullC, r.riseC)
    }

    private fun recompute(nowMs: Long, out: MutableList<AlertEvent>, finishRest: Boolean = true) {
        planResult = computePlan()
        if (startMs == null) return
        when (phase) {
            Phase.COOKING -> {
                val pullC = planResult.pullC
                prediction = if (pullC == null || !currentPlan.estimates) EtaPrediction(EtaState.NO_GOAL)
                else Eta.predictEta(samples.toList(), pullC, currentPlan.ovenC, currentPlan.shape)
                predictionAt = nowMs
            }
            Phase.RESTING -> {
                val pl = pull ?: return
                val since = samples.filter { it.t >= pl.t }
                val rp = CarryOver.restPeak(since, pl.c)
                rest = rp
                val last = since.lastOrNull()
                if (finishRest && rp.peaked && last != null && last.t - pl.t >= MIN_REST_S) finishRest(rp, out)
            }
            Phase.DONE -> {}
        }
    }

    private fun finishRest(rp: RestPeak, out: MutableList<AlertEvent>) {
        val pl = pull!!
        phase = Phase.DONE
        result = CookResult(rp.peakC, rp.riseC, pl.rise)
        val rest = samples.filter { it.t >= pl.t }
        if (pl.rise > 0 && RestLearning.canLearn(rest, pl.t)) {
            val previous = currentPlan.calib ?: 1.0
            val updated = CarryOver.updateCalib(previous, pl.rise, rp.riseC)
            calibration = CalibrationChange(currentPlan.shape, previous, updated)
            currentPlan = currentPlan.copy(calib = updated)
        }
        raise(out, AlertKind.REST_PEAK, tempC = Units.jsRound(rp.peakC).toInt(), riseC = rp.riseC)
    }

    /** A cook is in progress here, or in the saved cook the user is asked about ([alsoInProgress]). */
    fun inProgress() = alsoInProgress || ContactPolicy.cookInProgress(phase, samples)

    /** SIGNAL_LOST: the probe reports no signal while a cook is in progress. Cleared when the signal is back (or the cook is not in progress). */
    private fun signalLostCheck(out: MutableList<AlertEvent>) {
        // before a probe frame of this connection the old "no signal" reading says nothing: a stopped alarm keeps its flag
        if (!heard && !probeQuiet) return
        val want = (probe?.noSignal == true || probeQuiet) && inProgress()
        if (want && !firedLost) { firedLost = true; raise(out, AlertKind.SIGNAL_LOST) }
        else if (!want && firedLost) { firedLost = false; out += AlertEvent(AlertKind.SIGNAL_LOST, cleared = true) }
    }

    private fun checkAlerts(nowMs: Long, out: MutableList<AlertEvent>) {
        checkPull(out)
        val pr = validProbe ?: return
        val pullC = planResult.pullC ?: return
        if (startMs == null || phase != Phase.COOKING) return
        if (pr.tempC < Units.jsRound(pullC).toInt()) {
            val rem = remainingSec(nowMs)
            if (rem != null && rem <= FIVE_MIN_S && !firedFive) { firedFive = true; raise(out, AlertKind.FIVE_MINUTES) }
            if (rem != null && rem > REARM_FIVE_S) firedFive = false
        }
    }

    /**
     * The take-out alarm. It fires when the reading reaches the take-out temperature and is armed again when the take-out
     * temperature moves above the reading (goal raised), or the reading falls more than 1 degree below it (jitter alone
     * never re-arms). A take-out at or below the reading never sounds an alarm the user already stopped. Without a take-out
     * temperature (goal removed) a sounding alarm goes.
     */
    private fun checkPull(out: MutableList<AlertEvent>) {
        if (startMs == null || phase != Phase.COOKING) return
        val pullC = planResult.pullC
        if (pullC == null) {
            if (firedPull) out += AlertEvent(AlertKind.PULL, cleared = true)
            firedPull = false; firedPullAt = null
            return
        }
        val pullInt = Units.jsRound(pullC).toInt()
        val pr = validProbe
        if (firedPull && firedPullAt?.let { pullInt > it } == true && (pr == null || pr.tempC < pullInt)) {
            // the take-out temperature moved above the reading (goal raised): a sounding alarm goes, also while no reading is current
            out += AlertEvent(AlertKind.PULL, cleared = true)
            firedPull = false; firedPullAt = null
        }
        if (pr == null) return
        if (pr.tempC >= pullInt) {
            if (!firedPull) { firedPull = true; raise(out, AlertKind.PULL, pr.tempC, planResult.riseC) }
            firedPullAt = pullInt
        } else if (pr.tempC < pullInt - 1) {
            // the pull no longer applies (the reading fell): a sounding PULL alarm goes
            if (firedPull) out += AlertEvent(AlertKind.PULL, cleared = true)
            firedPull = false; firedPullAt = null
        }
    }

    private fun raise(out: MutableList<AlertEvent>, kind: AlertKind, tempC: Int? = null, riseC: Double? = null, label: String? = null) {
        if (alertSettings.isEnabled(kind)) out += AlertEvent(kind, false, tempC, riseC, label)
    }

    private fun elapsedSec(nowMs: Long): Double? = startMs?.let { (nowMs - it) / 1000.0 }

    /** Probe 1's temperature, unless the probe reports no signal. */
    private fun currentTemp(): Double? = probe?.takeIf { !it.noSignal }?.tempC?.toDouble()

    private fun checkCustom(nowMs: Long, out: MutableList<AlertEvent>) {
        if (customAlerts.isEmpty()) return
        for (a in customEval.evaluate(customAlerts, currentTemp(), elapsedSec(nowMs))) {
            raise(out, AlertKind.CUSTOM, currentTemp()?.toInt(), null, a.label)
        }
    }

    private fun publish() {
        state = CookState(
            phase, startMs, samples.toList(), planResult, prediction, predictionAt, pull, rest, result,
            calibration, probe, base, setpoint.pending, baseTracker.pending,
        )
    }

    companion object {
        const val SAMPLE_EVERY_S = 15
        const val SILENCE_MS = 90_000L
        const val MIN_REST_S = 300
        const val FIVE_MIN_S = 300
        const val REARM_FIVE_S = 480
        const val AUTO_RESEND_MS = 5000L
        const val MAX_TRIES = 3
    }
}
