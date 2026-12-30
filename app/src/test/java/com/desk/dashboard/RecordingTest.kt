package com.desk.dashboard

import com.desk.dashboard.media.Ambient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rain recording plays while it's still being decoded. */
class RecordingTest {
    @Test fun playsOnceASecondIsReady() {
        val r = Ambient.Recording()
        r.append(ShortArray(44_100), 2)
        assertFalse(r.playable)
        r.append(ShortArray(44_100), 2)
        assertTrue(r.playable)
        assertFalse(r.complete)
    }

    @Test fun aShortRecordingPlaysWhenItsComplete() {
        val r = Ambient.Recording().apply { append(shortArrayOf(1, 2), 2) }
        assertFalse(r.playable)
        r.complete = true
        assertTrue(r.playable)
    }

    @Test fun growsPastItsFirstSizeWithoutLosingAnything() {
        val r = Ambient.Recording()
        val chunk = ShortArray(1_000_000) { (it % 1000).toShort() }
        repeat(6) { r.append(chunk, 2) }
        assertEquals(6_000_000, r.size)
        assertEquals(999, r[999].toInt())
        assertEquals(1, r[5_000_001].toInt())
    }

    @Test fun monoGoesToBothEars() {
        val r = Ambient.Recording().apply { append(shortArrayOf(7, 9), 1) }
        assertEquals(listOf(7, 7, 9, 9), (0 until r.size).map { r[it].toInt() })
    }
}
