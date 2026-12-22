package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitsTest {
    @Test fun `celsius and fahrenheit convert both ways`() {
        assertEquals(212.0, Units.cToF(100.0), 1e-12)
        assertEquals(32.0, Units.cToF(0.0), 1e-12)
        assertEquals(-40.0, Units.cToF(-40.0), 1e-12)
        assertEquals(100.0, Units.fToC(212.0), 1e-12)
        assertEquals(63.0, Units.fToC(Units.cToF(63.0)), 1e-12)
    }

    @Test fun `rounding follows JavaScript Math round`() {
        assertEquals(3L, Units.jsRound(2.5)); assertEquals(-2L, Units.jsRound(-2.5))
        assertEquals(0L, Units.jsRound(-0.4)); assertEquals(60L, Units.jsRound(59.5))
    }

    @Test fun `unit helpers`() {
        assertEquals(131.0, Units.fromCelsius(55.0, TempUnit.F), 1e-12)
        assertEquals(55.0, Units.fromCelsius(55.0, TempUnit.C), 0.0)
        assertEquals(55.0, Units.toCelsius(131.0, TempUnit.F), 1e-12)
    }

    @Test fun typed_plan_fields_are_applied_only_inside_a_plausible_range() {
        val id = { v: Double -> v }
        assertEquals(FieldResult.Invalid, FieldInput.resolve("6", PlanField.GOAL, id))      // on the way to 65
        assertEquals(FieldResult.Valid(65.0), FieldInput.resolve("65", PlanField.GOAL, id))
        assertEquals(FieldResult.Valid(65.5), FieldInput.resolve("65,5", PlanField.GOAL, id))
        assertEquals(FieldResult.Invalid, FieldInput.resolve("abc", PlanField.OVEN, id))
        assertEquals(FieldResult.Invalid, FieldInput.resolve("1000", PlanField.OVEN, id))
        assertEquals(FieldResult.Clear, FieldInput.resolve("  ", PlanField.WEIGHT, id))
        // degrees F are converted before the check: 150 F = 65.6 C
        assertEquals(FieldResult.Valid(Units.toCelsius(150.0, TempUnit.F)), FieldInput.resolve("150", PlanField.GOAL) { Units.toCelsius(it, TempUnit.F) })
        assertEquals(FieldResult.Invalid, FieldInput.resolve("0", PlanField.THICKNESS, id))
    }
}

class PlanFieldCatalogTest {
    @org.junit.Test fun every_catalogue_target_is_an_allowed_goal() {
        for (c in Presets.all) for (l in c.levels) {
            org.junit.Assert.assertEquals("${c.id}/${l.id}", FieldResult.Valid(l.goalC), FieldInput.resolve(l.goalC.toString(), PlanField.GOAL) { it })
        }
        for (v in listOf(97.0, 98.0, 66.0)) org.junit.Assert.assertEquals(FieldResult.Valid(v), FieldInput.resolve(v.toString(), PlanField.GOAL) { it })
    }
}
