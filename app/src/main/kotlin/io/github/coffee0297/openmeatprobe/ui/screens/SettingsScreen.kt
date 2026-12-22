package io.github.coffee0297.openmeatprobe.ui.screens

import android.os.Build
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import io.github.coffee0297.openmeatprobe.AppLanguage
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.data.SWITCHABLE_ALERTS
import io.github.coffee0297.openmeatprobe.data.Settings
import io.github.coffee0297.openmeatprobe.ui.FullScreenHint

private fun label(k: AlertKind): Int = when (k) {
    AlertKind.FIVE_MINUTES -> R.string.alert_switch_five_minutes
    AlertKind.PULL -> R.string.alert_switch_pull
    AlertKind.SIGNAL_LOST -> R.string.alert_switch_signal_lost
    AlertKind.CONNECTION_LOST -> R.string.alert_switch_connection_lost
    AlertKind.LOW_BATTERY -> R.string.alert_switch_low_battery
    AlertKind.DEVICE_ALARM -> R.string.alert_switch_device_alarm
    AlertKind.REST_PEAK -> R.string.alert_switch_rest_peak
    AlertKind.CUSTOM -> R.string.alert_switch_custom
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: Settings, onBack: () -> Unit) {
    val container = LocalContext.current.container
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.settings_title), modifier = Modifier.semantics { heading() }) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (FullScreenHint.showInSettings(Build.VERSION.SDK_INT, rememberFullScreenAllowed())) FullScreenCard(onDismiss = null)
            Text(stringResource(R.string.settings_unit), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.unit == TempUnit.C, onClick = { container.setUnit(TempUnit.C) },
                    label = { Text(stringResource(R.string.unit_celsius)) }, modifier = Modifier.testTag("unit_c"),
                )
                FilterChip(
                    selected = settings.unit == TempUnit.F, onClick = { container.setUnit(TempUnit.F) },
                    label = { Text(stringResource(R.string.unit_fahrenheit)) }, modifier = Modifier.testTag("unit_f"),
                )
            }
            Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            val activity = LocalContext.current.findActivity()
            val language = container.language.collectAsState().value
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((l, label, tag) in listOf(
                    Triple(AppLanguage.DANISH, R.string.language_danish, "language_da"),
                    Triple(AppLanguage.ENGLISH, R.string.language_english, "language_en"),
                    Triple(AppLanguage.SYSTEM, R.string.language_system, "language_system"),
                )) {
                    FilterChip(
                        selected = language == l,
                        onClick = { if (language != l) { container.setLanguage(l); activity?.recreate() } },
                        label = { Text(stringResource(label)) }, modifier = Modifier.testTag(tag),
                    )
                }
            }
            Text(stringResource(R.string.settings_alerts), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.settings_alerts_hint), style = MaterialTheme.typography.bodyMedium)
            for (kind in SWITCHABLE_ALERTS) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(label(kind)), modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.alerts.isEnabled(kind),
                        onCheckedChange = { container.setAlert(kind, it) },
                        modifier = Modifier.testTag("alert_" + kind.name),
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
