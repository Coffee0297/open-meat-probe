package io.github.coffee0297.openmeatprobe

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import io.github.coffee0297.openmeatprobe.ble.Uuids
import io.github.coffee0297.openmeatprobe.ble.WriteGuard
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.PasteurCategory
import io.github.coffee0297.openmeatprobe.core.PlanField
import io.github.coffee0297.openmeatprobe.core.Sample
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo
import io.github.coffee0297.openmeatprobe.ui.AlertText
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.screens.BigTemp
import io.github.coffee0297.openmeatprobe.ui.theme.HeroColors
import io.github.coffee0297.openmeatprobe.ui.screens.LocalUnit
import io.github.coffee0297.openmeatprobe.ui.screens.PasteurCard
import io.github.coffee0297.openmeatprobe.ui.screens.StepField
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme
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

/** Fahrenheit, alarm wording, the pasteurisation sentence, the typed plan value and the write guard. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ReviewFixesUiTest {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()

    private fun alarm(kind: AlertKind, temp: Int? = null, rise: Double? = null) = AlarmInfo(1, kind, temp, rise)
    private fun lang(tag: String) = RuntimeEnvironment.setQualifiers(tag)

    // ---- 1: Fahrenheit ----

    @Test fun the_big_core_temperature_is_converted_to_fahrenheit() {
        rule.setContent { OpenMeatProbeTheme { BigTemp(50, TempUnit.F, HeroColors(Color.Blue, Color.White)) } }
        rule.onNodeWithTag("core_temp").assertTextEquals("122°F")
    }

    @Test fun the_big_core_temperature_stays_celsius_in_celsius() {
        rule.setContent { OpenMeatProbeTheme { BigTemp(50, TempUnit.C, HeroColors(Color.Blue, Color.White)) } }
        rule.onNodeWithTag("core_temp").assertTextEquals("50°C")
    }

    @Test fun differences_use_the_scale_without_the_offset() {
        assertEquals("7°", Format.delta(4.0, TempUnit.F, 0))
        assertEquals("4°", Format.delta(4.0, TempUnit.C, 0))
        assertEquals("122°", Format.deg(50.0, TempUnit.F))
        assertEquals("122°F", Format.degUnit(50, TempUnit.F))
    }

    @Test fun alarm_texts_show_fahrenheit() {
        lang("en")
        val t = AlertText.text(ctx, alarm(AlertKind.PULL, 50, 4.0), TempUnit.F)
        assertTrue(t, t.contains("122°F"))
        assertTrue(AlertText.title(ctx, alarm(AlertKind.PULL, 50, 4.0), TempUnit.F).contains("122°"))
    }

    // ---- 3, 5: wording ----

    @Test fun the_rest_peak_says_only_that_the_core_stopped_rising_unless_the_goal_was_reached() {
        lang("en")
        val plan = CookPlan(goalC = 54.0, foodId = "beef_roast")
        assertEquals("The core is no longer rising.", AlertText.text(ctx, alarm(AlertKind.REST_PEAK, 52), TempUnit.C, plan))
        assertEquals("The core is no longer rising.", AlertText.text(ctx, alarm(AlertKind.REST_PEAK, 55)))
        assertEquals("The core is no longer rising. The meat is ready.", AlertText.text(ctx, alarm(AlertKind.REST_PEAK, 55), TempUnit.C, plan))
    }

    @Test fun the_rest_peak_warns_under_the_safety_limit_instead_of_saying_ready() {
        lang("en")
        val plan = CookPlan(goalC = 55.0, foodId = "pork_chops")
        val t = AlertText.text(ctx, alarm(AlertKind.REST_PEAK, 56), TempUnit.C, plan)
        assertTrue(t, t.contains("below 63°") && !t.contains("ready"))
    }

    @Test fun the_rest_peak_is_neutral_for_bread_in_both_languages() {
        val plan = CookPlan(goalC = 96.0, foodId = "other_rye_bread")
        lang("en")
        assertEquals("The core is no longer rising. It is ready.", AlertText.text(ctx, alarm(AlertKind.REST_PEAK, 97), TempUnit.C, plan))
        lang("da")
        assertEquals("Kernen stiger ikke længere. Det er klar.", AlertText.text(ctx, alarm(AlertKind.REST_PEAK, 97), TempUnit.C, plan))
        assertEquals("Kernen har toppet, 97°", AlertText.title(ctx, alarm(AlertKind.REST_PEAK, 97), TempUnit.C, plan))
    }

    @Test fun the_connection_card_says_to_turn_bluetooth_on_only_while_it_is_off() {
        lang("da")
        assertEquals("Appen prøver at forbinde igen.", AlertText.text(ctx, alarm(AlertKind.CONNECTION_LOST), TempUnit.C, null, bluetoothOff = false))
        assertEquals("Slå Bluetooth til, så appen kan forbinde igen.", AlertText.text(ctx, alarm(AlertKind.CONNECTION_LOST), TempUnit.C, null, bluetoothOff = true))
        lang("en")
        assertEquals("Turn Bluetooth on so the app can connect again.", AlertText.text(ctx, alarm(AlertKind.CONNECTION_LOST), TempUnit.C, null, bluetoothOff = true))
    }

    @Test fun non_meat_food_never_says_meat() {
        val bread = CookPlan(goalC = 96.0, foodId = "other_rye_bread")
        for (l in listOf("da", "en")) {
            lang(l)
            for (kind in listOf(AlertKind.PULL, AlertKind.FIVE_MINUTES, AlertKind.REST_PEAK)) {
                val t = AlertText.text(ctx, alarm(kind, 96, 3.0), TempUnit.C, bread) + AlertText.title(ctx, alarm(kind, 96, 3.0), TempUnit.C, bread)
                assertFalse("$l $kind: $t", t.contains("kød", ignoreCase = true) || t.contains("meat", ignoreCase = true))
            }
        }
        lang("da"); assertEquals("Taget ud", ctx.getString(R.string.food_is_out))
        lang("en"); assertEquals("It's out", ctx.getString(R.string.food_is_out))
    }

    // ---- 12: the 30 seconds sentence ----

    @Test fun the_30_second_sentence_needs_30_seconds_held_now() {
        lang("en")
        // 40 s at 80 C (enough for poultry), then cooled and hot again for 10 s: the card must not claim 30 s held now
        val hot = (0..4).map { Sample(it * 10.0, 80.0) }
        val cooled = (5..9).map { Sample(it * 10.0, 62.0) }
        val hotAgain = (10..11).map { Sample(it * 10.0, 80.0) }   // hot again for 10 s only
        rule.setContent { OpenMeatProbeTheme { PasteurCard(hot + cooled + hotAgain, PasteurCategory.POULTRY, TempUnit.C) } }
        rule.onNodeWithTag("pasteur_line").assertTextContains("earlier", substring = true)
    }

    // ---- 10: a typed number is saved when the field leaves the screen ----

    @Test fun a_typed_value_is_saved_once_when_the_field_leaves_within_the_typing_delay() {
        var show by mutableStateOf(true)
        val saved = ArrayList<Double?>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            OpenMeatProbeTheme {
                CompositionLocalProvider(LocalUnit provides TempUnit.C) {
                    if (show) StepField("Goal", "°C", 55.0, "goal", PlanField.GOAL, { it }, { it }, 1.0, 55.0) { saved += it }
                }
            }
        }
        rule.onNodeWithTag("goal").performTextClearance()
        rule.onNodeWithTag("goal").performTextInput("63")
        rule.mainClock.advanceTimeBy(300)
        assertTrue("nothing saved before the delay", saved.isEmpty())
        show = false
        rule.mainClock.advanceTimeBy(5000)
        assertEquals(listOf<Double?>(63.0), saved)
    }

    @Test fun a_half_typed_invalid_value_is_not_saved_when_the_field_leaves() {
        var show by mutableStateOf(true)
        val saved = ArrayList<Double?>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            OpenMeatProbeTheme {
                CompositionLocalProvider(LocalUnit provides TempUnit.C) {
                    if (show) StepField("Goal", "°C", 55.0, "goal", PlanField.GOAL, { it }, { it }, 1.0, 55.0) { saved += it }
                }
            }
        }
        rule.onNodeWithTag("goal").performTextClearance()
        rule.onNodeWithTag("goal").performTextInput("6")
        show = false
        rule.mainClock.advanceTimeBy(5000)
        assertTrue(saved.isEmpty())
    }

    // ---- 19: the write guard ----

    private fun frame(type: Int) = Frames.withChecksum(byteArrayOf(0xcc.toByte(), 0xaa.toByte(), 0x0a, type.toByte(), 0, 0, 0, 0, 0))

    @Test fun only_the_frame_types_the_app_sends_pass_the_write_guard() {
        for (type in listOf(0x01, 0x02, 0x0f, 0xbb)) assertTrue("type $type", WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, frame(type)))
        for (type in listOf(0x00, 0x03, 0x04, 0x10, 0xaa, 0xfd, 0xfe, 0xff)) assertFalse("type $type", WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, frame(type)))
        assertFalse(WriteGuard.allowsFrameWrite(Uuids.FIRMWARE_UPDATE_SERVICE, Uuids.COMMAND, frame(0x01)))
        assertTrue(WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, Frames.buildSyncFrame()))
        assertTrue(WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, Frames.buildBaseFrame(300, false, true, false, false)))
        assertTrue(WriteGuard.allowsFrameWrite(Uuids.SERVICE, Uuids.COMMAND, Frames.buildProbeFrame(2, 100, 0, 0, 60.0)))
    }
}
