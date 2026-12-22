package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.ui.Permissions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartScreen(hasSavedCook: Boolean, onHistory: () -> Unit, onConnect: () -> Unit, onSimulate: () -> Unit, onDiagnostics: () -> Unit, onSettings: () -> Unit, onPlan: () -> Unit, permissionDenied: Boolean = false) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(permissionDenied) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Notifications are optional; only the Bluetooth permissions decide.
        if (Permissions.hasConnect(context)) { denied = false; onConnect() } else denied = true
    }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name), modifier = Modifier.semantics { heading() }) }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.start_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.start_body), style = MaterialTheme.typography.bodyLarge)
            if (hasSavedCook) Text(stringResource(R.string.resume_hint), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("resume_hint"))
            Button(
                onClick = {
                    if (Permissions.hasConnect(context)) onConnect()
                    else launcher.launch(Permissions.connect() + Permissions.notifications())
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("connect"),
            ) { Text(stringResource(R.string.connect_thermometer)) }
            if (denied) Text(stringResource(R.string.permission_needed), color = MaterialTheme.colorScheme.error)
            OutlinedButton(
                onClick = onSimulate,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("start_simulated"),
            ) { Text(stringResource(R.string.try_simulated)) }
            TextButton(onClick = onHistory, modifier = Modifier.heightIn(min = 48.dp).testTag("open_history")) {
                Text(stringResource(R.string.open_history))
            }
            TextButton(onClick = onPlan, modifier = Modifier.heightIn(min = 48.dp).testTag("open_plan")) {
                Text(stringResource(R.string.open_plan))
            }
            TextButton(onClick = onSettings, modifier = Modifier.heightIn(min = 48.dp).testTag("open_settings_start")) {
                Text(stringResource(R.string.open_settings))
            }
            TextButton(onClick = onDiagnostics, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.open_diagnostics))
            }
        }
    }
}
