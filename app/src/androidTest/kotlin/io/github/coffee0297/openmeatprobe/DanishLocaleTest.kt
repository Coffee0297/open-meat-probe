package io.github.coffee0297.openmeatprobe

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.coffee0297.openmeatprobe.ui.screens.StartScreen
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The start screen follows the language: with a Danish configuration it shows the Danish wording. */
@RunWith(AndroidJUnit4::class)
class DanishLocaleTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun localized(tag: String): Context {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(Locale.forLanguageTag(tag))
        return base.createConfigurationContext(cfg)
    }

    private fun show(ctx: Context) = rule.setContent {
        CompositionLocalProvider(LocalContext provides ctx, LocalActivityResultRegistryOwner provides rule.activity) {
            OpenMeatProbeTheme { StartScreen(false, {}, {}, {}, {}, {}, {}) }
        }
    }

    @Test fun start_screen_is_danish_in_a_danish_locale() {
        val da = localized("da-DK")
        assertEquals("Prøv med et simuleret termometer", da.getString(R.string.try_simulated))
        show(da)
        rule.onNodeWithText("Prøv med et simuleret termometer").assertIsDisplayed()
        rule.onNodeWithText("Forbind termometer").assertIsDisplayed()
    }

    @Test fun start_screen_is_english_by_default() {
        show(localized("en-US"))
        rule.onNodeWithText("Try with a simulated thermometer").assertIsDisplayed()
    }
}
