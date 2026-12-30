package com.desk.dashboard.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The photo showing now. [empty] is null until the folder has been read. */
class Slideshow(val image: ImageBitmap?, val empty: Boolean?, val next: () -> Unit)

/** Goes through the photos in [folder], a new one every [seconds], each decoded for [maxPx] pixels. */
@Composable
fun rememberSlideshow(folder: Uri, shuffle: Boolean, seconds: Int, maxPx: Int, fullColour: Boolean = false): Slideshow {
    val context = LocalContext.current
    val photos by produceState<List<Uri>?>(null, folder, shuffle) {
        value = withContext(Dispatchers.IO) { Photos.list(context, folder) }.let { if (shuffle) it.shuffled() else it }
    }
    var index by remember(folder) { mutableIntStateOf(0) }
    val count = photos?.size ?: 0
    // Keyed on the index too, so a photo skipped to by hand gets its full time.
    LaunchedEffect(photos, seconds, index) {
        if (count > 1) { delay(seconds * 1000L); index = (index + 1) % count }
    }
    var image by remember(folder) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(photos, index, maxPx) {
        val uri = photos?.getOrNull(index) ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) { Photos.decode(context, uri, maxPx, fullColour) }
        // One that can't be read is skipped rather than leaving a gap.
        if (decoded != null) image = decoded.asImageBitmap() else if (count > 1) index = (index + 1) % count
    }
    return Slideshow(image, photos?.isEmpty()) { if (count > 0) index = (index + 1) % count }
}

object Photos {
    /** Images directly in a folder the user picked; empty if it's gone or access was withdrawn. */
    fun list(context: Context, tree: Uri): List<Uri> = runCatching {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val out = mutableListOf<Uri>()
        context.contentResolver.query(
            children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1)?.startsWith("image/") == true) out += DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
            }
        }
        out.take(500)
    }.getOrDefault(emptyList())

    /** Decodes a photo no larger than needed for [maxPx] (keeps memory low on big photos), the right way up.
     *  [fullColour] avoids bands in skies, at twice the memory: worth it for a photo filling the screen. */
    fun decode(context: Context, uri: Uri, maxPx: Int, fullColour: Boolean = false): Bitmap? = runCatching {
        fun open() = context.contentResolver.openInputStream(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = if (fullColour) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565 }
        val bmp = open()?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        // Cameras save portrait photos lying down, with a note of which way is up.
        val orientation = runCatching {
            open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull()
        val turn = upright(orientation ?: ExifInterface.ORIENTATION_NORMAL) ?: return bmp
        Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, turn, true)
    }.getOrNull()

    private fun upright(orientation: Int): Matrix? = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> Matrix().apply { postRotate(90f) }
        ExifInterface.ORIENTATION_ROTATE_180 -> Matrix().apply { postRotate(180f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> Matrix().apply { postRotate(270f) }
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Matrix().apply { postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> Matrix().apply { postScale(1f, -1f) }
        ExifInterface.ORIENTATION_TRANSPOSE -> Matrix().apply { postRotate(90f); postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> Matrix().apply { postRotate(270f); postScale(-1f, 1f) }
        else -> null
    }
}
