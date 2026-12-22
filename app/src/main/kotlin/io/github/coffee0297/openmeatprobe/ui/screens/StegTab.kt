package io.github.coffee0297.openmeatprobe.ui.screens

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.BattKind
import io.github.coffee0297.openmeatprobe.core.CookNote
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.Hero
import io.github.coffee0297.openmeatprobe.core.HeroKey
import io.github.coffee0297.openmeatprobe.core.Heroes
import io.github.coffee0297.openmeatprobe.core.ContactPolicy
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.core.neutralFood
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.core.Stage
import io.github.coffee0297.openmeatprobe.core.Stages
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.ui.AlertText
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.FullScreenHint
import io.github.coffee0297.openmeatprobe.ui.HeroText
import io.github.coffee0297.openmeatprobe.ui.PresetText
import io.github.coffee0297.openmeatprobe.ui.chart.ChartRangeRow
import io.github.coffee0297.openmeatprobe.ui.chart.ChartState
import io.github.coffee0297.openmeatprobe.ui.chart.CookChartWithNow
import io.github.coffee0297.openmeatprobe.ui.chart.heroChartStyle
import io.github.coffee0297.openmeatprobe.ui.chart.liveChartData
import io.github.coffee0297.openmeatprobe.ui.chart.pageChartStyle
import io.github.coffee0297.openmeatprobe.ui.components.CutImage
import io.github.coffee0297.openmeatprobe.ui.components.MainButton
import io.github.coffee0297.openmeatprobe.ui.components.Panel
import io.github.coffee0297.openmeatprobe.ui.components.SectionTitle
import io.github.coffee0297.openmeatprobe.ui.components.SideButton
import io.github.coffee0297.openmeatprobe.ui.components.StatusBarIcons
import io.github.coffee0297.openmeatprobe.ui.components.rememberReducedMotion
import io.github.coffee0297.openmeatprobe.ui.theme.HeroColors
import io.github.coffee0297.openmeatprobe.ui.theme.OmpTheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the hero shows is decided here once: the stage of the cook and whether the reading is current. */
class StegModel(val stage: Stage, val old: Boolean, val lost: Boolean, val hero: Hero?, val coreC: Int?)

fun stegModel(s: ControllerState): StegModel {
    val cook = s.cook
    val probe = cook.probe
    val lost = probe == null || probe.noSignal || s.probeQuiet
    val old = !s.live && !s.simulated // the reading is from before the connection dropped, or not yet heard on this connection
    // While the old-cook question is open the new readings are not in the cook: the live temperature comes from the probe
    val previewC = if (s.oldCookChoice) probe?.takeUnless { it.noSignal }?.tempC else null
    val last = previewC?.toDouble() ?: cook.samples.lastOrNull()?.c
    val live = !old && !lost && last != null
    val stage = Stages.of(cook.phase, live, last, cook.plan.pullC, if (old) null else s.remainingSec, s.alarm?.kind == AlertKind.PULL)
    // An old reading is shown only as the last reading: no lead, time left or range is derived from it as if it were current.
    val hero = Heroes.of(cook, s.plan, if (old) null else s.remainingSec, s.nowMs)?.takeUnless { old || lost }
    val core = previewC?.takeIf { !old && !lost } ?: hero?.coreC ?: Heroes.of(cook, s.plan, null, s.nowMs)?.coreC ?: probe?.takeUnless { it.noSignal }?.tempC
    return StegModel(stage, old, lost, hero, core)
}

@Composable
private fun animatedHero(target: HeroColors): HeroColors {
    val reduced = rememberReducedMotion()
    val spec = if (reduced) snap<Color>() else tween(350)
    val container by animateColorAsState(target.container, spec, label = "hero")
    val on by animateColorAsState(target.on, spec, label = "heroText")
    return HeroColors(container, on)
}

