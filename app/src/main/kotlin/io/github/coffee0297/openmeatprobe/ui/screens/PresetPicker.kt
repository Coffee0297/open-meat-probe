package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.Cut
import io.github.coffee0297.openmeatprobe.core.Doneness
import io.github.coffee0297.openmeatprobe.core.Meat
import io.github.coffee0297.openmeatprobe.core.Preset
import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.PresetText

/**
 * Meat, then cut, then doneness. Choosing a doneness applies the preset to the plan (finished temperature, shape,
 * rest method, food-safety category). Levels below the USDA safe minimum stay selectable and are marked.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetPicker(plan: CookPlan, unit: TempUnit, onPlan: (CookPlan) -> Unit) {
    var meat by rememberSaveable { mutableStateOf<Meat?>(null) }
    var cut by rememberSaveable { mutableStateOf<Cut?>(null) }
    var applied by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.preset_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.preset_hint), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in Presets.meats) FilterChip(
                selected = meat == m, onClick = { meat = m; cut = null },
                label = { Text(stringResource(PresetText.meat(m))) }, modifier = Modifier.testTag("preset_meat_" + m.name),
            )
        }
        val mm = meat
        if (mm != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in Presets.cuts(mm)) FilterChip(
                selected = cut == c, onClick = { cut = c },
                label = { Text(stringResource(PresetText.cut(c))) }, modifier = Modifier.testTag("preset_cut_" + c.name),
            )
        }
        val cc = cut
        if (mm != null && cc != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (p in Presets.levels(mm, cc)) {
                val name = stringResource(PresetText.doneness(p.doneness)) + " " + Format.deg(p.goalC, unit)
                FilterChip(
                    selected = applied == p.id, onClick = { applied = p.id; onPlan(Presets.apply(plan, p)) },
                    label = { Text(if (p.belowSafeMinimum) stringResource(R.string.preset_below_minimum_chip, name) else name) },
                    modifier = Modifier.testTag("preset_done_" + p.doneness.name),
                )
            }
        }
        // The warning follows the goal in the plan, so it also shows after the goal was edited by hand.
        val selected: Preset? = applied?.let { id -> Presets.all.firstOrNull { it.id == id } }
        if (selected != null && plan.goalC == selected.goalC && selected.belowSafeMinimum) {
            Text(
                stringResource(R.string.preset_below_minimum, Format.degUnit(selected.goalC, unit), Format.degUnit(selected.safeMinC, unit)),
                color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("preset_warning"),
            )
        }
        Text(stringResource(R.string.safety_category), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in io.github.coffee0297.openmeatprobe.core.PasteurCategory.entries) FilterChip(
                selected = plan.category == c, onClick = { onPlan(plan.copy(category = c)) },
                label = { Text(stringResource(PresetText.category(c))) }, modifier = Modifier.testTag("category_" + c.name),
            )
        }
    }
}
