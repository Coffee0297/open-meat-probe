package io.github.coffee0297.openmeatprobe.shots

import androidx.compose.ui.test.performSemanticsAction
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.coffee0297.openmeatprobe.AppContainer
import io.github.coffee0297.openmeatprobe.OpenMeatProbeApp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.ble.FoundDevice
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.CookNote
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.PasteurCategory
import io.github.coffee0297.openmeatprobe.core.FoodCut
import io.github.coffee0297.openmeatprobe.core.Level
import io.github.coffee0297.openmeatprobe.core.Presets
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.neutralFood
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.data.CustomAlertEntity
import io.github.coffee0297.openmeatprobe.data.NoteEntity
import io.github.coffee0297.openmeatprobe.data.ReadingEntity
import io.github.coffee0297.openmeatprobe.data.Settings
import io.github.coffee0297.openmeatprobe.service.Notifications
import io.github.coffee0297.openmeatprobe.service.StatusModel
import io.github.coffee0297.openmeatprobe.ui.AlertText
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.screens.BaseControlsCard
import io.github.coffee0297.openmeatprobe.ui.screens.CookDetailScreen
import io.github.coffee0297.openmeatprobe.ui.screens.CustomAlertsCard
import io.github.coffee0297.openmeatprobe.ui.screens.DiagnosticsScreen
import io.github.coffee0297.openmeatprobe.ui.screens.HistoryScreen
import io.github.coffee0297.openmeatprobe.ui.screens.LiveScreen
import io.github.coffee0297.openmeatprobe.ui.screens.Tab
import io.github.coffee0297.openmeatprobe.ui.screens.AlarmAudibilityContent
import io.github.coffee0297.openmeatprobe.ui.screens.FullScreenCard
import io.github.coffee0297.openmeatprobe.ui.AlarmProblem
import io.github.coffee0297.openmeatprobe.ui.screens.PasteurCard
import io.github.coffee0297.openmeatprobe.ui.screens.PlanScreen
import io.github.coffee0297.openmeatprobe.ui.screens.ScanContent
import io.github.coffee0297.openmeatprobe.ui.screens.SettingsScreen
import io.github.coffee0297.openmeatprobe.ui.screens.StartScreen
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** How one scene is rendered: language, theme, font scale and screen width (dp). */
data class Variant(val tag: String, val lang: String = "da", val dark: Boolean = false, val fontScale: Float = 1f, val widthDp: Int = 411)

val DA_LIGHT = Variant("da_light")
val EXTRA_VARIANTS = listOf(
    Variant("en_light", lang = "en"),
    Variant("da_dark", dark = true),
    Variant("da_font2", fontScale = 2f),
    Variant("da_w320", widthDp = 320),
)
val ALL_VARIANTS = listOf(DA_LIGHT) + EXTRA_VARIANTS

/**
 * One screen to render. [script] produces the controller state, [prepare] fills the database, [interact] taps through
 * the UI first (dialogs, preset chips), [content] is the real composable. [scroll] scenes are also rendered at their
 * full scrolled height.
 */
class Shot(
    val id: String,
    val variants: List<Variant> = listOf(DA_LIGHT),
    val scroll: Boolean = true,
    val dialog: Boolean = false,
    /** What the alarm audibility card shows; nothing wrong by default. */
    val problems: List<AlarmProblem> = emptyList(),
    val state: () -> Scripted = { script() },
    val prepare: (AppContainer) -> Unit = {},
    val interact: (ComposeTestRule) -> Unit = {},
    val content: @Composable (Scripted) -> Unit,
)

private val C = TempUnit.C
private var seededId = 0L

private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }
private fun tap(r: ComposeTestRule, tag: String) {
    val was = r.mainClock.autoAdvance
    r.mainClock.autoAdvance = true // scrolling needs animation frames; the dialog that the tap opens does not (see render)
    r.onNodeWithTag(tag).performScrollTo()
    r.mainClock.autoAdvance = was
    r.onNodeWithTag(tag).performClick()
    if (was) r.waitForIdle()
}
private val F = TempUnit.F
private val BREAD = CookPlan(goalC = 50.0, foodId = "other_rye_bread")
private fun live(s: Scripted, seen: Boolean = true, tab: Tab = Tab.STEG, unit: TempUnit = C) = @Composable { LiveScreen(s.state, unit, {}, {}, {}, fullScreenHintSeen = seen, initialTab = tab) }

