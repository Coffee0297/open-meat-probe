package io.github.coffee0297.openmeatprobe

import android.app.Application
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.test.core.app.ApplicationProvider
import io.github.coffee0297.openmeatprobe.ui.AppRoot
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A second tap on a back control while the page is leaving must not pop the page under it (an empty screen). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ServiceTestApp::class, qualifiers = "da")
class BackTwiceUiTest {
    @get:Rule val rule = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    private val back get() = hasContentDescription(app.getString(R.string.back))

    private fun start() {
        rule.setContent { OpenMeatProbeTheme { AppRoot(alarmOpens = 0, freshLaunch = false) } }
        rule.waitForIdle()
    }

    private fun open(tag: String) {
        rule.onNodeWithTag(tag).performScrollTo().performClick()
        rule.waitForIdle()
    }

    /** Taps [control] twice within one frame of the exit animation. */
    private fun twice(control: SemanticsMatcher) {
        rule.mainClock.autoAdvance = false
        rule.onNode(control).performClick()
        rule.mainClock.advanceTimeByFrame()
        rule.onNode(control).performClick()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    private fun onStart() { rule.onNodeWithTag("open_plan").assertExists() }

    @Test fun plan_back() { start(); open("open_plan"); twice(hasTestTag("plan_back")); onStart() }
    @Test fun plan_apply() { start(); open("open_plan"); twice(hasTestTag("use_plan")); onStart() }
    @Test fun history_back() { start(); open("open_history"); twice(back); onStart() }
    @Test fun settings_back() { start(); open("open_settings_start"); twice(back); onStart() }
    @Test fun troubleshooting_back() {
        start(); open("open_settings_start"); open("settings_diagnostics"); twice(back)
        rule.onNodeWithTag("settings_diagnostics").assertExists()
    }
}
