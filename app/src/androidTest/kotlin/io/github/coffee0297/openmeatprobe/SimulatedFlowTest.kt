package io.github.coffee0297.openmeatprobe

import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.coffee0297.openmeatprobe.ui.MainActivity
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real UI against the simulated thermometer. Needs a device or emulator. */
@RunWith(AndroidJUnit4::class)
class SimulatedFlowTest {
    @get:Rule(order = 0) val language = LanguageRule(AppLanguage.ENGLISH)
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    @After fun stop() { rule.activity.container.controller.disconnect() }

    private fun startSimulation() {
        rule.onNodeWithTag("start_simulated").performClick()
        rule.waitUntil(timeoutMillis = 15_000) {
            rule.onAllNodesWithTag("core_temp").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun simulated_thermometer_shows_a_temperature_on_the_live_screen() {
        startSimulation()
        // wait until a real reading (not the "No reading yet" placeholder) is shown
        rule.waitUntil(timeoutMillis = 15_000) {
            rule.onAllNodes(hasTestTag("core_temp") and hasText("°C", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("core_temp").assertIsDisplayed()
    }

    @Test fun diagnostics_shows_the_received_frames() {
        startSimulation()
        rule.onNodeWithTag("tab_thermometer").performClick()
        rule.onNodeWithTag("open_diagnostics").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 15_000) {
            rule.onAllNodesWithTag("frame_row").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("share_diagnostics").assertIsDisplayed()
    }
}
