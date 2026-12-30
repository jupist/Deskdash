package com.desk.dashboard.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desk.dashboard.board.TileScope
import com.desk.dashboard.calendar.Event
import com.desk.dashboard.data.Forecast
import com.desk.dashboard.data.UpcomingDate
import com.desk.dashboard.system.is24h
import com.desk.dashboard.ui.CellStrip
import com.desk.dashboard.ui.Dash
import com.desk.dashboard.ui.Icon
import com.desk.dashboard.ui.Look
import com.desk.dashboard.ui.MatrixText
import com.desk.dashboard.ui.Rule
import com.desk.dashboard.ui.Style
import com.desk.dashboard.ui.Tile
import com.desk.dashboard.ui.Txt
import com.desk.dashboard.ui.Type
import com.desk.dashboard.ui.caps
import com.desk.dashboard.ui.cell
import com.desk.dashboard.ui.or
import com.desk.dashboard.ui.tc
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

// Tiles as the Cells style draws them (the agenda and important dates serve Dots too).

/** The time as a flip board filling the tile, with the date above it. */
@Composable
internal fun CellClock(t: TileScope, time: String, ampm: String?, sample: String, now: LocalDateTime) {
    val date = now.format(DateTimeFormatter.ofPattern(if (t.w > 3) "EEEE d MMMM" else "EEE d MMM", Locale.getDefault())).uppercase()
    val title = t.strOrNull("title")
    val showDate = t.bool("date", true)
    Tile(
        title ?: if (showDate) date else ClockModule.label(t),
        meta = listOfNotNull(date.takeIf { title != null && showDate }, ampm).joinToString("  ").ifEmpty { null },
    ) {
        Spacer(Modifier.height(if (t.h > 1) 12.dp else 4.dp))
        MatrixText(time, tc.ink, Modifier.fillMaxWidth().weight(1f), sample, field = true)
    }
}

/** One line per event, like a departure board, in whole rows; the next event is lit. */
@Composable
internal fun ColumnScope.BoardAgenda(t: TileScope, list: List<Event>, now: LocalDateTime, onOpen: (Event) -> Unit) {
    val today = now.toLocalDate()
    val next = list.firstOrNull { !it.allDay && it.start.isAfter(now) }
    fun dayOf(e: Event) = if (e.allDay && e.start.toLocalDate() < today) today else e.start.toLocalDate()
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val heading = 26.dp
        val headings = list.map(::dayOf).distinct().count { it != today }
        // Rows stretch so that they end at the bottom of the tile; what doesn't fit scrolls.
        // On a very short tile only the first rows show, so they get all of it, however little.
        val room = if (maxHeight < 100.dp) maxHeight else maxHeight - heading * headings
        val n = (room / 34.dp).toInt().coerceIn(1, maxOf(list.size, 1))
        val rowH = (room / n).coerceIn(if (maxHeight < 100.dp) 20.dp else 30.dp, 48.dp)
        LazyColumn(Modifier.fillMaxSize()) {
            var last = today
            list.forEach { e ->
                val d = dayOf(e)
                if (d != last) {
                    last = d
                    item(key = "h$d") {
                        Box(Modifier.height(heading), contentAlignment = Alignment.BottomStart) {
                            Txt(dayLabel(d, today).caps(), Type.small.copy(letterSpacing = Type.label.letterSpacing), tc.muted, Modifier.padding(bottom = 5.dp))
                        }
                    }
                }
                item(key = e.key) { BoardRow(t, e, now, e == next, Modifier.height(rowH)) { onOpen(e) } }
            }
        }
    }
}

