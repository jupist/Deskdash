package com.desk.dashboard.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desk.dashboard.alarm.Alarms
import com.desk.dashboard.board.TileScope
import com.desk.dashboard.data.Forecast
import com.desk.dashboard.data.WeatherRepo
import com.desk.dashboard.data.conditionWord
import com.desk.dashboard.data.skyOf
import com.desk.dashboard.media.MediaRepo
import com.desk.dashboard.media.NowPlaying
import com.desk.dashboard.system.is24h
import com.desk.dashboard.system.rememberMinute
import com.desk.dashboard.system.rememberSecond
import com.desk.dashboard.ui.Dash
import com.desk.dashboard.ui.DashIcons
import com.desk.dashboard.ui.DotArt
import com.desk.dashboard.ui.DotPicture
import com.desk.dashboard.ui.Icon
import com.desk.dashboard.ui.Look
import com.desk.dashboard.ui.MatrixText
import com.desk.dashboard.ui.Style
import com.desk.dashboard.ui.Txt
import com.desk.dashboard.ui.Type
import com.desk.dashboard.ui.pressable
import com.desk.dashboard.ui.rememberBrightness
import com.desk.dashboard.ui.rememberVolume
import com.desk.dashboard.ui.tc
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

// Tiles as the Dots style draws them: thin dotted figures, black and white, plenty of space, and
// red only for the present moment.

@Composable
private fun DotTile(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().padding(horizontal = Dash.tilePadH, vertical = Dash.tilePadV), content = content)

/** The time and date, the day as a line of dots with today's events on it, and the weather and alarm. */
@Composable
internal fun DotClock(t: TileScope, time: String, ampm: String?, sample: String, now: LocalDateTime) {
    val context = LocalContext.current
    val date = now.format(DateTimeFormatter.ofPattern(if (t.w > 3) "EEEE d MMMM" else "EEE d", Locale.getDefault()))
    val showDate = t.bool("date", true)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = maxHeight > 220.dp && maxWidth > 420.dp
        // Beside the time there's less room, so the day and month give up some letters.
        val beside = if (maxWidth > 760.dp) date else now.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
        DotTile {
            Row(Modifier.fillMaxWidth().let { if (full) it.height(this@BoxWithConstraints.maxHeight * 0.3f) else it.weight(1f) }) {
                MatrixText(time, tc.ink, Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * if (full) 0.56f else 0.84f).fillMaxHeight(), if (ampm != null) time else sample, maxPitch = 11f, alignment = Alignment.TopStart)
                if (ampm != null) Txt(ampm, Type.title, tc.ink, Modifier.padding(start = 8.dp))
                if (full) {
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        t.strOrNull("title")?.let { Txt(it, Type.title, tc.ink) }
                        if (showDate) Txt(beside, Type.display20, tc.muted)
                    }
                }
            }
            if (!full) {
                if (showDate && this@BoxWithConstraints.maxHeight > 110.dp) Txt(date, Type.body, tc.muted, Modifier.padding(top = 8.dp))
                return@DotTile
            }
            DayDots(now, Modifier.fillMaxWidth().weight(1f))
            val forecast = WeatherRepo.get(context).state.collectAsStateWithLifecycle().value.forecast
            val alarm by remember { Alarms.config(context) }.collectAsStateWithLifecycle(Alarms.cached)
            Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
                if (forecast != null) {
                    MatrixText("${forecast.current.temp.roundToInt()}°", tc.ink, Modifier.width(60.dp).fillMaxHeight(), maxPitch = 2.2f)
                    Txt(conditionWord(forecast.current.code), Type.body, tc.muted)
                }
                Spacer(Modifier.weight(1f))
                alarm?.takeIf { it.enabled }?.let {
                    Icon(DashIcons.bell, tc.muted, 16.dp)
                    Spacer(Modifier.width(7.dp))
                    Txt(timeText(it.time, t.uses24h()).let { (a, b) -> a + (b?.let { p -> " $p" } ?: "") }, Type.body, tc.muted)
                }
            }
        }
    }
}

