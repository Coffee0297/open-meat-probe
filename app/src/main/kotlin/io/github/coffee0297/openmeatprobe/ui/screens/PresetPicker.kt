package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import io.github.coffee0297.openmeatprobe.ui.CutArt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.FoodCut
import io.github.coffee0297.openmeatprobe.core.FoodGroup
import io.github.coffee0297.openmeatprobe.core.Level
import io.github.coffee0297.openmeatprobe.core.PasteurCategory
import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.core.SafetyKind
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.PresetText

/** A figure with decimals kept ("62.8°C"), so a limit never reads as the whole number just above a goal that is under it. */
private fun exact(celsius: Double, unit: TempUnit) = Format.field(Units.fromCelsius(celsius, unit)) + "°" + unit.name

@Composable
private fun isDanish(): Boolean = LocalConfiguration.current.locales[0].language == "da"

/**
 * Food picker: a button that opens a full-screen list with search, group headings and recently used on top (cut, then
 * doneness). Choosing applies the cut to the plan (finished temperature, shape, rest method, food-safety category).
 * The goal field of the plan card stays available for any temperature; a goal below the safe limit of the chosen
 * food is marked, never blocked.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetPicker(plan: CookPlan, unit: TempUnit, onPlan: (CookPlan) -> Unit) {
    val container = LocalContext.current.container
    val recents by container.settings.recentFoods.collectAsStateWithLifecycle(emptyList())
    val danish = isDanish()
    var open by rememberSaveable { mutableStateOf(false) }
    val cut = plan.foodId?.let(Presets::cut)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.preset_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.preset_hint), style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("preset_open")) {
            Text(cut?.let { PresetText.name(it, danish) } ?: stringResource(R.string.preset_choose))
        }
        if (cut != null) {
            if (cut.levels.isEmpty()) {
                Text(stringResource(R.string.preset_no_target), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("preset_no_target"))
            } else if (cut.levels.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (l in cut.levels) {
                        val name = stringResource(PresetText.doneness(l.doneness)) + " " + Format.deg(l.goalC, unit)
                        FilterChip(
                            selected = plan.goalC == l.goalC, onClick = { onPlan(Presets.apply(plan, cut, l)) },
                            label = { Text(if (cut.safety.warns(l.goalC)) stringResource(R.string.preset_below_minimum_chip, name) else name) },
                            modifier = Modifier.testTag("preset_level_" + l.id),
                        )
                    }
                }
            }
            // The warning follows the goal in the plan, so it also shows after the goal was typed by hand.
            FoodSafetyInfo(cut, plan.goalC, unit)
        }
        Text(stringResource(R.string.safety_category), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in PasteurCategory.entries) FilterChip(
                selected = plan.category == c, onClick = { onPlan(plan.copy(category = c)) },
                label = { Text(stringResource(PresetText.category(c))) }, modifier = Modifier.testTag("category_" + c.name),
            )
        }
    }
    if (open) FoodPickerDialog(
        recents = recents, danish = danish, unit = unit,
        onPick = { c, l -> onPlan(Presets.apply(plan, c, l)); container.rememberFood(c.id); open = false },
        onNone = { onPlan(plan.copy(foodId = null)); open = false },
        onDismiss = { open = false },
    )
}

/** The warning (red) when [goalC] is below the limit of [cut], else the neutral USDA note for whole cuts of beef, veal, lamb and game. */
@Composable
private fun FoodSafetyInfo(cut: FoodCut, goalC: Double?, unit: TempUnit) {
    val s = cut.safety
    val text = s.text ?: return
    if (s.warns(goalC)) {
        Text(
            stringResource(PresetText.warning(text), exact(goalC!!, unit), exact(s.minC, unit)),
            color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("preset_warning"),
        )
    } else if (s.kind == SafetyKind.NOTE) {
        Text(stringResource(PresetText.warning(text), exact(s.minC, unit)), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("preset_note"))
    }
}

