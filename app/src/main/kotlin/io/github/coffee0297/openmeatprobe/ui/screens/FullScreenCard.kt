package io.github.coffee0297.openmeatprobe.ui.screens

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import io.github.coffee0297.openmeatprobe.ui.components.OmpCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.ui.FullScreenHint

/** Whether the full-screen intent permission is currently granted; re-read every time the screen resumes (after the system page). */
@Composable
fun rememberFullScreenAllowed(): Boolean {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(FullScreenHint.allowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = FullScreenHint.allowed(context) }
    return allowed
}

/** One line saying the pull alarm will only be a heads-up notification, and a button to the system setting. */
@Composable
fun FullScreenCard(onDismiss: (() -> Unit)?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    OmpCard(modifier.fillMaxWidth().testTag("fullscreen_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.fullscreen_hint))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        try { context.startActivity(FullScreenHint.settingsIntent(context)) } catch (e: ActivityNotFoundException) { /* no such page */ }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("fullscreen_open_settings"),
                ) { Text(stringResource(R.string.fullscreen_open_settings)) }
                if (onDismiss != null) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp).testTag("fullscreen_dismiss")) {
                        Text(stringResource(R.string.ok))
                    }
                }
            }
        }
    }
}
