package io.github.coffee0297.openmeatprobe.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * From Android 14 the full-screen intent permission can be off by default. Without it the pull alarm is only a
 * heads-up notification (plus the sound), not a screen over the lock screen; the app says so and links to the setting.
 */
object FullScreenHint {
    fun showInSettings(sdkInt: Int, allowed: Boolean): Boolean = sdkInt >= 34 && !allowed

    fun showOnLive(sdkInt: Int, allowed: Boolean, seen: Boolean): Boolean = showInSettings(sdkInt, allowed) && !seen

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun settingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= 34) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + context.packageName))
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
}
