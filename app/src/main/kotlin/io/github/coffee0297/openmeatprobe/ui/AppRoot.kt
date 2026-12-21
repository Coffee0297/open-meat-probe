package io.github.coffee0297.openmeatprobe.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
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
fun AppRoot(alarmOpens: Int) {
    val context = LocalContext.current
    val container = context.container
    val nav = rememberNavController()
    val state by container.controller.state.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val startRoute = remember { if (container.controller.state.value.active) Routes.LIVE else Routes.START }

    LaunchedEffect(Unit) { container.autoReconnect() }
    // Alarm notification opened the app: go straight to the live screen.
    LaunchedEffect(alarmOpens) {
        if (alarmOpens > 0 && state.active) nav.navigate(Routes.LIVE) { launchSingleTop = true }
    }
    // A connection that was started (or reconnected) anywhere shows the live screen; a disconnect leaves it.
    LaunchedEffect(state.active) {
        val current = nav.currentDestination?.route
        if (state.active && (current == Routes.START || current == Routes.SCAN)) nav.navigate(Routes.LIVE) { popUpTo(Routes.START) { inclusive = true } }
        if (!state.active && current == Routes.LIVE) nav.navigate(Routes.START) { popUpTo(Routes.LIVE) { inclusive = true } }
    }

    NavHost(nav, startDestination = startRoute) {
        composable(Routes.START) {
            StartScreen(
                hasSavedCook = state.cook.samples.isNotEmpty(),
                onHistory = { nav.navigate(Routes.HISTORY) },
                onConnect = { nav.navigate(Routes.SCAN) },
                onSimulate = { container.startSimulated() },
                onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onPlan = { nav.navigate(Routes.PLAN) },
            )
        }
        composable(Routes.SCAN) {
            ScanScreen(
                onBack = { nav.popBackStack() },
                onPicked = { address -> container.connect(address) },
            )
        }
        composable(Routes.LIVE) {
            LiveScreen(
                state = state,
                unit = settings.unit,
                onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                fullScreenHintSeen = settings.fullScreenHintSeen,
            )
        }
        composable(Routes.HISTORY) {
            HistoryScreen(settings.unit, onBack = { nav.popBackStack() }, onOpen = { id -> nav.navigate("${Routes.DETAIL}/$id") })
        }
        composable("${Routes.DETAIL}/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            CookDetailScreen(
                id = entry.arguments?.getLong("id") ?: 0L,
                unit = settings.unit,
                onBack = { nav.popBackStack() },
                onCookAgain = { cook ->
                    container.cookAgain(cook)
                    // Back to the start screen, or the live screen when a thermometer is connected.
                    nav.navigate(if (state.active) Routes.LIVE else Routes.START) { launchSingleTop = true; popUpTo(Routes.START) { inclusive = state.active } }
                },
            )
        }
        composable(Routes.SETTINGS) { SettingsScreen(settings, onBack = { nav.popBackStack() }) }
        composable(Routes.PLAN) { PlanScreen(settings.unit, onBack = { nav.popBackStack() }) }
        composable(Routes.DIAGNOSTICS) { DiagnosticsScreen(onBack = { nav.popBackStack() }) }
    }
}
