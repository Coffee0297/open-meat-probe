package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import io.github.coffee0297.openmeatprobe.ui.components.OmpCard
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.CustomAlert
import io.github.coffee0297.openmeatprobe.core.CustomTrigger
import io.github.coffee0297.openmeatprobe.core.NumberInput
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.data.CustomAlertEntity
import io.github.coffee0297.openmeatprobe.ui.Format

private fun isTemp(t: CustomTrigger) = t == CustomTrigger.RISES_TO || t == CustomTrigger.FALLS_TO

private fun fromEntity(e: CustomAlertEntity) = CustomAlert(
    e.id, CustomTrigger.entries.firstOrNull { it.name == e.kind } ?: CustomTrigger.RISES_TO, e.value, e.repeat, e.label,
)

/** The user's alerts on temperature or elapsed time, with add, edit and delete. */
@Composable
fun CustomAlertsCard(unit: TempUnit, modifier: Modifier = Modifier) {
    val container = LocalContext.current.container
    val rows by container.customAlerts.collectAsStateWithLifecycle(initialValue = emptyList())
    var editing by rememberSaveable(stateSaver = AlertSaver) { mutableStateOf<CustomAlert?>(null) }
    OmpCard(modifier.fillMaxWidth().testTag("custom_alerts_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.custom_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (rows.isEmpty()) Text(stringResource(R.string.custom_none))
            for (e in rows) {
                val a = fromEntity(e)
                val summary = summary(a, unit)
                Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { editing = a }.testTag("custom_alert_row")) {
                    if (a.label.isNotBlank()) Text(a.label, style = MaterialTheme.typography.titleSmall)
                    Text(summary, style = MaterialTheme.typography.bodyMedium)
                }
            }
            OutlinedButton(
                onClick = { editing = CustomAlert(0, CustomTrigger.RISES_TO, 60.0) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("custom_alert_add"),
            ) { Text(stringResource(R.string.custom_add)) }
        }
    }
    editing?.let { a ->
        CustomAlertDialog(
            alert = a, unit = unit,
            onSave = { container.saveCustomAlert(it); editing = null },
            onDelete = { container.deleteCustomAlert(a.id); editing = null },
            onDismiss = { editing = null },
        )
    }
}

/** Keeps the open editor (and what it edits) over a rotation. */
private val AlertSaver = androidx.compose.runtime.saveable.listSaver<CustomAlert?, Any>(
    save = { a -> if (a == null) emptyList() else listOf(a.id, a.trigger.name, a.value, a.repeat, a.label) },
    restore = { l -> if (l.isEmpty()) null else CustomAlert(l[0] as Long, CustomTrigger.valueOf(l[1] as String), l[2] as Double, l[3] as Boolean, l[4] as String) },
)

/** The reminder editor opened directly (from the cook page): a new reminder that rises to 60 degrees by default. */
@Composable
fun AddReminderDialog(unit: TempUnit, onDismiss: () -> Unit) {
    val container = LocalContext.current.container
    CustomAlertDialog(
        alert = CustomAlert(0, CustomTrigger.RISES_TO, 60.0), unit = unit,
        onSave = { container.saveCustomAlert(it); onDismiss() }, onDelete = onDismiss, onDismiss = onDismiss,
    )
}

@Composable
private fun summary(a: CustomAlert, unit: TempUnit): String {
    val base = when (a.trigger) {
        CustomTrigger.RISES_TO -> stringResource(R.string.custom_summary_rises, Format.degUnit(a.value, unit))
        CustomTrigger.FALLS_TO -> stringResource(R.string.custom_summary_falls, Format.degUnit(a.value, unit))
        CustomTrigger.AFTER_MINUTES -> stringResource(R.string.custom_summary_after, Format.field(a.value))
        CustomTrigger.EVERY_MINUTES -> stringResource(R.string.custom_summary_every, Format.field(a.value))
    }
    return if (a.repeat && a.trigger != CustomTrigger.EVERY_MINUTES) base + stringResource(R.string.custom_summary_repeat) else base
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomAlertDialog(alert: CustomAlert, unit: TempUnit, onSave: (CustomAlert) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var trigger by rememberSaveable { mutableStateOf(alert.trigger) }
    var valueText by rememberSaveable {
        mutableStateOf(Format.field(if (isTemp(alert.trigger)) Units.fromCelsius(alert.value, unit) else alert.value))
    }
    var label by rememberSaveable { mutableStateOf(alert.label) }
    var repeat by rememberSaveable { mutableStateOf(alert.repeat) }
    val parsed = NumberInput.parse(valueText)
    val valid = parsed != null && parsed > 0 || (parsed != null && isTemp(trigger))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((t, res) in listOf(
                        CustomTrigger.RISES_TO to R.string.custom_trigger_rises, CustomTrigger.FALLS_TO to R.string.custom_trigger_falls,
                        CustomTrigger.AFTER_MINUTES to R.string.custom_trigger_after, CustomTrigger.EVERY_MINUTES to R.string.custom_trigger_every,
                    )) FilterChip(
                        selected = trigger == t,
                        onClick = {
                            // keep the number meaningful when switching between degrees and minutes
                            if (isTemp(t) != isTemp(trigger)) valueText = if (isTemp(t)) Format.field(Units.fromCelsius(60.0, unit)) else "10"
                            trigger = t
                        },
                        label = { Text(stringResource(res)) }, modifier = Modifier.testTag("ca_trigger_" + t.name),
                    )
                }
                OutlinedTextField(
                    value = valueText, onValueChange = { valueText = it }, singleLine = true,
                    label = { Text(if (isTemp(trigger)) stringResource(R.string.custom_value_temp, unit.name) else stringResource(R.string.custom_value_minutes)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("ca_value"),
                )
                OutlinedTextField(
                    value = label, onValueChange = { label = it }, singleLine = true,
                    label = { Text(stringResource(R.string.custom_label)) }, modifier = Modifier.fillMaxWidth().testTag("ca_label"),
                )
                if (trigger != CustomTrigger.EVERY_MINUTES) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = repeat, onCheckedChange = { repeat = it }, modifier = Modifier.testTag("ca_repeat"))
                        Text(stringResource(R.string.custom_repeat))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val v = parsed ?: return@TextButton
                    val stored = if (isTemp(trigger)) Units.toCelsius(v, unit) else v
                    onSave(alert.copy(trigger = trigger, value = stored, repeat = repeat && trigger != CustomTrigger.EVERY_MINUTES, label = label.trim()))
                },
                modifier = Modifier.testTag("ca_save"),
            ) { Text(stringResource(R.string.custom_save)) }
        },
        dismissButton = {
            Row {
                if (alert.id != 0L) TextButton(onClick = onDelete, modifier = Modifier.testTag("ca_delete")) {
                    Text(stringResource(R.string.custom_delete), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