@Composable
fun StegTab(
    state: ControllerState, unit: TempUnit, chart: ChartState,
    onOpenPlan: () -> Unit, onViewNote: (CookNote) -> Unit, onAddNote: () -> Unit, onAddReminder: () -> Unit, onNewCook: () -> Unit,
    menu: @Composable (Color) -> Unit, fullScreenHintSeen: Boolean,
) {
    val context = LocalContext.current
    val container = context.container
    val controller = container.controller
    val cook = state.cook
    val m = stegModel(state)
    val hc = animatedHero(OmpTheme.extras.hero.of(m.stage))
    StatusBarIcons(darkIcons = !hc.isDark)
    val alarm = state.alarm
    val takeOutAlarm = alarm != null && alarm.kind == AlertKind.PULL && m.stage == Stage.TAKE_OUT && cook.phase == Phase.COOKING
    val data = liveChartData(state)?.let { if (m.old || m.lost) it.copy(forecast = emptyList(), remainingSec = null, goalC = null, pullC = null) else it }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val areaHeight = maxHeight
    val scroll = rememberScrollState()
    // a new alarm shows its page from the top
    androidx.compose.runtime.LaunchedEffect(alarm?.id) { if (alarm != null) scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize()) {
    // the strip under the status bar stays in the hero colour while the page scrolls beneath it
    Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(hc.container))
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)) {
        if (takeOutAlarm) {
            AlarmHero(alarm!!, m, hc, unit, state.plan, menu, minHeight = minOf(areaHeight * 0.72f, 600.dp))
        } else {
            Hero(state, unit, m, hc, menu) {
                if (data != null) CookChartWithNow(data, unit, onViewNote, chart, heroChartStyle(hc), Modifier.fillMaxWidth().height(250.dp))
            }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (alarm != null && !takeOutAlarm) AlarmStrip(alarm, cook.phase == Phase.COOKING, unit, state.plan, state.link == LinkState.WAITING_FOR_BLUETOOTH)
            if (state.oldCookChoice) OldCookChoice()
            if (state.storageError) {
                Text(stringResource(R.string.storage_error), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("storage_error"))
            }
            AlarmAudibilityCard()
            if (FullScreenHint.showOnLive(Build.VERSION.SDK_INT, rememberFullScreenAllowed(), fullScreenHintSeen)) FullScreenCard(onDismiss = container::dismissFullScreenHint)

            if (takeOutAlarm && data != null) CookChartWithNow(data, unit, onViewNote, chart, pageChartStyle(), Modifier.fillMaxWidth().height(200.dp))
            if (data != null) ChartRangeRow(chart)
            TimeBlock(state, m, unit)

            when (cook.phase) {
                Phase.COOKING -> if (!takeOutAlarm) MainButton(
                    stringResource(if (state.plan.neutralFood) R.string.food_is_out else R.string.meat_is_out), controller::markPulled, Modifier.testTag("mark_pulled"), enabled = cook.samples.isNotEmpty(),
                )
                Phase.RESTING -> SideButton(stringResource(R.string.undo_pull), controller::undoPull, Modifier.fillMaxWidth().testTag("undo_pull"))
                Phase.DONE -> {
                    MainButton(stringResource(R.string.new_cook), onNewCook, Modifier.testTag("new_cook"))
                    SideButton(stringResource(R.string.undo_pull), controller::undoPull, Modifier.fillMaxWidth().testTag("undo_pull"))
                }
            }
            if (data != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SideButton(stringResource(R.string.add_note), onAddNote, Modifier.weight(1f).testTag("add_note"))
                SideButton(stringResource(R.string.add_reminder), onAddReminder, Modifier.weight(1f).testTag("add_reminder"))
            }
            CutRow(state, onOpenPlan)
            if (state.notes.isNotEmpty()) {
                SectionTitle(stringResource(R.string.notes_title))
                NoteList(state.notes, onOpen = onViewNote, startMs = cook.startMs)
            }
            val base = cook.base
            if (base != null && base.probeCount != 1) {
                Text(
                    androidx.compose.ui.res.pluralStringResource(R.plurals.probe_variant_hint, base.probeCount, base.probeCount),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("variant_hint"),
                )
            }
            // a finished cook whose core fell sharply is new meat on the probe: the old "reached" must not stand for it
            if (!(cook.phase == Phase.DONE && ContactPolicy.sharpFall(cook.samples))) PasteurCard(cook.samples, state.plan.category, unit)
        }
    }
    }
    }
}

