package io.github.coffee0297.openmeatprobe

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.test.core.app.ApplicationProvider
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.data.ReadingEntity
import io.github.coffee0297.openmeatprobe.ui.AppRoot
import io.github.coffee0297.openmeatprobe.ui.Permissions
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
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
    @Test fun detail_back() {
        val dao = (app as ServiceTestApp).container.db.cooks()
        // the list only shows cooks with a reading
        kotlin.concurrent.thread {
            kotlinx.coroutines.runBlocking {
                val id = dao.insertCook(CookEntity(startMs = 1L, title = "Steg", phase = "DONE", ended = true))
                dao.insertReadings(listOf(ReadingEntity(cookId = id, t = 0.0, c = 20.0)))
            }
        }.join()
        start(); open("open_history")
        // Room answers on its own thread: let the main looper take the result
        rule.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); rule.onAllNodesWithTag("history_row").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("history_row").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("history_row").assertDoesNotExist()
        twice(back)
        rule.onNodeWithTag("history_row").assertExists()
    }

    @Test fun scan_back() {
        shadowOf(app).grantPermissions(*Permissions.connect())
        start(); open("connect")
        rule.onNodeWithTag("open_plan").assertDoesNotExist()
        twice(back)
        onStart()
    }

    @Test fun troubleshooting_back() {
        start(); open("open_settings_start"); open("settings_diagnostics"); twice(back)
        rule.onNodeWithTag("settings_diagnostics").assertExists()
    }
}
