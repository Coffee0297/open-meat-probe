package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    @Test fun every_preset_has_a_shape_a_sensible_temperature_and_a_rest_method() {
        assertTrue(Presets.all.size >= 20)
        for (p in Presets.all) {
            assertTrue(p.id, p.goalC in 40.0..100.0)
            assertNotNull(p.shape); assertNotNull(p.rest)
        }
    }

    @Test fun ids_are_unique_and_every_meat_has_cuts_and_levels() {
        assertEquals(Presets.all.size, Presets.all.map { it.id }.toSet().size)
        for (m in Presets.meats) for (c in Presets.cuts(m)) assertTrue(Presets.levels(m, c).isNotEmpty())
        assertEquals(Meat.entries.toSet(), Presets.meats.toSet())
    }

    @Test fun safe_minimum_flag_is_computed_from_the_usda_minimums() {
        for (p in Presets.all) {
            val min = when {
                p.meat == Meat.POULTRY -> (165.0 - 32) * 5 / 9
                p.cut == Cut.GROUND -> (160.0 - 32) * 5 / 9
                else -> (145.0 - 32) * 5 / 9
            }
            assertEquals(p.id, min, p.safeMinC, 1e-9)
            assertEquals(p.id, p.goalC < min, p.belowSafeMinimum)
        }
    }

    @Test fun ground_meat_at_71_is_below_the_exact_minimum() {
        assertEquals(71.11, Presets.find(Meat.BEEF, Cut.GROUND, Doneness.DONE)!!.safeMinC, 0.01)
        assertTrue(Presets.all.filter { it.cut == Cut.GROUND }.none { it.belowSafeMinimum })
        assertTrue(71.0 < Presets.find(Meat.PORK, Cut.GROUND, Doneness.DONE)!!.safeMinC)
    }

    @Test fun known_cases() {
        fun at(m: Meat, c: Cut, d: Doneness) = Presets.find(m, c, d)!!
        assertTrue(at(Meat.BEEF, Cut.STEAK, Doneness.RARE).belowSafeMinimum)
        assertTrue(at(Meat.BEEF, Cut.STEAK, Doneness.MEDIUM).belowSafeMinimum)
        assertFalse(at(Meat.BEEF, Cut.STEAK, Doneness.MEDIUM_WELL).belowSafeMinimum)
        assertFalse(at(Meat.BEEF, Cut.GROUND, Doneness.DONE).belowSafeMinimum)
        assertFalse(at(Meat.POULTRY, Cut.BREAST, Doneness.DONE).belowSafeMinimum)
        assertFalse(at(Meat.POULTRY, Cut.THIGH, Doneness.TENDER).belowSafeMinimum)
        assertFalse(at(Meat.PORK, Cut.SHOULDER, Doneness.PULLED).belowSafeMinimum)
        assertTrue(at(Meat.PORK, Cut.CHOP, Doneness.MEDIUM_RARE).belowSafeMinimum)
        assertFalse(at(Meat.PORK, Cut.CHOP, Doneness.MEDIUM).belowSafeMinimum)
        assertTrue(at(Meat.FISH, Cut.FILLET, Doneness.MEDIUM).belowSafeMinimum)
        assertEquals(PasteurCategory.POULTRY, at(Meat.POULTRY, Cut.WHOLE, Doneness.DONE).category)
        assertEquals(PasteurCategory.OTHER_MEAT, at(Meat.PORK, Cut.ROAST, Doneness.WELL).category)
        assertEquals(PasteurCategory.OFF, at(Meat.FISH, Cut.FILLET, Doneness.DONE).category)
        val p = at(Meat.BEEF, Cut.BRISKET, Doneness.PULLED)
        assertTrue(p.goalC in 90.0..96.0)
    }

    @Test fun apply_fills_goal_shape_rest_and_category() {
        val preset = Presets.find(Meat.BEEF, Cut.STEAK, Doneness.MEDIUM_RARE)!!
        val plan = Presets.apply(CookPlan(ovenC = 200.0, goalC = 80.0, shape = Shape.ROUND), preset)
        assertEquals(55.0, plan.goalC!!, 0.0)
        assertEquals(Shape.FLAT, plan.shape)
        assertEquals(RestMethod.UNCOVERED, plan.rest)
        assertEquals(PasteurCategory.OTHER_MEAT, plan.category)
        assertEquals(200.0, plan.ovenC!!, 0.0)
    }
}
