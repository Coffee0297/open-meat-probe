package io.github.coffee0297.openmeatprobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.coffee0297.openmeatprobe.ble.SimulatedThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.data.SWITCHABLE_ALERTS
import io.github.coffee0297.openmeatprobe.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The cook flow in the real UI against the simulated thermometer. Needs a device or emulator. */
@RunWith(AndroidJUnit4::class)
class CookFlowTest {
    @get:Rule(order = 0) val language = LanguageRule(AppLanguage.ENGLISH)
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = rule.activity.container
    private fun str(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    @After fun reset() {
        container.controller.disconnect()
        container.simulatedSpeed = SimulatedThermometerLink.DEFAULT_SPEED
        container.setUnit(TempUnit.C)
        for (k in SWITCHABLE_ALERTS) container.setAlert(k, true)
        container.updatePlan(CookController.DEFAULT_PLAN)
    }

    private fun startSimulation(speed: Int = SimulatedThermometerLink.DEFAULT_SPEED) {
        container.simulatedSpeed = speed
        rule.onNodeWithTag("start_simulated").performClick()
        waitForReading()
    }

    private fun waitForReading() = rule.waitUntil(timeoutMillis = 15_000) {
        rule.onAllNodes(hasTestTag("core_temp") and hasText("°", substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForText(tag: String, text: String, timeoutMs: Long = 15_000) = rule.waitUntil(timeoutMs) {
        rule.onAllNodes(hasTestTag(tag) and hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun pull_alarm_then_the_meat_is_out_then_resting_then_undo() {
        startSimulation(speed = 120)
        // the simulated core rises from 8° to the pull temperature in about 40 s at this speed (the engine reports a lost connection if a frame is more than 90 simulated seconds apart, so the speed stays under 180)
        // the "5 minutes before" notice comes first; wait for the pull alarm itself
        rule.waitUntil(timeoutMillis = 180_000) { container.controller.state.value.alarm?.kind == AlertKind.PULL }
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("alarm_meat_out").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(AlertKind.PULL, container.controller.state.value.alarm?.kind)
        rule.onNodeWithTag("alarm_meat_out").performClick()
        waitForText("hero_lead", str(R.string.lead_resting))
        rule.onNodeWithTag("undo_pull").performScrollTo().assertIsDisplayed()
        assertEquals(Phase.RESTING, container.controller.state.value.cook.phase)
        assertTrue(container.controller.state.value.alarm == null)

        rule.onNodeWithTag("undo_pull").performClick()
        rule.onNodeWithTag("mark_pulled").performScrollTo().assertIsDisplayed()
        assertEquals(Phase.COOKING, container.controller.state.value.cook.phase)
    }

    @Test fun changing_the_alarm_temperature_is_confirmed_by_the_thermometer() {
        startSimulation()
        rule.onNodeWithTag("tab_thermometer").performClick()
        rule.onNodeWithTag("setpoint_up").performScrollTo().performClick()
        // the simulated thermometer starts with its alarm at 75°C; one press of + makes it 76
        waitForText("setpoint_note", str(R.string.setpoint_note_confirmed, "76°C"))
        assertEquals(76, container.controller.state.value.cook.probe?.targetC)
        rule.onNodeWithTag("setpoint").assertIsDisplayed()
    }

    @Test fun plan_accepts_comma_and_updates_the_pull_hint() {
        startSimulation()
        rule.onNodeWithTag("tab_plan").performClick()
        rule.onNodeWithTag("plan_weight").performScrollTo().performTextClearance()
        rule.onNodeWithTag("plan_weight").performTextInput("1,5")
        rule.waitUntil(5_000) { container.controller.state.value.plan.weightKg == 1.5 }
        waitForText("plan_hint", "°")
        assertEquals(1.5, container.controller.state.value.plan.weightKg!!, 0.0)
        rule.onNodeWithTag("shape_flad").performScrollTo().performClick()
        rule.onNodeWithTag("plan_thickness").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("plan_oven").performScrollTo().performTextClearance()
        waitForText("plan_hint", str(R.string.plan_no_oven))
    }

    @Test fun fahrenheit_is_used_in_the_core_temperature() {
        startSimulation()
        rule.onNodeWithTag("tab_thermometer").performClick()
        rule.onNodeWithTag("open_settings").performScrollTo().performClick()
        rule.onNodeWithTag("unit_f").performClick()
        rule.onNodeWithTag("alert_PULL").assertIsDisplayed()
        rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithTag("tab_steg").performClick()
        waitForText("core_temp", "°F")
    }

    @Test fun every_alert_has_a_switch_and_it_can_be_turned_off() {
        startSimulation()
        rule.onNodeWithTag("tab_thermometer").performClick()
        rule.onNodeWithTag("open_settings").performScrollTo().performClick()
        for (k in SWITCHABLE_ALERTS) rule.onNodeWithTag("alert_" + k.name).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("alert_PULL").performScrollTo().performClick()
        rule.waitUntil(5_000) { !pullSwitchOn() }
        // the switch is stored and the others stay on
        assertTrue(runBlocking { container.settings.settings.first().alerts.isEnabled(AlertKind.FIVE_MINUTES) })
    }

    private fun pullSwitchOn() = runBlocking { container.settings.settings.first().alerts.isEnabled(AlertKind.PULL) }

    @Test fun new_cook_asks_for_confirmation() {
        startSimulation()
        rule.waitUntil(15_000) { container.controller.state.value.cook.samples.size >= 2 }
        rule.onNodeWithTag("menu").performClick()
        rule.onNodeWithTag("menu_new_cook").performClick()
        rule.onNodeWithText(str(R.string.cancel)).performClick()
        assertTrue(container.controller.state.value.cook.samples.size >= 2)
        rule.onNodeWithTag("menu").performClick()
        rule.onNodeWithTag("menu_new_cook").performClick()
        rule.onNodeWithTag("new_cook_confirm").performClick()
        rule.waitUntil(5_000) { container.controller.state.value.cook.samples.size <= 1 }
    }
}
