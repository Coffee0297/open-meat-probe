package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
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
import io.github.coffee0297.openmeatprobe.ui.components.CutImage
import io.github.coffee0297.openmeatprobe.ui.components.SectionTitle

/** A figure with decimals kept ("62.8°C"), so a limit never reads as the whole number just above a goal that is under it. */
private fun exact(celsius: Double, unit: TempUnit) = Format.localField(Units.fromCelsius(celsius, unit)) + "°" + unit.name

/**
 * The chosen cut on the Plan tab: its picture and name (tap to change, opens the picker with pictures), the doneness levels,
 * one note when a level is under the safe minimum, and the food-safety guidance choice. Choosing applies the cut to the plan
 * (finished temperature, shape, rest method, food-safety category); the goal field stays for any temperature.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetPicker(plan: CookPlan, unit: TempUnit, onPlan: (CookPlan) -> Unit) {
    val container = LocalContext.current.container
    val recents by container.settings.recentFoods.collectAsStateWithLifecycle(emptyList())
    val danish = PresetText.isDanish()
    var open by rememberSaveable { mutableStateOf(false) }
    val cut = plan.foodId?.let(Presets::cut)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // the big picture and the name: the whole block is the button that opens the picker
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClickLabel = stringResource(R.string.preset_change)) { open = true }.testTag("preset_open").padding(bottom = 4.dp),
        ) {
            CutImage(cut, Modifier.fillMaxWidth().height(200.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(cut?.let { PresetText.name(it, danish) } ?: stringResource(R.string.preset_choose), style = MaterialTheme.typography.titleLarge)
                    if (cut != null) Text(stringResource(PresetText.group(cut.group)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else Text(stringResource(R.string.preset_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(stringResource(R.string.preset_change), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            }
        }
        if (cut != null) {
            if (cut.levels.isEmpty()) {
                Text(stringResource(R.string.preset_no_target), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("preset_no_target"))
            } else if (cut.levels.size > 1) {
                SectionTitle(stringResource(R.string.preset_levels))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (l in cut.levels) {
                        val below = cut.safety.warns(l.goalC)
                        val name = stringResource(PresetText.doneness(l.doneness)) + " " + Format.deg(l.goalC, unit)
                        FilterChip(
                            selected = plan.goalC == l.goalC, onClick = { onPlan(Presets.apply(plan, cut, l).copy(autoSend = true)) },
                            label = { Text(name, style = MaterialTheme.typography.labelLarge) },
                            leadingIcon = if (below) ({ Icon(Icons.Default.Warning, contentDescription = stringResource(R.string.preset_below_minimum_chip), tint = MaterialTheme.colorScheme.error) }) else null,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("preset_level_" + l.id),
                        )
                    }
                }
                if (cut.levels.any { cut.safety.warns(it.goalC) }) {
                    Text(stringResource(R.string.preset_below_minimum_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // The warning follows the goal in the plan, so it also shows after the goal was typed by hand.
            FoodSafetyInfo(cut, plan.goalC, unit)
        }
        SectionTitle(stringResource(R.string.safety_category))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in PasteurCategory.entries) FilterChip(
                selected = plan.category == c, onClick = { onPlan(plan.copy(category = c)) },
                label = { Text(stringResource(PresetText.category(c)), style = MaterialTheme.typography.labelLarge) },
                shape = MaterialTheme.shapes.medium, modifier = Modifier.heightIn(min = 48.dp).testTag("category_" + c.name),
            )
        }
    }
    if (open) FoodPickerDialog(
        recents = recents, danish = danish, unit = unit,
        onPick = { c, l -> onPlan(Presets.apply(plan, c, l).copy(autoSend = true)); container.rememberFood(c.id); open = false },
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
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.errorContainer).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                stringResource(PresetText.warning(text), exact(goalC!!, unit), exact(s.minC, unit)),
                color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.testTag("preset_warning"),
            )
        }
    } else if (s.kind == SafetyKind.NOTE) {
        Text(
            stringResource(PresetText.warning(text), exact(s.minC, unit)), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("preset_note"),
        )
    }
}

@Composable
private fun FoodPickerDialog(
    recents: List<String>, danish: Boolean, unit: TempUnit,
    onPick: (FoodCut, Level?) -> Unit, onNone: () -> Unit, onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    // System Back in the doneness step returns to the grid; only from the grid does it close the picker
    Dialog(onDismissRequest = { if (chosen != null) chosen = null else onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("food_dialog"), color = MaterialTheme.colorScheme.background) {
            val c = chosen?.let(Presets::cut)
            if (c != null) LevelStep(c, danish, unit, onBack = { chosen = null }, onPick = onPick)
            else CutGrid(
                query = query, onQuery = { query = it }, recents = recents, danish = danish, unit = unit, onDismiss = onDismiss, onNone = onNone,
                onCut = { cut -> if (cut.levels.size > 1) chosen = cut.id else onPick(cut, cut.levels.firstOrNull()) },
            )
        }
    }
}

@Composable
private fun CutGrid(
    query: String, onQuery: (String) -> Unit, recents: List<String>, danish: Boolean, unit: TempUnit,
    onDismiss: () -> Unit, onNone: () -> Unit, onCut: (FoodCut) -> Unit,
) {
    val matches = remember(query) { Presets.search(query) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("food_close")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.close))
            }
            OutlinedTextField(
                value = query, onValueChange = onQuery, singleLine = true, shape = MaterialTheme.shapes.medium,
                placeholder = { Text(stringResource(R.string.preset_search)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().testTag("food_search"),
            )
        }
        LazyVerticalGrid(
            GridCells.Adaptive(148.dp), Modifier.fillMaxSize().testTag("food_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.preset_none), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onNone).heightIn(min = 56.dp)
                        .padding(vertical = 14.dp, horizontal = 4.dp).testTag("food_none"),
                )
            }
            val recentCuts = if (query.isBlank()) recents.mapNotNull(Presets::cut) else emptyList()
            if (recentCuts.isNotEmpty()) {
                item(key = "h_recent", span = { GridItemSpan(maxLineSpan) }) { GroupHeading(stringResource(R.string.preset_recent)) }
                items(recentCuts, key = { "r_" + it.id }) { c -> CutCard(c, danish, unit, "food_recent_" + c.id) { onCut(c) } }
            }
            if (matches.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.preset_no_results), Modifier.padding(vertical = 16.dp).testTag("food_no_results"))
            }
            for (g in FoodGroup.entries) {
                val inGroup = matches.filter { it.group == g }
                if (inGroup.isEmpty()) continue
                item(key = "h_" + g.key, span = { GridItemSpan(maxLineSpan) }) { GroupHeading(stringResource(PresetText.group(g))) }
                items(inGroup, key = { it.id }) { c -> CutCard(c, danish, unit, "food_row_" + c.id) { onCut(c) } }
            }
        }
    }
}

@Composable
private fun LevelStep(cut: FoodCut, danish: Boolean, unit: TempUnit, onBack: () -> Unit, onPick: (FoodCut, Level?) -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("food_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Text(PresetText.name(cut, danish), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        }
        CutImage(cut, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(190.dp))
        SectionTitle(stringResource(R.string.preset_levels), Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (l in cut.levels) {
                val below = cut.safety.warns(l.goalC)
                val label = stringResource(PresetText.doneness(l.doneness))
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { onPick(cut, l) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp).testTag("food_level_" + l.id),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleMedium)
                        if (below) Text(stringResource(R.string.preset_below_minimum_chip), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (below) Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(Format.degUnit(l.goalC, unit), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun GroupHeading(text: String) {
    SectionTitle(text, Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp))
}

/** A grid card: the picture of the cut, its name (the other language beneath) and its temperature or range. */
@Composable
private fun CutCard(c: FoodCut, danish: Boolean, unit: TempUnit, tag: String, onClick: () -> Unit) {
    val temps = when (c.levels.size) {
        0 -> stringResource(R.string.preset_type_yourself)
        1 -> Format.deg(c.levels[0].goalC, unit)
        else -> Format.deg(c.levels.first().goalC, unit) + "–" + Format.deg(c.levels.last().goalC, unit)
    }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick).testTag(tag).padding(bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        CutImage(c, Modifier.fillMaxWidth().height(112.dp))
        Text(PresetText.name(c, danish), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        Text(temps, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
    }
}
