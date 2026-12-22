package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.BattKind
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.ui.components.OmpCard
import io.github.coffee0297.openmeatprobe.ui.components.SectionTitle
import io.github.coffee0297.openmeatprobe.ui.components.SideButton
import io.github.coffee0297.openmeatprobe.ui.components.StatusBarIcons
import io.github.coffee0297.openmeatprobe.ui.theme.OmpTheme

/** The Thermometer tab: the thermometer's own alarm and sound, units, batteries, probe 2, reminders, and the ways out. */
@Composable
fun ThermometerTab(state: ControllerState, unit: TempUnit, onHistory: () -> Unit, onSettings: () -> Unit, onDiagnostics: () -> Unit) {
    val container = LocalContext.current.container
    val controller = container.controller
    val base = state.cook.base
    val probe = state.cook.probe
    StatusBarIcons(darkIcons = !OmpTheme.extras.dark)
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.tab_thermometer), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        if (base != null && base.probeCount != 1) {
            Text(
                androidx.compose.ui.res.pluralStringResource(R.plurals.probe_variant_hint, base.probeCount, base.probeCount),
                color = MaterialTheme.colorScheme.error, modifier = Modifier.heightIn(min = 48.dp).testTag("variant_hint"),
            )
        }
        DeviceCard(state, unit, controller) { on -> container.updatePlan(state.plan.copy(autoSend = on)) }
        BaseControlsCard(state, controller)
        Probe2Card(state, unit, controller)
        OmpCard(Modifier.fillMaxWidth().testTag("battery_card")) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle(stringResource(R.string.battery_title))
                if (probe == null && base == null) Text(stringResource(R.string.base_wait))
                probe?.let { Text(stringResource(R.string.probe_battery, batteryWord(Frames.battLevel(BattKind.PROBE, it.battRaw)))) }
                base?.let { Text(stringResource(R.string.base_battery, batteryWord(Frames.battLevel(BattKind.BASE, it.battRaw)))) }
            }
        }
        CustomAlertsCard(unit)
        SideButton(stringResource(R.string.open_history), onHistory, Modifier.fillMaxWidth().testTag("open_history"))
        SideButton(stringResource(R.string.open_settings), onSettings, Modifier.fillMaxWidth().testTag("open_settings"))
        SideButton(stringResource(R.string.open_diagnostics), onDiagnostics, Modifier.fillMaxWidth().testTag("open_diagnostics"))
        SideButton(stringResource(R.string.disconnect), controller::disconnect, Modifier.fillMaxWidth().testTag("disconnect"))
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun batteryWord(level: Int): String = stringResource(
    when (level) { 3 -> R.string.battery_full; 2 -> R.string.battery_half; 1 -> R.string.battery_low; else -> R.string.battery_empty },
)
