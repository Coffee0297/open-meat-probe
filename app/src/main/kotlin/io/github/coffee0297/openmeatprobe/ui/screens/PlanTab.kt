package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import io.github.coffee0297.openmeatprobe.core.LinkState
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.material3.HorizontalDivider
import io.github.coffee0297.openmeatprobe.core.BaseStatus
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.SetpointState
import io.github.coffee0297.openmeatprobe.core.SetpointTracker
import io.github.coffee0297.openmeatprobe.ui.components.MainButton
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.neutralFood
import io.github.coffee0297.openmeatprobe.core.FieldInput
import io.github.coffee0297.openmeatprobe.core.FieldResult
import io.github.coffee0297.openmeatprobe.core.NumberInput
import io.github.coffee0297.openmeatprobe.core.PlanField
import io.github.coffee0297.openmeatprobe.core.PlanHint
import io.github.coffee0297.openmeatprobe.core.PlanHints
import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.core.RestMethod
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.core.Stage
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.core.estimates
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.HeroText
import io.github.coffee0297.openmeatprobe.ui.components.Panel
import io.github.coffee0297.openmeatprobe.ui.components.StepButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.coffee0297.openmeatprobe.ui.components.SectionTitle
import io.github.coffee0297.openmeatprobe.ui.components.StatusBarIcons
import io.github.coffee0297.openmeatprobe.ui.theme.HeroColors
import io.github.coffee0297.openmeatprobe.ui.theme.OmpTheme
import io.github.coffee0297.openmeatprobe.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlin.math.exp

/**
 * The Plan tab: a blue hero with the take-out and finished temperatures, the picture of the chosen cut, doneness,
 * oven temperature, weight or thickness (with - and +), shape and resting. Edits go straight to the running cook.
 */
@Composable
fun PlanTab(state: ControllerState, unit: TempUnit, onBack: (() -> Unit)? = null, onApplied: () -> Unit = {}) {
    val container = LocalContext.current.container
    val plan = state.plan
    val hint = PlanHints.of(plan, state.cook.plan)
    val hc = OmpTheme.extras.hero.of(Stage.COOKING)
    StatusBarIcons(darkIcons = !hc.isDark)
    val commits = remember { PlanCommits() }
    val focus = LocalFocusManager.current
    fun use() {
        if (!commits.commitAll()) return // the field shows what is wrong
        val committed = container.controller.state.value.plan
        if (committed.goalC == null) return
        container.applyPlan(committed.copy(autoSend = true))
        focus.clearFocus()
        onApplied()
    }
    Column(Modifier.fillMaxSize().testTag("plan_card")) {
        Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(hc.container))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
        PlanHero(plan, hint, unit, hc, onBack)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            HintStrip(hint, plan, unit)
            PresetPicker(plan, unit, container::updatePlan)
            PlanFields(plan, hint, unit, commits, container::updatePlan)
        }
        }
        UsePlanBar(state, unit, enabled = plan.goalC != null || commits.goalTyped, onUse = ::use)
    }
}

/** The fields' not yet applied text, so that the button can apply it (or stay, when it is not a valid number). */
internal class PlanCommits {
    private class Field(val commit: () -> Boolean, val reveal: () -> Unit)
    private val fields = LinkedHashMap<String, Field>()
    var goalTyped by mutableStateOf(false)
    fun add(tag: String, commit: () -> Boolean, reveal: () -> Unit) { fields[tag] = Field(commit, reveal) }
    fun remove(tag: String) { fields.remove(tag) }
    /** Every field gets the chance to show its error; the first wrong one is brought into view. True when all are fine. */
    fun commitAll(): Boolean {
        val wrong = fields.values.toList().filterNot { it.commit() }
        wrong.firstOrNull()?.reveal?.invoke()
        return wrong.isEmpty()
    }
}

