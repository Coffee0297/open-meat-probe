package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.delay
import io.github.coffee0297.openmeatprobe.core.FieldInput
import io.github.coffee0297.openmeatprobe.core.FieldResult
import io.github.coffee0297.openmeatprobe.core.PlanField
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.NumberInput
import io.github.coffee0297.openmeatprobe.core.PlanHint
import io.github.coffee0297.openmeatprobe.core.RestMethod
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.estimates
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.HeroText

/** The cook plan: edits go straight to [onPlan], which updates the running cook and the stored defaults. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanCard(plan: CookPlan, hint: PlanHint, unit: TempUnit, onPlan: (CookPlan) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Card(modifier.fillMaxWidth().testTag("plan_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.plan_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            PresetPicker(plan, unit, onPlan)
            // A food without an estimate (bread, cake, potatoes, reheating) shows only the target: these two blocks are skipped.
            if (plan.estimates) NumberField(
                label = stringResource(R.string.plan_oven, unit.name), value = plan.ovenC, unit = unit, tag = "plan_oven", field = PlanField.OVEN,
                toDisplay = { Units.fromCelsius(it, unit) }, fromDisplay = { Units.toCelsius(it, unit) },
            ) { onPlan(plan.copy(ovenC = it)) }
            NumberField(
                label = stringResource(R.string.plan_goal, unit.name), value = plan.goalC, unit = unit, tag = "plan_goal", field = PlanField.GOAL,
                toDisplay = { Units.fromCelsius(it, unit) }, fromDisplay = { Units.toCelsius(it, unit) },
            ) { onPlan(plan.copy(goalC = it)) }

            if (plan.estimates) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.plan_shape), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((shape, label) in listOf(Shape.FLAT to R.string.shape_flat, Shape.OBLONG to R.string.shape_oblong, Shape.ROUND to R.string.shape_round)) {
                    FilterChip(
                        selected = plan.shape == shape, onClick = { onPlan(plan.copy(shape = shape)) },
                        label = { Text(stringResource(label)) }, modifier = Modifier.testTag("shape_" + shape.key),
                    )
                }
            }
            if (plan.shape == Shape.FLAT) {
                NumberField(
                    label = stringResource(R.string.plan_thickness), value = plan.thicknessCm, unit = unit, tag = "plan_thickness", field = PlanField.THICKNESS,
                    toDisplay = { it }, fromDisplay = { it },
                ) { onPlan(plan.copy(thicknessCm = it)) }
            } else {
                NumberField(
                    label = stringResource(R.string.plan_weight), value = plan.weightKg, unit = unit, tag = "plan_weight", field = PlanField.WEIGHT,
                    toDisplay = { it }, fromDisplay = { it },
                ) { onPlan(plan.copy(weightKg = it)) }
            }

            Text(stringResource(R.string.plan_rest), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((rest, label) in listOf(RestMethod.UNCOVERED to R.string.rest_uncovered, RestMethod.FOIL to R.string.rest_foil, RestMethod.WRAPPED to R.string.rest_wrapped)) {
                    FilterChip(
                        selected = plan.rest == rest, onClick = { onPlan(plan.copy(rest = rest)) },
                        label = { Text(stringResource(label)) }, modifier = Modifier.testTag("rest_" + rest.name.lowercase()),
                    )
                }
            }
            }
            Text(HeroText.plan(context, hint, unit), modifier = Modifier.testTag("plan_hint"))
        }
    }
}

/**
 * A number field that takes a comma or a dot. [value] is the stored number; [toDisplay] and [fromDisplay] convert to and
 * from what the user types (degrees C/F). A typed number is applied when the keyboard says done, when the field loses focus,
 * or after [APPLY_DELAY_MS] without typing, and only inside the plausible range of [field] (so "65" never passes through a
 * "6" that would fire the pull alarm); anything else is shown as an error and not applied. The text follows [value] only when
 * they disagree after an outside change, so typing is never overwritten.
 */
@Composable
private fun NumberField(
    label: String, value: Double?, unit: TempUnit, tag: String, field: PlanField,
    toDisplay: (Double) -> Double, fromDisplay: (Double) -> Double,
    onValue: (Double?) -> Unit,
) {
    var text by remember { mutableStateOf(Format.field(value?.let(toDisplay))) }
    var dirty by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }
    fun commit() {
        if (!dirty) return
        when (val r = FieldInput.resolve(text, field, fromDisplay)) {
            is FieldResult.Valid -> { dirty = false; showError = false; onValue(r.value) }
            FieldResult.Clear -> { dirty = false; showError = false; onValue(null) }
            FieldResult.Invalid -> showError = true
        }
    }
    LaunchedEffect(value, unit) {
        val parsed = NumberInput.parse(text)?.let(fromDisplay)
        // the stored value changed (own commit, a preset, a unit switch): the text follows it and any pending edit is dropped
        if (parsed != value) { dirty = false; showError = false; text = Format.field(value?.let(toDisplay)) }
    }
    LaunchedEffect(text, dirty) {
        if (dirty) { delay(APPLY_DELAY_MS); commit() }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = t; dirty = true; showError = false },
        label = { Text(label) },
        singleLine = true,
        isError = showError,
        supportingText = if (showError) {
            { Text(stringResource(R.string.plan_value_range, Format.field(toDisplay(field.min)), Format.field(toDisplay(field.max)))) }
        } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { commit() }),
        modifier = Modifier.fillMaxWidth().testTag(tag).onFocusChanged { f ->
            if (hadFocus && !f.isFocused) commit()
            hadFocus = f.isFocused
        },
    )
}

private const val APPLY_DELAY_MS = 1500L