@Composable
private fun BoardRow(t: TileScope, e: Event, now: LocalDateTime, isNext: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val h24 = is24h(LocalContext.current)
    val c = tc
    val ink = if (isNext) c.onAccentFill else c.ink
    val muted = if (isNext) c.onAccentFill.copy(alpha = 0.75f) else c.muted
    val cells = Look.style == Style.CELLS
    BoxWithConstraints(modifier.fillMaxWidth().clickable(onClick = onClick)) {
        val roomy = maxWidth > 300.dp
        val some = maxWidth > 290.dp
        if (!isNext && cells) Rule()
        Row(
            Modifier.fillMaxSize().clip(if (cells) Dash.smallShape else CircleShape).background(if (isNext) c.accentFill else Color.Transparent)
                .padding(horizontal = if (isNext || cells) 10.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (t.bool("dots", true)) {
                val mark = if (isNext) ink else e.color?.takeIf { cells }?.let { Color(it) } ?: c.muted
                Box(Modifier.size(if (cells) 7.dp else 6.dp).clip(if (cells) Dash.smallShape else CircleShape).background(mark))
                Spacer(Modifier.width(10.dp))
            }
            Txt(
                if (e.allDay) "ALL DAY".or("All day") else timeText(e.start, h24).let { (a, b) -> a + (b?.let { " ${it.lowercase()}" } ?: "") },
                Type.display16, ink, Modifier.width(if (h24) 58.dp else 82.dp),
            )
            Column(Modifier.weight(1f)) {
                Txt(e.title, Type.body, ink)
                if (t.bool("location", false) && e.location != null) Txt(e.location, Type.meta, muted)
            }
            if (!e.allDay && (roomy || isNext && some)) Txt(relative(e.start, now), Type.meta, muted, Modifier.padding(start = 10.dp))
        }
    }
}

/** Important dates with one cell a day, on the same scale for every row, so the distances compare. */
@Composable
internal fun ColumnScope.BoardDates(t: TileScope, list: List<UpcomingDate>, today: LocalDate) {
    Spacer(Modifier.height(8.dp))
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val rows = (maxHeight / 38.dp).toInt().coerceAtLeast(1)
        val rowH = (maxHeight / rows.coerceAtMost(maxOf(list.size, 3))).coerceAtMost(64.dp)
        val most = (maxWidth / (if (Look.style == Style.DOTS) 7.dp else 5.dp)).toInt()
        val scale = list.take(rows).maxOf { ChronoUnit.DAYS.between(today, it.date).toInt() }.coerceIn(14, most)
        val room = maxWidth
        LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.id }) { BoardDate(it, today, Modifier.height(rowH), t, scale, room, rowH) }
        }
    }
}

@Composable
private fun BoardDate(e: UpcomingDate, today: LocalDate, modifier: Modifier, t: TileScope, scale: Int, room: Dp, height: Dp) {
    val days = ChronoUnit.DAYS.between(today, e.date).toInt()
    val c = tc
    val h24 = is24h(LocalContext.current)
    val soon = days <= 3
    val subs = listOfNotNull(
        e.date.format(DateTimeFormatter.ofPattern(if (room > 330.dp) "EEE d MMM" else "d MMM", Locale.getDefault())),
        e.time?.takeIf { t.bool("time", true) && room > 250.dp }?.let { timeText(it, h24).first },
        e.note?.takeIf { t.bool("notes", true) && room > 330.dp },
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(e.title, Type.body, c.ink, Modifier.weight(1f, fill = false))
                if (room > 200.dp) subs.forEach { Txt(it, Type.meta, c.muted) }
            }
            Txt(when (days) { 0 -> "today"; else -> "${days}d" }, Type.display16, if (soon) c.accent else c.ink)
        }
        if (height > 30.dp) {
            Spacer(Modifier.height(5.dp))
            CellStrip(scale, Modifier.fillMaxWidth().height(6.dp)) { if (it < days) (if (soon) c.accent else c.accentFill) else c.line }
        }
    }
}