/** The coloured block at the top: connection, big core temperature, take-out temperature, and the graph underneath. */
@Composable
private fun Hero(state: ControllerState, unit: TempUnit, m: StegModel, hc: HeroColors, menu: @Composable (Color) -> Unit, chart: @Composable () -> Unit) {
    val food = state.plan.neutralFood
    val context = LocalContext.current
    val cook = state.cook
    val hero = m.hero
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().background(hc.container).testTag("hero")) {
    val stacked = fontScale > 1.3f || maxWidth < 380.dp
    Column(Modifier.fillMaxWidth()) {
        HeroTopRow(state, m, hc, menu)
        val takeOut = cook.plan.pullC ?: state.plan.goalC
        val rightLabel: String?
        val rightValue: String?
        when (m.stage) {
            Stage.COOKING, Stage.NEARLY, Stage.TAKE_OUT -> {
                rightLabel = if (m.stage == Stage.TAKE_OUT) stringResource(R.string.hero_take_out_now) else stringResource(if (cook.plan.riseC > 0.5) R.string.hero_take_out_at else R.string.hero_goal)
                rightValue = takeOut?.let { Format.deg(it, unit) }
            }
            Stage.RESTING -> {
                rightLabel = stringResource(R.string.hero_risen)
                rightValue = "+" + Format.delta(max(0.0, cook.rest?.riseC ?: 0.0), unit, 0)
            }
            Stage.DONE -> {
                rightLabel = stringResource(R.string.hero_peak)
                rightValue = cook.result?.let { Format.deg(it.peakC, unit) }
            }
            Stage.NO_LIVE -> { rightLabel = null; rightValue = null }
        }
        val lastAt = state.lastReadingMs
        val coreBlock = @Composable { modifier: Modifier ->
            Column(modifier) {
                Text(
                    if (m.stage == Stage.NO_LIVE && m.coreC != null) {
                        if (lastAt != null) stringResource(R.string.core_temp_last_reading_at, Format.clock(context, lastAt)) else stringResource(R.string.core_temp_last_reading)
                    } else stringResource(R.string.core_temperature),
                    style = MaterialTheme.typography.labelLarge, color = hc.onMuted,
                    modifier = Modifier.then(if (m.stage == Stage.NO_LIVE) Modifier.testTag("core_temp_old") else Modifier),
                )
                BigTemp(m.coreC, unit, hc)
            }
        }
        val rightBlock = @Composable { modifier: Modifier ->
            if (rightLabel != null && rightValue != null) Column(modifier, horizontalAlignment = if (stacked) Alignment.Start else Alignment.End) {
                Text(rightLabel, style = MaterialTheme.typography.labelLarge, color = hc.onMuted, textAlign = if (stacked) TextAlign.Start else TextAlign.End)
                Text(
                    rightValue, style = MaterialTheme.typography.displaySmall, color = hc.on,
                    modifier = Modifier.testTag("take_out_temp"),
                )
            }
        }
        if (stacked) {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { coreBlock(Modifier); rightBlock(Modifier) }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
                coreBlock(Modifier.weight(1f, fill = false)); Spacer(Modifier.width(12.dp)); rightBlock(Modifier.padding(top = 6.dp))
            }
        }
        if (m.stage == Stage.NO_LIVE) {
            Text(
                reasonText(state), style = MaterialTheme.typography.titleMedium, color = hc.on,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).testTag("hero_reason"),
            )
        } else if (hero != null && m.stage == Stage.TAKE_OUT) {
            Text(HeroText.text(context, hero.lead, unit, food), style = MaterialTheme.typography.titleLarge, color = hc.on, modifier = Modifier.padding(horizontal = 20.dp).testTag("hero_lead"))
        }
        Spacer(Modifier.height(8.dp))
        chart()
        Spacer(Modifier.height(4.dp))
    }
    }
}

@Composable
private fun reasonText(s: ControllerState): String {
    val probe = s.cook.probe
    return when {
        s.link == LinkState.WAITING_FOR_BLUETOOTH -> stringResource(R.string.status_bluetooth_off)
        s.link == LinkState.RECONNECTING || s.link == LinkState.CONNECTING -> stringResource(R.string.status_reconnecting)
        probe != null && probe.noSignal -> stringResource(R.string.signal_lost_banner)
        s.link == LinkState.DISCONNECTED -> stringResource(R.string.status_not_connected)
        s.link == LinkState.CONNECTED && s.syncing -> stringResource(R.string.status_syncing)
        else -> stringResource(R.string.status_waiting_reading)
    }
}

