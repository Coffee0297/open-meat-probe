package io.github.coffee0297.openmeatprobe

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageTest {
    @Test fun no_stored_choice_is_danish() {
        assertEquals(AppLanguage.DANISH, AppLanguage.parse(null))
        assertEquals(AppLanguage.DANISH, AppLanguage.DEFAULT)
    }

    @Test fun unknown_stored_text_is_danish() {
        assertEquals(AppLanguage.DANISH, AppLanguage.parse(""))
        assertEquals(AppLanguage.DANISH, AppLanguage.parse("fr"))
    }

    @Test fun every_choice_round_trips() {
        for (l in AppLanguage.entries) assertEquals(l, AppLanguage.parse(l.stored))
    }

    @Test fun danish_and_english_ignore_the_phone_language() {
        val phone = Locale.GERMANY
        assertEquals("da", LanguagePolicy.locale(AppLanguage.DANISH, phone).language)
        assertEquals("DK", LanguagePolicy.locale(AppLanguage.DANISH, phone).country)
        assertEquals("en", LanguagePolicy.locale(AppLanguage.ENGLISH, phone).language)
    }

    @Test fun follow_phone_uses_the_phone_locale() {
        assertEquals(Locale.GERMANY, LanguagePolicy.locale(AppLanguage.SYSTEM, Locale.GERMANY))
        assertEquals(Locale.US, LanguagePolicy.locale(AppLanguage.SYSTEM, Locale.US))
    }
}
