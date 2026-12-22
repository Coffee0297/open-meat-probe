package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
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
                label = stringResource(R.string.plan_oven, unit.name), value = plan.ovenC, unit = unit, tag = "plan_oven",
                toDisplay = { Units.fromCelsius(it, unit) }, fromDisplay = { Units.toCelsius(it, unit) },
            ) { onPlan(plan.copy(ovenC = it)) }
            NumberField(
                label = stringResource(R.string.plan_goal, unit.name), value = plan.goalC, unit = unit, tag = "plan_goal",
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
                    label = stringResource(R.string.plan_thickness), value = plan.thicknessCm, unit = unit, tag = "plan_thickness",
                    toDisplay = { it }, fromDisplay = { it },
                ) { onPlan(plan.copy(thicknessCm = it)) }
            } else {
                NumberField(
                    label = stringResource(R.string.plan_weight), value = plan.weightKg, unit = unit, tag = "plan_weight",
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
 * A number field that takes a comma or a dot. [value] is the stored number; [toDisplay] and
 * [fromDisplay] convert to and from what the user types (°C/°F). The text follows [value] only when
 * they disagree, so typing is never overwritten.
 */
@Composable
private fun NumberField(
    label: String, value: Double?, unit: TempUnit, tag: String,
    toDisplay: (Double) -> Double, fromDisplay: (Double) -> Double,
    onValue: (Double?) -> Unit,
) {
    var text by remember { mutableStateOf(Format.field(value?.let(toDisplay))) }
    LaunchedEffect(value, unit) {
        val parsed = NumberInput.parse(text)?.let(fromDisplay)
        if (parsed != value) text = Format.field(value?.let(toDisplay))
    }
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = t; onValue(NumberInput.parse(t)?.let(fromDisplay)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}