@Composable
private fun HeroTopRow(state: ControllerState, m: StegModel, hc: HeroColors, menu: @Composable (Color) -> Unit) {
    val base = state.cook.base
    val probe = state.cook.probe
    val status = when {
        state.link == LinkState.CONNECTED && (state.syncing || probe == null) -> stringResource(R.string.hero_status_connected)
        state.link == LinkState.SIMULATED -> stringResource(R.string.hero_status_simulated)
        m.stage == Stage.NO_LIVE -> stringResource(if (state.link == LinkState.CONNECTED) R.string.hero_status_no_probe else R.string.hero_status_lost)
        state.link == LinkState.CONNECTED -> stringResource(R.string.hero_status_connected)
        else -> stringResource(R.string.hero_status_connecting)
    }
    val battery = probe?.let { stringResource(batteryWord(Frames.battLevel(BattKind.PROBE, it.battRaw))) }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(status, style = MaterialTheme.typography.labelLarge, color = hc.on, modifier = Modifier.testTag("connection_status"))
            if (battery != null && m.stage != Stage.NO_LIVE) Text(stringResource(R.string.hero_battery, battery), style = MaterialTheme.typography.labelMedium, color = hc.onMuted)
        }
        Box { menu(hc.on) }
    }
}

/** The core temperature: large digits, the unit small beside them. One text, so a screen reader reads "49 degrees C". */
@Composable
internal fun BigTemp(c: Int?, unit: TempUnit, hc: HeroColors, size: Float = 104f) {
    val density = LocalDensity.current
    // the 104 sp figure is already large text: it stops growing at font scale 1.3 so it still fits next to the take-out temperature
    val capped = (size * min(density.fontScale, 1.3f) / density.fontScale).sp
    val small = (size / 104f * 36f * min(density.fontScale, 1.3f) / density.fontScale).sp
    val text = buildAnnotatedString {
        append(c?.let { Units.jsRound(Units.fromCelsius(it.toDouble(), unit)).toString() } ?: "–")
        if (c != null) withStyle(SpanStyle(fontSize = small, fontWeight = FontWeight.Medium, letterSpacing = 0.sp)) { append("°" + unit.name) }
    }
    Text(
        text, color = hc.on, style = MaterialTheme.typography.displayLarge.copy(fontSize = capped, lineHeight = capped),
        maxLines = 1, softWrap = false,
        modifier = Modifier.testTag("core_temp").semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private fun batteryWord(level: Int) = when (level) { 3 -> R.string.battery_full; 2 -> R.string.battery_half; 1 -> R.string.battery_low; else -> R.string.battery_empty }

/** The take-out alarm: a full-width red block that fills the top of the screen, with two large buttons. */
@Composable
private fun AlarmHero(alarm: AlarmInfo, m: StegModel, hc: HeroColors, unit: TempUnit, plan: CookPlan, menu: @Composable (Color) -> Unit, minHeight: androidx.compose.ui.unit.Dp) {
    val food = plan.neutralFood
    val context = LocalContext.current
    val controller = context.container.controller
    Column(
        Modifier.fillMaxWidth().background(hc.container).heightIn(min = minHeight)
            .testTag("alarm_banner").semantics { liveRegion = LiveRegionMode.Assertive },
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f)); menu(hc.on)
            }
            Text(
                stringResource(if ((alarm.riseC ?: 0.0) > 0.5) (if (food) R.string.alarm_headline_food else R.string.alarm_headline) else R.string.alarm_headline_goal), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold),
                color = hc.on, modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() },
            )
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BigTemp(m.coreC, unit, hc, size = 140f)
            Text(AlertText.text(context, alarm, unit, plan), style = MaterialTheme.typography.titleMedium, color = hc.on, modifier = Modifier.testTag("alarm_text"))
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // white on red: the one place where a button is not navy
            AlarmButton(stringResource(if (food) R.string.food_is_out else R.string.meat_is_out), filled = true, hc = hc, tag = "alarm_meat_out", onClick = controller::markPulled)
            AlarmButton(stringResource(R.string.stop_alarm), filled = false, hc = hc, tag = "alarm_stop", onClick = controller::stopAlarm)
        }
    }
}

@Composable
private fun AlarmButton(text: String, filled: Boolean, hc: HeroColors, tag: String, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Box(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(shape)
            .then(if (filled) Modifier.background(hc.on) else Modifier.border(2.dp, hc.on, shape))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleLarge, color = if (filled) hc.container else hc.on, textAlign = TextAlign.Center)
    }
}

