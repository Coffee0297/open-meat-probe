package io.github.coffee0297.openmeatprobe.ui.screens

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
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.detail_title), modifier = Modifier.semantics { heading() }) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
        )
    }) { padding ->
        val l = loaded
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (l == null) return@Column
            val c = l.cook
            Text(Format.dateTime(context, c.startMs), style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("detail_date"))
            if (c.title.isNotBlank()) Text(c.title, style = MaterialTheme.typography.titleMedium)
            if (c.ovenC != null || c.goalC != null) {
                val na = "-"
                Text(stringResource(R.string.detail_plan, c.ovenC?.let { Format.degUnit(it, unit) } ?: na, c.goalC?.let { Format.degUnit(it, unit) } ?: na))
            }
            if (c.pullT != null && c.pullC != null) {
                Text(stringResource(R.string.detail_pull, Format.degUnit(c.pullC, unit), Format.duration(context, c.pullT)))
            }
            if (c.peakC != null && c.riseC != null) {
                Text(stringResource(R.string.detail_result, Format.degUnit(c.peakC, unit), Format.delta(c.riseC, unit), Format.delta(c.pullRise ?: 0.0, unit)), modifier = Modifier.testTag("detail_result"))
            }
            if (l.samples.isNotEmpty()) {
                CookChartBlock(ChartData(l.samples, c.goalC, null, c.pullT, notes = l.notes, samples2 = l.samples2), unit, onNoteClick = { viewing = it })
            }
            PasteurCard(l.samples, PasteurCategory.entries.firstOrNull { it.name == c.category } ?: PasteurCategory.OFF, unit)
            Text(stringResource(R.string.notes_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            if (l.notes.isEmpty()) Text(stringResource(R.string.detail_no_notes), style = MaterialTheme.typography.bodyMedium)
            else NoteList(l.notes, onOpen = { viewing = it })

            OutlinedButton(
                onClick = { Export.share(context, CsvCook(c.startMs, l.samples, c.pullT, l.notes)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("detail_export"),
            ) { Text(stringResource(R.string.export_csv)) }
            Button(onClick = { onCookAgain(c) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("cook_again")) {
                Text(stringResource(R.string.cook_again))
            }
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
        }
    }
    viewing?.let { NoteViewDialog(it, onDismiss = { viewing = null }) }
}
