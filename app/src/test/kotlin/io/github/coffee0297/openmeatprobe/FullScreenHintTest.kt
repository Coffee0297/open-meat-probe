package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ui.FullScreenHint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FullScreenHintTest {
    @Test fun older_android_never_shows_the_card() {
        assertFalse(FullScreenHint.showInSettings(sdkInt = 33, allowed = false))
        assertFalse(FullScreenHint.showOnLive(sdkInt = 33, allowed = false, seen = false))
    }

    @Test fun android_14_without_permission_shows_it_in_settings_always_and_on_the_live_screen_once() {
        assertTrue(FullScreenHint.showInSettings(sdkInt = 34, allowed = false))
        assertTrue(FullScreenHint.showOnLive(sdkInt = 34, allowed = false, seen = false))
        assertFalse(FullScreenHint.showOnLive(sdkInt = 34, allowed = false, seen = true))
        assertTrue(FullScreenHint.showInSettings(sdkInt = 36, allowed = false))
    }

    @Test fun with_permission_nothing_is_shown() {
        assertFalse(FullScreenHint.showInSettings(sdkInt = 34, allowed = true))
        assertFalse(FullScreenHint.showOnLive(sdkInt = 34, allowed = true, seen = false))
    }
}
