package io.github.coffee0297.openmeatprobe.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(primary = Color(0xFFB3261E), onPrimary = Color.White)
private val Dark = darkColorScheme(primary = Color(0xFFFFB4AB), onPrimary = Color(0xFF690005))

@Composable
fun OpenMeatProbeTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}