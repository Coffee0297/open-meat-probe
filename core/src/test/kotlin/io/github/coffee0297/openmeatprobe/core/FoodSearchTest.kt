package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodSearchTest {
    private fun ids(q: String) = Presets.search(q).map { it.id }

    @Test fun empty_query_returns_everything_in_catalogue_order() {
        assertEquals(Presets.all.map { it.id }, ids(""))
        assertEquals(Presets.all.map { it.id }, ids("   "))
    }

    @Test fun finds_danish_names_with_and_without_special_letters() {
        assertTrue("pork_flaeskesteg" in ids("flæskesteg"))
        assertTrue("pork_flaeskesteg" in ids("flaeskesteg"))
        assertTrue("pork_flaeskesteg" in ids("FLÆSK"))
        assertTrue("beef_cheeks" in ids("kaeber"))
        assertTrue("beef_cheeks" in ids("kæber"))
        assertTrue("beef_tenderloin" in ids("oksemorbrad"))
        assertTrue("beef_tenderloin" in ids("oksemoerbrad"))
        assertTrue("poultry_goose" in ids("gaas"))
        assertTrue("poultry_goose" in ids("gås"))
        assertTrue("beef_steak" in ids("entrecote"))
        assertTrue("beef_steak" in ids("boef"))
        assertTrue("beef_steak" in ids("bøf"))
        assertTrue("mince_pate" in ids("pate"))
        assertTrue("other_rye_bread" in ids("rugbrod"))
    }

    @Test fun finds_english_names() {
        assertTrue("pork_tenderloin" in ids("pork tenderloin"))
        assertTrue("fish_salmon" in ids("salmon"))
        assertTrue("poultry_duck_breast" in ids("duck breast"))
        assertTrue("veal_lamb_lamb_shank" in ids("shank"))
    }

    @Test fun every_word_must_match_and_unknown_words_find_nothing() {
        assertEquals(listOf("pork_tenderloin"), ids("svine moerbrad"))
        assertTrue(ids("zzzz").isEmpty())
        assertTrue("poultry_chicken_breast" in ids("kylling bryst"))
        assertTrue("pork_chops" !in ids("kylling bryst"))
    }

    @Test fun name_prefix_comes_before_other_matches() {
        val r = ids("kalv")
        assertEquals("veal_lamb_veal_roast", r.first())
        assertTrue("veal_lamb_veal_tenderloin" in r)
    }

    @Test fun every_cut_is_found_by_its_own_names() {
        for (c in Presets.all) {
            assertTrue(c.id, c.id in ids(c.nameDa))
            assertTrue(c.id, c.id in ids(c.nameEn))
        }
    }

    @Test fun recents_keep_the_newest_first_without_duplicates_and_cap_the_list() {
        var r = emptyList<String>()
        for (id in listOf("a", "b", "c", "a", "d", "e", "f")) r = Recents.push(r, id, 5)
        assertEquals(listOf("f", "e", "d", "a", "c"), r)
        assertEquals(listOf("x", "a"), Recents.push(listOf("a"), "x", 5))
        assertEquals(listOf("a", "b"), Recents.decode(Recents.encode(listOf("a", "b"))))
        assertEquals(emptyList<String>(), Recents.decode(null))
        assertEquals(emptyList<String>(), Recents.decode(""))
    }
}
