package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import io.github.coffee0297.openmeatprobe.ui.components.OmpCard
import io.github.coffee0297.openmeatprobe.ui.components.StepButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.SetpointState
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.ui.Format

/** The thermometer's own alarm: -/+ with debounce, "use the pull temperature", auto-send, silence (renderDevice). */
@Composable
fun DeviceCard(state: ControllerState, unit: TempUnit, controller: CookController, onAutoSend: (Boolean) -> Unit) {
    val probe = state.cook.probe ?: return
    val pending = state.cook.pendingSetpoint
    val shown = state.draftTargetC ?: pending?.takeIf { it.state != SetpointState.CONFIRMED }?.value ?: probe.targetC
    val pull = state.cook.plan.pullC
    val dec = stringResource(R.string.setpoint_decrease)
    val inc = stringResource(R.string.setpoint_increase)
    OmpCard(Modifier.fillMaxWidth().testTag("device_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.setpoint_label), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StepButton("−", dec, Modifier.testTag("setpoint_down")) { controller.nudgeSetpoint(-1) }
                Text(Format.degUnit(shown, unit), style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f).testTag("setpoint"), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                StepButton("+", inc, Modifier.testTag("setpoint_up")) { controller.nudgeSetpoint(1) }
            }
            OutlinedButton(
                onClick = controller::usePullAsSetpoint,
                enabled = pull != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("use_pull"),
            ) {
                Text(if (pull != null) stringResource(R.string.use_pull_temperature, Format.deg(pull, unit)) else stringResource(R.string.use_pull_temperature_none))
            }
            val note = when (pending?.state) {
                SetpointState.SENT -> stringResource(R.string.setpoint_note_sending, Format.degUnit(pending.value, unit))
                SetpointState.SILENT -> stringResource(R.string.setpoint_note_silent, Format.degUnit(pending.value, unit), Format.degUnit(probe.targetC, unit))
                SetpointState.CONFIRMED -> stringResource(R.string.setpoint_note_confirmed, Format.degUnit(pending.value, unit))
                null -> stringResource(R.string.setpoint_note_default)
            }
            Text(
                note,
                color = if (pending?.state == SetpointState.SILENT) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("setpoint_note"),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.auto_send))
                    Text(stringResource(R.string.auto_send_support), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(checked = state.plan.autoSend, onCheckedChange = onAutoSend, modifier = Modifier.testTag("auto_send"))
            }
            if (state.cook.base?.alarm == true) {
                OutlinedButton(
                    onClick = controller::silenceBase,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("silence"),
                ) { Text(stringResource(R.string.silence_thermometer)) }
            }
            if (state.silenceFailed) Text(stringResource(R.string.silence_failed), color = MaterialTheme.colorScheme.error)
        }
    }
}
