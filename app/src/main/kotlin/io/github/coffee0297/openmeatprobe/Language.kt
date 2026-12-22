package io.github.coffee0297.openmeatprobe

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/** The language choice in Settings. A missing choice (every install before this setting existed) is Danish. */
enum class AppLanguage(val stored: String) {
    DANISH("da"), ENGLISH("en"), SYSTEM("system");

    companion object {
        val DEFAULT = DANISH
        fun parse(stored: String?): AppLanguage = entries.firstOrNull { it.stored == stored } ?: DEFAULT
    }
}

/** Pure part of the language handling (unit tested without Android). */
object LanguagePolicy {
    val DANISH: Locale = Locale.forLanguageTag("da-DK")
    val ENGLISH: Locale = Locale.forLanguageTag("en")

    /** The locale for [language]; [phone] is the phone's own language. */
    fun locale(language: AppLanguage, phone: Locale): Locale = when (language) {
        AppLanguage.DANISH -> DANISH
        AppLanguage.ENGLISH -> ENGLISH
        AppLanguage.SYSTEM -> phone
    }
}

/**
 * The app's own language switch, the same on every Android version from 26. The choice lives in SharedPreferences (not
 * DataStore) because it is read synchronously before the first screen is drawn: no flash of the wrong language. Contexts are
 * wrapped with [wrap] in `attachBaseContext` of the application, the activity and the service, and the JVM default locale
 * follows (number and date formatting).
 */
object LanguageStore {
    private const val PREFS = "language"
    private const val KEY = "choice"

    fun get(context: Context): AppLanguage =
        AppLanguage.parse(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))

    /** Stores the choice; null forgets it (back to the Danish default). */
    fun set(context: Context, language: AppLanguage?) {
        val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (language == null) e.remove(KEY) else e.putString(KEY, language.stored)
        e.commit()
    }

    private fun phoneLocales() = Resources.getSystem().configuration.locales

    /** [base] with the chosen language; also makes it the JVM default locale. */
    fun wrap(base: Context): Context {
        val language = get(base)
        val locale = LanguagePolicy.locale(language, phoneLocales()[0])
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        if (language == AppLanguage.SYSTEM) config.setLocales(phoneLocales()) else config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
