package io.github.coffee0297.openmeatprobe.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.CookCsv
import io.github.coffee0297.openmeatprobe.core.CsvCook
import java.io.File

object Export {
    /** Writes the CSV to the cache and opens the share sheet (ACTION_SEND, text/csv). */
    fun share(context: Context, cook: CsvCook) {
        try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, CookCsv.fileName(cook.startMs))
            file.writeText(CookCsv.build(cook), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, context.getString(R.string.export_csv_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, R.string.export_failed, Toast.LENGTH_LONG).show()
        }
    }
}
