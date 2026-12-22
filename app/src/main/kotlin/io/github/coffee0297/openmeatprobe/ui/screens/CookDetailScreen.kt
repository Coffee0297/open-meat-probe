package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.style.TextAlign
import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.ui.PresetText
import io.github.coffee0297.openmeatprobe.ui.components.CutImage
import io.github.coffee0297.openmeatprobe.ui.components.MainButton
import io.github.coffee0297.openmeatprobe.ui.components.Panel
import io.github.coffee0297.openmeatprobe.ui.components.SectionTitle
import io.github.coffee0297.openmeatprobe.ui.components.SideButton
import io.github.coffee0297.openmeatprobe.ui.components.SubScreen
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.CookNote
import io.github.coffee0297.openmeatprobe.core.PasteurCategory
import io.github.coffee0297.openmeatprobe.core.CsvCook
import io.github.coffee0297.openmeatprobe.core.Sample
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.ui.Export
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.chart.ChartData
import io.github.coffee0297.openmeatprobe.ui.chart.CookChartBlock
import kotlinx.coroutines.launch

private class Loaded(val cook: CookEntity, val samples: List<Sample>, val notes: List<CookNote>, val samples2: List<Sample> = emptyList())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookDetailScreen(id: Long, unit: TempUnit, onBack: () -> Unit, onCookAgain: (CookEntity) -> Unit) {
    val context = LocalContext.current
    val container = context.container
    val scope = rememberCoroutineScope()
    val controllerState by container.controller.state.collectAsStateWithLifecycle()
    val loaded by produceState<Loaded?>(null, id) {
        val dao = container.db.cooks()
        val c = dao.cook(id)
        value = c?.let { Loaded(it, dao.readings(id).map { r -> Sample(r.t, r.c) }, dao.notes(id).map { n -> CookNote(n.t, n.text, n.photoPath, n.id) }, dao.readings2(id).map { r -> Sample(r.t, r.c) }) }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<CookNote?>(null) }
    val danish = PresetText.isDanish()
    SubScreen(stringResource(R.string.detail_title), onBack) { padding ->
        val l = loaded
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 8.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (l == null) return@Column
            val c = l.cook
            val cut = c.foodId?.let(Presets::cut)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                CutImage(cut, 72.dp)
                Column {
                    Text(cut?.let { PresetText.name(it, danish) } ?: c.title.ifBlank { stringResource(R.string.detail_title) }, style = MaterialTheme.typography.titleLarge)
                    Text(Format.dateTime(context, c.startMs), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("detail_date"))
                }
            }
            if (l.samples.isNotEmpty()) {
                CookChartBlock(ChartData(l.samples, c.goalC, null, c.pullT, notes = l.notes, samples2 = l.samples2, startMs = c.startMs), unit, onNoteClick = { viewing = it })
            }
            val facts = buildList {
                c.ovenC?.let { add(stringResource(R.string.detail_fact_oven) to Format.degUnit(it, unit)) }
                c.goalC?.let { add(stringResource(R.string.detail_fact_goal) to Format.degUnit(it, unit)) }
                if (c.pullT != null && c.pullC != null) add(stringResource(R.string.detail_fact_pulled) to stringResource(R.string.detail_pulled_value, Format.degUnit(c.pullC, unit), Format.duration(context, c.pullT)))
                c.peakC?.let { add(stringResource(R.string.detail_fact_peak) to Format.degUnit(it, unit)) }
                if (c.riseC != null) add(stringResource(R.string.detail_fact_rise) to stringResource(R.string.detail_rise_value, Format.delta(c.riseC, unit), Format.delta(c.pullRise ?: 0.0, unit)))
            }
            if (facts.isNotEmpty()) Panel(Modifier.testTag("detail_facts")) {
                for ((k, v) in facts) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(k, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
                    Text(v, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End, modifier = Modifier.weight(0.55f).then(if (k == stringResource(R.string.detail_fact_rise)) Modifier.testTag("detail_result") else Modifier))
                }
            }
            PasteurCard(l.samples, PasteurCategory.entries.firstOrNull { it.name == c.category } ?: PasteurCategory.OFF, unit)
            SectionTitle(stringResource(R.string.notes_title))
            if (l.notes.isEmpty()) Text(stringResource(R.string.detail_no_notes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else NoteList(l.notes, onOpen = { viewing = it }, startMs = c.startMs)

            MainButton(stringResource(R.string.cook_again), { onCookAgain(c) }, Modifier.testTag("cook_again"))
            SideButton(
                stringResource(R.string.export_csv),
                { Export.share(context, CsvCook(c.startMs, l.samples, c.pullT, l.notes)) },
                Modifier.fillMaxWidth().testTag("detail_export"),
            )
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("delete_cook")) {
                Text(stringResource(R.string.delete_cook), color = MaterialTheme.colorScheme.error)
            }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text(stringResource(R.string.delete_cook_title)) },
                    text = {
                        // the cook still being recorded: deleting it ends it and starts a new empty cook
                        val running = controllerState.cookId == c.id
                        Text(stringResource(R.string.delete_cook_text) + if (running) "\n\n" + stringResource(R.string.delete_cook_running) else "")
                    },
                    confirmButton = {
                        TextButton(onClick = { confirmDelete = false; scope.launch { container.deleteCook(c.id); onBack() } }, modifier = Modifier.testTag("delete_confirm")) {
                            Text(stringResource(R.string.delete_cook_confirm), color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    viewing?.let { NoteViewDialog(it, onDismiss = { viewing = null }) }
}
