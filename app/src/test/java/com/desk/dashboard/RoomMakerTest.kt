package com.desk.dashboard

import com.desk.dashboard.board.GridLayout
import com.desk.dashboard.board.TileSpec
import com.desk.dashboard.modules.TimerModule
import com.desk.dashboard.ui.RoomMaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Adding a tile to a full dashboard: it waits until others have made room. */
class RoomMakerTest {
    private val full = GridLayout(12, 6, listOf(TileSpec("a", "clock", 0, 0, 6, 6), TileSpec("b", "note", 6, 0, 6, 6)))
    private var layout = full
    private val undo = mutableListOf<GridLayout>()
    private val room = RoomMaker(undo, { layout }, { layout = it }).apply { preset = "p" }
    private fun remove(id: String) { undo += layout; layout = layout.copy(tiles = layout.tiles.filter { it.id != id }) }

    @Test fun goesStraightInWhenThereIsRoom() {
        layout = full.copy(tiles = full.tiles.take(1))
        room.add(TimerModule)
        assertNull(room.waiting)
        assertEquals(listOf("clock", "timer"), layout.tiles.map { it.type })
    }

    @Test fun waitsForRoomAndGoesInOnDone() {
        room.add(TimerModule)
        assertEquals(TimerModule, room.waiting)
        assertEquals(full, layout)
        assertFalse(room.finish()) // still full: nothing happens
        assertEquals(TimerModule, room.waiting)
        remove("b")
        assertTrue(room.hasRoom(layout))
        assertTrue(room.finish())
        assertNull(room.waiting)
        assertEquals(listOf("clock", "timer"), layout.tiles.map { it.type })
    }

    @Test fun cancellingPutsTheRemovedTileBack() {
        room.add(TimerModule)
        remove("b")
        room.cancel()
        assertNull(room.waiting)
        assertEquals(full, layout)
        assertTrue(undo.isEmpty())
        assertTrue(room.finish()) // Done is just Done again
        assertEquals(full, layout)
    }

    @Test fun neverPutsALayoutIntoAnotherPreset() {
        room.add(TimerModule)
        room.preset = "other"
        layout = full.copy(tiles = emptyList())
        room.cancel()
        assertTrue(layout.tiles.isEmpty())
    }
}
