package io.github.coffee0297.openmeatprobe

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** values-da must have exactly the keys of values (lint also fails the build on MissingTranslation). */
class TranslationParityTest {
    private val key = Regex("""<(string|plurals) name="(\w+)"""")
    private fun keys(path: String): Set<String> {
        val f = listOf(File(path), File("app/$path")).first { it.exists() }
        return key.findAll(f.readText()).map { it.groupValues[1] + ":" + it.groupValues[2] }.toSet()
    }
    private fun placeholders(path: String): Map<String, List<String>> {
        val f = listOf(File(path), File("app/$path")).first { it.exists() }
        val entry = Regex("""name="(\w+)"[^>]*>(.*?)</""", RegexOption.DOT_MATCHES_ALL)
        return entry.findAll(f.readText()).associate { m ->
            m.groupValues[1] to Regex("""%\d\$[sd]""").findAll(m.groupValues[2]).map { it.value }.sorted().toList()
        }
    }

    @Test fun danish_has_every_key_and_nothing_extra() {
        val en = keys("src/main/res/values/strings.xml")
        val da = keys("src/main/res/values-da/strings.xml")
        assertTrue(en.size > 250)
        assertEquals("missing in da", emptySet<String>(), en - da)
        assertEquals("extra in da", emptySet<String>(), da - en)
    }

    @Test fun placeholders_match_between_languages() {
        val en = placeholders("src/main/res/values/strings.xml")
        val da = placeholders("src/main/res/values-da/strings.xml")
        for ((k, v) in en) if (v.isNotEmpty()) assertEquals(k, v.toSet(), da[k]?.toSet())
    }
}
