package io.github.coffee0297.openmeatprobe.ui.components

import androidx.compose.ui.graphics.drawscope.translate
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.FoodCut
import io.github.coffee0297.openmeatprobe.ui.CutArt

/** True when the user has switched animations off (system setting): nothing in the app should animate then. */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** A secondary screen: a plain top bar with a back arrow, page colour, content scrolls under [content]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    StatusBarIcons(darkIcons = !io.github.coffee0297.openmeatprobe.ui.theme.OmpTheme.extras.dark)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = { actions() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background),
            )
        },
        content = content,
    )
}

/** A heading that stands on the page itself (no card): small, muted, bold. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.semantics { heading() })
}

/** One tinted block with rounded corners: the only kind of card in the app. */
@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainer, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(color).padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** The main button: navy with white text (light), light with navy text (dark). */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
}

@Composable
fun SideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

/**
 * The picture of a cut on a tinted rounded block: only the part of the drawing that has paint (its transparent margins are cut off),
 * fitted into the block. Decorative unless [description] is given: the name next to it says what it is.
 */
@Composable
fun CutImage(cut: FoodCut?, modifier: Modifier = Modifier, description: String? = null) {
    val key = cut?.illustration
    val res = key?.let { CutArt.res(it) }
    val tint = MaterialTheme.colorScheme.surfaceContainerHighest
    val bitmap = res?.let { ImageBitmap.imageResource(it) }
    val crop = key?.let { CutArt.crop(it) }
    val placeholder = androidx.compose.ui.graphics.vector.rememberVectorPainter(NavIcons.Thermometer)
    val placeholderTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    Canvas(
        modifier.clip(MaterialTheme.shapes.medium).background(tint)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier.clearAndSetSemantics { }),
    ) {
        if (bitmap == null || crop == null) {
            val s = minOf(size.width, size.height) * 0.45f
            translate((size.width - s) / 2, (size.height - s) / 2) {
                with(placeholder) { draw(androidx.compose.ui.geometry.Size(s, s), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(placeholderTint)) }
            }
            return@Canvas
        }
        val srcW = ((crop.right - crop.left) * bitmap.width).toInt().coerceAtLeast(1)
        val srcH = ((crop.bottom - crop.top) * bitmap.height).toInt().coerceAtLeast(1)
        val pad = minOf(size.width, size.height) * 0.1f
        val boxW = size.width - 2 * pad; val boxH = size.height - 2 * pad
        val scale = minOf(boxW / srcW, boxH / srcH)
        val dw = (srcW * scale).toInt().coerceAtLeast(1); val dh = (srcH * scale).toInt().coerceAtLeast(1)
        drawImage(
            bitmap, srcOffset = IntOffset((crop.left * bitmap.width).toInt(), (crop.top * bitmap.height).toInt()), srcSize = IntSize(srcW, srcH),
            dstOffset = IntOffset(((size.width - dw) / 2).toInt(), ((size.height - dh) / 2).toInt()), dstSize = IntSize(dw, dh),
            filterQuality = FilterQuality.High,
        )
    }
}

/** A square [CutImage] of [size]. */
@Composable
fun CutImage(cut: FoodCut?, size: Dp, modifier: Modifier = Modifier, description: String? = null) = CutImage(cut, modifier.size(size), description)

/** A row on a list page that is one tap target of at least 56 dp. */
@Composable
fun TapRow(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

val PageHorizontal = 20.dp
val MaxContentWidth = 640.dp

/** Status bar icons: dark when the colour under the status bar is light. A no-op where there is no activity (previews). */
@Composable
fun StatusBarIcons(darkIcons: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = darkIcons
    }
}

@Composable
fun StepButton(symbol: String, description: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClickLabel = description, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp), color = MaterialTheme.colorScheme.onSurface) }
}


/** The one kind of card: a tinted block, no shadow. */
@Composable
fun OmpCard(modifier: Modifier = Modifier, container: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.material3.Card(
        modifier, shape = MaterialTheme.shapes.medium,
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = container),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(0.dp), content = content,
    )
}
