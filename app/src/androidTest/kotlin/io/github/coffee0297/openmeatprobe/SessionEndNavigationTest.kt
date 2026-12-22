package io.github.coffee0297.openmeatprobe

import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.coffee0297.openmeatprobe.ui.MainActivity
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The session ends (Disconnect in the notification) while Settings or Diagnostics is open: Back must not land on a dead live screen. */
@RunWith(AndroidJUnit4::class)
class SessionEndNavigationTest {
    @get:Rule(order = 0) val language = LanguageRule(AppLanguage.ENGLISH)
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    @After fun stop() { rule.activity.container.controller.disconnect() }

    @Test fun back_from_settings_after_the_session_ended_goes_to_the_start_screen() {
        rule.onNodeWithTag("start_simulated").performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("tab_thermometer").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tab_thermometer").performClick()
        rule.onNodeWithTag("open_settings").performScrollTo().performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("unit_f").fetchSemanticsNodes().isNotEmpty() }
        // what the notification's Disconnect action does
        rule.activity.runOnUiThread { rule.activity.container.controller.disconnect() }
        rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("start_simulated").fetchSemanticsNodes().isNotEmpty() }
        assert(rule.onAllNodesWithTag("core_temp").fetchSemanticsNodes().isEmpty())
    }
}
