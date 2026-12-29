package com.desk.dashboard

import com.desk.dashboard.ui.Appearance
import com.desk.dashboard.ui.Corners
import com.desk.dashboard.ui.Style
import org.junit.Assert.assertEquals
import org.junit.Test

class StyleTest {
    private val mine = Appearance(family = "ember", corners = Corners.SOFT, fonts = "editorial", textScale = 1.15f)

    @Test fun classicIsTheDefault() = assertEquals(Style.CLASSIC, Appearance().style)

    @Test fun leavingDotsPutsTheLookBack() {
        val dots = mine.withStyle(Style.DOTS)
        assertEquals("mono", dots.family)
        assertEquals(mine, dots.withStyle(Style.CLASSIC))
        assertEquals(mine.copy(style = Style.CELLS), dots.withStyle(Style.CELLS))
    }

    @Test fun cellsKeepsTheLook() = assertEquals(mine.copy(style = Style.CELLS), mine.withStyle(Style.CELLS))

    @Test fun choosingDotsTwiceKeepsWhatToGoBackTo() =
        assertEquals(mine, mine.withStyle(Style.DOTS).withStyle(Style.DOTS).withStyle(Style.CLASSIC))
}
