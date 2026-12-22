package io.github.coffee0297.openmeatprobe

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.coffee0297.openmeatprobe.service.AlarmPlayer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ServiceTestApp::class)
class AlarmPlayerTest {
    private class Recording(var toneFails: Boolean = false, var vibrationFails: Boolean = false) :
        AlarmPlayer(ApplicationProvider.getApplicationContext<Application>()) {
        val calls = ArrayList<String>()
        override fun vibrate(loop: Boolean) { calls += "vibrate"; if (vibrationFails) throw IllegalStateException("no vibrator") }
        override fun playTone(loop: Boolean) { calls += "tone"; if (toneFails) throw UnsupportedOperationException("no audio") }
        override fun playRingtone(loop: Boolean) { calls += "ringtone" }
    }

    @Test fun vibration_starts_first_and_the_tone_follows() {
        val p = Recording(); p.start(true)
        assertEquals(listOf("vibrate", "tone"), p.calls)
    }

    @Test fun when_the_audio_path_throws_the_vibration_has_started_and_the_alarm_ringtone_takes_over() {
        val p = Recording(toneFails = true); p.start(true)
        assertEquals(listOf("vibrate", "tone", "ringtone"), p.calls)
    }

    @Test fun a_failing_vibration_does_not_stop_the_sound() {
        val p = Recording(vibrationFails = true); p.start(false)
        assertEquals(listOf("vibrate", "tone"), p.calls)
    }

    @Test fun the_real_audio_path_failing_in_a_test_environment_never_escapes_and_stop_is_safe() {
        val p = AlarmPlayer(ApplicationProvider.getApplicationContext<Application>())
        p.start(true); p.stop(); p.stop()
    }
}
