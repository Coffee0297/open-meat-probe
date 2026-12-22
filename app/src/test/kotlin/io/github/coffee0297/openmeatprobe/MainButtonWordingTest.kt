package io.github.coffee0297.openmeatprobe

import android.app.Application
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.shots.ROAST_PLAN
import io.github.coffee0297.openmeatprobe.shots.script
import io.github.coffee0297.openmeatprobe.ui.screens.LiveScreen
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The normal main button of the Cook tab: food that is not meat is "taken out", meat is "the meat is out". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ServiceTestApp::class)
class MainButtonWordingTest {
    @get:Rule val rule = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>() as OpenMeatProbeApp

    private fun showButton(plan: CookPlan, lang: String) {
        RuntimeEnvironment.setQualifiers(lang)
        val s = script(plan) { cookFor(40) }          // cooking, no alarm yet: the normal main button
        app.container = AppContainer(app, s.controller)
        rule.setContent { OpenMeatProbeTheme { LiveScreen(s.state, TempUnit.C, {}, {}, {}) } }
    }

    @Test fun bread_shows_taget_ud_on_the_main_button() {
        showButton(CookPlan(goalC = 50.0, foodId = "other_rye_bread"), "da")
        rule.onNodeWithTag("mark_pulled").assertTextEquals("Taget ud")
    }

    @Test fun bread_shows_its_out_in_english() {
        showButton(CookPlan(goalC = 50.0, foodId = "other_rye_bread"), "en")
        rule.onNodeWithTag("mark_pulled").assertTextEquals("It's out")
    }

    @Test fun a_roast_still_shows_the_meat_wording() {
        showButton(ROAST_PLAN, "da")
        rule.onNodeWithTag("mark_pulled").assertTextEquals("Kødet er taget ud")
    }
}
