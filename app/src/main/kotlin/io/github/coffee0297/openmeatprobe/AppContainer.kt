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
import android.net.Uri
import androidx.core.content.FileProvider
import io.github.coffee0297.openmeatprobe.core.RestMethod
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.data.CustomAlertEntity
import io.github.coffee0297.openmeatprobe.core.CustomAlert
import io.github.coffee0297.openmeatprobe.core.CustomTrigger
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Manual dependency injection: one container, held by the [Application]. */
class AppContainer(private val app: Context, controllerOverride: CookController? = null) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val scanner = Scanner(app)

    val settings = SettingsRepository(app)
    val db by lazy { AppDatabase.create(app) }

    /** Clock speed of the simulated thermometer; instrumented tests raise it to reach the pull alarm quickly. */
    @Volatile var simulatedSpeed = SimulatedThermometerLink.DEFAULT_SPEED

    /** The time range chosen under the graph, kept for the session (a new process starts with the whole cook). */
    @Volatile var chartRange = io.github.coffee0297.openmeatprobe.core.ChartRange.WHOLE

    /** The language choice; the service listens to re-word its notifications. */
    val language = kotlinx.coroutines.flow.MutableStateFlow(LanguageStore.get(app))

    /** Test hook: replaces the Bluetooth link of [connect], so the service can be driven by a fake thermometer. */
    @Volatile var linkOverride: (() -> ThermometerLink)? = null

    /** Test hook: the simulated thermometer also reports a second probe. */
    @Volatile var simulatedProbe2 = false

    /** [controllerOverride] is a seam for the screenshot tests: a controller driven by a script instead of a thermometer. */
    val controller: CookController = controllerOverride ?: CookController(
        scope = scope,
        store = DataStoreDeviceStore(app),
        factory = object : LinkFactory {
            override fun gatt(): ThermometerLink = linkOverride?.invoke() ?: GattThermometerLink(app, scope)
            override fun simulated(): ThermometerLink = SimulatedThermometerLink(scope, speed = simulatedSpeed, probe2 = simulatedProbe2)
        },
        calibrations = db.calibrations(),
        cooks = db.cooks(),
    )

    /** Completes once the saved cook is restored: a reconnect waits for it (restore first, then reconnect). */
    private val restored = kotlinx.coroutines.CompletableDeferred<Unit>()
    private var autoReconnectTried = false

    init {
        controller.onPlanChanged = { plan -> scope.launch { settings.savePlan(plan) } }
        if (controllerOverride == null) scope.launch {
            val first = settings.settings.first()
            controller.setAlerts(first.alerts)
            controller.setCustomAlerts(db.customAlerts().all().map(::customOf))
            controller.setPlan(first.plan)
            controller.loadCalibrations()
            controller.resume()
            restored.complete(Unit)
            cleanOrphanPhotos()
            settings.settings.map { it.alerts }.distinctUntilChanged().collect { controller.setAlerts(it) }
        }
        if (controllerOverride == null) scope.launch { db.customAlerts().flow().collect { controller.setCustomAlerts(it.map(::customOf)) } }
    }

    private fun customOf(e: CustomAlertEntity) = CustomAlert(
        e.id, CustomTrigger.entries.firstOrNull { it.name == e.kind } ?: CustomTrigger.RISES_TO, e.value, e.repeat, e.label,
    )

    val customAlerts get() = db.customAlerts().flow()

    fun saveCustomAlert(a: CustomAlert) {
        scope.launch { db.customAlerts().upsert(CustomAlertEntity(a.id, a.trigger.name, a.value, a.repeat, a.label)) }
    }

    fun deleteCustomAlert(id: Long) { scope.launch { db.customAlerts().delete(id) } }

    /** Applies a plan edit to the running cook and remembers it as the default for the next one. */
    fun updatePlan(plan: CookPlan) {
        controller.setPlan(plan)
        scope.launch { settings.savePlan(plan) }
    }

    /** The plan page's button, see [CookController.applyPlan]. */
    fun applyPlan(plan: CookPlan) {
        controller.applyPlan(plan)
        scope.launch { settings.savePlan(plan) }
    }

    // ---- notes, photos, history ----

    private companion object { const val ORPHAN_AGE_MS = 60 * 60 * 1000L }

    private val photoDir get() = File(app.filesDir, "photos").apply { mkdirs() }

    /** A new empty file for a photo (camera target or copy of a picked image). */
    fun newPhotoFile(): File = File(photoDir, "note-" + UUID.randomUUID() + ".jpg")

    fun photoUri(file: File): Uri = FileProvider.getUriForFile(app, app.packageName + ".fileprovider", file)

    /** Copies a picked image into the app's private photo folder; null when it cannot be read. */
    suspend fun importPhoto(source: Uri): File? = withContext(Dispatchers.IO) {
        val out = newPhotoFile()
        try {
            val input = app.contentResolver.openInputStream(source) ?: return@withContext null
            input.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
            out
        } catch (e: Exception) { out.delete(); null }
    }

    /** Photo files no note refers to (a dialog that was left, a camera that never returned) are removed; recent ones may still be in use. */
    private suspend fun cleanOrphanPhotos() = withContext(Dispatchers.IO) {
        try {
            val used = db.cooks().allPhotoPaths().toSet()
            val cutoff = System.currentTimeMillis() - ORPHAN_AGE_MS
            photoDir.listFiles()?.forEach { if (it.path !in used && it.lastModified() < cutoff) it.delete() }
        } catch (e: Exception) { /* cleaning is best effort */ }
    }

    /**
     * Deletes the photo files of a cook, then the cook with its readings and notes. When it is the cook being recorded it is
     * ended first (a new empty cook starts), so the controller never writes to a missing row.
     */
    suspend fun deleteCook(id: Long) {
        controller.cookDeleted(id)
        controller.flushWrites()
        deleteCookRows(id)
    }

    private suspend fun deleteCookRows(id: Long) = withContext(Dispatchers.IO) {
        val dao = db.cooks()
        for (n in dao.notesWithPhotos(id)) n.photoPath?.let { File(it).delete() }
        dao.deleteCook(id)
    }

    /** "Cook this again": the stored plan becomes the current plan (the calibration stays per shape). */
    fun cookAgain(c: CookEntity) {
        val old = controller.state.value.plan
        updatePlan(
            CookPlan(
                ovenC = c.ovenC, goalC = c.goalC, shape = Shape.entries.firstOrNull { it.name == c.shape } ?: old.shape,
                weightKg = c.weightKg, thicknessCm = c.thicknessCm,
                rest = RestMethod.entries.firstOrNull { it.name == c.rest }, autoSend = true,
                category = io.github.coffee0297.openmeatprobe.core.PasteurCategory.entries.firstOrNull { it.name == c.category } ?: io.github.coffee0297.openmeatprobe.core.PasteurCategory.OFF,
                foodId = c.foodId,
            ),
        )
    }

    /** Puts a picked cut at the top of the recently used list. */
    fun rememberFood(id: String) { scope.launch { settings.pushRecentFood(id) } }

    fun setAlert(kind: AlertKind, on: Boolean) { scope.launch { settings.setAlert(kind, on) } }

    fun dismissFullScreenHint() { scope.launch { settings.setFullScreenHintSeen() } }

    /** Stores the language and makes it current for new contexts; the caller recreates its activity. */
    fun setLanguage(l: AppLanguage) {
        LanguageStore.set(app, l)
        language.value = l
    }

    fun setUnit(unit: TempUnit) { scope.launch { settings.setUnit(unit) } }

    /** Connects to a real thermometer and keeps the cook alive in the foreground service. */
    fun connect(address: String) {
        controller.connect(address)
        CookService.start(app)
    }

    /** Reconnects to the remembered thermometer when Bluetooth permission is already granted. */
    suspend fun autoReconnect(freshLaunch: Boolean = true) {
        // Once per process unless the app was really started anew: a rotation after Disconnect must not reconnect.
        val first = !autoReconnectTried
        autoReconnectTried = true
        if (!freshLaunch && !first) return
        restored.await()
        if (io.github.coffee0297.openmeatprobe.ui.Permissions.hasConnect(app) && controller.autoReconnect()) CookService.start(app)
    }

    fun startSimulated() {
        controller.startSimulated()
        CookService.start(app)
    }
}

open class OpenMeatProbeApp : Application() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(LanguageStore.wrap(base))

    lateinit var container: AppContainer
        internal set

    override fun onCreate() {
        super.onCreate()
        container = newContainer()
    }

    /** A seam for tests that run without the real database and settings. */
    protected open fun newContainer() = AppContainer(this)
}

val Context.container: AppContainer get() = (applicationContext as OpenMeatProbeApp).container
