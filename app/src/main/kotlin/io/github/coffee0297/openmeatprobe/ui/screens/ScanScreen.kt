package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import io.github.coffee0297.openmeatprobe.core.SignalStrength
import io.github.coffee0297.openmeatprobe.ui.components.CutImage
import io.github.coffee0297.openmeatprobe.ui.components.MainButton
import io.github.coffee0297.openmeatprobe.ui.components.Panel
import io.github.coffee0297.openmeatprobe.ui.components.SubScreen
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.ble.FoundDevice
import androidx.compose.ui.semantics.heading
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
@Composable
fun ScanContent(bluetoothOn: Boolean, devices: List<FoundDevice>, onBack: () -> Unit, onTurnOnBluetooth: () -> Unit, onPicked: (String) -> Unit, animate: Boolean = true) {
    SubScreen(stringResource(R.string.scan_title), onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!bluetoothOn) {
                Panel {
                    Text(stringResource(R.string.scan_bluetooth_off), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.scan_bluetooth_off_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                MainButton(stringResource(R.string.turn_on_bluetooth), onTurnOnBluetooth)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(if (devices.isEmpty()) R.string.scan_searching else R.string.scan_found), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    if (animate && !io.github.coffee0297.openmeatprobe.ui.components.rememberReducedMotion()) LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape), color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.secondaryContainer)
                    else LinearProgressIndicator(progress = { 0.35f }, modifier = Modifier.fillMaxWidth().clip(CircleShape), color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.secondaryContainer)
                }
                if (devices.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        CutImage(null, Modifier.size(120.dp))
                        Text(stringResource(R.string.scan_none_yet), style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Panel {
                            Text(stringResource(R.string.scan_tip_1))
                            Text(stringResource(R.string.scan_tip_2))
                            Text(stringResource(R.string.scan_tip_3))
                        }
                    }
                }
                LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(devices, key = { it.address }) { d -> DeviceRow(d, onPicked) }
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(d: FoundDevice, onPicked: (String) -> Unit) {
    val description = stringResource(R.string.connect_to_device, d.name)
    val strength = SignalStrength.of(d.rssi)
    val word = stringResource(when (strength) { SignalStrength.STRONG -> R.string.signal_strong; SignalStrength.MEDIUM -> R.string.signal_medium; SignalStrength.WEAK -> R.string.signal_weak })
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button) { onPicked(d.address) }.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { contentDescription = description + ", " + word }.testTag("device_row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SignalBars(strength)
        Column(Modifier.weight(1f)) {
            Text(d.name, style = MaterialTheme.typography.titleMedium)
            Text(word, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f) Text(stringResource(R.string.connect_short), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    }
}

/** Three bars; as many as are filled as the signal is strong. */
@Composable
private fun SignalBars(strength: SignalStrength) {
    val filled = when (strength) { SignalStrength.STRONG -> 3; SignalStrength.MEDIUM -> 2; SignalStrength.WEAK -> 1 }
    val on = MaterialTheme.colorScheme.secondary
    val off = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.size(28.dp).clearAndSetSemantics { }) {
        val w = size.width / 5f
        for (i in 0 until 3) {
            val h = size.height * (0.4f + 0.3f * i)
            drawRoundRect(if (i < filled) on else off, Offset(i * 2 * w, size.height - h), Size(w * 1.4f, h), CornerRadius(w / 2))
        }
    }
}