/** A connected cook on a plan that is followed (or not), with a thermometer that holds the take-out temperature ([echo]) or another. */
private fun followScript(follow: Boolean, echo: Boolean = true, soundOn: Boolean = true, then: suspend Driver.() -> Unit = {}): Scripted = script(planOf(ROAST_PLAN, roundPreset()).copy(autoSend = follow)) {
    sound = soundOn
    val pull = io.github.coffee0297.openmeatprobe.core.Units.jsRound(state.cook.plan.pullC!!).toInt()
    alarmC = if (echo) pull else pull + 10
    cookFor(20)
    wait(10)
    then()
}

@Composable
private fun Page(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

/** What a notification says: its title, text and buttons, read from the real [Notification] the app builds. */
@Composable
private fun NotificationData(label: String, n: Notification) {
    val extras = n.extras
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(extras.getCharSequence(Notification.EXTRA_TITLE).toString(), style = MaterialTheme.typography.titleMedium)
            Text(extras.getCharSequence(Notification.EXTRA_TEXT).toString(), style = MaterialTheme.typography.bodyMedium)
            val actions = n.actions?.joinToString("   |   ") { it.title } ?: ""
            if (actions.isNotEmpty()) Text(actions, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            val flags = buildList {
                if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) add("ongoing") else add("dismissible")
                if (n.fullScreenIntent != null) add("full-screen intent")
            }.joinToString(", ")
            Text(flags, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A cut with one of its levels (null: a cut that has a single, directly applied target). */
private class Pick(val cut: FoodCut, val level: Level)

private fun preset(pick: (Pick) -> Boolean): Pick =
    Presets.all.filter { it.supportsEstimate }.flatMap { c -> c.levels.map { Pick(c, it) } }.first(pick)

/** The plan as the picker would leave it (the picker itself is a full-screen dialog that never idles under the paused test clock). */
private fun planOf(base: CookPlan, p: Pick): CookPlan = Presets.apply(base, p.cut, p.level)

private fun seedHistory(c: AppContainer) = io {
    c.db.clearAllTables()
    val dao = c.db.cooks()
    val now = System.currentTimeMillis()
    val foods = listOf("pork_flaeskesteg", "beef_tenderloin", "poultry_chicken_leg", "veal_lamb_lamb_leg", "pork_neck")
    val rows = listOf(
        Triple("Flæskesteg", 54.0, 1.8), Triple("Oksemørbrad", 52.0, 1.2), Triple("Kyllingelår", 78.0, 0.9),
        Triple("Lammekølle", 58.0, 2.1), Triple("Svinenakke", 90.0, 2.6),
    )
    rows.forEachIndexed { i, (title, goal, kg) ->
        val id = dao.insertCook(
            CookEntity(
                startMs = now - (i + 1) * 3L * 86_400_000L, title = title, foodId = foods[i], ovenC = 160.0, goalC = goal, weightKg = kg, rest = "FOIL",
                phase = "DONE", pullT = 6200.0 + i * 300, pullC = goal - 3, pullRise = 3.0, peakC = goal + 0.5, riseC = 3.5, ended = true,
                category = if (i == 2) "POULTRY" else "OFF",
            ),
        )
        if (i == 0) seededId = id
        dao.insertReadings((0..130).map { k -> ReadingEntity(cookId = id, t = k * 60.0, c = 8 + (goal - 8) * (1 - Math.exp(-k * 60.0 / 3300.0)) ) })
        if (i == 0) {
            dao.insertNote(NoteEntity(cookId = id, t = 1800.0, text = "Vendt og pensler med smør"))
            dao.insertNote(NoteEntity(cookId = id, t = 5400.0, text = "Ovnen sænket til 140"))
        }
    }
}

private fun roundPreset() = preset { it.cut.shape == Shape.ROUND && !it.cut.safety.warns(it.level.goalC) }
private fun flatPreset() = preset { it.cut.shape == Shape.FLAT && !it.cut.safety.warns(it.level.goalC) }

@Suppress("LocalContextGetResourceValueCall") // a fixed context in a screenshot scene: there is no configuration change
val SCENES: List<Shot> = listOf(
    // start and scan
    Shot("start", ALL_VARIANTS, scroll = true, state = { script {} }) { _ ->
        StartScreen(hasSavedCook = false, onHistory = {}, onConnect = {}, onSimulate = {}, onSettings = {}, onPlan = {})
    },
    Shot("start_with_last_cook", ALL_VARIANTS, prepare = { seedHistory(it) }, state = { script(planOf(ROAST_PLAN, roundPreset())) }) { _ ->
        StartScreen(hasSavedCook = false, onHistory = {}, onConnect = {}, onSimulate = {}, onSettings = {}, onPlan = {})
    },
    Shot("start_permission_missing", state = { script {} }) { _ ->
        StartScreen(hasSavedCook = false, onHistory = {}, onConnect = {}, onSimulate = {}, onSettings = {}, onPlan = {}, permissionDenied = true)
    },
    Shot("scan_searching", scroll = false) { _ -> ScanContent(true, emptyList(), {}, {}, {}, animate = false) },
    Shot("scan_devices_found", ALL_VARIANTS, scroll = false) { _ ->
        ScanContent(true, listOf(FoundDevice("JOYBIBIQ-7721", "C4:0F:AA:10:77:21", -58), FoundDevice("JOYBIBIQ-3F09", "C4:0F:AA:10:3F:09", -81), FoundDevice("JOYBIBIQ-A210", "C4:0F:AA:10:A2:10", -72)), {}, {}, {}, animate = false)
    },
    Shot("scan_bluetooth_off", scroll = false) { _ -> ScanContent(false, emptyList(), {}, {}, {}) },

    // live
    Shot("live_just_connected", state = { script { connect(); frame(21) } }, content = { s -> live(s)() }),
    Shot("live_mid_cook", ALL_VARIANTS, state = { script { cookFor(40) } }, content = { s -> live(s)() }),
    Shot("live_five_minutes_left", ALL_VARIANTS, state = { script { cookToAlarm(AlertKind.FIVE_MINUTES) } }, content = { s -> live(s)() }),
    Shot("live_take_out_alarm", ALL_VARIANTS, state = { script { cookToAlarm(AlertKind.PULL) } }, content = { s -> live(s)() }),
    Shot("live_take_out_alarm_left_on_plan_tab", state = { script { cookToAlarm(AlertKind.PULL) } }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("live_resting_bread", state = { script(BREAD) { cookToAlarm(AlertKind.PULL); rest(6) } }, content = { s -> live(s)() }),
    Shot("live_take_out_alarm_bread_en", listOf(Variant("en_light", lang = "en")), state = { script(BREAD) { cookToAlarm(AlertKind.PULL) } }, content = { s -> live(s)() }),
    Shot("live_five_minutes_bread", state = { script(BREAD) { cookFor(40) } }, content = { s ->
        LiveScreen(s.state.copy(alarm = AlarmInfo(99, AlertKind.FIVE_MINUTES, null, null)), C, {}, {}, {})
    }),
    Shot("live_mid_cook_fahrenheit", state = { script { cookFor(40) } }, content = { s -> live(s, unit = F)() }),
    Shot("live_take_out_alarm_fahrenheit", state = { script { cookToAlarm(AlertKind.PULL) } }, content = { s -> live(s, unit = F)() }),
    Shot("live_goal_reached_bread", state = { script(CookPlan(goalC = 50.0, foodId = "other_rye_bread")) { cookToAlarm(AlertKind.PULL) } }, content = { s -> live(s)() }),
    Shot("live_resting", ALL_VARIANTS, state = { script { cookToAlarm(AlertKind.PULL); rest(6) } }, content = { s -> live(s)() }),
    Shot("live_done", ALL_VARIANTS, state = { script { cookToAlarm(AlertKind.PULL); rest(2); restUntilDone() } }, content = { s -> live(s)() }),
    Shot("live_connection_lost_stale", ALL_VARIANTS, state = {
        script { cookFor(40); link._state.value = LinkState.RECONNECTING; wait(150) }
    }, content = { s -> live(s)() }),
    Shot("live_bluetooth_off", state = {
        script { cookFor(40); link._state.value = LinkState.WAITING_FOR_BLUETOOTH; wait(30) }
    }, content = { s -> live(s)() }),
    Shot("live_signal_lost", state = { script { cookFor(40); frame(0, status = 8) } }, content = { s -> live(s)() }),
    Shot("live_low_battery", state = { script { cookFor(40); frame(state.cook.probe!!.tempC, status = 5) } }, content = { s -> live(s)() }),
    Shot("live_setpoint_not_confirmed", state = { script { cookFor(40); controller.sendSetpoint(60); wait(10) } }, content = { s -> live(s, tab = Tab.THERMOMETER)() }),
    Shot("live_probe_2", state = { script { cookFor(40); base(probes = 2); link.emit(probe2(34)); wait(1) } }, content = { s -> live(s, tab = Tab.THERMOMETER)() }),
    // the real path: a cook that was left 40 minutes ago, new meat on the probe; a normal new cook runs and the old one is offered
    Shot("live_old_cook_choice", state = { script { cookFor(20); controller.disconnect(); wait(40 * 60); cookFor(3) } }, content = { s -> LiveScreen(s.state, C, {}, {}, {}) }),
    Shot("live_thermometer_tab", ALL_VARIANTS, state = { script { cookFor(40); base(probes = 1) } }, content = { s -> live(s, tab = Tab.THERMOMETER)() }),
    Shot("live_thermometer_tab_probe_2", state = { script { cookFor(40); base(probes = 2); link.emit(probe2(34)); wait(1) } }, content = { s -> live(s, tab = Tab.THERMOMETER)() }),
    Shot("live_plan_tab", ALL_VARIANTS, state = { script(planOf(ROAST_PLAN, roundPreset())) { cookFor(20) } }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("audibility_warnings", scroll = false) { _ ->
        Page { AlarmAudibilityContent(listOf(AlarmProblem.VOLUME_OFF, AlarmProblem.NOTIFICATIONS_OFF)); FullScreenCard(onDismiss = {}) }
    },
    Shot("live_fullscreen_alarm_hint", state = { script { cookFor(40) } }, content = { s -> live(s, seen = false)() }),

    // plan
    Shot("plan_round", ALL_VARIANTS, state = { script(planOf(ROAST_PLAN, roundPreset())) }) { _ -> PlanScreen(C, {}) },
    // the line above "Use this plan", with the thermometer connected inside the tabs
    Shot("plan_tab_confirmed", ALL_VARIANTS, state = { followScript(follow = true) }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("plan_tab_not_confirmed", ALL_VARIANTS, state = { followScript(follow = true, echo = false) }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("plan_tab_follow_off", ALL_VARIANTS, state = { followScript(follow = false, echo = false) }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("plan_tab_sound_off", ALL_VARIANTS, state = { followScript(follow = true, soundOn = false) }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("plan_tab_changed_on_thermometer", ALL_VARIANTS, state = { followScript(follow = true) { alarmC += 3; wait(30); frame(curve(elapsedS)) } }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("plan_tab_resting", ALL_VARIANTS, state = { followScript(follow = true) { cookToAlarm(AlertKind.PULL); rest(2) } }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("plan_tab_done", ALL_VARIANTS, state = { followScript(follow = true) { cookToAlarm(AlertKind.PULL); rest(2); restUntilDone() } }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("plan_tab_waiting", state = { script(planOf(ROAST_PLAN, roundPreset()).copy(autoSend = true)) { connect() } }, content = { s -> live(s, tab = Tab.PLAN)() }),
    Shot("plan_not_connected", ALL_VARIANTS, state = { script(planOf(ROAST_PLAN, roundPreset()).copy(autoSend = true)) }) { _ -> PlanScreen(C, {}) },
    Shot("plan_round_fahrenheit", state = { script(planOf(ROAST_PLAN, roundPreset())) }) { _ -> PlanScreen(F, {}) },
    Shot("plan_picker", dialog = true, scroll = false, state = { script(planOf(ROAST_PLAN, roundPreset())) }, interact = { tap(it, "preset_open") }) { _ -> PlanScreen(C, {}) },
    Shot("plan_picker_levels", dialog = true, scroll = false, state = { script(ROAST_PLAN) }, interact = { tap(it, "preset_open"); tap(it, "food_row_beef_steak") }) { _ -> PlanScreen(C, {}) },
    Shot("plan_no_estimate_food", state = { script(CookPlan(ovenC = null, goalC = 96.0, foodId = "other_rye_bread")) }) { _ -> PlanScreen(C, {}) },
    Shot("plan_flat", state = { script(planOf(CookPlan(ovenC = 200.0, shape = Shape.FLAT, thicknessCm = 3.0), flatPreset())) }) { _ -> PlanScreen(C, {}) },
    Shot("plan_no_oven_temperature", state = { script(planOf(CookPlan(ovenC = null, shape = Shape.ROUND, weightKg = 1.8), roundPreset())) }) { _ -> PlanScreen(C, {}) },
    Shot("plan_below_minimum_doneness", ALL_VARIANTS, state = { script(CookPlan(ovenC = 200.0, goalC = 55.0, shape = Shape.OBLONG, weightKg = 1.2, category = PasteurCategory.OTHER_MEAT, foodId = "pork_chops")) }) { _ -> PlanScreen(C, {}) },

    // dialogs and cards
    Shot("add_note_dialog", dialog = true, scroll = false, state = { script { cookFor(40) } }, interact = { tap(it, "add_note") }, content = { s -> live(s)() }),
    Shot("custom_alerts_list", scroll = false, prepare = { c ->
        io { c.db.clearAllTables(); c.db.customAlerts().upsert(CustomAlertEntity(kind = "RISES_TO", value = 45.0, repeat = false, label = "Vend kødet")); c.db.customAlerts().upsert(CustomAlertEntity(kind = "FALLS_TO", value = 35.0, repeat = true, label = "")) }
    }) { _ -> Page { CustomAlertsCard(C) } },
    Shot("custom_alert_editor", dialog = true, scroll = false, interact = { tap(it, "custom_alert_add") }) { _ -> Page { CustomAlertsCard(C) } },
    Shot("live_menu", dialog = true, scroll = false, state = { script { cookFor(40) } }, interact = { it.onNodeWithTag("menu").performClick() }, content = { s -> live(s)() }),
    Shot("new_cook_confirm", dialog = true, scroll = false, state = { script { cookToAlarm(AlertKind.PULL); rest(2); restUntilDone() } }, interact = { tap(it, "new_cook") }, content = { s -> live(s)() }),
    Shot("base_controls_card", scroll = false, state = { script { cookFor(20) } }) { s -> Page { BaseControlsCard(s.state, s.controller) } },
    Shot("pasteurisation_card", scroll = false, state = { script(ROAST_PLAN.copy(category = PasteurCategory.POULTRY)) { cookFor(60) } }) { s ->
        Page { PasteurCard(s.state.cook.samples, PasteurCategory.POULTRY, C) }
    },

    // history
    Shot("history_empty", scroll = false, prepare = { c -> io { c.db.clearAllTables() } }) { _ -> HistoryScreen(C, {}, {}) },
    Shot("history_with_cooks", prepare = { seedHistory(it) }) { _ -> HistoryScreen(C, {}, {}) },
    Shot("cook_detail", prepare = { seedHistory(it) }) { _ -> CookDetailScreen(seededId, C, {}, {}) },

    // settings, diagnostics
    Shot("settings", ALL_VARIANTS) { _ -> SettingsScreen(Settings(), {}) },
    Shot("diagnostics", state = { script { cookFor(15) } }) { _ -> DiagnosticsScreen({}) },

    // notifications, as data: the title, text and buttons of the notification the app builds
    Shot("notification_status_live", scroll = false, state = { script { cookFor(40) } }) { s ->
        val ctx = LocalContext.current
        val m = StatusModel.of(s.state) as StatusModel.Live
        val title = ctx.getString(R.string.notification_title, Format.degUnit(m.coreC, C))
        val text = m.remainingSec?.let { ctx.getString(R.string.time_left, Format.duration(ctx, it)) } ?: ctx.getString(R.string.notification_text_waiting)
        Page { NotificationData("Status, ongoing", Notifications.status(ctx, title, text)) }
    },
    Shot("notification_status_connection_lost", scroll = false, state = { script { cookFor(40); link._state.value = LinkState.RECONNECTING; wait(150) } }) { s ->
        val ctx = LocalContext.current
        val m = StatusModel.of(s.state) as StatusModel.Lost
        val text = ctx.getString(R.string.notification_lost_text, Format.degUnit(m.lastC!!, C), Format.clock(ctx, m.atMs!!))
        Page { NotificationData("Status, ongoing", Notifications.status(ctx, ctx.getString(R.string.notification_lost_title), text)) }
    },
    Shot("notification_alarm_take_out", scroll = false, state = { script { cookToAlarm(AlertKind.PULL) } }) { s ->
        val ctx = LocalContext.current
        val a = s.state.alarm!!
        Page { NotificationData("Alarm channel, high priority", Notifications.alarm(ctx, a, AlertText.title(ctx, a, C), AlertText.text(ctx, a, C))) }
    },
    Shot("notification_alarm_five_minutes", scroll = false, state = { script { cookToAlarm(AlertKind.FIVE_MINUTES) } }) { s ->
        val ctx = LocalContext.current
        val a = s.state.alarm!!
        Page { NotificationData("Alarm channel, high priority", Notifications.alarm(ctx, a, AlertText.title(ctx, a, C), AlertText.text(ctx, a, C))) }
    },
    Shot("notification_alarm_take_out_fahrenheit_bread", scroll = false, state = { script(BREAD) { cookToAlarm(AlertKind.PULL) } }) { s ->
        val ctx = LocalContext.current
        val a = s.state.alarm!!
        Page { NotificationData("Alarm channel, high priority", Notifications.alarm(ctx, a, AlertText.title(ctx, a, F, s.state.plan), AlertText.text(ctx, a, F, s.state.plan), s.state.plan.neutralFood)) }
    },
    Shot("notification_thermometer_gone", listOf(DA_LIGHT, Variant("en_light", lang = "en")), scroll = false) { _ ->
        Page { NotificationData("Status channel, one-off message", Notifications.stopped(LocalContext.current, early = true)) }
    },
    Shot("notification_stopped_looking", scroll = false) { _ ->
        Page { NotificationData("Status channel, one-off message", Notifications.stopped(LocalContext.current)) }
    },
)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenshotsTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val out = File(System.getProperty("omp.shots.out") ?: "build/shots-out").apply { mkdirs() }
    private val app get() = ApplicationProvider.getApplicationContext<Application>() as OpenMeatProbeApp

    @Test fun render_every_scene() {
        if (System.getenv("OMP_ONLY") == null) out.listFiles { f -> f.extension == "png" }?.forEach { it.delete() }
        val shots = ArrayList<File>(); val fulls = ArrayList<File>(); val failures = ArrayList<String>()
        val only = System.getenv("OMP_ONLY")?.split(',')?.toSet()
        for ((i, scene) in SCENES.withIndex()) {
            if (only != null && scene.id !in only) continue
            val nn = "%02d".format(i + 1)
            for (v in scene.variants) {
                try {
                    val img = render(scene, v, heightDp = 914)
                    val f = File(out, "${nn}_${scene.id}_${v.tag}.png"); ImageIO.write(img, "png", f); shots += f
                    if (scene.scroll) {
                        val full = renderFull(scene, v)
                        if (full != null) { val ff = File(out, "${nn}_${scene.id}_${v.tag}_full.png"); ImageIO.write(full, "png", ff); fulls += ff }
                    }
                    println("SHOT ok   $nn ${scene.id} ${v.tag}")
                } catch (e: Throwable) {
                    failures += "$nn ${scene.id} ${v.tag}: ${e::class.simpleName} ${e.message?.take(300)}"
                    println("SHOT FAIL $nn ${scene.id} ${v.tag}: $e")
                    e.printStackTrace(System.out)
                }
            }
        }
        RuntimeEnvironment.setFontScale(1f)
        if (only == null) {
            ContactSheets.build(shots, out, "sheet", perSheet = 8, fitHeight = true)
            ContactSheets.build(fulls, out, "sheet_full", perSheet = 4, fitHeight = false)
        }
        println("SHOTS: ${shots.size} screens, ${fulls.size} full-height, ${failures.size} failures -> ${out.absolutePath}")
        assertTrue("scenes failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /** The scene at a height tall enough for its whole scroll content, cropped to the content; null when it fits one screen. */
    private fun renderFull(scene: Shot, v: Variant): BufferedImage? {
        var h = if (v.fontScale > 1f) 7000 else 3500
        repeat(3) {
            val img = render(scene, v, h)
            val density = 420 / 160.0
            // the plan page's fixed bar (and whatever is below it) and the tab screens' navigation bar are at the bottom of any height: not content
            val bar = barTop
            val ignore = if (bar != null) img.height - bar else if (scene.id.startsWith("live_")) (150 * density).toInt() else 0
            val last = lastContentRow(img, ignore)
            if (last < img.height - ignore - 8 * density) {
                val keep = minOf(img.height, last + (24 * density).toInt())
                if (bar == null) return if (keep <= (914 * density).toInt() + 4) null else img.getSubimage(0, 0, img.width, keep)
                if (keep + ignore <= (914 * density).toInt() + 4) return null
                // the content, then the bar right under it
                val out = BufferedImage(img.width, keep + ignore, BufferedImage.TYPE_INT_ARGB)
                val g = out.createGraphics()
                g.drawImage(img.getSubimage(0, 0, img.width, keep), 0, 0, null)
                g.drawImage(img.getSubimage(0, bar, img.width, ignore), 0, keep, null)
                g.dispose()
                return out
            }
            h *= 2
        }
        error("content taller than the capture")
    }

    /** Where the plan page's fixed bar starts in the latest picture; null on other screens. */
    private var barTop: Int? = null

    private fun lastContentRow(img: BufferedImage, ignoreBottom: Int = 0): Int {
        val bg = img.getRGB(2, img.height - 1 - ignoreBottom)
        for (y in img.height - 1 - ignoreBottom downTo 0) for (x in 0 until img.width step 3) if (img.getRGB(x, y) != bg) return y
        return 0
    }

    private fun render(scene: Shot, v: Variant, heightDp: Int): BufferedImage {
        RuntimeEnvironment.setFontScale(v.fontScale)
        RuntimeEnvironment.setQualifiers("${v.lang}-w${v.widthDp}dp-h${heightDp}dp-port-${if (v.dark) "night" else "notnight"}-420dpi")
        java.util.Locale.setDefault(java.util.Locale(v.lang))
        io.github.coffee0297.openmeatprobe.ui.AlarmAudibility.testOverride = scene.problems
        rule.mainClock.autoAdvance = true
        val ctx: Context = app
        val scripted = scene.state()
        val container = AppContainer(app, scripted.controller)
        app.container = container
        io { container.db.clearAllTables() } // every scene starts from an empty database
        scene.prepare(container)
        ActivityScenario.launch(ComponentActivity::class.java).use { sc ->
            sc.onActivity { a ->
                // the display follows the qualifiers above but the activity's resources keep 1 px per dp: give them the real density and font scale
                // (Compose and its dialog windows read both from here)
                val res = a.resources
                res.displayMetrics.density = 420 / 160f; res.displayMetrics.densityDpi = 420; res.displayMetrics.scaledDensity = 420 / 160f * v.fontScale
                res.configuration.densityDpi = 420; res.configuration.fontScale = v.fontScale
                a.setContent { OpenMeatProbeTheme(dark = v.dark) { scene.content(scripted) } }
            }
            rule.waitForIdle()
            settle()
            // a dialog's text field blinks its cursor for ever, so Compose never reports idle: step the clock by hand
            if (scene.dialog) rule.mainClock.autoAdvance = false
            scene.interact(rule)
            barTop = if (scene.dialog) null else rule.onAllNodesWithTag("plan_bar").fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top?.toInt()
            if (scene.dialog) repeat(5) { shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(200) } else settle()
            if (scene.dialog) {
                val f = File(out, "_dialog_tmp.png")
                captureScreenRoboImage(f.path)
                val img = ImageIO.read(f); f.delete()
                rule.mainClock.autoAdvance = true
                return img
            }
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            return BufferedImage(bmp.width, bmp.height, BufferedImage.TYPE_INT_ARGB).also { it.setRGB(0, 0, bmp.width, bmp.height, px, 0, bmp.width) }
        }
    }

    /** Lets Room and DataStore (real threads) deliver to the main thread. */
    private fun settle() { repeat(12) { Thread.sleep(40); rule.waitForIdle() } }
}
