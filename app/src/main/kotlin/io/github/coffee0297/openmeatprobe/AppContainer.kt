package io.github.coffee0297.openmeatprobe

import android.app.Application
import android.content.Context
import io.github.coffee0297.openmeatprobe.ble.GattThermometerLink
import io.github.coffee0297.openmeatprobe.ble.Scanner
import io.github.coffee0297.openmeatprobe.ble.SimulatedThermometerLink
import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.data.AppDatabase
import io.github.coffee0297.openmeatprobe.data.DataStoreDeviceStore
import io.github.coffee0297.openmeatprobe.data.SettingsRepository
import io.github.coffee0297.openmeatprobe.service.CookService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Manual dependency injection: one container, held by the [Application]. */
class AppContainer(private val app: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val scanner = Scanner(app)

    val settings = SettingsRepository(app)
    private val db by lazy { AppDatabase.create(app) }

    /** Clock speed of the simulated thermometer; instrumented tests raise it to reach the pull alarm quickly. */
    @Volatile var simulatedSpeed = SimulatedThermometerLink.DEFAULT_SPEED

    val controller = CookController(
        scope = scope,
        store = DataStoreDeviceStore(app),
        factory = object : LinkFactory {
            override fun gatt(): ThermometerLink = GattThermometerLink(app, scope)
            override fun simulated(): ThermometerLink = SimulatedThermometerLink(scope, speed = simulatedSpeed)
        },
        calibrations = db.calibrations(),
    )

    init {
        scope.launch {
            val first = settings.settings.first()
            controller.setAlerts(first.alerts)
            controller.setPlan(first.plan)
            controller.loadCalibrations()
            settings.settings.map { it.alerts }.distinctUntilChanged().collect { controller.setAlerts(it) }
        }
    }

    /** Applies a plan edit to the running cook and remembers it as the default for the next one. */
    fun updatePlan(plan: CookPlan) {
        controller.setPlan(plan)
        scope.launch { settings.savePlan(plan) }
    }

    fun setAlert(kind: AlertKind, on: Boolean) { scope.launch { settings.setAlert(kind, on) } }

    fun setUnit(unit: TempUnit) { scope.launch { settings.setUnit(unit) } }

    /** Connects to a real thermometer and keeps the cook alive in the foreground service. */
    fun connect(address: String) {
        controller.connect(address)
        CookService.start(app)
    }

    /** Reconnects to the remembered thermometer when Bluetooth permission is already granted. */
    suspend fun autoReconnect() {
        if (io.github.coffee0297.openmeatprobe.ui.Permissions.hasConnect(app) && controller.autoReconnect()) CookService.start(app)
    }

    fun startSimulated() {
        controller.startSimulated()
        CookService.start(app)
    }
}

class OpenMeatProbeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

val Context.container: AppContainer get() = (applicationContext as OpenMeatProbeApp).container
