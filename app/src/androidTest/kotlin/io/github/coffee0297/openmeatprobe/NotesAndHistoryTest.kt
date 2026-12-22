package io.github.coffee0297.openmeatprobe

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.coffee0297.openmeatprobe.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Chart, notes and history in the real UI. Needs a device or emulator. */
@RunWith(AndroidJUnit4::class)
class NotesAndHistoryTest {
    @get:Rule(order = 0) val language = LanguageRule(AppLanguage.ENGLISH)
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    @After fun stop() { rule.activity.container.controller.disconnect() }

    private fun waitForReading() = rule.waitUntil(timeoutMillis = 15_000) {
        rule.onAllNodes(hasTestTag("core_temp") and hasText("°", substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun simulated_cook_shows_the_chart_and_a_pinned_note() {
        rule.onNodeWithTag("start_simulated").performClick()
        waitForReading()
        rule.onNodeWithTag("cook_chart").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("add_note").performScrollTo().performClick()
        rule.onNodeWithTag("note_chip_2").performClick() // "Turned"
        rule.onNodeWithTag("note_save").performClick()
        rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodesWithTag("note_row").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("note_row").performScrollTo().assertIsDisplayed()
        rule.onNode(hasTestTag("note_row") and hasText("Turned", substring = true)).assertIsDisplayed()
        // a typed note
        rule.onNodeWithTag("add_note").performScrollTo().performClick()
        rule.onNodeWithTag("note_text").performTextInput("Probe moved")
        rule.onNodeWithTag("note_save").performClick()
        rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodesWithTag("note_row").fetchSemanticsNodes().size == 2 }
        rule.onNode(hasTestTag("note_row") and hasText("Probe moved", substring = true)).performScrollTo().assertIsDisplayed()
        // the chart's description now mentions the note
        rule.onNode(hasTestTag("cook_chart")).assertContentDescriptionContains("2 notes", substring = true)
        // tapping the row opens the note
        rule.onNode(hasTestTag("note_row") and hasText("Turned", substring = true)).performClick()
        rule.onNodeWithTag("note_view_text").assertIsDisplayed()
        rule.onNodeWithTag("note_view_close").performClick()
        // simulated cooks are not stored
        assertTrue(runBlocking { rule.activity.container.db.cooks().openCook() } == null)
    }

    @Test fun history_shows_its_empty_state() {
        val stored = runBlocking { rule.activity.container.db.cooks().openCook() }
        assumeTrue("needs a device without saved cooks", stored == null && runBlocking { rule.activity.container.db.cooks().summaries().let { it.first() } }.isEmpty())
        rule.onNodeWithTag("open_history").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodesWithTag("history_empty").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("history_empty").assertIsDisplayed()
    }
}
