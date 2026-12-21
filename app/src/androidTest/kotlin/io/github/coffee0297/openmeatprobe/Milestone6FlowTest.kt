package io.github.coffee0297.openmeatprobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.coffee0297.openmeatprobe.ble.SimulatedThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.PasteurCategory
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.data.SWITCHABLE_ALERTS
import io.github.coffee0297.openmeatprobe.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Milestone 6 in the real UI against the simulated thermometer: presets, custom alerts, base controls, probe 2. */
@RunWith(AndroidJUnit4::class)
class Milestone6FlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = rule.activity.container
    private fun str(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    @After fun reset() {
        container.controller.disconnect()
        container.simulatedSpeed = SimulatedThermometerLink.DEFAULT_SPEED
        container.simulatedProbe2 = false
        container.setUnit(TempUnit.C)
        for (k in SWITCHABLE_ALERTS) container.setAlert(k, true)
        container.updatePlan(CookController.DEFAULT_PLAN)
        runBlocking { val dao = container.db.customAlerts(); dao.all().forEach { dao.delete(it.id) } }
    }

    private fun startSimulation(speed: Int = SimulatedThermometerLink.DEFAULT_SPEED) {
        container.simulatedSpeed = speed
        rule.onNodeWithTag("start_simulated").performClick()
        rule.waitUntil(timeoutMillis = 15_000) {
            rule.onAllNodes(hasTestTag("core_temp") and hasText("°", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForText(tag: String, text: String, timeoutMs: Long = 15_000) = rule.waitUntil(timeoutMs) {
        rule.onAllNodes(hasTestTag(tag) and hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun picking_a_preset_changes_the_goal_and_marks_levels_below_the_usda_minimum() {
        startSimulation()
        rule.onNodeWithTag("preset_meat_BEEF").performScrollTo().performClick()
        rule.onNodeWithTag("preset_cut_STEAK").performScrollTo().performClick()
        rule.onNodeWithTag("preset_done_MEDIUM").performScrollTo().performClick()
        rule.waitUntil(5_000) { container.controller.state.value.plan.goalC == 60.0 }
        val plan = container.controller.state.value.plan
        assertEquals(Shape.FLAT, plan.shape)
        assertEquals(PasteurCategory.OTHER_MEAT, plan.category)
        rule.onNodeWithTag("preset_warning").performScrollTo().assertIsDisplayed()
        waitForText("preset_warning", "USDA safe minimum")
        rule.onNodeWithTag("pasteur_card").performScrollTo().assertIsDisplayed()

        // a level at or above the minimum shows no warning
        rule.onNodeWithTag("preset_done_MEDIUM_WELL").performScrollTo().performClick()
        rule.waitUntil(5_000) { container.controller.state.value.plan.goalC == 66.0 }
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("preset_warning").fetchSemanticsNodes().isEmpty() }

        rule.onNodeWithTag("preset_meat_POULTRY").performScrollTo().performClick()
        rule.onNodeWithTag("preset_cut_BREAST").performScrollTo().performClick()
        rule.onNodeWithTag("preset_done_DONE").performScrollTo().performClick()
        rule.waitUntil(5_000) { container.controller.state.value.plan.category == PasteurCategory.POULTRY }
        assertEquals(74.0, container.controller.state.value.plan.goalC!!, 0.0)
        rule.onNodeWithTag("category_OFF").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("pasteur_card").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun a_custom_temperature_alert_fires() {
        startSimulation()
        // the simulated core rises slowly at first, so aim well above it; the alert is armed from the moment it is saved
        val now = container.controller.state.value.cook.probe!!.tempC
        rule.onNodeWithTag("custom_alert_add").performScrollTo().performClick()
        rule.onNodeWithTag("ca_value").performTextClearance()
        rule.onNodeWithTag("ca_value").performTextInput((now + 10).toString())
        rule.onNodeWithTag("ca_label").performTextInput("Glaze it")
        rule.onNodeWithTag("ca_save").performClick()
        rule.waitUntil(170_000) { container.controller.state.value.alarm?.kind == AlertKind.CUSTOM }
        waitForText("alarm_text", "Glaze it")
        rule.onNodeWithTag("alarm_stop").performScrollTo().performClick()
        // it is listed, and can be removed again
        rule.onNodeWithTag("custom_alert_row").performScrollTo().performClick()
        rule.onNodeWithTag("ca_delete").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("custom_alert_row").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun toggling_the_base_sound_is_confirmed_by_the_thermometer() {
        startSimulation()
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("base_sound").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("base_sound").performScrollTo().performClick()
        waitForText("base_note_SOUND", str(R.string.base_note_confirmed))
        assertTrue(container.controller.state.value.cook.base!!.sound)
        // the timer: set a value, start it
        rule.onNodeWithTag("base_timer_value").performScrollTo().performTextInput("90")
        rule.onNodeWithTag("base_timer_set").performScrollTo().performClick()
        waitForText("base_note_TIMER_VALUE", str(R.string.base_note_confirmed))
        assertEquals(90, container.controller.state.value.cook.base!!.timerSec)
    }

    @Test fun probe_2_is_shown_logged_and_its_setpoint_is_confirmed() {
        container.simulatedProbe2 = true
        startSimulation()
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("probe2_card").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("probe2_card").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("variant_hint").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("probe2_up").performScrollTo().performClick()
        waitForText("probe2_note", str(R.string.setpoint_note_confirmed, "61°C"))
        rule.waitUntil(15_000) { container.controller.state.value.samples2.size >= 2 }
        assertEquals(2, container.controller.state.value.cook.base?.probeCount)
        // probe 1 stays the one the plan and ETA follow
        assertEquals(1, container.controller.state.value.cook.probe?.probe)
    }
}
