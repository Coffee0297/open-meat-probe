package io.github.coffee0297.openmeatprobe.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.cook.LogDirection
import io.github.coffee0297.openmeatprobe.cook.LogEntry
import java.io.File
import java.util.Locale

/**
 * The text of the shared diagnostics file: app version, Android release and SDK, and the last
 * frames. It holds no thermometer address or name and no device manufacturer or model.
 */
object DiagnosticsReport {
    fun build(
        entries: List<LogEntry>, versionName: String, versionCode: Long, androidRelease: String, sdkInt: Int,
        maxFrames: Int = 200,
    ): String {
        val newestFirst = entries.takeLast(maxFrames).reversed()
        val newest = newestFirst.firstOrNull()?.atMs ?: 0L
        val sb = StringBuilder()
        sb.append("Open Meat Probe diagnostics\n")
        sb.append("App: ").append(versionName).append(" (").append(versionCode).append(")\n")
        sb.append("Android: ").append(androidRelease).append(" (SDK ").append(sdkInt).append(")\n")
        sb.append("Frames: ").append(newestFirst.size).append(", newest first, time in seconds before the newest\n\n")
        for (e in newestFirst) {
            val dir = when (e.direction) { LogDirection.IN -> "IN  "; LogDirection.OUT -> "OUT "; LogDirection.NOTE -> "NOTE" }
            sb.append(String.format(Locale.ROOT, "-%.1f s  ", (newest - e.atMs) / 1000.0)).append(dir).append("  ")
            if (e.hex.isNotEmpty()) sb.append(e.hex).append("  ")
            sb.append(e.text).append('\n')
        }
        return sb.toString()
    }

    /** Writes the report to the cache folder and opens the share sheet for it. */
    fun share(context: Context, text: String) {
        val dir = File(context.cacheDir, "diagnostics").apply { mkdirs() }
        val file = File(dir, "open-meat-probe-diagnostics.txt")
        file.writeText(text)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.diagnostics_title))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("", uri)
        val chooser = Intent.createChooser(send, context.getString(R.string.share_diagnostics_chooser))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
