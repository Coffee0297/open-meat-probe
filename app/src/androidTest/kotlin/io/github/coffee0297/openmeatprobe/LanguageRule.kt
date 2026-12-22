package io.github.coffee0297.openmeatprobe

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** Sets the app language before the activity of the test starts (rule order 0) and puts the old choice back afterwards. */
class LanguageRule(private val language: AppLanguage? = AppLanguage.ENGLISH) : TestWatcher() {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var before: AppLanguage? = null

    override fun starting(description: Description) {
        before = context.getSharedPreferences("language", 0).getString("choice", null)?.let(AppLanguage::parse)
        LanguageStore.set(context, language)
    }

    override fun finished(description: Description) { LanguageStore.set(context, before) }
}