@Composable
private fun FoodPickerDialog(
    recents: List<String>, danish: Boolean, unit: TempUnit,
    onPick: (FoodCut, Level?) -> Unit, onNone: () -> Unit, onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("food_dialog")) {
            var query by rememberSaveable { mutableStateOf("") }
            var chosen by rememberSaveable { mutableStateOf<String?>(null) }
            val c = chosen?.let(Presets::cut)
            if (c != null) LevelStep(c, danish, unit, onBack = { chosen = null }, onPick = onPick)
            else CutList(
                query = query, onQuery = { query = it }, recents = recents, danish = danish, unit = unit, onDismiss = onDismiss, onNone = onNone,
                onCut = { cut -> if (cut.levels.size > 1) chosen = cut.id else onPick(cut, cut.levels.firstOrNull()) },
            )
        }
    }
}

@Composable
private fun CutList(
    query: String, onQuery: (String) -> Unit, recents: List<String>, danish: Boolean, unit: TempUnit,
    onDismiss: () -> Unit, onNone: () -> Unit, onCut: (FoodCut) -> Unit,
) {
    val matches = remember(query) { Presets.search(query) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("food_close")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.close))
            }
            OutlinedTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                placeholder = { Text(stringResource(R.string.preset_search)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().testTag("food_search"),
            )
        }
        LazyColumn(Modifier.fillMaxSize().testTag("food_list")) {
            item(key = "none") {
                FoodRow(stringResource(R.string.preset_none), null, "", Modifier.testTag("food_none"), onNone)
            }
            val recentCuts = if (query.isBlank()) recents.mapNotNull(Presets::cut) else emptyList()
            if (recentCuts.isNotEmpty()) {
                item(key = "h_recent") { GroupHeading(stringResource(R.string.preset_recent)) }
                items(recentCuts, key = { "r_" + it.id }) { c -> CutRow(c, danish, unit, "food_recent_" + c.id) { onCut(c) } }
            }
            if (matches.isEmpty()) item(key = "empty") {
                Text(stringResource(R.string.preset_no_results), Modifier.padding(16.dp).testTag("food_no_results"))
            }
            for (g in FoodGroup.entries) {
                val inGroup = matches.filter { it.group == g }
                if (inGroup.isEmpty()) continue
                item(key = "h_" + g.key) { GroupHeading(stringResource(PresetText.group(g))) }
                items(inGroup, key = { it.id }) { c -> CutRow(c, danish, unit, "food_row_" + c.id) { onCut(c) } }
            }
        }
    }
}

@Composable
private fun LevelStep(cut: FoodCut, danish: Boolean, unit: TempUnit, onBack: () -> Unit, onPick: (FoodCut, Level?) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("food_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Text(PresetText.name(cut, danish), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        }
        GroupHeading(stringResource(R.string.preset_levels))
        for (l in cut.levels) {
            val below = cut.safety.warns(l.goalC)
            val label = stringResource(PresetText.doneness(l.doneness)) + " " + Format.degUnit(l.goalC, unit)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onPick(cut, l) }.padding(horizontal = 16.dp).testTag("food_level_" + l.id),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (below) stringResource(R.string.preset_below_minimum_chip, label) else label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (below) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun GroupHeading(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
    )
}

@Composable
private fun CutRow(c: FoodCut, danish: Boolean, unit: TempUnit, tag: String, onClick: () -> Unit) {
    val other = PresetText.name(c, !danish)
    val temps = when (c.levels.size) {
        0 -> ""
        1 -> Format.deg(c.levels[0].goalC, unit)
        else -> Format.deg(c.levels.first().goalC, unit) + "–" + Format.deg(c.levels.last().goalC, unit)
    }
    FoodRow(PresetText.name(c, danish), c, temps, Modifier.testTag(tag), onClick, secondary = other.takeIf { !it.equals(PresetText.name(c, danish), true) })
}

/** One row of at least 48 dp: room for a picture (the cut's drawing, a letter when there is none), the name, the temperatures. */
@Composable
private fun FoodRow(name: String, c: FoodCut?, temps: String, modifier: Modifier, onClick: () -> Unit, secondary: String? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val art = c?.let { CutArt.res(it.illustration) }
        if (art != null) {
            // decorative: the name next to it already says what it is
            Image(painterResource(art), contentDescription = null, modifier = Modifier.size(40.dp).clip(CircleShape))
        } else Box(
            Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape).clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) { Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (secondary != null) Text(secondary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (temps.isNotEmpty()) Text(temps, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