/** Midnight to midnight: events in white with their times above and names below, now in red. */
@Composable
private fun DayDots(now: LocalDateTime, modifier: Modifier) {
    val today = now.toLocalDate()
    val events = rememberEvents(1).orEmpty().filter { !it.allDay && it.start.toLocalDate() == today }
    val h24 = is24h(LocalContext.current)
    val c = tc
    val red = Dash.now
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val width = maxWidth
        val count = 24 * if (width > 520.dp) 4 else 2
        fun spot(d: LocalDateTime) = if (d.toLocalDate() > today) count else (d.hour * 60 + d.minute) * count / 1440
        val busy = events.flatMap { e -> spot(e.start)..maxOf(spot(e.start), spot(e.end.minusMinutes(1))) }.toSet()
        fun wide(s: String) = with(density) { measurer.measure(s, Type.meta, maxLines = 1).size.width.toDp() } + 2.dp
        fun at(i: Int) = width * (i / count.toFloat())

        // Names shorten to make way for the next; one with hardly any room is left to the agenda.
        var free = 0.dp
        val sorted = events.sortedBy { it.start }
        val named = sorted.mapIndexedNotNull { i, e ->
            val next = sorted.getOrNull(i + 1)?.let { at(spot(it.start)) - 10.dp } ?: width
            val full = maxOf(wide(e.title), 46.dp)
            val x = at(spot(e.start)).coerceAtMost(width - full)
            val w = if (next - x >= 56.dp) minOf(full, next - x) else full
            if (x < free) null else { free = x + w + 8.dp; Triple(e, x, w) }
        }
        named.forEach { (e, x, w) ->
            Txt(timeText(e.start, h24).first, Type.body, c.ink, Modifier.offset(x = x, y = (-22).dp))
            Txt(e.title, Type.meta, c.muted, Modifier.offset(x = x, y = 20.dp).width(w))
        }
        for (h in 0 until 24 step 6) {
            val x = at(h * count / 24)
            if (named.none { (_, a, w) -> x + 22.dp > a && x < a + w }) {
                Txt(if (h24) "%02d".format(h) else "${(h + 11) % 12 + 1}${if (h < 12) "a" else "p"}", Type.meta, c.muted.copy(alpha = 0.6f), Modifier.offset(x = x, y = 20.dp))
            }
        }
        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            val pitch = size.width / count
            val y = size.height / 2
            for (i in 0 until count) drawCircle(if (i in busy) c.ink else c.line, pitch * 0.47f, Offset((i + 0.5f) * pitch, y))
            drawCircle(c.fill, pitch * 1.25f, Offset((spot(now) + 0.5f) * pitch, y))
            drawCircle(red, pitch * 0.9f, Offset((spot(now) + 0.5f) * pitch, y))
        }
    }
}

/** A round clock face: hour hand in dots, a thin minute hand, and the second hand in red. */
@Composable
internal fun AnalogClock(t: TileScope) {
    // Read only while drawing, so each tick redraws this face and recomposes nothing.
    val clock = rememberSecond()
    val c = tc
    val frame = Dash.frame
    val red = if (Look.style == Style.DOTS) Dash.now else c.accent
    val dotted = Look.style == Style.DOTS
    val text = rememberMinute().value.format(DateTimeFormatter.ofPattern("HH:mm"))
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = text }) {
        val now = clock.value
        val r = size.minDimension / 2
        if (dotted) {
            // The tile itself becomes the round face.
            drawRect(frame)
            drawCircle(c.fill, r)
        }
        fun point(turn: Float, far: Float) = (turn * 2 * PI).let { Offset(center.x + sin(it).toFloat() * far, center.y - cos(it).toFloat() * far) }
        for (i in 0 until 12) drawCircle(if (i % 3 == 0) c.muted else c.line, 1.6.dp.toPx(), point(i / 12f, r * 0.88f))
        val minute = (now.minute + now.second / 60f) / 60f
        val hour = (now.hour % 12 + minute) / 12f
        drawLine(c.muted, center, point(minute, r * 0.76f), 2.5.dp.toPx(), StrokeCap.Round)
        if (dotted) for (i in 0..5) drawCircle(c.ink, r * 0.052f, point(hour, r * 0.1f * i))
        else drawLine(c.ink, center, point(hour, r * 0.5f), 5.dp.toPx(), StrokeCap.Round)
        if (t.bool("seconds", true)) {
            val s = now.second / 60f
            drawLine(red, center, point(s, r * 0.82f), 1.2.dp.toPx())
            drawCircle(red, 3.dp.toPx(), point(s, r * 0.82f))
        }
        drawCircle(c.ink, r * 0.052f, center)
    }
}

