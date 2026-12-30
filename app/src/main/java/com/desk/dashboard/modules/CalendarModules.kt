package com.desk.dashboard.modules

import com.desk.dashboard.ui.Style
import com.desk.dashboard.ui.Look
import com.desk.dashboard.ui.or
import com.desk.dashboard.ui.caps
import com.desk.dashboard.remote.datesDao
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desk.dashboard.board.LocalDashActions
import com.desk.dashboard.board.Module
import com.desk.dashboard.board.Size
import com.desk.dashboard.board.TileScope
import com.desk.dashboard.calendar.CalendarHub
import com.desk.dashboard.calendar.Event
import com.desk.dashboard.calendar.OpenTarget
import com.desk.dashboard.data.CalendarSource
import com.desk.dashboard.data.DashDb
import com.desk.dashboard.data.UpcomingDate
import com.desk.dashboard.system.rememberMinute
import com.desk.dashboard.system.rememberToday
import com.desk.dashboard.ui.Dash
import com.desk.dashboard.ui.DashIcons
import com.desk.dashboard.ui.Display
import com.desk.dashboard.ui.MiniButton
import com.desk.dashboard.ui.Rule
import com.desk.dashboard.ui.Segmented
import com.desk.dashboard.ui.SettingRow
import com.desk.dashboard.ui.SwitchRow
import com.desk.dashboard.ui.Tile
import com.desk.dashboard.ui.Txt
import com.desk.dashboard.ui.Type
import com.desk.dashboard.ui.pressable
import com.desk.dashboard.ui.tc
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

internal fun dayLabel(d: LocalDate, today: LocalDate): String = when (d) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    else -> d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
}

/** "now", "in 25 min", "in 3 h", "in 1 h 20 min". */
internal fun relative(start: LocalDateTime, now: LocalDateTime): String {
    val mins = Duration.between(now, start).toMinutes()
    return when {
        mins <= 0 -> "now"
        mins < 60 -> "in $mins min"
        mins % 60 == 0L || mins >= 180 -> "in ${mins / 60} h"
        else -> "in ${mins / 60} h ${mins % 60} min"
    }
}

