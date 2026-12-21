package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.PasteurCategory
import io.github.coffee0297.openmeatprobe.core.Pasteurization
import io.github.coffee0297.openmeatprobe.core.Sample
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.ui.Format

/** The pasteurisation guidance card (live screen and cook detail). Nothing is drawn when the category is OFF. */
@Composable
fun PasteurCard(samples: List<Sample>, category: PasteurCategory, unit: TempUnit, modifier: Modifier = Modifier) {
    if (category == PasteurCategory.OFF) return
    val context = LocalContext.current
    val r = remember(samples.size, samples.lastOrNull(), category) { Pasteurization.evaluate(samples, category) }
    Card(modifier.fillMaxWidth().testTag("pasteur_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.pasteur_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (r == null) {
                Text(stringResource(R.string.pasteur_no_data))
            } else {
                val pct = Math.floor(r.fraction.coerceAtMost(1.0) * 100 + 1e-9).toInt()
                LinearProgressIndicator(progress = { r.fraction.coerceIn(0.0, 1.0).toFloat() }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.pasteur_progress, pct), modifier = Modifier.testTag("pasteur_progress"))
                val line = when {
                    r.belowTable -> stringResource(R.string.pasteur_below_table, Format.degUnit(r.lowestC, unit))
                    r.requiredSec <= 0.0 && r.done -> stringResource(R.string.pasteur_instant_reached, Format.degUnit(r.referenceC, unit))
                    r.requiredSec <= 0.0 -> stringResource(R.string.pasteur_held, dur(context, r.heldSec), dur(context, Pasteurization.INSTANT_HOLD_S), Format.degUnit(r.referenceC, unit))
                    else -> stringResource(R.string.pasteur_held, dur(context, r.heldSec), dur(context, r.requiredSec), Format.degUnit(r.referenceC, unit))
                }
                Text(line, modifier = Modifier.testTag("pasteur_line"))
                Text(
                    stringResource(if (r.done) R.string.pasteur_done else R.string.pasteur_not_done),
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("pasteur_state"),
                )
            }
            Text(stringResource(R.string.pasteur_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Whole seconds under a minute, otherwise minutes ("45 s", "8 min", "1 h 5 min"). */
private fun dur(context: android.content.Context, sec: Double): String =
    if (sec < 60) "${Math.round(sec)} s" else Format.duration(context, sec)
