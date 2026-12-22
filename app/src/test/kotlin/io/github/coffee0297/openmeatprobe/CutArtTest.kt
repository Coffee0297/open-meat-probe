package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.ui.CutArt
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CutArtTest {
    @Test fun every_catalogue_illustration_key_resolves_to_a_drawable() {
        for (c in Presets.all) assertNotNull("no drawable for ${c.id} (${c.illustration})", CutArt.res(c.illustration))
    }

    @Test fun no_drawable_is_unused() {
        val used = Presets.all.map { it.illustration }.toSet()
        assertTrue("unused: ${CutArt.keys - used}", CutArt.keys.all { it in used })
    }
}
