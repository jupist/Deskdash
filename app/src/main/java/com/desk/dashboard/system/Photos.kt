package com.desk.dashboard.system

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random

private const val REREAD_MS = 10 * 60_000L

/** The photo showing now. [empty] is null until the folder has been read. */
class Slideshow(val image: ImageBitmap?, val empty: Boolean?, val next: () -> Unit)

/** Goes through the photos in [folder], a new one every [seconds], each decoded for [maxPx] pixels. */
@Composable
fun rememberSlideshow(folder: Uri, shuffle: Boolean, seconds: Int, maxPx: Int, fullColour: Boolean = false): Slideshow {
    val context = LocalContext.current
    var photos by remember(folder) { mutableStateOf<List<Uri>?>(null) }
    var index by remember(folder) { mutableIntStateOf(0) }
    LaunchedEffect(folder, shuffle) {
        photos = withContext(Dispatchers.IO) { Photos.list(context, folder) }.let { if (shuffle) it.shuffled() else it }
        index = 0
        // A frame can run for weeks: photos added or deleted meanwhile are picked up, without losing the place.
        while (true) {
            delay(REREAD_MS)
            val found = withContext(Dispatchers.IO) { Photos.list(context, folder) }
            val old = photos.orEmpty()
            val merged = Photos.merge(old, found, shuffle, index)
            if (merged == old) continue
            val at = merged.indexOf(old.getOrNull(index))
            index = if (at >= 0) at else index.coerceIn(0, maxOf(0, merged.lastIndex))
            photos = merged
        }
    }
    val count = photos?.size ?: 0
    // Keyed on the index too, so a photo skipped to by hand gets its full time.
    LaunchedEffect(photos, seconds, index) {
        if (count > 1) { delay(seconds * 1000L); index = (index + 1) % count }
    }
    var image by remember(folder) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(photos, index, maxPx) {
        if (photos?.isEmpty() == true) image = null
        val uri = photos?.getOrNull(index) ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) { Photos.decode(context, uri, maxPx, fullColour) }
        // One that can't be read is skipped rather than leaving a gap.
        if (decoded != null) image = decoded.asImageBitmap()
        else if (count > 1) { delay(500); index = (index + 1) % count } // not in a tight loop, should none be readable
    }
    return Slideshow(image, photos?.isEmpty()) { if (count > 0) index = (index + 1) % count }
}

/**
 * Picks a folder of photos, starting in the camera's. Older Android otherwise opens on an empty
 * "Recent" page, with the device's own storage hidden behind a menu.
 */
class PickPhotoFolder : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent =
        super.createIntent(context, input ?: CAMERA).putExtra("android.content.extra.SHOW_ADVANCED", true)

    private companion object {
        val CAMERA: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:DCIM")
    }
}

object Photos {
    /**
     * Images in a folder the user picked; if it only holds folders (as the camera's DCIM does), the
     * images in those. Empty if it's gone or access was withdrawn.
     */
    fun list(context: Context, tree: Uri): List<Uri> = runCatching {
        val (images, folders) = children(context, tree, DocumentsContract.getTreeDocumentId(tree))
        images.ifEmpty { folders.take(200).flatMap { children(context, tree, it).first } }
    }.getOrDefault(emptyList())

    /**
     * [old] brought up to date with what's in the folder now ([found]). Shuffled, the order so far
     * stays and new photos are mixed in after the one showing ([at]), so they come up this time round.
     */
    fun <T> merge(old: List<T>, found: List<T>, shuffle: Boolean, at: Int, random: Random = Random.Default): List<T> {
        if (!shuffle) return found
        val now = found.toHashSet()
        val had = old.toHashSet()
        val fresh = found.filter { it !in had }
        if (fresh.isEmpty() && old.all { it in now }) return old
        val done = old.take(at + 1).filter { it in now }
        val ahead = old.drop(at + 1).filter { it in now }
        // Drawn at random from the two, so what was ahead keeps its order.
        val fromFresh = (List(fresh.size) { true } + List(ahead.size) { false }).shuffled(random)
        val f = fresh.shuffled(random).iterator()
        val a = ahead.iterator()
        return done + fromFresh.map { if (it) f.next() else a.next() }
    }

    /** The images in a folder, and the ids of the folders in it (hidden ones aside). */
    private fun children(context: Context, tree: Uri, id: String): Pair<List<Uri>, List<String>> {
        val images = mutableListOf<Uri>()
        val folders = mutableListOf<String>()
        context.contentResolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, id),
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val type = c.getString(1) ?: continue
                if (type.startsWith("image/")) images += DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
                else if (type == DocumentsContract.Document.MIME_TYPE_DIR && c.getString(2)?.startsWith(".") != true) folders += c.getString(0)
            }
        }
        return images to folders
    }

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
