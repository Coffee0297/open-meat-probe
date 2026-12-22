package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    private fun cut(id: String) = Presets.cut(id) ?: error("no cut $id")

    // ---- data integrity ----

    @Test fun ids_are_unique_and_the_catalogue_is_the_agreed_list() {
        assertEquals(Presets.all.size, Presets.all.map { it.id }.toSet().size)
        assertEquals(50, Presets.all.size)
        for (g in FoodGroup.entries) assertTrue(g.name, Presets.cuts(g).isNotEmpty())
        for (c in Presets.all) {
            assertEquals(c.id, c.levels.size, c.levels.map { it.id }.toSet().size)
            assertTrue(c.id, c.id.startsWith(c.group.key + "_"))
        }
    }

    @Test fun every_cut_has_names_in_both_languages() {
        for (c in Presets.all) {
            assertTrue(c.id, c.nameDa.isNotBlank() && c.nameEn.isNotBlank())
        }
        assertEquals("Flæskesteg", cut("pork_flaeskesteg").nameDa)
        assertEquals("Oksekæber", cut("beef_cheeks").nameDa)
        assertEquals(1, Presets.all.map { it.nameDa }.groupBy { it }.values.maxOf { it.size })
    }

    @Test fun illustration_keys_are_the_agreed_pictures_and_all_are_used() {
        val keys = setOf(
            "beef_roast", "beef_roastbeef", "beef_culotte", "beef_tenderloin", "beef_rib_roast", "beef_steak", "beef_flank", "beef_tomahawk", "beef_brisket", "beef_cheeks",
            "pork_flaeskesteg", "pork_neck", "pork_tenderloin", "pork_chops", "pork_ham", "pork_hamburgerryg", "pork_pulled", "pork_ribs", "pork_sausage",
            "veal_lamb_veal_roast", "veal_lamb_lamb_leg", "veal_lamb_lamb_rack", "veal_lamb_lamb_shank",
            "poultry_chicken", "poultry_chicken_breast", "poultry_chicken_leg", "poultry_duck", "poultry_duck_breast", "poultry_goose", "poultry_turkey", "poultry_turkey_breast",
            "game_venison_leg", "game_venison_loin", "game_wild_boar",
            "fish_salmon", "fish_cod", "fish_tuna", "fish_whole_fish",
            "mince_burger", "mince_meatloaf", "mince_forloren_hare", "mince_meatballs", "mince_pate",
            "other_rye_bread", "other_wheat_bread", "other_cheesecake", "other_potatoes", "other_reheat",
        )
        assertEquals(keys, Presets.all.map { it.illustration }.toSet())
        assertEquals("veal_lamb_veal_roast", cut("veal_lamb_veal_tenderloin").illustration)
        assertEquals("veal_lamb_lamb_rack", cut("veal_lamb_lamb_culotte").illustration)
    }

    @Test fun every_target_has_a_registered_source_with_url_and_date() {
        for (s in FoodSources.all) {
            assertTrue(s.id, s.url.startsWith("https://") && s.title.isNotBlank() && Regex("""\d{4}-\d{2}-\d{2}""").matches(s.dateRead))
        }
        for (c in Presets.all) for (l in c.levels) {
            assertTrue(c.id + "/" + l.id, l.sources.isNotEmpty())
            for (s in l.sources) assertNotNull("${c.id}/${l.id}: $s", FoodSources.get(s))
        }
        for (s in FoodSources.all) assertTrue("unused source " + s.id, Presets.all.any { c -> c.levels.any { s.id in it.sources } || s.id in c.safetySources })
    }

    @Test fun temperatures_are_sensible_and_levels_rise_in_order() {
        for (c in Presets.all) {
            for (l in c.levels) assertTrue(c.id + "/" + l.id, l.goalC in 45.0..100.0)
            assertEquals(c.id, c.levels.sortedBy { it.goalC }, c.levels)
            assertEquals(c.id, c.levels.map { it.goalC }.toSet().size, c.levels.size)
        }
    }

    @Test fun cuts_without_a_target_are_exactly_these() {
        assertEquals(
            setOf("beef_cheeks", "fish_cod", "fish_tuna", "fish_whole_fish"),
            Presets.all.filter { it.levels.isEmpty() }.map { it.id }.toSet(),
        )
    }

    // ---- safety ----

    @Test fun every_cut_follows_the_rule_of_its_kind_of_food() {
        for (c in Presets.all) {
            val s = c.safety
            when (c.id) {
                "pork_sausage", "mince_burger", "mince_meatloaf", "mince_forloren_hare", "mince_meatballs", "mince_pate" ->
                    { assertEquals(c.id, SafetyKind.WARN, s.kind); assertEquals(c.id, 75.0, s.minC, 0.0) }
                "other_reheat" -> { assertEquals(SafetyKind.WARN, s.kind); assertEquals(75.0, s.minC, 0.0) }
                "game_wild_boar" -> { assertEquals(SafetyKind.WARN, s.kind); assertEquals(71.0, s.minC, 0.0); assertEquals(3, s.restMin) }
                "other_rye_bread", "other_wheat_bread", "other_cheesecake", "other_potatoes" -> assertEquals(c.id, SafetyKind.NONE, s.kind)
                else -> when (c.group) {
                    FoodGroup.POULTRY -> { assertEquals(c.id, SafetyKind.WARN, s.kind); assertEquals(c.id, 75.0, s.minC, 0.0) }
                    FoodGroup.PORK -> { assertEquals(c.id, SafetyKind.WARN, s.kind); assertEquals(c.id, Units.fToC(145.0), s.minC, 1e-9); assertEquals(3, s.restMin) }
                    FoodGroup.FISH -> { assertEquals(c.id, SafetyKind.WARN, s.kind); assertEquals(c.id, Units.fToC(145.0), s.minC, 1e-9) }
                    FoodGroup.BEEF, FoodGroup.VEAL_LAMB, FoodGroup.GAME -> { assertEquals(c.id, SafetyKind.NOTE, s.kind); assertEquals(c.id, Units.fToC(145.0), s.minC, 1e-9) }
                    else -> error(c.id)
                }
            }
        }
    }

    @Test fun warnings_sit_on_the_right_side_of_each_limit() {
        assertTrue(cut("pork_chops").safety.warns(62.7)); assertFalse(cut("pork_chops").safety.warns(63.0))
        assertFalse(cut("pork_chops").safety.warns(62.8))
        assertTrue(cut("mince_burger").safety.warns(74.9)); assertFalse(cut("mince_burger").safety.warns(75.0))
        assertTrue(cut("poultry_chicken_breast").safety.warns(74.9)); assertFalse(cut("poultry_chicken_breast").safety.warns(75.0))
        assertTrue(cut("fish_salmon").safety.warns(62.7)); assertFalse(cut("fish_salmon").safety.warns(63.0))
        assertTrue(cut("other_reheat").safety.warns(74.0)); assertFalse(cut("other_reheat").safety.warns(75.0))
        assertTrue(cut("game_wild_boar").safety.warns(70.9)); assertFalse(cut("game_wild_boar").safety.warns(71.0))
        assertFalse(cut("pork_chops").safety.warns(null))
    }

    @Test fun whole_cuts_of_beef_veal_lamb_and_game_never_warn_only_note() {
        for (c in Presets.all.filter { it.safety.kind == SafetyKind.NOTE }) {
            assertFalse(c.id, c.safety.warns(40.0))
            assertTrue(c.id, c.group in setOf(FoodGroup.BEEF, FoodGroup.VEAL_LAMB, FoodGroup.GAME))
        }
        assertEquals(SafetyKind.NOTE, cut("beef_steak").safety.kind)
        assertEquals(SafetyKind.NOTE, cut("veal_lamb_lamb_rack").safety.kind)
        assertEquals(SafetyKind.NOTE, cut("game_venison_loin").safety.kind)
    }

    @Test fun known_cases_at_the_levels() {
        fun warn(cutId: String, levelId: String) = cut(cutId).safety.warns(cut(cutId).level(levelId)!!.goalC)
        assertTrue(warn("poultry_duck_breast", "pink"))
        assertTrue(warn("poultry_duck_breast", "medium"))
        assertFalse(warn("poultry_duck_breast", "done"))
        assertTrue(warn("fish_salmon", "medium"))
        assertTrue(warn("fish_salmon", "done"))
        assertFalse(warn("fish_salmon", "safe_min"))
        assertFalse(warn("pork_flaeskesteg", "done"))
        assertFalse(warn("pork_tenderloin", "pink"))
        assertFalse(warn("mince_burger", "done"))
        assertFalse(warn("pork_pulled", "pulled"))
        assertEquals(PasteurCategory.POULTRY, cut("poultry_duck_breast").category)
        assertEquals(PasteurCategory.OTHER_MEAT, cut("pork_sausage").category)
        assertEquals(PasteurCategory.OTHER_MEAT, cut("mince_pate").category)
        assertEquals(PasteurCategory.OTHER_MEAT, cut("beef_steak").category)
    }

    @Test fun pasteurisation_card_is_for_meat_and_poultry_only() {
        for (c in Presets.all) when (c.group) {
            FoodGroup.FISH, FoodGroup.OTHER -> assertEquals(c.id, PasteurCategory.OFF, c.category)
            FoodGroup.POULTRY -> assertEquals(c.id, PasteurCategory.POULTRY, c.category)
            else -> assertEquals(c.id, PasteurCategory.OTHER_MEAT, c.category)
        }
    }

    // ---- no-estimate foods ----

    @Test fun bread_cake_potatoes_and_reheating_do_not_support_an_estimate_and_nothing_else_does_not() {
        val none = setOf("other_rye_bread", "other_wheat_bread", "other_cheesecake", "other_potatoes", "other_reheat")
        assertEquals(none, Presets.all.filter { !it.supportsEstimate }.map { it.id }.toSet())
    }

    @Test fun apply_fills_goal_shape_rest_category_and_food() {
        val steak = cut("beef_steak")
        val plan = Presets.apply(CookPlan(ovenC = 200.0, goalC = 80.0, shape = Shape.ROUND), steak, steak.level("medium_rare"))
        assertEquals(56.0, plan.goalC!!, 0.0)
        assertEquals(Shape.FLAT, plan.shape)
        assertEquals(RestMethod.UNCOVERED, plan.rest)
        assertEquals(PasteurCategory.OTHER_MEAT, plan.category)
        assertEquals("beef_steak", plan.foodId)
        assertEquals(200.0, plan.ovenC!!, 0.0)
        assertTrue(plan.estimates)
    }

    @Test fun applying_a_cut_without_a_target_clears_the_goal_so_the_user_types_it() {
        val plan = Presets.apply(CookPlan(goalC = 80.0), cut("fish_cod"), null)
        assertNull(plan.goalC)
        assertEquals("fish_cod", plan.foodId)
    }

    @Test fun applying_a_no_estimate_food_drops_the_oven_and_turns_estimates_off() {
        val bread = cut("other_rye_bread")
        val plan = Presets.apply(CookPlan(ovenC = 220.0, goalC = 60.0, shape = Shape.FLAT, weightKg = 1.0, thicknessCm = 3.0), bread, bread.levels.single())
        assertNull(plan.ovenC)
        assertEquals(97.0, plan.goalC!!, 0.0)
        assertFalse(plan.estimates)
        assertEquals(PasteurCategory.OFF, plan.category)
        // picking an ordinary food turns estimates back on
        val back = Presets.apply(plan, cut("pork_flaeskesteg"), cut("pork_flaeskesteg").levels.single())
        assertTrue(back.estimates)
    }

    @Test fun an_old_plan_without_a_food_estimates_as_before() {
        assertTrue(CookPlan(ovenC = 180.0, goalC = 55.0).estimates)
        assertTrue(CookPlan(foodId = "no_such_food").estimates)
    }
}
