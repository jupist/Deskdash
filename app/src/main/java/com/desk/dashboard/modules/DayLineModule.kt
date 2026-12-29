package com.desk.dashboard.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.desk.dashboard.board.Module
import com.desk.dashboard.board.Size
import com.desk.dashboard.board.TileScope
import com.desk.dashboard.system.is24h
import com.desk.dashboard.system.rememberMinute
import com.desk.dashboard.ui.CellStrip
import com.desk.dashboard.ui.Dash
import com.desk.dashboard.ui.DashIcons
import com.desk.dashboard.ui.Txt
import com.desk.dashboard.ui.Type
import com.desk.dashboard.ui.cell
import com.desk.dashboard.ui.tc

/** Midnight to midnight in quarter-hour cells: what's gone, now, and the events still to come. */
object DayLineModule : Module(
    "dayline", "Day line", "The whole day as one line, with your events on it.",
    DashIcons.sliders, Size(12, 1), Size(4, 1),
) {
    @Composable
    override fun Content(t: TileScope) {
        val now = rememberMinute().value
        val today = now.toLocalDate()
        val events = rememberEvents(1).orEmpty().filter { !it.allDay && it.start.toLocalDate() == today }
        val h24 = is24h(LocalContext.current)
        val colors = tc
        val mark = Dash.now
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Dash.tilePadH), contentAlignment = Alignment.CenterStart) {
            val width = maxWidth
            val per = if (width > 560.dp) 4 else 2 // cells an hour
            val count = 24 * per
            fun cellOf(d: java.time.LocalDateTime) = if (d.toLocalDate() > today) count else (d.hour * 60 + d.minute) * per / 60
            val here = cellOf(now)
            val busy = events.flatMap { e -> cellOf(e.start)..maxOf(cellOf(e.start), cellOf(e.end.minusMinutes(1))) }.toSet()

            // Event names above their cells; one that would run into the last is left to the agenda.
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val style = Type.meta
            val names = remember(events, width, h24, style) {
                var free = 0.dp
                events.sortedBy { it.start }.mapNotNull { e ->
                    val text = timeText(e.start, h24).first + "  " + e.title
                    val w = with(density) { measurer.measure(text, style, maxLines = 1).size.width.toDp() } + 2.dp
                    val x = (width * (cellOf(e.start) / count.toFloat())).coerceAtMost(width - w)
                    if (x < free) null else { free = x + w + 14.dp; Triple(x, w, text) }
                }
            }
            val strip = (maxHeight * 0.24f).coerceIn(14.dp, 30.dp)
            names.forEach { (x, w, text) -> Txt(text, style, colors.ink, Modifier.width(w).offset(x = 0.dp).padding(0.dp).then(Modifier.offset(x = x, y = -(strip / 2 + 14.dp)))) }

            CellStrip(count, Modifier.fillMaxWidth().height(strip)) { i ->
                when {
                    i == here -> mark
                    i in busy -> Dash.alt
                    i < here -> colors.accentFill
                    else -> colors.line
                }
            }
            val step = if (width > 560.dp) 3 else 6
            for (h in 0 until 24 step step) {
                val label = if (h24) "%02d".format(h) else "${(h + 11) % 12 + 1}${if (h < 12) "a" else "p"}"
                Txt(label, Type.meta, colors.muted, Modifier.offset(x = width * (h / 24f), y = strip / 2 + 14.dp))
            }
            // A taller mark at now, so it's found at a glance.
            Canvas(Modifier.fillMaxWidth().height(strip + 12.dp)) {
                val pitch = size.width / count
                val x = kotlin.math.floor(here * pitch)
                cell(mark, x, 0f, kotlin.math.floor((here + 1) * pitch) - x - kotlin.math.floor((pitch * 0.22f).coerceIn(1f, 3f * density.density)), size.height)
            }
        }
    }
}
