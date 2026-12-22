package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import io.github.coffee0297.openmeatprobe.ui.components.OmpCard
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

/**
 * The pasteurisation guidance card (cook page and cook detail): one clear state, the detail behind "Read more".
 * Nothing is drawn when the category is OFF.
 */
@Composable
fun PasteurCard(samples: List<Sample>, category: PasteurCategory, unit: TempUnit, modifier: Modifier = Modifier) {
    if (category == PasteurCategory.OFF) return
    val context = LocalContext.current
    val r = remember(samples.size, samples.lastOrNull(), category) { Pasteurization.evaluate(samples, category) }
    var more by rememberSaveable { mutableStateOf(false) }
    OmpCard(modifier.fillMaxWidth().testTag("pasteur_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.pasteur_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (r == null) {
                Text(stringResource(R.string.pasteur_no_data), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val fraction = r.fraction.coerceIn(0.0, 1.0).toFloat()
                val pct = Math.floor(r.fraction.coerceAtMost(1.0) * 100 + 1e-9).toInt()
                Text(
                    stringResource(if (r.done) R.string.pasteur_done else R.string.pasteur_not_done),
                    style = MaterialTheme.typography.headlineSmall, color = if (r.done) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("pasteur_state"),
                )
                ProgressBar(fraction, Modifier.fillMaxWidth().height(10.dp))
                Text(stringResource(R.string.pasteur_progress, pct), style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag("pasteur_progress"))
                val line = when {
                    r.belowTable -> stringResource(R.string.pasteur_below_table, Format.degUnit(r.lowestC, unit))
                    r.requiredSec <= 0.0 && r.done && r.heldSec >= 30.0 -> stringResource(R.string.pasteur_instant_reached, Format.degUnit(r.referenceC, unit))
                    r.requiredSec <= 0.0 && r.done -> stringResource(R.string.pasteur_reached_earlier, Format.degUnit(r.referenceC, unit))
                    r.requiredSec <= 0.0 -> stringResource(R.string.pasteur_held_instant, dur(context, r.heldSec), Format.degUnit(r.referenceC, unit))
                    else -> stringResource(R.string.pasteur_held, dur(context, r.heldSec), dur(context, r.requiredSec), Format.degUnit(r.referenceC, unit))
                }
                Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("pasteur_line"))
            }
            Text(
                stringResource(if (more) R.string.pasteur_less else R.string.pasteur_more), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.heightIn(min = 48.dp).clickable { more = !more }.padding(vertical = 12.dp).testTag("pasteur_more"),
            )
            if (more) Text(stringResource(R.string.pasteur_disclaimer), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A rounded bar; at zero it is only the track (no stray dot at the start). */
@Composable
private fun ProgressBar(fraction: Float, modifier: Modifier) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val fill = MaterialTheme.colorScheme.secondary
    Canvas(modifier) {
        drawRoundRect(track, size = size, cornerRadius = CornerRadius(size.height / 2))
        val w = size.width * fraction
        if (w >= size.height) drawRoundRect(fill, size = Size(w, size.height), cornerRadius = CornerRadius(size.height / 2))
        else if (w > 0f) drawRoundRect(fill, size = Size(w, size.height), cornerRadius = CornerRadius(w / 2))
    }
}

/** Whole seconds under a minute, otherwise minutes ("45 s", "8 min", "1 h 5 min"). */
private fun dur(context: android.content.Context, sec: Double): String =
    if (sec < 60) "${Math.round(sec)} s" else Format.duration(context, sec)
