package io.github.coffee0297.openmeatprobe.ui

import android.content.Context
import android.content.Intent
import io.github.coffee0297.openmeatprobe.LanguageStore
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Bumped each time the activity is opened from an alarm notification. */
    private var alarmOpens by mutableIntStateOf(0)

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(LanguageStore.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        val fresh = savedInstanceState == null
        setContent {
            OpenMeatProbeTheme { AppRoot(alarmOpens, freshLaunch = fresh) }
        }
        // The lock-screen flags belong to the alarm screen only: reset them as soon as no alarm is sounding.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.controller.state.map { it.alarm == null }.distinctUntilChanged().collect { if (it) resetLockScreenFlags() }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.controller.setForeground(true)
    }

    override fun onStop() {
        resetLockScreenFlags()
        container.controller.setForeground(false)
        super.onStop()
    }

    private fun resetLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(false)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_ALARM, false) != true) return
        // consume the extra: a rotation or a later recreation must not open the alarm screen again
        intent.removeExtra(EXTRA_ALARM)
        alarmOpens++
        // The pull alarm opens the app over the lock screen and wakes the display.
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
    }

    companion object { const val EXTRA_ALARM = "io.github.coffee0297.openmeatprobe.ALARM" }
}