/** Every other alarm: a calm strip under the hero. Notices (five minutes, low battery, rest peak) take an OK; looping ones a Stop. */
@Composable
private fun AlarmStrip(alarm: AlarmInfo, cooking: Boolean, unit: TempUnit, plan: CookPlan, bluetoothOff: Boolean) {
    val food = plan.neutralFood
    val context = LocalContext.current
    val controller = context.container.controller
    val loud = alarm.loops
    val bg = if (loud) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
    val fg = if (loud) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(bg).padding(16.dp)
            .testTag("alarm_banner").semantics { liveRegion = LiveRegionMode.Assertive },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(AlertText.title(context, alarm, unit, plan), style = MaterialTheme.typography.titleMedium, color = fg, modifier = Modifier.semantics { heading() })
        Text(AlertText.text(context, alarm, unit, plan, bluetoothOff), color = fg, modifier = Modifier.testTag("alarm_text"))
        if (alarm.kind == AlertKind.PULL && cooking) MainButton(stringResource(if (food) R.string.food_is_out else R.string.meat_is_out), controller::markPulled, Modifier.testTag("alarm_meat_out"))
        SideButton(stringResource(if (loud) R.string.stop_alarm else R.string.ok), controller::stopAlarm, Modifier.fillMaxWidth().testTag("alarm_stop"))
    }
}

@Composable
private fun OldCookChoice() {
    val controller = LocalContext.current.container.controller
    Panel(Modifier.testTag("old_cook_choice")) {
        Text(stringResource(R.string.old_cook_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.old_cook_text))
        MainButton(stringResource(R.string.old_cook_continue), controller::continueCook, Modifier.testTag("old_cook_continue"))
        SideButton(stringResource(R.string.old_cook_new), controller::newCook, Modifier.fillMaxWidth().testTag("old_cook_new"))
    }
}

/** Time left and the clock time it is ready, or the one line that says why there is no estimate. */
@Composable
private fun TimeBlock(state: ControllerState, m: StegModel, unit: TempUnit) {
    val food = state.plan.neutralFood
    val context = LocalContext.current
    val hero = m.hero ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val eta = hero.eta
        val range = hero.sub.firstOrNull { it.key == HeroKey.SUB_RANGE }
        when {
            eta?.key == HeroKey.ETA_IN -> {
                Text(
                    stringResource(R.string.time_left, Format.duration(context, eta.a)),
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp), modifier = Modifier.testTag("hero_eta"),
                )
                val at = Format.clock(context, eta.atMs)
                val pm = range?.let { max(1, ((it.b - it.a) / 120.0).roundToInt()) }
                Text(
                    if (pm != null) stringResource(R.string.ready_about_range, at, pm) else stringResource(R.string.ready_about, at),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("hero_sub"),
                )
            }
            eta != null -> {
                val first = m.stage == Stage.RESTING || m.stage == Stage.DONE
                if (first) Text(HeroText.text(context, hero.lead, unit, food), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp), modifier = Modifier.testTag("hero_lead"))
                Text(HeroText.text(context, eta, unit, food), style = MaterialTheme.typography.bodyLarge.takeIf { first } ?: MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("hero_eta"))
            }
        }
        for (s in hero.sub) if (s.key != HeroKey.SUB_RANGE) {
            Text(HeroText.text(context, s, unit, food), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("hero_sub"))
        }
        if (m.stage == Stage.RESTING) Text(stringResource(R.string.phase_hint_resting), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (m.stage == Stage.DONE) Text(stringResource(if (state.simulated) R.string.phase_hint_done_simulated else R.string.phase_hint_done), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (hero.lead.key == HeroKey.LEAD_NO_GOAL) Text(stringResource(R.string.plan_no_goal), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The chosen cut: its picture and name. Tapping opens the plan. */
@Composable
private fun CutRow(state: ControllerState, onOpenPlan: () -> Unit) {
    val cut = state.plan.foodId?.let(Presets::cut)
    val danish = PresetText.isDanish()
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onOpenPlan).heightIn(min = 88.dp).padding(12.dp).testTag("cut_row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (cut != null) CutImage(cut, 88.dp)
        Column(Modifier.weight(1f)) {
            Text(cut?.let { PresetText.name(it, danish) } ?: stringResource(R.string.cut_none), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (cut != null) R.string.cut_open_plan else R.string.cut_choose), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun HeroMenuButton(onClick: () -> Unit, tint: Color) {
    IconButton(onClick = onClick, modifier = Modifier.size(52.dp).testTag("menu")) {
        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu), tint = tint)
    }
}
