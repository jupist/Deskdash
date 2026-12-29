package com.desk.dashboard

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.desk.dashboard.board.BoardStore
import com.desk.dashboard.board.Boards
import com.desk.dashboard.board.Defaults
import com.desk.dashboard.board.GridLayout
import com.desk.dashboard.board.Preset
import com.desk.dashboard.board.TileSpec
import com.desk.dashboard.data.AppearanceStore
import com.desk.dashboard.ui.Appearance
import com.desk.dashboard.ui.Look
import com.desk.dashboard.ui.Style
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Each style keeps its own arrangement; none of them touches another's. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StyleLayoutTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val mine = GridLayout(12, 6, listOf(TileSpec("n", "note", 0, 0, 4, 3)))
    private val moved = GridLayout(12, 6, listOf(TileSpec("n", "note", 6, 2, 4, 3)))

    private fun use(s: Style) = Look.apply(app, Appearance().withStyle(s))
    private fun shown() = BoardStore.layoutFor(BoardStore.boards.value!!.active, 12, 6)
    private fun start(vararg layouts: GridLayout) =
        BoardStore.replaceAll(Boards(listOf(Preset("p", "Desk", layouts.associateBy { it.key }, layouts.firstOrNull()?.key)), "p"))

    @Test fun eachStyleHasItsOwnDefault() {
        start()
        val seen = Style.entries.map { use(it); assertEquals(Defaults.landscape, shown()); shown() }
        assertEquals(3, seen.distinct().size)
    }

    @Test fun arrangingOneStyleLeavesClassicAlone() {
        use(Style.CLASSIC); start(mine)
        use(Style.DOTS)
        assertEquals("starts from the user's own tiles", mine, shown())
        BoardStore.saveLayout(moved)
        assertEquals(moved, shown())
        use(Style.CLASSIC)
        assertEquals(mine, shown())
        use(Style.CELLS)
        assertEquals(mine, shown())
    }

    @Test fun resettingOneStyleLeavesTheOthersAlone() {
        use(Style.CLASSIC); start(mine)
        use(Style.DOTS); BoardStore.resetActive()
        assertEquals(Defaults.landscape, shown())
        use(Style.CLASSIC)
        assertEquals(mine, shown())
        BoardStore.resetActive()
        assertEquals(Defaults.landscape, shown())
        use(Style.DOTS)
        assertNotEquals(mine, shown())
    }

    @Test fun theStyleIsSaved() = runBlocking {
        val before = AppearanceStore.flow(app).first()
        assertEquals(Style.CLASSIC, before.style)
        AppearanceStore.update(app) { it.withStyle(Style.DOTS) }
        assertEquals(before.withStyle(Style.DOTS), AppearanceStore.flow(app).first())
        AppearanceStore.update(app) { it.withStyle(Style.CLASSIC) }
        assertEquals(before, AppearanceStore.flow(app).first())
    }
}