/** Temperature, a dotted picture of the sky, and the place; wide tiles add the next 24 hours. */
@Composable
internal fun DotWeather(t: TileScope, f: Forecast, city: String?, ink: Color, stale: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val art = DotArt.sky(skyOf(f.current.code), f.current.isDay == 1)
        val temp = "${f.current.temp.roundToInt()}°"
        val small = maxHeight < 150.dp
        val wide = maxWidth > 400.dp && !small && f.hourly != null
        val h = maxHeight
        DotTile {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                if (small) {
                    MatrixText(temp, ink, Modifier.weight(1f).fillMaxHeight(), "00°", maxPitch = 5f, alignment = Alignment.CenterStart)
                    if (this@BoxWithConstraints.maxWidth > 120.dp) DotPicture(art, ink, Modifier.fillMaxHeight().aspectRatio(1f))
                    return@Row
                }
                Column(if (wide) Modifier.width(150.dp).fillMaxHeight() else Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                    MatrixText(temp, ink, Modifier.height(h * 0.17f), "00°", maxPitch = 6f, alignment = Alignment.TopCenter)
                    DotPicture(art, ink, Modifier.size(h * 0.32f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt(if (city != null && !wide) city else conditionWord(f.current.code), Type.title, ink)
                        if (f.daily.max.isNotEmpty()) Txt(
                            "${f.daily.max[0].roundToInt()}° / ${f.daily.min[0].roundToInt()}°" + (f.current.feels?.takeIf { wide || h > 260.dp }?.let { "  feels ${it.roundToInt()}°" } ?: ""),
                            Type.meta, tc.muted,
                        )
                    }
                }
                if (wide) {
                    Spacer(Modifier.width(24.dp))
                    HourCells(f, Modifier.weight(1f).fillMaxHeight(), stale)
                }
            }
        }
    }
}