/** Now in large figures, the next 24 hours as a chart, and the days ahead. */
@Composable
internal fun ColumnScope.CellWeather(t: TileScope, f: Forecast, ink: Color, stale: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val boxW = maxWidth
        val boxH = maxHeight
        val days = f.daily.max.indices.take(minOf(t.int("days", 5) + 1, (boxW / 84.dp).toInt())).drop(1)
        val showDays = t.bool("bars", true) && boxH > 130.dp && days.size > 1
        val side = boxW > 380.dp && f.hourly != null
        @Composable
        fun Today(align: Alignment.Horizontal, large: Boolean) = Column(horizontalAlignment = align) {
            Icon(skyIcon(f.current.code, f.current.isDay == 1), ink, 20.dp)
            if (large) Spacer(Modifier.height(6.dp))
            if (f.daily.max.isNotEmpty() && boxH > 40.dp) Txt("${f.daily.max[0].roundToInt()}° / ${f.daily.min[0].roundToInt()}°", Type.meta, ink)
            if (boxH > 70.dp) f.current.feels?.let { Txt("Feels ${it.roundToInt()}°", Type.meta, tc.muted) }
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().weight(1f).padding(top = if (boxH > 60.dp) 8.dp else 0.dp), verticalAlignment = Alignment.Bottom) {
                MatrixText("${f.current.temp.roundToInt()}°", ink, (if (side) Modifier.width(boxW * 0.26f) else Modifier.weight(1f)).fillMaxHeight(), sample = "00°", maxPitch = 9f)
                if (side) {
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.width(boxW * 0.19f)) { Today(Alignment.Start, true) }
                    HourCells(f, Modifier.weight(1f).fillMaxHeight(), stale)
                } else if (boxW > 140.dp) Today(Alignment.End, false)
            }
            if (showDays) {
                Spacer(Modifier.height(14.dp))
                Rule()
                Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    days.forEach { d ->
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Txt(dayName(f.daily.dates[d]), Type.meta, tc.muted)
                            Spacer(Modifier.width(7.dp))
                            Txt("${f.daily.max[d].roundToInt()}/${f.daily.min[d].roundToInt()}", Type.meta, ink)
                        }
                    }
                }
            }
        }
    }
}

/** The next 24 hours of temperature, one column an hour, with the high named and the hours below. */
@Composable
internal fun HourCells(f: Forecast, modifier: Modifier, stale: Boolean) {
    val h = f.hourly ?: return
    val now = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0)
    val hours = h.time.indices.filter { runCatching { !LocalDateTime.parse(h.time[it]).isBefore(now) }.getOrDefault(false) }.take(24)
    if (hours.size < 2) return
    val temps = hours.map { h.temp[it] }
    val lo = temps.min()
    val hi = temps.max()
    val c = tc
    val nowColor = Dash.now
    BoxWithConstraints(modifier) {
        val label = 18.dp
        val width = maxWidth
        val chart = maxHeight - label * 2
        val rows = (chart / (width / 24)).toInt().coerceIn(3, 12)
        fun level(v: Double) = if (hi - lo < 0.5) rows / 2 else 1 + ((v - lo) / (hi - lo) * (rows - 1)).roundToInt()
        Canvas(Modifier.fillMaxWidth().height(chart).align(Alignment.Center)) {
            val pitch = size.width / 24
            val rowPitch = size.height / rows
            val gap = floor((pitch * 0.2f).coerceAtLeast(1f))
            temps.forEachIndexed { i, v ->
                val n = level(v)
                for (r in 0 until rows) {
                    val x = floor(i * pitch)
                    val y = floor((rows - 1 - r) * rowPitch)
                    val color = when { r >= n -> c.line.copy(alpha = c.line.alpha * 0.55f); i == 0 -> nowColor; else -> c.accentFill }
                    cell(if (stale) color.copy(alpha = color.alpha * 0.5f) else color, x, y, floor((i + 1) * pitch) - x - gap, floor((rows - r) * rowPitch) - y - gap)
                }
            }
        }
        @Composable
        fun Mark(i: Int, text: String, y: Dp, color: Color) = Txt(text, Type.meta, color, Modifier.offset(x = (width * (i / 24f)).coerceAtMost(width - 26.dp), y = y))
        Mark(temps.indexOf(hi), "${hi.roundToInt()}°", 0.dp, c.ink)
        hours.forEachIndexed { i, k -> if (i % 6 == 0) Mark(i, h.time[k].substring(11, 13), maxHeight - 14.dp, c.muted) }
    }
}
