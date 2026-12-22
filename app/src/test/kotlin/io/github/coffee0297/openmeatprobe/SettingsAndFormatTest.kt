package io.github.coffee0297.openmeatprobe

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.RestMethod
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.data.toSettings
import io.github.coffee0297.openmeatprobe.ui.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SettingsAndFormatTest {
    @Test fun empty_preferences_give_the_defaults_with_every_alert_on() {
        val s = emptyPreferences().toSettings()
        assertEquals(TempUnit.C, s.unit)
        assertEquals(CookController.DEFAULT_PLAN, s.plan)
        for (k in AlertKind.entries) assertTrue(k.name, s.alerts.isEnabled(k))
    }

    @Test fun alert_switches_and_unit_are_read() {
        val s = preferencesOf(
            stringPreferencesKey("unit") to "F",
            booleanPreferencesKey("alert_PULL") to false,
            booleanPreferencesKey("alert_REST_PEAK") to true,
        ).toSettings()
        assertEquals(TempUnit.F, s.unit)
        assertFalse(s.alerts.isEnabled(AlertKind.PULL))
        assertTrue(s.alerts.isEnabled(AlertKind.REST_PEAK))
        assertTrue(s.alerts.isEnabled(AlertKind.FIVE_MINUTES))
        assertTrue(s.alerts.isEnabled(AlertKind.CUSTOM))
    }

    @Test fun a_saved_plan_keeps_empty_fields_empty() {
        val s = preferencesOf(
            booleanPreferencesKey("plan_saved") to true,
            doublePreferencesKey("plan_goal_c") to 57.0,
            stringPreferencesKey("plan_shape") to "FLAT",
            doublePreferencesKey("plan_thickness_cm") to 2.5,
            stringPreferencesKey("plan_rest") to "WRAPPED",
            booleanPreferencesKey("plan_auto_send") to true,
        ).toSettings().plan
        assertNull(s.ovenC)
        assertEquals(57.0, s.goalC!!, 0.0)
        assertEquals(Shape.FLAT, s.shape)
        assertEquals(2.5, s.thicknessCm!!, 0.0)
        assertNull(s.weightKg)
        assertEquals(RestMethod.WRAPPED, s.rest)
        assertTrue(s.autoSend)
        assertNull(s.foodId) // plans stored before the picker had no food
    }

    @Test fun the_food_of_a_saved_plan_is_read_and_a_plan_without_it_is_unchanged() {
        val p = preferencesOf(
            booleanPreferencesKey("plan_saved") to true,
            doublePreferencesKey("plan_goal_c") to 97.0,
            stringPreferencesKey("plan_food_id") to "other_rye_bread",
        ).toSettings().plan
        assertEquals("other_rye_bread", p.foodId)
    }

    @Test fun temperatures_follow_the_unit() {
        assertEquals("55°", Format.deg(55.0, TempUnit.C))
        assertEquals("131°", Format.deg(55.0, TempUnit.F))
        assertEquals("131°F", Format.degUnit(55.0, TempUnit.F))
        assertEquals("49°C", Format.degUnit(49, TempUnit.C))
        assertEquals("49°", Format.deg(48.5, TempUnit.C))
    }

    @Test fun differences_have_no_32_offset_and_drop_empty_decimals() {
        val old = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals("5.4°", Format.delta(5.4, TempUnit.C))
            assertEquals("5°", Format.delta(5.0, TempUnit.C))
            assertEquals("9°", Format.delta(5.0, TempUnit.F))
            assertEquals("10°", Format.delta(10.0, TempUnit.C, 0))
            assertEquals("0°", Format.delta(0.0, TempUnit.C))
        } finally { Locale.setDefault(old) }
    }

    @Test fun field_text_is_short() {
        assertEquals("", Format.field(null))
        assertEquals("180", Format.field(180.0))
        assertEquals("1.2", Format.field(1.2))
        assertEquals("176.7", Format.field(176.6666))
    }
}
