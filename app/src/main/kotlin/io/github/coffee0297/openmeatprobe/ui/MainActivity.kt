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
import io.github.coffee0297.openmeatprobe.ui.theme.OpenMeatProbeTheme

class MainActivity : ComponentActivity() {
    /** Bumped each time the activity is opened from an alarm notification. */
    private var alarmOpens by mutableIntStateOf(0)

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(LanguageStore.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            OpenMeatProbeTheme { AppRoot(alarmOpens) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_ALARM, false) != true) return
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
