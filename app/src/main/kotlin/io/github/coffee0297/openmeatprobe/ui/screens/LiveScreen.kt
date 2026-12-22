package io.github.coffee0297.openmeatprobe.ui.screens

import android.os.Build
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.BattKind
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.PlanHints
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.core.CookNote
import io.github.coffee0297.openmeatprobe.ui.AlertText
import io.github.coffee0297.openmeatprobe.ui.Export
import io.github.coffee0297.openmeatprobe.ui.FullScreenHint
import io.github.coffee0297.openmeatprobe.ui.chart.CookChartBlock
import io.github.coffee0297.openmeatprobe.ui.chart.liveChartData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(state: ControllerState, unit: TempUnit, onDiagnostics: () -> Unit, onSettings: () -> Unit, fullScreenHintSeen: Boolean = true) {
    val context = LocalContext.current
    val container = context.container
    val controller = container.controller
    val cook = state.cook
    val probe = cook.probe
    val base = cook.base
    var confirmNew by rememberSaveable { mutableStateOf(false) }
    var addingNote by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<CookNote?>(null) }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.live_title), modifier = Modifier.semantics { heading() }) },
            actions = {
                IconButton(onClick = onSettings, modifier = Modifier.size(48.dp).testTag("open_settings")) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.open_settings))
                }
                IconButton(onClick = onDiagnostics, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Info, contentDescription = stringResource(R.string.open_diagnostics))
                }
            },
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.alarm?.let { alarm ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().testTag("alarm_banner").semantics { liveRegion = LiveRegionMode.Assertive }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Warning, contentDescription = null)
                            Text(AlertText.text(context, alarm, unit), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("alarm_text"))
                        }
                        if (alarm.kind == AlertKind.PULL && cook.phase == Phase.COOKING) {
                            Button(onClick = controller::markPulled, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("alarm_meat_out")) {
                                Text(stringResource(R.string.meat_is_out))
                            }
                        }
                        OutlinedButton(onClick = controller::stopAlarm, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("alarm_stop")) {
                            Text(stringResource(if (alarm.loops) R.string.stop_alarm else R.string.ok))
                        }
                    }
                }
            }

            if (state.oldCookChoice) {
                Card(modifier = Modifier.fillMaxWidth().testTag("old_cook_choice")) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.old_cook_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                        Text(stringResource(R.string.old_cook_text))
                        Button(onClick = controller::continueCook, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("old_cook_continue")) {
                            Text(stringResource(R.string.old_cook_continue))
                        }
                        OutlinedButton(onClick = controller::newCook, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("old_cook_new")) {
                            Text(stringResource(R.string.old_cook_new))
                        }
                    }
                }
            }
            if (state.storageError) {
                Text(stringResource(R.string.storage_error), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("storage_error"))
            }
            AlarmAudibilityCard()

            if (FullScreenHint.showOnLive(Build.VERSION.SDK_INT, rememberFullScreenAllowed(), fullScreenHintSeen)) {
                FullScreenCard(onDismiss = container::dismissFullScreenHint)
            }

            Text(statusText(state), style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("connection_status"))

            HeroCard(state, unit)
            if (probe?.noSignal == true) Text(stringResource(R.string.signal_lost_banner), color = MaterialTheme.colorScheme.error)

            liveChartData(state)?.let { data ->
                CookChartBlock(data, unit, onNoteClick = { viewing = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { addingNote = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("add_note")) {
                        Text(stringResource(R.string.add_note))
                    }
                    OutlinedButton(
                        onClick = { controller.csvCook()?.let { Export.share(context, it) } },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_csv"),
                    ) { Text(stringResource(R.string.export_csv)) }
                }
                if (state.notes.isNotEmpty()) {
                    Text(stringResource(R.string.notes_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    NoteList(state.notes, onOpen = { viewing = it })
                }
            }

            if (cook.phase == Phase.COOKING) {
                Button(
                    onClick = controller::markPulled,
                    enabled = cook.samples.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("mark_pulled"),
                ) { Text(stringResource(R.string.meat_is_out)) }
            } else {
                Text(
                    stringResource(if (cook.phase == Phase.RESTING) R.string.phase_hint_resting else R.string.phase_hint_done),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = controller::undoPull, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("undo_pull")) {
                    Text(stringResource(R.string.undo_pull))
                }
            }

            if (base != null && base.probeCount != 1) {
                Text(
                    pluralStringResource(R.plurals.probe_variant_hint, base.probeCount, base.probeCount),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.clickable(onClick = onDiagnostics).heightIn(min = 48.dp).testTag("variant_hint"),
                )
            }
            PasteurCard(cook.samples, state.plan.category, unit)
            Probe2Card(state, unit, controller)

            DeviceCard(state, unit, controller) { on -> container.updatePlan(state.plan.copy(autoSend = on)) }

            PlanCard(state.plan, PlanHints.of(state.plan, cook.plan), unit, container::updatePlan)

            BaseControlsCard(state, controller)
            CustomAlertsCard(unit)

            // batteries
            base?.let { Text(stringResource(R.string.base_battery, batteryText(Frames.battLevel(BattKind.BASE, it.battRaw)))) }
            probe?.let { Text(stringResource(R.string.probe_battery, batteryText(Frames.battLevel(BattKind.PROBE, it.battRaw)))) }

            TextButton(
                onClick = { confirmNew = true },
                enabled = cook.samples.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("new_cook"),
            ) { Text(stringResource(R.string.new_cook)) }
            OutlinedButton(onClick = controller::disconnect, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("disconnect")) {
                Text(stringResource(R.string.disconnect))
            }
        }
    }
    if (addingNote) {
        AddNoteDialog(
            onSave = { text, photo -> controller.addNote(text, photo?.path); addingNote = false },
            onDismiss = { addingNote = false },
        )
    }
    viewing?.let { NoteViewDialog(it, onDismiss = { viewing = null }) }
    if (confirmNew) {
        AlertDialog(
            onDismissRequest = { confirmNew = false },
            title = { Text(stringResource(R.string.new_cook_confirm_title)) },
            text = { Text(stringResource(R.string.new_cook_confirm_text)) },
            confirmButton = {
                TextButton(onClick = { confirmNew = false; controller.newCook() }, modifier = Modifier.testTag("new_cook_confirm")) {
                    Text(stringResource(R.string.new_cook_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { confirmNew = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun statusText(s: ControllerState): String = when (s.link) {
    LinkState.DISCONNECTED -> stringResource(R.string.status_not_connected)
    LinkState.CONNECTING -> stringResource(R.string.status_connecting)
    LinkState.CONNECTED -> if (s.syncing) stringResource(R.string.status_syncing) else stringResource(R.string.status_connected)
    LinkState.RECONNECTING -> stringResource(R.string.status_reconnecting)
    LinkState.WAITING_FOR_BLUETOOTH -> stringResource(R.string.status_bluetooth_off)
    LinkState.SIMULATED -> stringResource(R.string.status_simulated)
}

@Composable
private fun batteryText(level: Int): String = stringResource(
    when (level) { 3 -> R.string.battery_full; 2 -> R.string.battery_half; 1 -> R.string.battery_low; else -> R.string.battery_empty },
)
