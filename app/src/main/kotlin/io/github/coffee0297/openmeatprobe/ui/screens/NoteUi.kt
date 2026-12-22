package io.github.coffee0297.openmeatprobe.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.CookNote
import io.github.coffee0297.openmeatprobe.ui.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Decodes a photo scaled to about [maxPx] on its long side and turned upright by its EXIF tag. */
fun decodePhoto(path: String, maxPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
    val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val degrees = try {
        when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
        }
    } catch (e: Exception) { 0f }
    return if (degrees == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
}

@Composable
fun PhotoImage(path: String, description: String, size: Dp?, modifier: Modifier = Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, path) { value = withContext(Dispatchers.IO) { decodePhoto(path, 1200)?.asImageBitmap() } }
    val b = bitmap ?: return
    val m = (if (size != null) modifier.size(size) else modifier.fillMaxWidth()).semantics { contentDescription = description }
    Image(b, null, m, contentScale = if (size != null) ContentScale.Crop else ContentScale.FillWidth)
}

/** The notes of a cook, one row each: time, text, small photo. Tap a row to open it. */
@Composable
fun NoteList(notes: List<CookNote>, onOpen: (CookNote) -> Unit, modifier: Modifier = Modifier, startMs: Long? = null) {
    val context = LocalContext.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (n in notes.sortedBy { it.t }) {
            val time = Format.elapsed(n.t)
            val clock = startMs?.let { Format.clock(context, it + (n.t * 1000).toLong()) }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onOpen(n) }.testTag("note_row"),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.widthIn(min = 56.dp)) {
                    Text(time, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    if (clock != null) Text(stringResource(R.string.note_clock, clock), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(n.text.ifBlank { stringResource(R.string.note_photo_attached) }, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                n.photo?.let { PhotoImage(it, stringResource(R.string.note_photo_description, time), 48.dp) }
            }
        }
    }
}

/** A note opened from the list or from its marker on the chart. */
@Composable
fun NoteViewDialog(note: CookNote, onDismiss: () -> Unit) {
    val time = Format.elapsed(note.t)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.note_time, time)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (note.text.isNotBlank()) Text(note.text, modifier = Modifier.testTag("note_view_text"))
                note.photo?.let { PhotoImage(it, stringResource(R.string.note_photo_description, time), null) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("note_view_close")) { Text(stringResource(R.string.close)) } },
    )
}

/** Text, quick chips and an optional photo (photo picker or camera). [onSave] gets the text and the stored photo file. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddNoteDialog(onSave: (text: String, photo: File?) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val container = context.container
    val scope = rememberCoroutineScope()
    // Typed text, the attached photo and the camera target survive a rotation (paths are saved, not files).
    var text by rememberSaveable { mutableStateOf("") }
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    val photo = photoPath?.let { File(it) }
    val cameraTarget = cameraPath?.let { File(it) }
    fun setPhoto(f: File?) { photo?.takeIf { it != f }?.delete(); photoPath = f?.path }
    val failed = stringResource(R.string.note_photo_failed)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val f = container.importPhoto(uri)
            if (f == null) Toast.makeText(context, failed, Toast.LENGTH_SHORT).show() else setPhoto(f)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraTarget
        if (ok && f != null && f.length() > 0) setPhoto(f) else f?.delete()
        cameraPath = null
    }
    val chips = listOf(R.string.note_chip_foil, R.string.note_chip_heat_down, R.string.note_chip_turned, R.string.note_chip_wood)
    fun cancel() { photo?.delete(); onDismiss() }
    AlertDialog(
        onDismissRequest = ::cancel,
        title = { Text(stringResource(R.string.note_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    text, { text = it }, label = { Text(stringResource(R.string.note_hint)) },
                    modifier = Modifier.fillMaxWidth().testTag("note_text"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips.forEachIndexed { i, id ->
                        val label = stringResource(id)
                        AssistChip(onClick = { text = label }, label = { Text(label) }, modifier = Modifier.testTag("note_chip_$i"))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).testTag("note_pick_photo"),
                    ) { Text(stringResource(R.string.note_choose_photo)) }
                    OutlinedButton(
                        onClick = {
                            val f = container.newPhotoFile(); cameraPath = f.path
                            try { camera.launch(container.photoUri(f)) } catch (e: Exception) { f.delete(); cameraPath = null; Toast.makeText(context, failed, Toast.LENGTH_SHORT).show() }
                        },
                        modifier = Modifier.weight(1f).testTag("note_take_photo"),
                    ) { Text(stringResource(R.string.note_take_photo)) }
                }
                photo?.let { f ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PhotoImage(f.path, stringResource(R.string.note_photo_attached), 64.dp)
                        Text(stringResource(R.string.note_photo_attached), Modifier.weight(1f).testTag("note_photo_attached"))
                        TextButton(onClick = { setPhoto(null) }) { Text(stringResource(R.string.note_remove_photo)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(text, photo) },
                enabled = text.isNotBlank() || photo != null,
                modifier = Modifier.heightIn(min = 48.dp).testTag("note_save"),
            ) { Text(stringResource(R.string.note_save)) }
        },
        dismissButton = { TextButton(onClick = ::cancel) { Text(stringResource(R.string.cancel)) } },
    )
}
