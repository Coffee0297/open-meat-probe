package io.github.coffee0297.openmeatprobe

import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.coffee0297.openmeatprobe.ui.MainActivity
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.screens.StartScreen
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme
import io.github.coffee0297.openmeatprobe.core.TempUnit
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Language: the app starts in Danish whatever the phone says, and Settings switches it. */
@RunWith(AndroidJUnit4::class)
class DanishLocaleTest {
    @get:Rule(order = 0) val language = LanguageRule(null) // no stored choice: an install from before the setting
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    private val target get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun without_a_choice_the_app_is_danish_even_on_an_english_phone() {
        // the emulator's own language is English
        assertEquals("en", android.content.res.Resources.getSystem().configuration.locales[0].language)
        rule.onNodeWithText("Prøv med et simuleret termometer").assertIsDisplayed()
        rule.onNodeWithText("Forbind termometer").assertIsDisplayed()
        assertEquals("da", rule.activity.resources.configuration.locales[0].language)
        assertEquals("5,4°", Format.delta(5.4, TempUnit.C)) // Danish decimal comma
    }

    @Test fun the_settings_choice_switches_the_language_and_is_kept() {
        rule.onNodeWithTag("open_settings_start").performClick()
        rule.onNodeWithTag("language_en").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 10_000) { LanguageStore.get(target) == AppLanguage.ENGLISH }
        rule.waitUntil(timeoutMillis = 10_000) { rule.activity.resources.configuration.locales[0].language == "en" }
        rule.onNodeWithTag("language_en").assertIsDisplayed()
        assertEquals("5.4°", Format.delta(5.4, TempUnit.C))
        // and back to the phone's language and to Danish
        rule.onNodeWithTag("language_system").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 10_000) { LanguageStore.get(target) == AppLanguage.SYSTEM }
        rule.onNodeWithTag("language_da").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 10_000) { rule.activity.resources.configuration.locales[0].language == "da" }
    }

    @Test fun a_wrapped_context_follows_the_choice() {
        LanguageStore.set(target, AppLanguage.ENGLISH)
        assertEquals("Try with a simulated thermometer", LanguageStore.wrap(target).getString(R.string.try_simulated))
        LanguageStore.set(target, AppLanguage.DANISH)
        assertEquals("Prøv med et simuleret termometer", LanguageStore.wrap(target).getString(R.string.try_simulated))
        LanguageStore.set(target, AppLanguage.SYSTEM)
        assertEquals("Try with a simulated thermometer", LanguageStore.wrap(target).getString(R.string.try_simulated))
    }
}
