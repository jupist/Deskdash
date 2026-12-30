package com.desk.dashboard

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.desk.dashboard.system.Photos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhotosTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    /** A 400 x 200 photo, its left half red, marked with [orientation]. */
    private fun photo(orientation: Int): Uri {
        val file = File(app.cacheDir, "p$orientation.jpg")
        val b = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        for (x in 0 until 400) for (y in 0 until 200) b.setPixel(x, y, if (x < 200) Color.RED else Color.BLUE)
        file.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "$orientation"); saveAttributes() }
        return Uri.fromFile(file)
    }

    @Test fun portraitPhotosStandUp() {
        val b = Photos.decode(app, photo(ExifInterface.ORIENTATION_ROTATE_90), 400)!!
        assertEquals(200 to 400, b.width to b.height)
        // The left of the stored picture is the top once it's turned.
        assertEquals(true, Color.red(b.getPixel(100, 50)) > 200)
        assertEquals(true, Color.blue(b.getPixel(100, 350)) > 200)
    }

    @Test fun otherPhotosAreLeftAlone() {
        val b = Photos.decode(app, photo(ExifInterface.ORIENTATION_NORMAL), 400)!!
        assertEquals(400 to 200, b.width to b.height)
    }

    @Test fun bigPhotosAreScaledDown() = assertEquals(100, Photos.decode(app, photo(1), 100)!!.width)

    @Test fun newPhotosAreMixedInAheadAndDeletedOnesDropped() {
        val old = (1..1000).toList().shuffled(Random(1))
        val now = old.filter { it != old[3] && it != old[500] } + (2000..2010)
        val merged = Photos.merge(old, now, shuffle = true, at = 9, Random(2))
        assertEquals(now.toSet(), merged.toSet())
        assertEquals(now.size, merged.size)
        assertEquals(old.take(10) - old[3], merged.take(9)) // what's been shown stays where it was
        assertEquals(old[9], merged[8])
        assertEquals(old, Photos.merge(old, old.sorted(), shuffle = true, at = 9)) // nothing changed
        assertEquals(old.sorted(), Photos.merge(old, old.sorted(), shuffle = false, at = 9))
    }

    @Test fun unreadableFilesAreSkipped() {
        val f = File(app.cacheDir, "x.jpg").apply { writeText("not a photo") }
        assertNull(Photos.decode(app, Uri.fromFile(f), 400))
        assertEquals(emptyList<Uri>(), Photos.list(app, Uri.parse("content://gone/tree/x")))
    }
}
