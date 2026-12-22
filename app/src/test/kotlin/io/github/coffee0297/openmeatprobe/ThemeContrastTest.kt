package io.github.coffee0297.openmeatprobe

import androidx.compose.ui.graphics.Color
import io.github.coffee0297.openmeatprobe.core.Stage
import io.github.coffee0297.openmeatprobe.ui.theme.Contrast
import io.github.coffee0297.openmeatprobe.ui.theme.DarkScheme
import io.github.coffee0297.openmeatprobe.ui.theme.HeroPalette
import io.github.coffee0297.openmeatprobe.ui.theme.LightScheme
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text needs 4.5:1 (large text 3:1); the hero colours and the colour roles are computed for both themes. */
class ThemeContrastTest {
    private fun check(name: String, fg: Color, bg: Color, min: Double = 4.5) {
        val r = Contrast.ratio(fg, bg)
        assertTrue("$name: contrast %.2f is under $min".format(r), r >= min)
    }

    @Test fun hero_text_in_every_stage_and_theme() {
        for (dark in listOf(false, true)) for (stage in Stage.entries) {
            val h = HeroPalette(dark).of(stage)
            check("hero $stage dark=$dark text", h.on, h.container)
            check("hero $stage dark=$dark muted text", h.onMuted, h.container)
        }
    }

    @Test fun live_hero_colours_are_distinct_from_the_no_reading_colour() {
        for (dark in listOf(false, true)) {
            val none = HeroPalette(dark).of(Stage.NO_LIVE).container
            for (s in listOf(Stage.COOKING, Stage.NEARLY, Stage.TAKE_OUT)) assertTrue(HeroPalette(dark).of(s).container != none)
        }
    }

    @Test fun colour_roles_in_both_themes() {
        for ((name, s) in listOf("light" to LightScheme, "dark" to DarkScheme)) {
            for ((bgName, bg) in listOf("background" to s.background, "surface" to s.surface, "container" to s.surfaceContainer, "containerHigh" to s.surfaceContainerHigh)) {
                check("$name onSurface on $bgName", s.onSurface, bg)
                check("$name onSurfaceVariant on $bgName", s.onSurfaceVariant, bg)
                check("$name secondary on $bgName", s.secondary, bg)
                check("$name error on $bgName", s.error, bg)
                check("$name tertiary on $bgName", s.tertiary, bg)
                check("$name outline on $bgName (non-text, 3:1)", s.outline, bg, 3.0)
            }
            check("$name button", s.onPrimary, s.primary)
            check("$name selected chip", s.onSecondaryContainer, s.secondaryContainer)
            check("$name primary container", s.onPrimaryContainer, s.primaryContainer)
            check("$name error container", s.onErrorContainer, s.errorContainer)
            check("$name tertiary container", s.onTertiaryContainer, s.tertiaryContainer)
            check("$name on error", s.onError, s.error)
            check("$name on secondary", s.onSecondary, s.secondary)
            check("$name on tertiary", s.onTertiary, s.tertiary)
        }
    }
}
