package io.github.coffee0297.openmeatprobe

import androidx.compose.ui.test.assertCountEquals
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
    @get:Rule(order = 0) val language = LanguageRule(AppLanguage.ENGLISH)
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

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

    private fun openPicker() {
        rule.onNodeWithTag("tab_plan").performClick()
        rule.onNodeWithTag("preset_open").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("food_search").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun search(q: String) { rule.onNodeWithTag("food_search").performTextInput(q) }

    private fun plan() = container.controller.state.value.plan

    @Test fun choosing_flaeskesteg_by_search_without_the_special_letters() {
        startSimulation()
        openPicker()
        search("flaeskesteg")
        rule.onNodeWithTag("food_row_pork_flaeskesteg").assertIsDisplayed()
        rule.onAllNodesWithTag("food_row_beef_steak").assertCountEquals(0)
        rule.onNodeWithTag("food_row_pork_flaeskesteg").performClick()
        rule.waitUntil(5_000) { plan().foodId == "pork_flaeskesteg" }
        assertEquals(65.0, plan().goalC!!, 0.0)
        assertEquals(Shape.OBLONG, plan().shape)
        assertEquals(PasteurCategory.OTHER_MEAT, plan().category)
        rule.onAllNodesWithTag("food_search").assertCountEquals(0)
        rule.onAllNodesWithTag("preset_warning").assertCountEquals(0)
        rule.onNodeWithTag("tab_steg").performClick()
        rule.onNodeWithTag("pasteur_card").performScrollTo().assertIsDisplayed()

        // the picked cut is on top of the list next time
        openPicker()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("food_recent_pork_flaeskesteg").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("food_recent_pork_flaeskesteg").assertIsDisplayed()
        rule.onNodeWithTag("food_close").performClick()
    }

    @Test fun finds_a_cut_by_its_danish_and_english_names_and_has_group_headings() {
        startSimulation()
        openPicker()
        search("kaeber")
        rule.onNodeWithTag("food_row_beef_cheeks").assertIsDisplayed()
        rule.onAllNodesWithTag("food_row_beef_steak").assertCountEquals(0)
        rule.onNodeWithTag("food_search").performTextClearance()
        search("salmon")
        rule.onNodeWithTag("food_row_fish_salmon").assertIsDisplayed()
        rule.onNodeWithTag("food_search").performTextClearance()
        search("xyzxyz")
        rule.onNodeWithTag("food_no_results").assertIsDisplayed()
        rule.onNodeWithTag("food_close").performClick()
    }

    @Test fun duck_breast_levels_below_the_poultry_limit_are_marked_and_beef_gets_only_a_note() {
        startSimulation()
        openPicker(); search("andebryst")
        rule.onNodeWithTag("food_row_poultry_duck_breast").performClick()
        rule.onNodeWithTag("food_level_medium").performClick()
        rule.waitUntil(5_000) { plan().goalC == 62.0 }
        assertEquals(PasteurCategory.POULTRY, plan().category)
        rule.onNodeWithTag("preset_warning").performScrollTo().assertIsDisplayed()
        waitForText("preset_warning", "poultry")
        rule.onNodeWithTag("preset_level_done").performScrollTo().performClick()
        rule.waitUntil(5_000) { plan().goalC == 75.0 }
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("preset_warning").fetchSemanticsNodes().isEmpty() }

        openPicker(); search("bof")
        rule.onNodeWithTag("food_row_beef_steak").performClick()
        rule.onNodeWithTag("food_level_medium_rare").performClick()
        rule.waitUntil(5_000) { plan().goalC == 56.0 }
        rule.onAllNodesWithTag("preset_warning").assertCountEquals(0)
        rule.onNodeWithTag("preset_note").performScrollTo().assertIsDisplayed()
        waitForText("preset_note", "USDA")

        // typing a temperature by hand is still possible
        rule.onNodeWithTag("plan_goal").performScrollTo().performTextClearance()
        rule.onNodeWithTag("plan_goal").performTextInput("63")
        rule.waitUntil(5_000) { plan().goalC == 63.0 }
        assertEquals("beef_steak", plan().foodId)
    }

    @Test fun bread_shows_only_the_target_and_other_foods_bring_the_oven_field_back() {
        startSimulation()
        openPicker(); search("rugbrod")
        rule.onNodeWithTag("food_row_other_rye_bread").performClick()
        rule.waitUntil(5_000) { plan().foodId == "other_rye_bread" }
        assertEquals(97.0, plan().goalC!!, 0.0)
        assertEquals(null, plan().ovenC)
        rule.onAllNodesWithTag("plan_oven").assertCountEquals(0)
        rule.onAllNodesWithTag("plan_weight").assertCountEquals(0)
        rule.onAllNodesWithTag("plan_thickness").assertCountEquals(0)
        rule.onAllNodesWithTag("rest_foil").assertCountEquals(0)
        rule.onNodeWithTag("plan_goal").performScrollTo().assertIsDisplayed()
        waitForText("plan_hint", "no time estimate")

        openPicker(); search("kyllingebryst")
        rule.onNodeWithTag("food_row_poultry_chicken_breast").performClick()
        rule.waitUntil(5_000) { plan().foodId == "poultry_chicken_breast" }
        assertEquals(PasteurCategory.POULTRY, plan().category)
        rule.onNodeWithTag("plan_oven").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("category_OFF").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("pasteur_card").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun a_custom_temperature_alert_fires() {
        startSimulation()
        // the simulated core rises slowly at first, so aim well above it; the alert is armed from the moment it is saved
        val now = container.controller.state.value.cook.probe!!.tempC
        rule.onNodeWithTag("tab_thermometer").performClick()
        rule.onNodeWithTag("custom_alert_add").performScrollTo().performClick()
        rule.onNodeWithTag("ca_value").performTextClearance()
        rule.onNodeWithTag("ca_value").performTextInput((now + 10).toString())
        rule.onNodeWithTag("ca_label").performTextInput("Glaze it")
        rule.onNodeWithTag("ca_save").performClick()
        rule.waitUntil(170_000) { container.controller.state.value.alarm?.kind == AlertKind.CUSTOM }
        rule.onNodeWithTag("tab_steg").performClick()
        waitForText("alarm_text", "Glaze it")
        rule.onNodeWithTag("alarm_stop").performScrollTo().performClick()
        rule.onNodeWithTag("tab_thermometer").performClick()
        // it is listed, and can be removed again
        rule.onNodeWithTag("custom_alert_row").performScrollTo().performClick()
        rule.onNodeWithTag("ca_delete").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("custom_alert_row").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun toggling_the_base_sound_is_confirmed_by_the_thermometer() {
        startSimulation()
        rule.onNodeWithTag("tab_thermometer").performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("base_sound").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("base_sound").performScrollTo().performClick()
        waitForText("base_note_SOUND", str(R.string.base_note_confirmed))
        assertTrue(container.controller.state.value.cook.base!!.sound)
    }

    @Test fun probe_2_is_shown_logged_and_its_setpoint_is_confirmed() {
        container.simulatedProbe2 = true
        startSimulation()
        rule.onNodeWithTag("tab_thermometer").performClick()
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
