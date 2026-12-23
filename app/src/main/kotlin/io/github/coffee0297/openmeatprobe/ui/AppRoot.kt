package io.github.coffee0297.openmeatprobe.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.coffee0297.openmeatprobe.core.Phase
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.ui.screens.DiagnosticsScreen
import io.github.coffee0297.openmeatprobe.data.Settings
import io.github.coffee0297.openmeatprobe.ui.screens.CookDetailScreen
import io.github.coffee0297.openmeatprobe.ui.screens.HistoryScreen
import io.github.coffee0297.openmeatprobe.ui.screens.LiveScreen
import androidx.navigation.NavType
import androidx.navigation.navArgument
import io.github.coffee0297.openmeatprobe.ui.screens.PlanScreen
import io.github.coffee0297.openmeatprobe.ui.screens.SettingsScreen
import io.github.coffee0297.openmeatprobe.ui.screens.ScanScreen
import io.github.coffee0297.openmeatprobe.ui.screens.StartScreen

object Routes {
    const val START = "start"
    const val SCAN = "scan"
    const val LIVE = "live"
    const val DIAGNOSTICS = "diagnostics"
    const val SETTINGS = "settings"
    const val PLAN = "plan"
    const val HISTORY = "history"
    const val DETAIL = "cook"
}

@Composable
fun AppRoot(alarmOpens: Int, freshLaunch: Boolean = true) {
    val context = LocalContext.current
    val container = context.container
    val nav = rememberNavController()
    val state by container.controller.state.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val startRoute = remember { if (container.controller.state.value.active) Routes.LIVE else Routes.START }

    // Only a real start of the app reconnects; a rotation (the activity is recreated) after Disconnect must not.
    LaunchedEffect(Unit) { container.autoReconnect(freshLaunch) }
    // Alarm notification opened the app: go straight to the live screen.
    LaunchedEffect(alarmOpens) {
        if (alarmOpens > 0 && state.active) nav.navigate(Routes.LIVE) { launchSingleTop = true }
    }
    // A connection that was started (or reconnected) anywhere shows the live screen; when the session ends (Disconnect in the
    // notification, giving up) the live screen is left. Keyed on the destination too, so it also holds when the screen was
    // restored or navigated to after the session had ended.
    val current = nav.currentBackStackEntryAsState().value?.destination?.route
    LaunchedEffect(state.active, current) {
        if (state.active && (current == Routes.START || current == Routes.SCAN)) nav.navigate(Routes.LIVE) { popUpTo(Routes.START) { inclusive = true } }
        if (!state.active && current == Routes.LIVE) nav.navigate(Routes.START) { popUpTo(Routes.LIVE) { inclusive = true } }
    }

    // every back control pops its own page by name: a second tap while it is leaving then pops nothing
    NavHost(nav, startDestination = startRoute) {
        composable(Routes.START) {
            StartScreen(
                hasSavedCook = state.cook.samples.isNotEmpty() && state.cook.phase != Phase.DONE,
                onHistory = { nav.navigate(Routes.HISTORY) },
                onConnect = { nav.navigate(Routes.SCAN) },
                onSimulate = { container.startSimulated() },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onPlan = { nav.navigate(Routes.PLAN) },
                onOpenCook = { id -> nav.navigate("${Routes.DETAIL}/$id") },
            )
        }
        composable(Routes.SCAN) {
            ScanScreen(
                onBack = { nav.popBackStack(Routes.SCAN, inclusive = true) },
                onPicked = { address -> container.connect(address) },
            )
        }
        composable(Routes.LIVE) {
            LiveScreen(
                state = state,
                unit = settings.unit,
                onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onHistory = { nav.navigate(Routes.HISTORY) },
                fullScreenHintSeen = settings.fullScreenHintSeen,
                alarmOpens = alarmOpens,
            )
        }
        composable(Routes.HISTORY) {
            HistoryScreen(settings.unit, onBack = { nav.popBackStack(Routes.HISTORY, inclusive = true) }, onOpen = { id -> nav.navigate("${Routes.DETAIL}/$id") })
        }
        composable("${Routes.DETAIL}/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            CookDetailScreen(
                id = entry.arguments?.getLong("id") ?: 0L,
                unit = settings.unit,
                onBack = { nav.popBackStack("${Routes.DETAIL}/{id}", inclusive = true) },
                onCookAgain = { cook ->
                    container.cookAgain(cook)
                    // Back to the start screen, or the live screen when a thermometer is connected.
                    nav.navigate(if (state.active) Routes.LIVE else Routes.START) { launchSingleTop = true; popUpTo(Routes.START) { inclusive = state.active } }
                },
            )
        }
        composable(Routes.SETTINGS) { SettingsScreen(settings, onBack = { nav.popBackStack(Routes.SETTINGS, inclusive = true) }, onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) }) }
        composable(Routes.PLAN) { PlanScreen(settings.unit, onBack = { nav.popBackStack(Routes.PLAN, inclusive = true) }) }
        composable(Routes.DIAGNOSTICS) { DiagnosticsScreen(onBack = { nav.popBackStack(Routes.DIAGNOSTICS, inclusive = true) }) }
    }
}