/** The track in plain type, its progress in dots, and bare controls; the cover in grey. */
@Composable
internal fun DotPlayer(np: NowPlaying, repo: MediaRepo, app: String, showArt: Boolean) {
    val context = LocalContext.current
    val position = rememberPosition(np)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val art = np.art?.takeIf { showArt && maxWidth > 360.dp }
        val side = minOf(maxHeight - Dash.tilePadV * 2, maxWidth * 0.38f)
        val times = maxWidth - (if (art != null) side else 0.dp) > 300.dp
        val lines = if (maxHeight > 210.dp) 2 else 1
        val cover: @Composable (Modifier) -> Unit = { m ->
            val grey = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
            if (art != null) Image(
                art, null, m.clip(RoundedCornerShape(14.dp)).pressable({ openApp(context, np.pkg) }, 0.98f),
                contentScale = ContentScale.Crop, colorFilter = grey,
            )
        }
        // Tall enough: the cover across the top, everything else under it.
        if (art != null && maxHeight > 330.dp && maxHeight > maxWidth * 0.6f) {
            Column(Modifier.fillMaxSize().padding(Dash.tilePadV)) {
                cover(Modifier.fillMaxWidth().weight(1f))
                Spacer(Modifier.height(16.dp))
                DotTrack(np, repo, app, position, times = true, lines = 1, Modifier.fillMaxWidth())
            }
            return@BoxWithConstraints
        }
        Row(Modifier.fillMaxSize().padding(Dash.tilePadV), verticalAlignment = Alignment.CenterVertically) {
            if (art != null) {
                cover(Modifier.size(side))
                Spacer(Modifier.width(18.dp))
            }
            DotTrack(np, repo, app, position, times, lines, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun DotTrack(np: NowPlaying, repo: MediaRepo, app: String, position: Long, times: Boolean, lines: Int, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(DashIcons.music, tc.muted, 16.dp)
            Spacer(Modifier.width(8.dp))
            Txt(app, Type.meta, tc.muted)
        }
        Column {
            Txt(np.title, Type.display20, tc.ink, maxLines = lines)
            Txt(listOf(np.artist, np.album).filter { it.isNotBlank() }.joinToString(" — "), Type.bodySmall, tc.muted)
            Spacer(Modifier.height(12.dp))
            val c = tc
            val part = if (np.durationMs > 0) (position / np.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                val n = (size.width / 6.5.dp.toPx()).toInt().coerceAtLeast(2)
                val pitch = size.width / n
                for (i in 0 until n) drawCircle(if ((i + 0.5f) / n <= part) c.ink else c.line, pitch * 0.46f, Offset((i + 0.5f) * pitch, size.height / 2))
                drawCircle(c.ink, size.height / 2, Offset((size.width * part).coerceIn(size.height / 2, size.width - size.height / 2), size.height / 2))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (times) Txt(clockText(position), Type.meta, tc.muted, Modifier.weight(1f))
                listOf(DashIcons.prev to repo::previous, (if (np.playing) DashIcons.pause else DashIcons.play) to repo::togglePlay, DashIcons.next to repo::next).forEach { (icon, act) ->
                    Box(Modifier.size(48.dp, 36.dp).pressable({ act() }, 0.88f), contentAlignment = Alignment.Center) { Icon(icon, tc.ink, 22.dp) }
                }
                if (times) Txt(if (np.durationMs > 0) clockText(np.durationMs) else "", Type.meta.copy(textAlign = TextAlign.End), tc.muted, Modifier.weight(1f))
            }
        }
    }
}

private fun clockText(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Playback position, ticking once a second while playing. */
@Composable
private fun rememberPosition(np: NowPlaying): Long {
    var pos by remember { mutableLongStateOf(np.positionNow()) }
    LaunchedEffect(np) {
        pos = np.positionNow()
        while (np.playing) {
            delay((1000 - pos % 1000).coerceAtLeast(50))
            pos = np.positionNow()
        }
    }
    return pos
}

/** Volume and brightness as upright bars rising through a line of dots. */
@Composable
internal fun DotControls(onLock: (() -> Unit)?) {
    val volume = rememberVolume()
    val brightness = rememberBrightness()
    Row(Modifier.fillMaxSize().padding(vertical = Dash.tilePadV), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(Triple(DashIcons.volume, "Volume", volume), Triple(DashIcons.sun, "Brightness", brightness)).forEach { (icon, name, level) ->
            Column(Modifier.fillMaxHeight().semantics { contentDescription = name }, horizontalAlignment = Alignment.CenterHorizontally) {
                UprightSlider(level.first, level.second, Modifier.weight(1f).width(56.dp))
                Spacer(Modifier.height(14.dp))
                Icon(icon, tc.muted, 22.dp)
            }
        }
        if (onLock != null) Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
            Box(Modifier.pressable(onLock, 0.9f)) { Icon(DashIcons.lock, tc.muted, 22.dp) }
        }
    }
}

@Composable
private fun UprightSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier) {
    val change by rememberUpdatedState(onChange)
    val c = tc
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                fun at(y: Float) = (1 - y / size.height).coerceIn(0f, 1f)
                change(at(down.position.y))
                while (true) {
                    val p = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!p.pressed) break
                    p.consume()
                    change(at(p.position.y))
                }
            }
        }
    ) {
        val w = 14.dp.toPx()
        val pitch = 7.dp.toPx()
        val x = size.width / 2
        val top = w / 2 + (size.height - w) * (1 - value.coerceIn(0f, 1f))
        var y = pitch / 2
        while (y < top - w / 2) { drawCircle(c.line, pitch * 0.46f, Offset(x, y)); y += pitch }
        drawLine(c.ink, Offset(x, top), Offset(x, size.height - w / 2), w, StrokeCap.Round)
    }
}
