package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.ble.FoundDevice
import io.github.coffee0297.openmeatprobe.container

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(onBack: () -> Unit, onPicked: (String) -> Unit) {
    val context = LocalContext.current
    val scanner = context.container.scanner
    var bluetoothOn by remember { mutableStateOf(scanner.isBluetoothOn()) }
    var devices by remember { mutableStateOf<List<FoundDevice>>(emptyList()) }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        bluetoothOn = scanner.isBluetoothOn()
    }
    LaunchedEffect(bluetoothOn) {
        if (bluetoothOn) scanner.scan().collect { devices = it }
    }
    ScanContent(bluetoothOn, devices, onBack, onTurnOnBluetooth = { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }, onPicked = onPicked)
}

/** The stateless part of the scan screen: what it shows for Bluetooth off, searching and devices found. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanContent(bluetoothOn: Boolean, devices: List<FoundDevice>, onBack: () -> Unit, onTurnOnBluetooth: () -> Unit, onPicked: (String) -> Unit) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.scan_title), modifier = Modifier.semantics { heading() }) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!bluetoothOn) {
                Text(stringResource(R.string.scan_bluetooth_off))
                Button(
                    onClick = onTurnOnBluetooth,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.turn_on_bluetooth)) }
            } else {
                Text(stringResource(R.string.scan_searching))
                if (devices.isEmpty()) Text(stringResource(R.string.scan_none_yet))
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(devices, key = { it.address }) { d ->
                        val description = stringResource(R.string.connect_to_device, d.name)
                        ListItem(
                            headlineContent = { Text(d.name) },
                            supportingContent = { Text(stringResource(R.string.signal_strength, d.rssi)) },
                            modifier = Modifier
                                .heightIn(min = 56.dp)
                                .semantics { contentDescription = description }
                                .clickable { onPicked(d.address) },
                        )
                    }
                }
            }
        }
    }
}
