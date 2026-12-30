package com.desk.dashboard

import com.desk.dashboard.board.Grid
import com.desk.dashboard.board.GridLayout
import com.desk.dashboard.board.Modules
import com.desk.dashboard.board.ReadyMade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReadyMadeTest {
    private fun check(name: String, l: GridLayout) {
        for (t in l.tiles) {
            assertTrue("$name: ${t.id} is a known tile", Modules.get(t.type) != null)
            assertTrue("$name: ${t.id} overlaps or sticks out", Grid.fits(t, l.tiles, l.cols, l.rows))
            val min = Modules.minSize(t.type)
            assertTrue("$name: ${t.id} is too small", t.w >= min.w && t.h >= min.h)
        }
        assertEquals("$name fills the screen", l.cols * l.rows, l.tiles.sumOf { it.w * it.h })
    }

    @Test fun everyLayoutFillsTheScreenExactly() = ReadyMade.all.forEach { r ->
        assertEquals("12x6", r.landscape.key)
        assertEquals("5x10", r.portrait.key)
        check("${r.name}, landscape", r.landscape)
        check("${r.name}, portrait", r.portrait)
    }

    @Test fun eachPresetGetsItsOwnTiles() {
        var n = 0
        val r = ReadyMade.all.first { it.name == "Kitchen" }
        val a = r.toPreset { "id${n++}" }
        val b = r.toPreset { "id${n++}" }
        fun ids(p: com.desk.dashboard.board.Preset) = p.layouts.values.flatMap { l -> l.tiles.map { it.id } }.toSet()
        assertTrue(ids(a).intersect(ids(b)).isEmpty())
        // The same tile keeps one id across both orientations, so its list or timer follows it.
        val wide = a.layouts.getValue("12x6").tiles.first { it.type == "checklist" }
        val tall = a.layouts.getValue("5x10").tiles.first { it.type == "checklist" }
        assertEquals(wide.id, tall.id)
        assertEquals(2, a.layouts.getValue("12x6").tiles.filter { it.type == "timer" }.map { it.id }.distinct().size)
    }
}