/** Fixed under the plan: what the thermometer does, and the button that makes it do what the plan says. */
@Composable
private fun UsePlanBar(state: ControllerState, unit: TempUnit, enabled: Boolean, onUse: () -> Unit) {
    val want = state.cook.plan.pullC?.takeIf { state.plan.goalC != null }?.let { Units.jsRound(it).toInt().coerceIn(SetpointTracker.MIN, SetpointTracker.MAX) }
    val pending = state.cook.pendingSetpoint
    val status = BaseStatus.of(
        follow = state.plan.autoSend, phase = state.cook.phase, wantC = want, heardC = state.baseTargetC,
        silent = pending != null && pending.value == want && pending.state == SetpointState.SILENT,
        soundOn = state.cook.base?.sound != false, connected = state.link == LinkState.CONNECTED || state.link == LinkState.SIMULATED,
        changedOnBase = state.changedOnBase,
    )
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).testTag("plan_bar")) {
        HorizontalDivider()
        Column(
            // above the navigation bar and the keyboard (inside the tabs the bar's own space is already used up)
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            fun deg(c: Int) = Format.deg(c.toDouble(), unit)
            val text = when (status) {
                null -> null
                is BaseStatus.Beeps -> stringResource(R.string.base_beeps, deg(status.c))
                is BaseStatus.Sending -> stringResource(R.string.base_sending, deg(status.c))
                is BaseStatus.NotConfirmed -> stringResource(R.string.base_not_confirmed, deg(status.c), deg(status.atC))
                is BaseStatus.Later -> stringResource(R.string.base_later, deg(status.c))
                is BaseStatus.LaterAfterApply -> stringResource(R.string.base_later_apply, deg(status.c))
                is BaseStatus.StandsAt -> stringResource(R.string.base_stands_apply, deg(status.atC), deg(status.applyC))
                is BaseStatus.SetButSoundOff -> stringResource(R.string.base_sound_off, deg(status.c))
                is BaseStatus.NotConfirmedSoundOff -> stringResource(R.string.base_not_confirmed_sound_off, deg(status.c), deg(status.atC))
                BaseStatus.Waiting -> stringResource(R.string.base_waiting)
                BaseStatus.FoodResting -> stringResource(R.string.base_resting)
                BaseStatus.PreviousDone -> stringResource(R.string.base_done)
                BaseStatus.ChangedOnThermometer -> stringResource(R.string.base_changed)
            }
            if (text != null) Text(
                text, style = MaterialTheme.typography.bodyMedium,
                color = if (status is BaseStatus.NotConfirmed || status is BaseStatus.NotConfirmedSoundOff) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().testTag("plan_status").semantics { liveRegion = LiveRegionMode.Polite },
            )
            MainButton(stringResource(if (state.cook.phase == Phase.DONE) R.string.plan_use_new else R.string.plan_use), onUse, Modifier.fillMaxWidth().testTag("use_plan"), enabled = enabled)
        }
    }
}

@Composable
private fun PlanHero(plan: CookPlan, hint: PlanHint, unit: TempUnit, hc: HeroColors, onBack: (() -> Unit)?) {
    val fontScale = LocalDensity.current.fontScale
    Column(Modifier.fillMaxWidth().background(hc.container)) {
        Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 20.dp, end = 20.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("plan_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = hc.on)
            }
            Text(stringResource(R.string.plan_title), style = MaterialTheme.typography.titleLarge, color = hc.on, modifier = Modifier.semantics { heading() })
        }
        val ready = hint as? PlanHint.Ready
        val goal = plan.goalC
        val stacked = fontScale > 1.3f
        val pullLabel = if (ready != null && ready.riseC > 0.5) stringResource(R.string.hero_take_out_at) else stringResource(R.string.hero_goal)
        val pullText = (ready?.pullC ?: goal)?.let { Format.deg(it, unit) } ?: "–"
        val doneText = goal?.let { Format.deg(it, unit) } ?: "–"
        val left = @Composable { Column {
            Text(pullLabel, style = MaterialTheme.typography.labelLarge, color = hc.onMuted)
            Text(pullText, style = MaterialTheme.typography.displayLarge.copy(fontSize = (84f * minOf(fontScale, 1.3f) / fontScale).sp, lineHeight = (84f * minOf(fontScale, 1.3f) / fontScale).sp), color = hc.on, modifier = Modifier.testTag("plan_take_out"))
        } }
        val right = @Composable { Column(horizontalAlignment = if (stacked) Alignment.Start else Alignment.End) {
            Text(stringResource(R.string.plan_done_after_rest), style = MaterialTheme.typography.labelLarge, color = hc.onMuted)
            Text(doneText, style = MaterialTheme.typography.displaySmall, color = hc.on, modifier = Modifier.testTag("plan_finished"))
        } }
        if (ready != null && ready.riseC > 0.5) {
            if (stacked) Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { left(); right() }
            else Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) { left(); Box(Modifier.padding(top = 6.dp)) { right() } }
            PlanCurve(pullC = ready.pullC, goalC = ready.goalC, hc = hc, modifier = Modifier.fillMaxWidth().height(124.dp).padding(horizontal = 20.dp, vertical = 8.dp))
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) { left() }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * A small illustrative curve (not a forecast): the oven part in white up to the take-out temperature, the rest part in amber
 * up to the finished temperature.
 */
