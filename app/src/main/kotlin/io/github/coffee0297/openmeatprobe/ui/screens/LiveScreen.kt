package io.github.coffee0297.openmeatprobe.ui.screens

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
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.BattKind
import io.github.coffee0297.openmeatprobe.core.EtaState
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.SetpointState
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.ui.AlertText
import io.github.coffee0297.openmeatprobe.ui.Format

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(state: ControllerState, onDiagnostics: () -> Unit) {
    val context = LocalContext.current
    val controller = context.container.controller
    val cook = state.cook
    val probe = cook.probe
    val base = cook.base
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.live_title)) },
            actions = {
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
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().testTag("alarm_banner")) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Warning, contentDescription = null)
                            Text(AlertText.text(context, alarm), style = MaterialTheme.typography.titleMedium)
                        }
                        Button(onClick = controller::stopAlarm, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                            Text(stringResource(R.string.stop_alarm))
                        }
                    }
                }
            }

            Text(statusText(state), style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("connection_status"))

            Text(stringResource(R.string.core_temperature), style = MaterialTheme.typography.labelLarge)
            val tempText = if (probe == null || probe.noSignal) stringResource(R.string.core_temp_none)
            else stringResource(R.string.core_temp_value, probe.tempC)
            Text(
                tempText,
                fontSize = if (probe == null || probe.noSignal) 28.sp else 96.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("core_temp"),
            )
            if (probe?.noSignal == true) {
                Text(stringResource(R.string.signal_lost_banner), color = MaterialTheme.colorScheme.error)
            }

            // time left, pull temp, phase
            Text(phaseText(state), style = MaterialTheme.typography.titleMedium)
            timeLeftText(state)?.let { Text(it, modifier = Modifier.testTag("time_left")) }
            state.plan.takeIf { it.goalC != null }?.let { _ ->
                val pull = cook.plan.pullC
                if (pull != null) {
                    val p = Units.jsRound(pull).toInt()
                    val rise = Units.jsRound(cook.plan.riseC).toInt()
                    Text(if (cook.plan.riseC > 0.5) stringResource(R.string.pull_at_rise, p, rise) else stringResource(R.string.pull_at, p))
                }
            }
            cook.result?.let {
                Text(stringResource(R.string.rest_result, Units.jsRound(it.peakC).toInt(), it.riseC))
            }

            // setpoint
            Text(stringResource(R.string.setpoint_label), style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val target = probe?.targetC
                val dec = stringResource(R.string.setpoint_decrease)
                val inc = stringResource(R.string.setpoint_increase)
                OutlinedButton(
                    onClick = { target?.let { controller.sendSetpoint(it - 1) } },
                    enabled = target != null,
                    modifier = Modifier.size(56.dp).semantics { contentDescription = dec },
                ) { Text("−", modifier = Modifier.testTag("setpoint_down"), fontSize = 22.sp) }
                Text(
                    if (target == null) stringResource(R.string.setpoint_none) else stringResource(R.string.setpoint_value, target),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.testTag("setpoint"),
                )
                OutlinedButton(
                    onClick = { target?.let { controller.sendSetpoint(it + 1) } },
                    enabled = target != null,
                    modifier = Modifier.size(56.dp).semantics { contentDescription = inc },
                ) { Text("+", modifier = Modifier.testTag("setpoint_up"), fontSize = 22.sp) }
            }
            when (cook.pendingSetpoint?.state) {
                SetpointState.SENT -> Text(stringResource(R.string.setpoint_sent))
                SetpointState.CONFIRMED -> Text(stringResource(R.string.setpoint_confirmed))
                SetpointState.SILENT -> Text(stringResource(R.string.setpoint_silent), color = MaterialTheme.colorScheme.error)
                null -> {}
            }

            // batteries
            base?.let { Text(stringResource(R.string.base_battery, batteryText(Frames.battLevel(BattKind.BASE, it.battRaw)))) }
            probe?.let { Text(stringResource(R.string.probe_battery, batteryText(Frames.battLevel(BattKind.PROBE, it.battRaw)))) }

            // actions
            if (cook.phase == Phase.COOKING) {
                Button(
                    onClick = controller::markPulled,
                    enabled = cook.samples.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("mark_pulled"),
                ) { Text(stringResource(R.string.meat_is_out)) }
            } else {
                OutlinedButton(onClick = controller::undoPull, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.undo_pull))
                }
            }
            TextButton(onClick = controller::newCook, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.new_cook)) }
            OutlinedButton(onClick = controller::disconnect, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("disconnect")) {
                Text(stringResource(R.string.disconnect))
            }
        }
    }
}

@Composable
private fun statusText(s: ControllerState): String = when (s.link) {
    LinkState.DISCONNECTED -> stringResource(R.string.status_not_connected)
    LinkState.CONNECTING -> stringResource(R.string.status_connecting)
    LinkState.CONNECTED -> if (s.syncing) stringResource(R.string.status_syncing) else stringResource(R.string.status_connected)
    LinkState.RECONNECTING -> stringResource(R.string.status_reconnecting)
    LinkState.SIMULATED -> stringResource(R.string.status_simulated)
}

@Composable
private fun phaseText(s: ControllerState): String = when (s.cook.phase) {
    Phase.COOKING -> stringResource(R.string.phase_cooking)
    Phase.RESTING -> stringResource(R.string.phase_resting)
    Phase.DONE -> stringResource(R.string.phase_done)
}

@Composable
private fun timeLeftText(s: ControllerState): String? {
    if (s.cook.phase != Phase.COOKING || s.cook.samples.isEmpty()) return null
    val context = LocalContext.current
    return when (s.cook.prediction.state) {
        EtaState.OK -> s.remainingSec?.let { stringResource(R.string.time_left, Format.duration(context, it)) }
        EtaState.REACHED -> stringResource(R.string.time_left_reached)
        else -> stringResource(R.string.time_left_unknown)
    }
}

@Composable
private fun batteryText(level: Int): String = stringResource(
    when (level) { 3 -> R.string.battery_full; 2 -> R.string.battery_half; 1 -> R.string.battery_low; else -> R.string.battery_empty },
)
