package io.github.coffee0297.openmeatprobe.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.AlertSettings
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.PasteurCategory
import io.github.coffee0297.openmeatprobe.core.Recents
import io.github.coffee0297.openmeatprobe.core.RestMethod
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.core.TempUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The alert kinds that have a switch on the settings screen, in display order. */
val SWITCHABLE_ALERTS = listOf(
    AlertKind.FIVE_MINUTES, AlertKind.PULL, AlertKind.SIGNAL_LOST, AlertKind.CONNECTION_LOST,
    AlertKind.LOW_BATTERY, AlertKind.DEVICE_ALARM, AlertKind.REST_PEAK, AlertKind.CUSTOM,
)

/** Everything kept in DataStore besides the remembered device. Plan temperatures are °C. */
data class Settings(
    val unit: TempUnit = TempUnit.C,
    val alerts: AlertSettings = AlertSettings.ALL,
    val plan: CookPlan = CookController.DEFAULT_PLAN,
    /** The one-time full-screen alarm hint on the live screen was dismissed. */
    val fullScreenHintSeen: Boolean = false,
)

private object Keys {
    val unit = stringPreferencesKey("unit")
    fun alert(k: AlertKind) = booleanPreferencesKey("alert_" + k.name)
    val oven = doublePreferencesKey("plan_oven_c")
    val goal = doublePreferencesKey("plan_goal_c")
    val shape = stringPreferencesKey("plan_shape")
    val weight = doublePreferencesKey("plan_weight_kg")
    val thickness = doublePreferencesKey("plan_thickness_cm")
    val rest = stringPreferencesKey("plan_rest")
    val autoSend = booleanPreferencesKey("plan_auto_send")
    val category = stringPreferencesKey("plan_category")
    val foodId = stringPreferencesKey("plan_food_id")
    val recentFoods = stringPreferencesKey("recent_foods")
    val planSaved = booleanPreferencesKey("plan_saved")
    val fullScreenHintSeen = booleanPreferencesKey("fullscreen_hint_seen")
}

fun Preferences.toSettings(): Settings {
    val def = CookController.DEFAULT_PLAN
    val enabled = AlertKind.entries.filter { it !in SWITCHABLE_ALERTS || this[Keys.alert(it)] != false }.toSet()
    // Before the first save the web app's defaults apply; afterwards a missing value means "left empty".
    val saved = this[Keys.planSaved] == true
    val plan = if (!saved) def else CookPlan(
        ovenC = this[Keys.oven],
        goalC = this[Keys.goal],
        shape = Shape.entries.firstOrNull { it.name == this[Keys.shape] } ?: def.shape,
        weightKg = this[Keys.weight],
        thicknessCm = this[Keys.thickness],
        rest = RestMethod.entries.firstOrNull { it.name == this[Keys.rest] } ?: def.rest,
        autoSend = this[Keys.autoSend] == true,
        category = PasteurCategory.entries.firstOrNull { it.name == this[Keys.category] } ?: PasteurCategory.OFF,
        foodId = this[Keys.foodId],
    )
    return Settings(
        unit = if (this[Keys.unit] == TempUnit.F.name) TempUnit.F else TempUnit.C,
        alerts = AlertSettings(enabled),
        plan = plan,
        fullScreenHintSeen = this[Keys.fullScreenHintSeen] == true,
    )
}

class SettingsRepository(private val context: Context) {
    val settings: Flow<Settings> = context.settingsStore.data.map { it.toSettings() }

    /** Cuts picked lately, newest first (ids). */
    val recentFoods: Flow<List<String>> = context.settingsStore.data.map { Recents.decode(it[Keys.recentFoods]) }

    suspend fun pushRecentFood(id: String) {
        context.settingsStore.edit { it[Keys.recentFoods] = Recents.encode(Recents.push(Recents.decode(it[Keys.recentFoods]), id)) }
    }

    suspend fun setUnit(unit: TempUnit) { context.settingsStore.edit { it[Keys.unit] = unit.name } }

    suspend fun setFullScreenHintSeen() { context.settingsStore.edit { it[Keys.fullScreenHintSeen] = true } }

    suspend fun setAlert(kind: AlertKind, on: Boolean) { context.settingsStore.edit { it[Keys.alert(kind)] = on } }

    /** Stores the plan fields (not the calibration, which lives in Room). */
    suspend fun savePlan(p: CookPlan) {
        context.settingsStore.edit {
            it[Keys.planSaved] = true
            fun put(k: Preferences.Key<Double>, v: Double?) { if (v == null) it.remove(k) else it[k] = v }
            put(Keys.oven, p.ovenC); put(Keys.goal, p.goalC); put(Keys.weight, p.weightKg); put(Keys.thickness, p.thicknessCm)
            it[Keys.shape] = p.shape.name
            val r = p.rest
            if (r == null) it.remove(Keys.rest) else it[Keys.rest] = r.name
            it[Keys.autoSend] = p.autoSend
            it[Keys.category] = p.category.name
            val f = p.foodId
            if (f == null) it.remove(Keys.foodId) else it[Keys.foodId] = f
        }
    }
}