@Composable
private fun PlanCurve(pullC: Double, goalC: Double, hc: HeroColors, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val ovenWord = stringResource(R.string.plan_curve_oven)
    val restWord = stringResource(R.string.plan_curve_rest)
    val description = stringResource(R.string.plan_curve_description)
    val amber = Palette.Amber
    Canvas(modifier.semantics { contentDescription = description }) {
        val labelH = 20.dp.toPx()
        val h = size.height - labelH
        val w = size.width
        val split = 0.64f
        fun yOf(f: Float) = h * (1f - f) * 0.86f + h * 0.07f
        val startF = 0.10f; val pullF = 0.72f; val goalF = 0.93f
        val oven = Path(); val rest = Path()
        val n = 40
        for (i in 0..n) {
            val t = i / n.toFloat()
            val f = startF + (pullF - startF) * ((1f - exp(-3.2f * t)) / (1f - exp(-3.2f)))
            val x = w * split * t; val y = yOf(f)
            if (i == 0) oven.moveTo(x, y) else oven.lineTo(x, y)
        }
        for (i in 0..n) {
            val t = i / n.toFloat()
            val f = pullF + (goalF - pullF) * ((1f - exp(-4f * t)) / (1f - exp(-4f)))
            val x = w * split + w * (1f - split) * t; val y = yOf(f)
            if (i == 0) rest.moveTo(x, y) else rest.lineTo(x, y)
        }
        val fill = Path().apply { addPath(oven); lineTo(w * split, h); lineTo(0f, h); close() }
        drawPath(fill, Brush.verticalGradient(listOf(hc.on.copy(alpha = 0.25f), hc.on.copy(alpha = 0f)), 0f, h))
        val fill2 = Path().apply { addPath(rest); lineTo(w, h); lineTo(w * split, h); close() }
        drawPath(fill2, Brush.verticalGradient(listOf(amber.copy(alpha = 0.3f), amber.copy(alpha = 0f)), 0f, h))
        drawLine(hc.on.copy(alpha = 0.55f), Offset(w * split, 0f), Offset(w * split, h), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
        drawPath(oven, hc.on, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(rest, amber, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(hc.on, 6.dp.toPx(), Offset(w * split, yOf(pullF)))
        drawCircle(amber, 6.dp.toPx(), Offset(w, yOf(goalF)).let { Offset(it.x - 6.dp.toPx(), it.y) })
        val style = TextStyle(color = hc.onMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        val a = measurer.measure(ovenWord, style); val b = measurer.measure(restWord, style)
        drawText(a, topLeft = Offset(w * split / 2f - a.size.width / 2f, h + 3.dp.toPx()))
        drawText(b, topLeft = Offset(w * split + w * (1f - split) / 2f - b.size.width / 2f, h + 3.dp.toPx()))
    }
}

/** "It rises about 6 degrees more while it rests": amber. Other hints are plain advice on a tinted block. */
@Composable
private fun HintStrip(hint: PlanHint, plan: CookPlan, u: TempUnit) {
    val context = LocalContext.current
    val ready = hint as? PlanHint.Ready
    if (ready != null && ready.riseC > 0.5) {
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(OmpTheme.extras.warnFill).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(stringResource(R.string.plan_rises, Format.delta(ready.riseC, u, 0)), style = MaterialTheme.typography.titleMedium, color = OmpTheme.extras.onWarnFill, modifier = Modifier.testTag("plan_hint"))
            if (ready.adjusted) Text(stringResource(R.string.plan_adjusted_suffix), style = MaterialTheme.typography.bodyMedium, color = OmpTheme.extras.onWarnFill)
        }
    } else {
        val text = HeroText.plan(context, hint, u, plan.neutralFood)
        if (text.isNotBlank()) Panel { Text(text, Modifier.testTag("plan_hint")) }
    }
}

val LocalUnit = compositionLocalOf { TempUnit.C }

@Composable
private fun PlanFields(plan: CookPlan, hint: PlanHint, unit: TempUnit, commits: PlanCommits, onPlan: (CookPlan) -> Unit) {
    // the same word as the hero: "finished after resting" only where the hero shows a carry-over, otherwise the plain target
    val carry = (hint as? PlanHint.Ready)?.let { it.riseC > 0.5 } == true
    CompositionLocalProvider(LocalUnit provides unit) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (plan.estimates) StepField(
                label = stringResource(R.string.plan_oven), suffix = "°" + unit.name, value = plan.ovenC, tag = "plan_oven", field = PlanField.OVEN,
                toDisplay = { Units.fromCelsius(it, unit) }, fromDisplay = { Units.toCelsius(it, unit) }, step = 5.0, start = 180.0, commits = commits,
            ) { onPlan(plan.copy(ovenC = it)) }
            StepField(
                label = stringResource(if (carry) R.string.plan_goal else R.string.plan_goal_target), suffix = "°" + unit.name, value = plan.goalC, tag = "plan_goal", field = PlanField.GOAL,
                toDisplay = { Units.fromCelsius(it, unit) }, fromDisplay = { Units.toCelsius(it, unit) }, step = 1.0, start = 55.0, commits = commits,
            ) { onPlan(plan.copy(goalC = it)) }
            if (plan.estimates) {
                if (plan.shape == Shape.FLAT) StepField(
                    label = stringResource(R.string.plan_thickness), suffix = "cm", value = plan.thicknessCm, tag = "plan_thickness", field = PlanField.THICKNESS,
                    toDisplay = { it }, fromDisplay = { it }, step = 0.5, start = 3.0, commits = commits,
                ) { onPlan(plan.copy(thicknessCm = it)) }
                else StepField(
                    label = stringResource(R.string.plan_weight), suffix = "kg", value = plan.weightKg, tag = "plan_weight", field = PlanField.WEIGHT,
                    toDisplay = { it }, fromDisplay = { it }, step = 0.1, start = 1.5, commits = commits,
                ) { onPlan(plan.copy(weightKg = it)) }

                SectionTitle(stringResource(R.string.plan_shape))
                ChoiceRow(
                    listOf(Shape.FLAT to R.string.shape_flat, Shape.OBLONG to R.string.shape_oblong, Shape.ROUND to R.string.shape_round),
                    selected = plan.shape, tag = { "shape_" + it.key }, onSelect = { onPlan(plan.copy(shape = it)) },
                )
                SectionTitle(stringResource(if (plan.neutralFood) R.string.plan_rest_food else R.string.plan_rest))
                ChoiceRow(
                    listOf(RestMethod.UNCOVERED to R.string.rest_uncovered, RestMethod.FOIL to R.string.rest_foil, RestMethod.WRAPPED to R.string.rest_wrapped),
                    selected = plan.rest, tag = { "rest_" + it.name.lowercase() }, onSelect = { onPlan(plan.copy(rest = it)) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(options: List<Pair<T, Int>>, selected: T?, tag: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, label) in options) {
            FilterChip(
                selected = selected == value, onClick = { onSelect(value) }, label = { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.heightIn(min = 48.dp).testTag(tag(value)), shape = MaterialTheme.shapes.medium,
            )
        }
    }
}

/**
 * A plan number with - and + and direct typing. [value] is the stored number; [toDisplay] and [fromDisplay] convert to and
 * from what the user types (degrees C or F). A typed number is applied when the keyboard says done, when the field loses
 * focus, or after [APPLY_DELAY_MS] without typing, and only inside the plausible range of [field] (so "65" never passes
 * through a "6" that would fire the pull alarm); anything else is shown as an error and not applied. The - and + buttons
 * apply at once. The text follows [value] only when they disagree after an outside change, so typing is never overwritten.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StepField(
    label: String, suffix: String, value: Double?, tag: String, field: PlanField,
    toDisplay: (Double) -> Double, fromDisplay: (Double) -> Double, step: Double, start: Double,
    commits: PlanCommits? = null,
    onValue: (Double?) -> Unit,
) {
    var text by remember { mutableStateOf(Format.localField(value?.let(toDisplay))) }
    var dirty by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }
    // read at commit time: a commit held by an effect or by the button must use the plan of now
    val latestOnValue by rememberUpdatedState(onValue)
    val latestFromDisplay by rememberUpdatedState(fromDisplay)
    /** False when the typed text is not a valid number (then the error is shown). */
    fun commit(): Boolean {
        if (!dirty) return true
        when (val r = FieldInput.resolve(text, field, latestFromDisplay)) {
            is FieldResult.Valid -> { dirty = false; showError = false; latestOnValue(r.value) }
            FieldResult.Clear -> { dirty = false; showError = false; latestOnValue(null) }
            FieldResult.Invalid -> { showError = true; return false }
        }
        return true
    }
    fun nudge(dir: Int) {
        val shown = NumberInput.parse(text) ?: value?.let(toDisplay) ?: start
        val next = fromDisplay((Math.round((shown + dir * step) * 10) / 10.0)).coerceIn(field.min, field.max)
        dirty = false; showError = false
        onValue(next)
    }
    LaunchedEffect(value, LocalUnit.current) {
        val parsed = NumberInput.parse(text)?.let(fromDisplay)
        if (parsed != value) { dirty = false; showError = false; text = Format.localField(value?.let(toDisplay)) }
    }
    LaunchedEffect(text, dirty) {
        if (dirty) { delay(APPLY_DELAY_MS); commit() }
    }
    // leaving the tab within the typing delay must not lose the number; commit() saves once and only a valid value
    val latestCommit by rememberUpdatedState<() -> Boolean>({ commit() })
    val focusRequester = remember { FocusRequester() }
    val intoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        commits?.add(tag, { latestCommit() }) { focusRequester.requestFocus(); scope.launch { intoView.bringIntoView() } }
        onDispose { latestCommit(); commits?.remove(tag) }
    }
    if (field == PlanField.GOAL) SideEffect { commits?.goalTyped = dirty && text.isNotBlank() }
    val less = stringResource(R.string.step_less, label)
    val more = stringResource(R.string.step_more, label)
    Column(Modifier.bringIntoViewRequester(intoView), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val measurer = rememberTextMeasurer()
        val labelStyle = MaterialTheme.typography.bodyLarge
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // the stepper (two buttons, the field and three gaps) keeps its width; the label gets the rest, or its own line when it would not fit
            val density = LocalDensity.current
            val labelWidth = with(density) { measurer.measure(label, labelStyle, softWrap = false).size.width.toDp() }
            val stacked = maxWidth - STEPPER_WIDTH - 8.dp < labelWidth
            val stepper = @Composable {
                StepButton("−", less, Modifier.testTag("$tag-")) { nudge(-1) }
                OutlinedTextField(
                    value = text,
                    onValueChange = { t -> text = t; dirty = true; showError = false },
                    singleLine = true, isError = showError,
                    suffix = { Text(suffix) },
                    textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.End),
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { commit() }),
                    modifier = Modifier.width(128.dp).focusRequester(focusRequester).testTag(tag).semantics { contentDescription = label }.onFocusChanged { f ->
                        if (hadFocus && !f.isFocused) commit()
                        hadFocus = f.isFocused
                    },
                )
                StepButton("+", more, Modifier.testTag("$tag+")) { nudge(1) }
            }
            if (stacked) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = labelStyle)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { stepper() }
            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, style = labelStyle, modifier = Modifier.weight(1f))
                stepper()
            }
        }
        if (showError) Text(
            stringResource(R.string.plan_value_range, Format.localField(toDisplay(field.min)), Format.localField(toDisplay(field.max))),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.End),
        )
    }
}

private const val APPLY_DELAY_MS = 1500L

/** Two 48 dp buttons, the 128 dp field and the gaps between them. */
private val STEPPER_WIDTH = 48.dp + 48.dp + 128.dp + 16.dp

/** The plan before (or without) a connected thermometer: the same tab with a back arrow. */
@Composable
fun PlanScreen(unit: TempUnit, onBack: () -> Unit) {
    // "Use this plan" goes back from here
    val container = LocalContext.current.container
    val state by container.controller.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { PlanTab(state, unit, onBack, onApplied = onBack) }
}
