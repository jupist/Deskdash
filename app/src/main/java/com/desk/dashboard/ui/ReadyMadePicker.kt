package com.desk.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desk.dashboard.board.BoardStore
import com.desk.dashboard.board.GridLayout
import com.desk.dashboard.board.Modules
import com.desk.dashboard.board.ReadyMade

/** The presets that come with the app. Picking one adds it to the user's presets and switches to it. */
@Composable
internal fun ReadyMadePicker(onClose: () -> Unit, onPicked: () -> Unit = onClose) {
    val boards by BoardStore.boards.collectAsStateWithLifecycle()
    Overlay(onDismiss = onClose, width = 820.dp) {
        PanelHeader("Ready-made presets", onClose)
        Txt("Adds a preset you can change however you like. Your own stay as they are.", Type.meta, Dash.muted, Modifier.padding(bottom = 12.dp), maxLines = 2)
        LazyVerticalGrid(
            GridCells.Adaptive(220.dp), Modifier.fillMaxWidth().heightIn(max = 520.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(ReadyMade.all, key = { it.name }) { r ->
                // One that's already there is switched to, rather than added twice.
                val have = boards?.presets?.firstOrNull { it.name == r.name }
                Column(
                    Modifier.clip(Dash.shape).border(1.dp, Dash.line, Dash.shape)
                        .pressable({ if (have != null) BoardStore.setActive(have.id) else BoardStore.add(r); onPicked() }).padding(12.dp),
                ) {
                    Sketch(r.landscape)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt(r.name, Type.body, Dash.ink, Modifier.weight(1f))
                        if (have != null) Txt("Added", Type.meta, Dash.accentText)
                    }
                    Spacer(Modifier.height(4.dp))
                    Txt(r.description, Type.meta, Dash.muted, Modifier.heightIn(min = 40.dp), maxLines = 3)
                }
            }
        }
    }
}

/** A layout drawn small: its tiles in the current colours, each with its icon. */
@Composable
private fun Sketch(l: GridLayout) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1.7f).clip(Dash.smallShape).background(Dash.frame).padding(5.dp)) {
        val gap = 3.dp
        val cw = (maxWidth + gap) / l.cols
        val ch = (maxHeight + gap) / l.rows
        l.tiles.forEach { t ->
            val c = tileColors(TileStyle.entries.firstOrNull { it.name == t.style } ?: TileStyle.PLAIN)
            Box(
                Modifier.offset(cw * t.x, ch * t.y).size(cw * t.w - gap, ch * t.h - gap).clip(androidx.compose.foundation.shape.RoundedCornerShape(Dash.radius / 5)).background(c.fill),
                contentAlignment = Alignment.Center,
            ) { Modules.get(t.type)?.let { Icon(it.icon, c.muted, 11.dp) } }
        }
    }
}
