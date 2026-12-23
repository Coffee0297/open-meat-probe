package io.github.coffee0297.openmeatprobe

import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.collectAsState
import androidx.test.core.app.ApplicationProvider
import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.CookState
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.InFrame
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.PendingSetpoint
import io.github.coffee0297.openmeatprobe.core.PlanResult
import io.github.coffee0297.openmeatprobe.core.SetpointState
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.ui.screens.PlanTab
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The "Use this plan" button and the line about what the thermometer does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ServiceTestApp::class, qualifiers = "da")
class PlanApplyUiTest {
    @get:Rule val rule = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>() as OpenMeatProbeApp
    private var applied = 0
    private val link = FakeLink(Clock { 0L })
    private lateinit var controller: CookController

    private fun show(plan: CookPlan, unit: TempUnit = TempUnit.C, state: ControllerState? = null, connect: Boolean = false) {
        controller = CookController(
            scope = CoroutineScope(Job() + Dispatchers.Unconfined), store = MemoryStore(),
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = link
                override fun simulated(): ThermometerLink = link
            },
            wallClock = Clock { 0L }, plan = plan, holdFirstFrame = false,
        )
        if (connect) { controller.connect("AA"); link.emit(probeFrame(20, 75)) }
        app.container = AppContainer(app, controller)
        rule.setContent { OpenMeatProbeTheme { PlanTab(state ?: controller.state.collectAsState().value, unit, onApplied = { applied++ }) } }
    }

    private val plan get() = controller.state.value.plan
    private val goal50 = CookPlan(goalC = 50.0)

    private fun press() { rule.onNodeWithTag("use_plan").performClick(); rule.waitForIdle() }
    private fun typeGoal(text: String) {
        rule.onNodeWithTag("plan_goal").performTextClearance()
        rule.onNodeWithTag("plan_goal").performTextInput(text)
    }

    @Test fun apply_turns_following_on_sends_and_leaves() {
        show(goal50, connect = true)
        press()
        assertTrue(plan.autoSend)
        assertEquals(1, applied)
        assertEquals(50 + 50, link.writesOfType(0x01).single()[7].toInt() and 0xff)
    }

    @Test fun choosing_a_food_and_a_doneness_turns_following_on() {
        show(CookPlan())
        rule.onNodeWithTag("preset_open").performScrollTo().performClick()
        rule.onNodeWithTag("food_search").performTextInput("bøf")
        rule.onNodeWithTag("food_row_beef_steak").performClick()
        rule.onNodeWithTag("food_level_medium_rare").performClick()
        rule.waitForIdle()
        assertTrue(plan.autoSend)
    }

    @Test fun changing_the_doneness_on_the_plan_page_turns_following_on() {
        show(CookPlan(goalC = 56.0, foodId = "beef_steak"))
        rule.onNodeWithTag("preset_level_medium").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(plan.autoSend)
    }

    @Test fun cook_again_turns_following_on() {
        show(CookPlan())
        app.container.cookAgain(
            io.github.coffee0297.openmeatprobe.data.CookEntity(
                startMs = 0, simulated = false, ovenC = null, goalC = 56.0, shape = "ROUND", weightKg = null, thicknessCm = null,
                rest = null, category = "OFF", foodId = "beef_steak", phase = "DONE", pullT = null, pullC = null, pullRise = null,
                peakC = null, riseC = null,
            ),
        )
        assertTrue(plan.autoSend)
    }

    @Test fun apply_commits_the_number_still_being_typed() {
        show(goal50, connect = true)
        rule.onNodeWithTag("plan_goal").performScrollTo()
        rule.mainClock.autoAdvance = false     // the 1.5 s idle commit must not do it for us
        typeGoal("57")
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithTag("use_plan").performClick()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(57.0, plan.goalC!!, 0.0)
        assertTrue(plan.autoSend)
        assertEquals(57 + 50, link.writesOfType(0x01).last()[7].toInt() and 0xff)
        assertEquals(1, applied)
    }

    @Test fun an_invalid_number_shows_the_error_and_stays() {
        show(goal50)
        rule.onNodeWithTag("plan_goal").performScrollTo()
        rule.mainClock.autoAdvance = false
        typeGoal("999")
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithTag("use_plan").performClick()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("Skriv en værdi mellem", substring = true).assertExists()
        assertFalse(plan.autoSend)
        assertEquals(0, applied)
    }

    @Test fun without_a_goal_the_button_is_disabled_and_there_is_no_line() {
        show(CookPlan())
        rule.onNodeWithTag("use_plan").assertIsNotEnabled()
        rule.onNodeWithTag("plan_status").assertDoesNotExist()
    }

    @Test fun a_temperature_typed_on_an_empty_plan_can_be_used_at_once() {
        show(CookPlan())
        rule.onNodeWithTag("plan_goal").performScrollTo()
        rule.mainClock.autoAdvance = false
        typeGoal("65")
        rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithTag("use_plan").assertIsEnabled()
        rule.onNodeWithTag("use_plan").performClick()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(65.0, plan.goalC!!, 0.0)
        assertEquals(1, applied)
    }

    private fun line(
        follow: Boolean, heard: Int?, pending: SetpointState? = null, unit: TempUnit = TempUnit.C, en: Boolean = false,
        link: LinkState = if (heard == null) LinkState.DISCONNECTED else LinkState.CONNECTED, phase: Phase = Phase.COOKING,
        sound: Boolean = true, changed: Boolean = false,
    ): String {
        if (en) RuntimeEnvironment.setQualifiers("en")
        val p = CookPlan(goalC = 50.0, autoSend = follow)
        val s = ControllerState(
            plan = p, baseTargetC = heard, link = link, changedOnBase = changed,
            cook = CookState(
                phase = phase, plan = PlanResult(null, 50.0, 0.0), pendingSetpoint = pending?.let { PendingSetpoint(50, 0, it) },
                base = Frames.parseFrame(baseFrame(sound = sound)) as InFrame.Base,
            ),
        )
        show(p, unit, state = s)
        val n = rule.onNodeWithTag("plan_status").fetchSemanticsNode()
        assertEquals(androidx.compose.ui.semantics.LiveRegionMode.Polite, n.config[androidx.compose.ui.semantics.SemanticsProperties.LiveRegion])
        return n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString { it.text }
    }

    @Test fun line_waiting() = assertEquals("Venter på termometeret …", line(true, null, link = LinkState.CONNECTED))
    @Test fun line_sound_off() = assertEquals("Termometeret er sat til 50°, men lyden er slået fra.", line(true, 50, sound = false))
    @Test fun line_resting() = assertEquals("Maden hviler. Temperaturen sendes ved næste stegning.", line(true, 60, phase = Phase.RESTING))
    @Test fun line_changed_on_the_thermometer() =
        assertEquals("Temperaturen blev ændret på termometeret. Planen følges ikke længere.", line(false, 60, changed = true))
    @Test fun line_done_and_the_button_starts_a_new_cook() {
        assertEquals("Den forrige stegning er færdig.", line(true, 50, phase = Phase.DONE))
        rule.onNodeWithText("Start ny stegning").assertExists()
    }

    @Test fun an_invalid_field_out_of_view_is_scrolled_to_and_focused() {
        show(goal50)
        rule.onNodeWithTag("plan_goal").performScrollTo()
        typeGoal("999")
        rule.onNodeWithTag("plan_weight").performScrollTo().performClick()
        rule.onNodeWithTag("rest_wrapped").performScrollTo()
        rule.onNodeWithTag("plan_goal").assertIsNotDisplayed()
        press()
        rule.onNodeWithTag("plan_goal").assertIsDisplayed().assertIsFocused()
        assertEquals(0, applied)
    }

    @Test fun line_confirmed() = assertEquals("Termometeret bipper ved 50°", line(true, 50))
    @Test fun line_sending() = assertEquals("Sender 50° til termometeret …", line(true, 60, SetpointState.SENT))
    @Test fun line_not_confirmed() = assertEquals("Termometeret har ikke bekræftet 50°. Det bipper ved 60°.", line(true, 60, SetpointState.SILENT))
    @Test fun line_not_connected() = assertEquals("50° sendes, når termometeret er forbundet.", line(true, null))
    @Test fun line_follow_off() = assertEquals("Termometeret står på 60°. Tryk på Brug planen for at sende 50°.", line(false, 60))
    @Test fun line_follow_off_not_connected() = assertEquals("Tryk på Brug planen, så sendes 50°, når termometeret er forbundet.", line(false, null))
    @Test fun line_in_fahrenheit_and_english() = assertEquals("The thermometer is set to 140°. Tap Use this plan to send 122°.", line(false, 60, unit = TempUnit.F, en = true))
}
