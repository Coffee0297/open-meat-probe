package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.CookNote
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.ui.Export
import io.github.coffee0297.openmeatprobe.ui.chart.rememberChartState
import io.github.coffee0297.openmeatprobe.ui.components.NavIcons

enum class Tab(val tag: String, val label: Int, val icon: ImageVector) {
    STEG("tab_steg", R.string.tab_cook, NavIcons.Cook),
    PLAN("tab_plan", R.string.tab_plan, NavIcons.Plan),
    THERMOMETER("tab_thermometer", R.string.tab_thermometer, NavIcons.Thermometer),
}

/** The screen while a thermometer is connected: three tabs, Cook / Plan / Thermometer. */
@Composable
fun LiveScreen(
    state: ControllerState, unit: TempUnit, onDiagnostics: () -> Unit, onSettings: () -> Unit, onHistory: () -> Unit = {},
    fullScreenHintSeen: Boolean = true, initialTab: Tab = Tab.STEG, alarmOpens: Int = 0,
) {
    val context = LocalContext.current
    val container = context.container
    val controller = container.controller
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var confirmNew by rememberSaveable { mutableStateOf(false) }
    var addingNote by rememberSaveable { mutableStateOf(false) }
    var addingReminder by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<CookNote?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val chart = rememberChartState()
    // the take-out alarm lives on the Cook tab: a new one, or opening the app from its notification, shows that tab
    androidx.compose.runtime.LaunchedEffect(state.alarm?.id, alarmOpens) { if (state.alarm?.kind == io.github.coffee0297.openmeatprobe.core.AlertKind.PULL) tab = Tab.STEG }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = androidx.compose.ui.unit.Dp.Hairline) {
                for (t in Tab.entries) {
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = {
                            // the labels are short words in a bar of three: they stop growing at font scale 1.3
                            val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale
                            Text(stringResource(t.label), style = MaterialTheme.typography.labelMedium.copy(fontSize = (14f * minOf(fs, 1.3f) / fs).sp), maxLines = 1)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer, selectedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant, unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier.testTag(t.tag),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            when (tab) {
                Tab.STEG -> StegTab(
                    state, unit, chart,
                    onOpenPlan = { tab = Tab.PLAN }, onViewNote = { viewing = it }, onAddNote = { addingNote = true },
                    onAddReminder = { addingReminder = true }, onNewCook = { confirmNew = true },
                    menu = { tint ->
                        HeroMenuButton({ menuOpen = true }, tint)
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.open_history)) }, onClick = { menuOpen = false; onHistory() }, modifier = Modifier.testTag("menu_history"))
                            DropdownMenuItem(text = { Text(stringResource(R.string.open_settings)) }, onClick = { menuOpen = false; onSettings() }, modifier = Modifier.testTag("menu_settings"))
                            DropdownMenuItem(text = { Text(stringResource(R.string.open_diagnostics)) }, onClick = { menuOpen = false; onDiagnostics() }, modifier = Modifier.testTag("menu_diagnostics"))
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.export_csv)) }, enabled = state.cook.samples.isNotEmpty(),
                                onClick = { menuOpen = false; controller.csvCook()?.let { Export.share(context, it) } }, modifier = Modifier.testTag("export_csv"),
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.new_cook)) }, enabled = state.cook.samples.isNotEmpty(),
                                onClick = { menuOpen = false; confirmNew = true }, modifier = Modifier.testTag("menu_new_cook"),
                            )
                        }
                    },
                    fullScreenHintSeen = fullScreenHintSeen,
                )
                Tab.PLAN -> PlanTab(state, unit, onApplied = { tab = Tab.STEG })
                Tab.THERMOMETER -> ThermometerTab(state, unit, onHistory, onSettings, onDiagnostics)
            }
        }
    }
    if (addingNote) {
        AddNoteDialog(
            onSave = { text, photo -> controller.addNote(text, photo?.path); addingNote = false },
            onDismiss = { addingNote = false },
        )
    }
    if (addingReminder) AddReminderDialog(unit) { addingReminder = false }
    viewing?.let { NoteViewDialog(it, onDismiss = { viewing = null }) }
    if (confirmNew) {
        AlertDialog(
            onDismissRequest = { confirmNew = false },
            title = { Text(stringResource(R.string.new_cook_confirm_title)) },
            text = { Text(stringResource(if (state.simulated) R.string.new_cook_confirm_text_simulated else R.string.new_cook_confirm_text)) },
            confirmButton = {
                TextButton(onClick = { confirmNew = false; controller.newCook() }, modifier = Modifier.testTag("new_cook_confirm")) {
                    Text(stringResource(R.string.new_cook_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { confirmNew = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
