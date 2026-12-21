package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.Sample
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.data.CookSummary
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.chart.MiniChart

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(unit: TempUnit, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val container = LocalContext.current.container
    val list by container.db.cooks().summaries().collectAsStateWithLifecycle(initialValue = null)
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.history_title), modifier = Modifier.semantics { heading() }) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
        )
    }) { padding ->
        val rows = list
        when {
            rows == null -> Box(Modifier.fillMaxSize().padding(padding))
            rows.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("history_empty"))
            }
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rows, key = { it.cook.id }) { HistoryRow(it, unit) { onOpen(it.cook.id) } }
            }
        }
    }
}

@Composable
private fun HistoryRow(s: CookSummary, unit: TempUnit, onClick: () -> Unit) {
    val context = LocalContext.current
    val container = context.container
    val samples by produceState<List<Sample>>(emptyList(), s.cook.id, s.readings) {
        value = container.db.cooks().readings(s.cook.id).map { Sample(it.t, it.c) }
    }
    val c = s.cook
    val description = stringResource(R.string.history_thumbnail)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("history_row")) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(Format.dateTime(context, c.startMs), style = MaterialTheme.typography.titleMedium)
                if (c.title.isNotBlank()) Text(c.title, style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.history_duration, Format.duration(context, s.lastT ?: 0.0)), style = MaterialTheme.typography.bodyMedium)
                val line = listOfNotNull(
                    c.goalC?.let { stringResource(R.string.history_goal, Format.degUnit(it, unit)) },
                    (c.peakC ?: s.maxC)?.let { stringResource(R.string.history_peak, Format.degUnit(it, unit)) },
                ).joinToString(", ")
                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium)
                if (!c.ended) Text(stringResource(R.string.history_in_progress), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            MiniChart(samples, c.goalC, Modifier.size(width = 96.dp, height = 56.dp).semantics { contentDescription = description })
        }
    }
}
