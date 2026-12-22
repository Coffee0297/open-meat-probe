package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.layout.*
import io.github.coffee0297.openmeatprobe.ui.components.MainButton
import io.github.coffee0297.openmeatprobe.ui.components.Panel
import io.github.coffee0297.openmeatprobe.ui.components.SectionTitle
import io.github.coffee0297.openmeatprobe.ui.components.SubScreen
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.coffee0297.openmeatprobe.BuildConfig
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.ui.FrameText
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.cook.LogDirection
import io.github.coffee0297.openmeatprobe.ui.DiagnosticsReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val log by context.container.controller.log.collectAsStateWithLifecycle()
    val state by context.container.controller.state.collectAsStateWithLifecycle()
    val newestFirst = remember(log) { log.asReversed() }
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    SubScreen(stringResource(R.string.diagnostics_title), onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MainButton(
                stringResource(R.string.share_diagnostics),
                {
                    val text = DiagnosticsReport.build(
                        log, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong(),
                        android.os.Build.VERSION.RELEASE, android.os.Build.VERSION.SDK_INT,
                    )
                    DiagnosticsReport.share(context, text)
                },
                Modifier.testTag("share_diagnostics"),
            )
            Text(stringResource(R.string.diagnostics_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val base = state.cook.base
            if (base != null) {
                Panel {
                    SectionTitle(stringResource(R.string.diagnostics_group_thermometer))
                    Text(stringResource(R.string.probe_count_line, base.probeCount), modifier = Modifier.testTag("probe_count"))
                    if (base.probeCount != 1) Text(pluralStringResource(R.plurals.probe_variant_hint, base.probeCount, base.probeCount), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("variant_hint_diag"))
                }
            }
            SectionTitle(stringResource(R.string.diagnostics_group_packets))
            if (newestFirst.isEmpty()) Text(stringResource(R.string.diagnostics_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.fillMaxSize().testTag("frame_list")) {
                items(newestFirst, key = { it.id }) { e ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("frame_row")) {
                        val dir = stringResource(
                            when (e.direction) {
                                LogDirection.IN -> R.string.direction_in
                                LogDirection.OUT -> R.string.direction_out
                                LogDirection.NOTE -> R.string.direction_note
                            },
                        )
                        Text("${timeFormat.format(Date(e.atMs))}  $dir", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        if (e.hex.isNotEmpty()) Text(e.hex, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                        Text(FrameText.describe(context, e), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
