package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.BaseControl
import io.github.coffee0297.openmeatprobe.core.SetpointState
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.cook.CookController

/** Timer, sound and display unit of the base unit. Each change is confirmed (or not) by the next base frames. */
@Composable
fun BaseControlsCard(state: ControllerState, controller: CookController, modifier: Modifier = Modifier) {
    val base = state.cook.base
    val pending = state.cook.pendingBase
    var timerText by remember { mutableStateOf("") }
    @Composable fun note(c: BaseControl) {
        val p = pending[c] ?: return
        Text(
            stringResource(when (p.state) {
                SetpointState.SENT -> R.string.base_note_sending
                SetpointState.CONFIRMED -> R.string.base_note_confirmed
                SetpointState.SILENT -> R.string.base_note_silent
            }),
            color = if (p.state == SetpointState.SILENT) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("base_note_" + c.name),
        )
    }
    Card(modifier.fillMaxWidth().testTag("base_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.base_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (base == null) { Text(stringResource(R.string.base_wait)); return@Column }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.base_sound), modifier = Modifier.weight(1f))
                Switch(checked = base.sound, onCheckedChange = { controller.setBaseControl(BaseControl.SOUND, if (it) 1 else 0) }, modifier = Modifier.testTag("base_sound"))
            }
            note(BaseControl.SOUND)
            Text(stringResource(R.string.base_unit), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !base.unitF, onClick = { controller.setBaseControl(BaseControl.UNIT_F, 0) }, label = { Text(stringResource(R.string.unit_celsius)) }, modifier = Modifier.testTag("base_unit_c"))
                FilterChip(selected = base.unitF, onClick = { controller.setBaseControl(BaseControl.UNIT_F, 1) }, label = { Text(stringResource(R.string.unit_fahrenheit)) }, modifier = Modifier.testTag("base_unit_f"))
            }
            note(BaseControl.UNIT_F)
            Text(stringResource(R.string.base_timer_value) + ": ${base.timerSec}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag("base_timer_now"))
            OutlinedTextField(
                value = timerText, onValueChange = { timerText = it.filter(Char::isDigit).take(5) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("base_timer_value"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { timerText.toIntOrNull()?.let { controller.setBaseControl(BaseControl.TIMER_VALUE, it) } },
                    enabled = timerText.toIntOrNull() != null, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("base_timer_set"),
                ) { Text(stringResource(R.string.base_timer_set)) }
                OutlinedButton(
                    onClick = { controller.setBaseControl(BaseControl.TIMER_RUN, if (base.timerOn) 0 else 1) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("base_timer_toggle"),
                ) { Text(stringResource(if (base.timerOn) R.string.base_timer_stop else R.string.base_timer_start)) }
            }
            note(BaseControl.TIMER_VALUE)
            note(BaseControl.TIMER_RUN)
        }
    }
}
