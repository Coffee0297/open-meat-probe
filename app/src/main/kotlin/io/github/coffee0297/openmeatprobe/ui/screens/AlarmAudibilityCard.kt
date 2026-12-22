package io.github.coffee0297.openmeatprobe.ui.screens

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import io.github.coffee0297.openmeatprobe.ui.components.OmpCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import io.github.coffee0297.openmeatprobe.ui.AlarmAudibility
import io.github.coffee0297.openmeatprobe.ui.AlarmProblem

/** Warns when an alarm could not be heard or seen (alarm volume 0, total silence, notifications off) with a button to the right setting. Read again on every resume. */
@Composable
fun AlarmAudibilityCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var problems by remember { mutableStateOf(AlarmAudibility.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { problems = AlarmAudibility.read(context) }
    AlarmAudibilityContent(problems, modifier)
}

/** The stateless card: one line and one button per problem. */
@Composable
fun AlarmAudibilityContent(problems: List<AlarmProblem>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    if (problems.isEmpty()) return
    OmpCard(modifier.fillMaxWidth().testTag("alarm_audibility"), container = MaterialTheme.colorScheme.errorContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (p in problems) {
                Text(
                    stringResource(
                        when (p) {
                            AlarmProblem.VOLUME_OFF -> R.string.alarm_warn_volume
                            AlarmProblem.TOTAL_SILENCE -> R.string.alarm_warn_silence
                            AlarmProblem.NOTIFICATIONS_OFF -> R.string.alarm_warn_notifications
                        },
                    ),
                )
                OutlinedButton(
                    onClick = { try { context.startActivity(AlarmAudibility.settingsIntent(context, p)) } catch (e: ActivityNotFoundException) { /* no such page */ } },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("alarm_audibility_" + p.name.lowercase()),
                ) {
                    Text(stringResource(if (p == AlarmProblem.NOTIFICATIONS_OFF) R.string.alarm_warn_open_notifications else R.string.alarm_warn_open_sound))
                }
            }
        }
    }
}