fun open(context: Context, t: OpenTarget) {
    try {
        when (t) {
            is OpenTarget.Device -> context.startActivity(CalendarSource.openIntent(t))
            is OpenTarget.Link -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(t.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            OpenTarget.None -> {}
        }
    } catch (_: ActivityNotFoundException) {}
}

/** Events for the next [days] days, kept up to date while shown; null until first loaded. */
@Composable
internal fun rememberEvents(days: Int): List<Event>? {
    val context = LocalContext.current
    val minute by rememberMinute()
    val version by CalendarHub.version.collectAsStateWithLifecycle()
    var deviceVersion by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { runCatching { CalendarSource.changes(context).collect { deviceVersion++ } } }
    // Remote sources refresh in the background while a tile shows them.
    LaunchedEffect(Unit) {
        while (true) {
            CalendarHub.syncIfStale(context)
            delay(10 * 60_000L)
        }
    }
    var events by remember { mutableStateOf<List<Event>?>(null) }
    LaunchedEffect(minute, version, deviceVersion, days) { events = CalendarHub.events(context, days) }
    return events
}

object AgendaModule : Module(
    "agenda", "Agenda", "Upcoming events from your calendars: device, iCal links and Google.",
    DashIcons.calendar, Size(5, 2), Size(2, 1),
) {
    override fun label(t: TileScope) = t.strOrNull("title") ?: if (t.int("days", 2) <= 2) "Today" else "Agenda"

    @Composable
    override fun Content(t: TileScope) {
        val overlay = com.desk.dashboard.board.LocalOverlay.current
        val context = LocalContext.current
        val actions = LocalDashActions.current
        val days = t.int("days", 2)
        val minute by rememberMinute()
        val sources by CalendarHub.sources.collectAsStateWithLifecycle()
        val events = rememberEvents(days)

        val hasAnySource = CalendarSource.hasPermission(context) || sources.feeds.isNotEmpty() || sources.google != null
        val connect = { actions?.openSettings?.invoke("calendars") ?: Unit }
        Tile(label(t), if (!hasAnySource && isShortTile()) Modifier.pressable(connect, 0.98f) else Modifier) {
            val list = events
            if (!hasAnySource && isShortTile()) {
                // No height for the button: the whole tile is one.
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Txt("No calendar connected", Type.body, tc.muted, Modifier.weight(1f))
                    if (com.desk.dashboard.ui.LocalTileSize.current.width > 330.dp) Txt("TAP TO CONNECT".or("Tap to connect"), Type.meta, tc.muted)
                }
                return@Tile
            }
            if (!hasAnySource) {
                Spacer(Modifier.weight(1f))
                Txt("No calendar connected", Type.body, tc.muted)
                Spacer(Modifier.height(10.dp))
                Box { MiniButton("Connect a calendar", tc.ink, tc.accentFill) { connect() } }
                return@Tile
            }
            if (list == null) return@Tile
            val short = isShortTile()
            Spacer(Modifier.height(if (short) 3.dp else 8.dp))
            if (list.isEmpty()) {
                Txt(if (days <= 1) "Nothing else today" else "Nothing in the next $days days", Type.body, tc.muted)
                return@Tile
            }
            if (Look.style != Style.CLASSIC) {
                BoardAgenda(t, list, minute) { e -> overlay { EventSheet(e) { overlay(null) } } }
                return@Tile
            }
            val today = minute.toLocalDate()
            val grouped = days > 2 || list.any { it.start.toLocalDate() != list.first().start.toLocalDate() } && days > 1
            val nextTimed = list.firstOrNull { !it.allDay && it.start.isAfter(minute) }
            val dots = t.bool("dots", true)
            if (short) {
                // One line: what's next, without the day headings.
                val e = nextTimed ?: list.first()
                val d = e.start.toLocalDate()
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                    EventRow(e, minute, isNext = true, showDay = false, dots = dots, location = false, line = true, day = if (d > today) dayLabel(d, today).caps() else null) {
                        overlay { EventSheet(e) { overlay(null) } }
                    }
                }
                return@Tile
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                var lastDay: LocalDate? = null
                list.forEach { e ->
                    val d = if (e.allDay && e.start.toLocalDate().isBefore(today)) today else e.start.toLocalDate()
                    if (grouped && d != lastDay) {
                        lastDay = d
                        item(key = "h$d") {
                            Txt(
                                dayLabel(d, today).caps(), Type.small.copy(letterSpacing = Type.label.letterSpacing),
                                if (d == today) tc.accent else tc.muted, Modifier.padding(top = 8.dp, bottom = 4.dp),
                            )
                        }
                    }
                    item(key = e.key) {
                        EventRow(e, minute, isNext = e == nextTimed, showDay = !grouped && d != today, dots = dots, location = t.bool("location", false)) {
                            overlay { EventSheet(e) { overlay(null) } }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun EventRow(e: Event, now: LocalDateTime, isNext: Boolean, showDay: Boolean, dots: Boolean, location: Boolean, line: Boolean = false, day: String? = null, onClick: () -> Unit) {
        val h24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
            if (!line) Rule()
            Row(Modifier.fillMaxWidth().let { if (line) it else it.heightIn(min = 34.dp).padding(vertical = 6.dp) }, verticalAlignment = Alignment.CenterVertically) {
                // Hardly any width either: the time and the title, nothing else.
                val tight = line && com.desk.dashboard.ui.LocalTileSize.current.width < 200.dp
                if (dots && !tight) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(e.color?.let { Color(it) } ?: tc.muted))
                    Spacer(Modifier.width(10.dp))
                }
                Row(if (tight) Modifier.padding(end = 8.dp) else Modifier.width(if (h24) 66.dp else 84.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (e.allDay) Txt("ALL DAY".or("All day"), Type.meta, tc.ink)
                    else Txt(timeText(e.start, h24).let { (a, b) -> a + (b?.let { " ${it.lowercase()}" } ?: "") }, Type.display16, tc.ink)
                }
                Column(Modifier.weight(1f)) {
                    Txt(e.title, Type.body, tc.ink)
                    if (location && e.location != null) Txt(e.location, Type.meta, tc.muted)
                }
                val rel = when {
                    tight -> null
                    day != null -> day
                    showDay -> "TMRW".or("Tomorrow")
                    e.allDay -> null
                    else -> relative(e.start, now)
                }
                if (rel != null) {
                    Txt(rel, Type.meta.copy(textAlign = TextAlign.End), if (isNext) tc.accent else tc.muted, Modifier.padding(start = 10.dp))
                }
            }
        }
    }

    @Composable
    override fun Settings(t: TileScope) {
        val actions = LocalDashActions.current
        SettingRow("Days ahead") {
            Segmented(listOf(1, 2, 3, 7, 14), t.int("days", 2), { if (it == 1) "Today" else "$it" }) { t.set("days", it) }
        }
        SwitchRow("Calendar colour dots", checked = t.bool("dots", true), onToggle = { t.set("dots", !t.bool("dots", true)) })
        SwitchRow("Show locations", checked = t.bool("location", false), onToggle = { t.set("location", !t.bool("location", false)) })
        TitleSetting(t, label(t))
        SettingRow("Calendars and accounts", "Device, iCal links, files and Google") {
            MiniButton("Open", Dash.ink) { actions?.openSettings?.invoke("calendars") }
        }
    }
}

private val trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
private val mon = DateTimeFormatter.ofPattern("MMM", Locale.getDefault())

/** A tile one row high on a phone: its label and a single line. */
@Composable
internal fun isShortTile(): Boolean {
    val size = com.desk.dashboard.ui.LocalTileSize.current
    return size != androidx.compose.ui.unit.DpSize.Unspecified && size.height < 80.dp
}

object CountdownModule : Module(
    "countdown", "Important dates", "Days left until exams, deadlines and trips you add.",
    DashIcons.flag, Size(6, 2), Size(2, 1),
) {
    override fun label(t: TileScope) = t.str("title", "Upcoming")

    @Composable
    override fun Content(t: TileScope) {
        val actions = LocalDashActions.current
        val dao = LocalContext.current.datesDao()
        val today by rememberToday()
        val entries by remember(today) { dao.upcoming(today) }.collectAsStateWithLifecycle(null)
        val list = entries ?: return Tile(label(t)) {}
        val open = { actions?.openSettings?.invoke("countdowns") ?: Unit }

        if (list.isEmpty()) {
            Tile(label(t), Modifier.pressable(open, 0.98f)) {
                val size = com.desk.dashboard.ui.LocalTileSize.current
                Spacer(Modifier.weight(1f))
                if (isShortTile()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Txt("No dates yet", Type.body, tc.muted, Modifier.weight(1f))
                    if (size.width > 240.dp) Txt("TAP TO ADD".or("Tap to add"), Type.meta, tc.muted)
                } else {
                    Txt("No dates yet", Type.body, tc.muted)
                    Txt("TAP TO ADD".or("Tap to add"), Type.meta, tc.muted)
                }
            }
            return
        }
        Tile(label(t), Modifier.pressable(open, 0.99f)) {
            if (Look.style != Style.CLASSIC) return@Tile BoardDates(t, list, today)
            val short = isShortTile()
            Spacer(Modifier.height(if (short) 2.dp else 6.dp))
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val narrow = maxWidth < 330.dp
                // As many rows as fit at a comfortable height, stretched to fill the tile; the rest scroll.
                val rows = (maxHeight / 32.dp).toInt().coerceAtLeast(1)
                val rowH = maxHeight / rows
                LazyColumn(Modifier.fillMaxSize()) {
                    items(list, key = { it.id }) { DateRow(it, today, Modifier.height(rowH), t, narrow, rule = !short) }
                }
            }
        }
    }

    @Composable
    private fun DateRow(e: UpcomingDate, today: LocalDate, modifier: Modifier, t: TileScope, narrow: Boolean, rule: Boolean) {
        val days = ChronoUnit.DAYS.between(today, e.date)
        val big = TextStyle(fontFamily = Display, fontSize = 22.sp, lineHeight = 22.sp, lineHeightStyle = trim)
        Column(modifier.fillMaxWidth()) {
            if (rule) Rule()
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (rule || com.desk.dashboard.ui.LocalTileSize.current.width > 200.dp) Row(Modifier.width(if (narrow) 70.dp else 92.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("%02d".format(e.date.dayOfMonth), big, tc.ink)
                    Spacer(Modifier.width(6.dp))
                    Txt(e.date.format(mon).caps(), Type.meta, tc.muted)
                }
                Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(e.title, Type.body, tc.ink, Modifier.weight(2f, fill = false))
                    val subs = listOfNotNull(
                        e.time?.takeIf { t.bool("time", true) }?.let { timeText(it, android.text.format.DateFormat.is24HourFormat(LocalContext.current)).first },
                        e.note?.takeIf { t.bool("notes", true) },
                    )
                    if (!narrow) subs.forEach { Txt(it, Type.meta, tc.muted, Modifier.padding(start = 12.dp).weight(1f, fill = false)) }
                }
                Txt(
                    when (days) { 0L -> "today"; 1L -> if (narrow) "tmrw" else "tomorrow"; else -> "${days}d" },
                    big.copy(fontSize = 20.sp, lineHeight = 20.sp), if (days <= 3) tc.accent else tc.ink,
                )
            }
        }
    }

    @Composable
    override fun Settings(t: TileScope) {
        val actions = LocalDashActions.current
        SwitchRow("Show times", checked = t.bool("time", true), onToggle = { t.set("time", !t.bool("time", true)) })
        SwitchRow("Show notes", checked = t.bool("notes", true), onToggle = { t.set("notes", !t.bool("notes", true)) })
        TitleSetting(t, "Upcoming")
        SettingRow("Add or edit dates") {
            MiniButton("Open", Dash.ink) { actions?.openSettings?.invoke("countdowns") }
        }
    }
}

private val sheetDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/**
 * One event from the agenda: when and where, a way to keep it in Important dates (a copy, so it
 * stays even if the event changes), and the event in its calendar app.
 */
@Composable
private fun EventSheet(e: Event, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val dao = context.datesDao()
    val day = e.start.toLocalDate()
    val saved by remember { dao.upcoming(LocalDate.of(1970, 1, 1)) }.collectAsStateWithLifecycle(emptyList())
    val added = saved.any { it.title == e.title && it.date == day }
    var category by remember { mutableStateOf(com.desk.dashboard.data.Category.OTHER) }
    val h24 = android.text.format.DateFormat.is24HourFormat(context)
    fun clock(t: LocalDateTime) = timeText(t, h24).let { (a, b) -> a + (b?.let { " ${it.lowercase()}" } ?: "") }
    val whenText = day.format(sheetDay) + when {
        e.allDay -> ", all day"
        e.end.toLocalDate() == day && e.end.isAfter(e.start) -> ", ${clock(e.start)} to ${clock(e.end)}"
        else -> ", ${clock(e.start)}"
    }
    com.desk.dashboard.ui.Overlay(onDismiss = onClose, width = 520.dp) {
        com.desk.dashboard.ui.PanelHeader(e.title, onClose)
        Txt(whenText, Type.body, Dash.ink, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        Txt(listOfNotNull(e.location, e.calendar.takeIf { it.isNotBlank() }).joinToString(", "), Type.meta, Dash.muted, maxLines = 2)
        Spacer(Modifier.height(18.dp))
        if (added) {
            Txt("In Important dates", Type.meta, Dash.accentText)
        } else {
            Txt("Keep it in Important dates as", Type.meta, Dash.muted)
            Spacer(Modifier.height(8.dp))
            com.desk.dashboard.ui.Chips(com.desk.dashboard.data.Category.entries, { it == category }, { it.label }) { category = it }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!added) com.desk.dashboard.ui.PrimaryButton("Add to Important dates") {
                scope.launch {
                    dao.upsert(
                        UpcomingDate(
                            title = e.title.take(UpcomingDate.TITLE_MAX), date = day,
                            time = if (e.allDay) null else e.start.toLocalTime().withSecond(0).withNano(0),
                            category = category,
                        )
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (e.open != OpenTarget.None) MiniButton("Open in calendar", Dash.ink) { onClose(); open(context, e.open) }
        }
    }
}
