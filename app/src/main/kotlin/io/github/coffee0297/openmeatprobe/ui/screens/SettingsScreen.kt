package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import io.github.coffee0297.openmeatprobe.ui.components.Panel
import io.github.coffee0297.openmeatprobe.ui.components.SectionTitle
import io.github.coffee0297.openmeatprobe.ui.components.SideButton
import io.github.coffee0297.openmeatprobe.ui.components.SubScreen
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import io.github.coffee0297.openmeatprobe.AppLanguage
import androidx.compose.ui.platform.LocalContext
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(settings: Settings, onBack: () -> Unit, onDiagnostics: () -> Unit = {}) {
    val container = LocalContext.current.container
    SubScreen(stringResource(R.string.settings_title), onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 8.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (FullScreenHint.showInSettings(Build.VERSION.SDK_INT, rememberFullScreenAllowed())) FullScreenCard(onDismiss = null)
            SectionTitle(stringResource(R.string.settings_unit))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionChip(settings.unit == TempUnit.C, stringResource(R.string.unit_celsius), "unit_c") { container.setUnit(TempUnit.C) }
                OptionChip(settings.unit == TempUnit.F, stringResource(R.string.unit_fahrenheit), "unit_f") { container.setUnit(TempUnit.F) }
            }
            SectionTitle(stringResource(R.string.settings_language))
            val activity = LocalContext.current.findActivity()
            val language = container.language.collectAsState().value
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((l, label, tag) in listOf(
                    Triple(AppLanguage.DANISH, R.string.language_danish, "language_da"),
                    Triple(AppLanguage.ENGLISH, R.string.language_english, "language_en"),
                    Triple(AppLanguage.SYSTEM, R.string.language_system, "language_system"),
                )) {
                    OptionChip(language == l, stringResource(label), tag) { if (language != l) { container.setLanguage(l); activity?.recreate() } }
                }
            }
            SectionTitle(stringResource(R.string.settings_alerts))
            Text(stringResource(R.string.settings_alerts_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Panel(padding = 4.dp) {
                for (kind in SWITCHABLE_ALERTS) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(label(kind)), modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(
                            checked = settings.alerts.isEnabled(kind),
                            onCheckedChange = { container.setAlert(kind, it) },
                            modifier = Modifier.testTag("alert_" + kind.name),
                        )
                    }
                }
            }
            SideButton(stringResource(R.string.open_diagnostics), onDiagnostics, Modifier.fillMaxWidth().testTag("settings_diagnostics"))
            Text(stringResource(R.string.settings_diagnostics_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun OptionChip(selected: Boolean, text: String, tag: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(text, style = MaterialTheme.typography.labelLarge) },
        shape = MaterialTheme.shapes.medium, modifier = Modifier.heightIn(min = 48.dp).testTag(tag),
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
