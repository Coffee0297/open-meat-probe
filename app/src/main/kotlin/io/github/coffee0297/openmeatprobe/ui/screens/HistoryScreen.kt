package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.ui.PresetText
import io.github.coffee0297.openmeatprobe.ui.components.CutImage
import io.github.coffee0297.openmeatprobe.ui.components.MainButton
import io.github.coffee0297.openmeatprobe.ui.components.SubScreen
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

@Composable
fun HistoryScreen(unit: TempUnit, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val container = LocalContext.current.container
    val list by container.db.cooks().summaries().collectAsStateWithLifecycle(initialValue = null)
    SubScreen(stringResource(R.string.history_title), onBack) { padding ->
        val rows = list
        when {
            rows == null -> Box(Modifier.fillMaxSize().padding(padding))
            rows.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            ) {
                CutImage(null, 120.dp)
                Text(stringResource(R.string.history_empty_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.testTag("history_empty"))
                MainButton(stringResource(R.string.history_empty_action), onBack)
            }
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(rows, key = { it.cook.id }) { HistoryRow(it, unit) { onOpen(it.cook.id) } }
                item { Spacer(Modifier.height(16.dp)) }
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
    val cut = c.foodId?.let(Presets::cut)
    val danish = PresetText.isDanish()
    val description = stringResource(R.string.history_thumbnail)
    val name = cut?.let { PresetText.name(it, danish) } ?: c.title.ifBlank { stringResource(R.string.detail_title) }
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick).padding(12.dp).testTag("history_row"),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        CutImage(cut, 64.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(Format.dateTime(context, c.startMs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val line = listOfNotNull(
                stringResource(R.string.history_duration, Format.duration(context, s.lastT ?: 0.0)),
                (c.peakC ?: s.maxC)?.let { stringResource(R.string.history_peak, Format.degUnit(it, unit)) },
            ).joinToString("  ·  ")
            Text(line, style = MaterialTheme.typography.bodyMedium)
            if (!c.ended) Text(stringResource(R.string.history_in_progress), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        }
        MiniChart(samples, c.goalC, Modifier.size(width = 72.dp, height = 48.dp).semantics { contentDescription = description })
    }
}
