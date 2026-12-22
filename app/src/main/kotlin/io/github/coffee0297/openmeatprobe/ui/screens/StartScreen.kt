package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.core.Stage
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.Permissions
import io.github.coffee0297.openmeatprobe.ui.PresetText
import io.github.coffee0297.openmeatprobe.ui.components.CutImage
import io.github.coffee0297.openmeatprobe.ui.components.MainButton
import io.github.coffee0297.openmeatprobe.ui.components.SectionTitle
import io.github.coffee0297.openmeatprobe.ui.components.SideButton
import io.github.coffee0297.openmeatprobe.ui.components.StatusBarIcons
import io.github.coffee0297.openmeatprobe.ui.theme.OmpTheme

/** Shown while no thermometer is connected: a clear first step (connect), the last cook, and the rest one tap away. */
@Composable
fun StartScreen(
    hasSavedCook: Boolean, onHistory: () -> Unit, onConnect: () -> Unit, onSimulate: () -> Unit, onSettings: () -> Unit, onPlan: () -> Unit,
    onOpenCook: (Long) -> Unit = {}, permissionDenied: Boolean = false,
) {
    val context = LocalContext.current
    val container = context.container
    var denied by remember { mutableStateOf(permissionDenied) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Notifications are optional; only the Bluetooth permissions decide.
        if (Permissions.hasConnect(context)) { denied = false; onConnect() } else denied = true
    }
    val plan by container.controller.state.collectAsStateWithLifecycle()
    val cut = plan.plan.foodId?.let(Presets::cut)
    val danish = PresetText.isDanish()
    val hc = OmpTheme.extras.hero.of(Stage.COOKING)
    StatusBarIcons(darkIcons = !hc.isDark)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(hc.container))
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(hc.container).padding(bottom = 28.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, color = hc.on, modifier = Modifier.weight(1f).semantics { heading() })
                IconButton(onClick = onSettings, modifier = Modifier.size(52.dp).testTag("open_settings_start")) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.open_settings), tint = hc.on)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CutImage(cut, 148.dp, Modifier.clickable(onClick = onPlan))
                Text(
                    cut?.let { PresetText.name(it, danish) } ?: stringResource(R.string.start_no_cut),
                    style = MaterialTheme.typography.titleLarge, color = hc.on, textAlign = TextAlign.Center,
                )
                Text(stringResource(R.string.start_headline), style = MaterialTheme.typography.headlineMedium, color = hc.on, textAlign = TextAlign.Center)
                Text(stringResource(R.string.start_body), style = MaterialTheme.typography.bodyLarge, color = hc.onMuted, textAlign = TextAlign.Center)
            }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MainButton(
                stringResource(R.string.connect_thermometer),
                { if (Permissions.hasConnect(context)) onConnect() else launcher.launch(Permissions.connect() + Permissions.notifications()) },
                Modifier.testTag("connect"),
            )
            if (denied) {
                Text(
                    stringResource(R.string.permission_needed), color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.errorContainer).padding(14.dp),
                )
            }
            SideButton(stringResource(R.string.try_simulated), onSimulate, Modifier.fillMaxWidth().testTag("start_simulated"))
            if (hasSavedCook) Text(stringResource(R.string.resume_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("resume_hint"))
            LastCook(onOpenCook)
            if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SideButton(stringResource(R.string.open_history), onHistory, Modifier.weight(1f).testTag("open_history"))
                    SideButton(stringResource(R.string.open_plan), onPlan, Modifier.weight(1f).testTag("open_plan"))
                }
            } else {
                SideButton(stringResource(R.string.open_history), onHistory, Modifier.fillMaxWidth().testTag("open_history"))
                SideButton(stringResource(R.string.open_plan), onPlan, Modifier.fillMaxWidth().testTag("open_plan"))
            }
        }
    }
    }
}

/** The latest cook in the history: its picture, name, when and how it ended. Nothing when there is none. */
@Composable
private fun LastCook(onOpen: (Long) -> Unit) {
    val container = LocalContext.current.container
    val context = LocalContext.current
    val list by container.db.cooks().summaries().collectAsStateWithLifecycle(initialValue = null)
    val last = list?.firstOrNull() ?: return
    val c = last.cook
    val cut = c.foodId?.let(Presets::cut)
    val danish = PresetText.isDanish()
    SectionTitle(stringResource(R.string.start_last_cook))
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { onOpen(c.id) }.padding(12.dp).testTag("last_cook"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CutImage(cut, 56.dp)
        Column(Modifier.weight(1f)) {
            Text(cut?.let { PresetText.name(it, danish) } ?: c.title.ifBlank { stringResource(R.string.detail_title) }, style = MaterialTheme.typography.titleMedium)
            Text(Format.dateTime(context, c.startMs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
