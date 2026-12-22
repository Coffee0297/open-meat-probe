package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import io.github.coffee0297.openmeatprobe.ui.components.OmpCard
import io.github.coffee0297.openmeatprobe.ui.components.StepButton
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
import io.github.coffee0297.openmeatprobe.core.BattKind
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.SetpointState
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.ui.Format

/** Probe 2 (when the thermometer reports it): temperature, alarm temperature with -/+, battery and signal. */
@Composable
fun Probe2Card(state: ControllerState, unit: TempUnit, controller: CookController, modifier: Modifier = Modifier) {
    val p = state.probe2 ?: return
    val pending = state.pendingSetpoint2
    // a frame heard on this connection a moment ago; anything else is the last reading, not the current signal
    val live = state.live && !state.probeQuiet
    val shown = state.draftTarget2C ?: pending?.takeIf { it.state != SetpointState.CONFIRMED }?.value ?: p.targetC
    val dec = stringResource(R.string.setpoint_decrease)
    val inc = stringResource(R.string.setpoint_increase)
    OmpCard(modifier.fillMaxWidth().testTag("probe2_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.probe2_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(
                when {
                    p.noSignal -> stringResource(R.string.probe2_signal_lost)
                    !live -> stringResource(R.string.probe2_last_reading, Format.degUnit(p.tempC, unit))
                    else -> stringResource(R.string.probe2_temp, Format.degUnit(p.tempC, unit))
                },
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("probe2_temp"),
            )
            Text(stringResource(R.string.probe2_setpoint), style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StepButton("−", dec, Modifier.testTag("probe2_down")) { controller.nudgeSetpoint2(-1) }
                Text(Format.degUnit(shown, unit), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("probe2_setpoint"))
                StepButton("+", inc, Modifier.testTag("probe2_up")) { controller.nudgeSetpoint2(1) }
            }
            val note = when (pending?.state) {
                SetpointState.SENT -> stringResource(R.string.setpoint_note_sending, Format.degUnit(pending.value, unit))
                SetpointState.SILENT -> stringResource(R.string.setpoint_note_silent, Format.degUnit(pending.value, unit), Format.degUnit(p.targetC, unit))
                SetpointState.CONFIRMED -> stringResource(R.string.setpoint_note_confirmed, Format.degUnit(pending.value, unit))
                null -> null
            }
            if (note != null) Text(note, modifier = Modifier.testTag("probe2_note"))
            val level = Frames.battLevel(BattKind.PROBE, p.battRaw)
            Text(stringResource(R.string.probe2_battery, stringResource(
                when (level) { 3 -> R.string.battery_full; 2 -> R.string.battery_half; 1 -> R.string.battery_low; else -> R.string.battery_empty },
            )))
            Text(stringResource(when { p.noSignal -> R.string.probe2_signal_lost; !live -> R.string.probe2_signal_unknown; else -> R.string.probe2_signal_ok }))
        }
    }
}
