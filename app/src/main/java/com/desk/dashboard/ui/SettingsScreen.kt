package com.desk.dashboard.ui

import com.desk.dashboard.remote.findActivity
import com.desk.dashboard.remote.isRemote
import com.desk.dashboard.remote.RemoteContext
import com.desk.dashboard.remote.RemoteSession
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desk.dashboard.BuildConfig
import com.desk.dashboard.board.BoardStore
import com.desk.dashboard.board.LocalDashActions
import com.desk.dashboard.data.DisplaySettings
import com.desk.dashboard.system.Updates
import kotlinx.coroutines.launch

private class Page(val id: String, val title: String, val icon: ImageVector, val summary: String)

private val pages = listOf(
    Page("appearance", "Appearance", DashIcons.palette, "Theme, fonts, corners"),
    Page("dashboard", "Dashboard", DashIcons.grid, "Layout, presets, top bar"),
    Page("calendars", "Calendars", DashIcons.calendar, "Device, iCal links, Google"),
    Page("tasks", "Tasks", DashIcons.checklist, "Google Tasks and Todoist"),
    Page("countdowns", "Important dates", DashIcons.flag, "Exams, deadlines, trips and more"),
    Page("weather", "Weather", DashIcons.cloud, "Place and units"),
    Page("alarm", "Alarm", DashIcons.bell, "Time, repeat, sound, snooze"),
    Page("photos", "Photos", DashIcons.image, "Photo mode and slideshow"),
    Page("night", "Night mode", DashIcons.moon, "Schedule and dim clock"),
    Page("display", "Display & power", DashIcons.phone, "Screen on, home app"),
    Page("permissions", "Permissions", DashIcons.shield, "What Deskdash can access"),
    Page("remote", "Remote control", DashIcons.link, "Change a dashboard from a phone"),
    Page("backup", "Backup", DashIcons.file, "Export and import your setup"),
    Page("about", "About", DashIcons.info, "Version and credits"),
)

/** Pages a phone can change on a tablet it's controlling. */
private val remotePages = setOf("appearance", "dashboard", "countdowns", "weather", "alarm", "night")

/**
 * Settings: a list of pages beside the selected page on wide screens; on narrow screens the list
 * and the page take turns. [initial] opens straight at a page (from a tile's shortcut).
 */
@Composable
fun SettingsScreen(initial: String?, onDone: () -> Unit) {
    var current by rememberSaveable { mutableStateOf(initial) }
    var overlay by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Dash.frame)) {
        val wide = maxWidth >= 720.dp
        // Controlling a tablet: only what can be set from afar (device settings stay on the device).
        val remote = LocalContext.current.isRemote
        val pages = if (remote) pages.filter { it.id in remotePages } else pages
        val app = LocalContext.current.applicationContext
        LaunchedEffect(remote) { if (!remote) Updates.checkDaily(app) }
        val update by Updates.state.collectAsStateWithLifecycle()
        val page = pages.firstOrNull { it.id == current } ?: if (wide) pages[0] else null
        BackHandler {
            when {
                overlay != null -> overlay = null
                !wide && page != null -> current = null
                else -> onDone()
            }
        }
        Column(Modifier.fillMaxSize().imePadding().padding(Dash.gap)) {
            Row(Modifier.fillMaxWidth().height(Dash.topBar).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!wide && page != null) {
                    IconButton(DashIcons.back, outline = false) { current = null }
                    HSpace(8.dp)
                }
                Txt(if (!wide && page != null) page.title else if (remote) "Tablet settings" else "Settings", Type.secondary, Dash.ink, Modifier.weight(1f))
                OutlineButton("Done", DashIcons.check, onDone)
            }
            Spacer(Modifier.height(Dash.gap))
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Dash.gap)) {
                if (wide || page == null) {
                    Column(
                        (if (wide) Modifier.width(260.dp) else Modifier.fillMaxWidth()).fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        pages.forEach { p ->
                            val news = if (p.id == "about" && update.status == Updates.Status.AVAILABLE) "${update.latest} is available" else null
                            NavItem(p, selected = wide && p == page, news) { current = p.id }
                        }
                        if (remote) Txt(
                            "Calendars, photos, display, permissions and backup are set on the tablet itself.",
                            Type.meta, Dash.muted, Modifier.padding(horizontal = 14.dp, vertical = 12.dp), maxLines = 3,
                        )
                    }
                }
                if (page != null) {
                    AnimatedContent(page, transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) }, label = "page", modifier = Modifier.weight(1f)) { p ->
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(Dash.gap),
                        ) {
                            Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(Dash.gap)) {
                                if (wide) Txt(p.title, Type.secondary.copy(fontSize = Type.display20.fontSize), Dash.ink, Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp))
                                PageContent(p.id) { overlay = it }
                                Spacer(Modifier.height(24.dp))
                            }
                        }
                    }
                }
            }
        }
        overlay?.invoke()
    }
}

@Composable
private fun NavItem(p: Page, selected: Boolean, news: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(Dash.smallShape)
            .background(if (selected) Dash.tile else androidx.compose.ui.graphics.Color.Transparent)
            .pressable(onClick, 0.98f).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(p.icon, if (selected) Dash.accentText else Dash.muted, 18.dp)
        HSpace(14.dp)
        Column(Modifier.weight(1f)) {
            Txt(p.title, Type.body, if (selected) Dash.ink else Dash.ink)
            Txt(news ?: p.summary, Type.meta, if (news != null) Dash.accentText else Dash.muted)
        }
    }
}

@Composable
private fun PageContent(id: String, showOverlay: ((@Composable () -> Unit)?) -> Unit) {
    when (id) {
        "appearance" -> AppearancePage()
        "dashboard" -> DashboardPage(showOverlay)
        "calendars" -> {
            CalendarSection()
            SubscriptionsSection()
            GoogleSection()
        }
        "tasks" -> TasksPage()
        "countdowns" -> DatesSection(showOverlay)
        "weather" -> WeatherSection()
        "alarm" -> AlarmSection(showOverlay)
        "night" -> {
            NightSection(showOverlay)
            NightExtras(showOverlay)
        }
        "photos" -> PhotosPage()
        "display" -> DisplaySection()
        "permissions" -> PermissionsSection()
        "remote" -> RemotePage(showOverlay)
        "backup" -> BackupPage(showOverlay)
        "about" -> AboutPage()
    }
}

/** A tablet's presets, from a phone controlling it: pick which is in use. */
@Composable
private fun RemotePresets(session: RemoteSession) {
    val state by session.state.collectAsStateWithLifecycle()
    val b = (state as? RemoteSession.State.Ready)?.board ?: return
    Section("Presets") {
        Txt("Saved dashboards on the tablet. The one you pick is its dashboard.", Type.meta, Dash.muted, maxLines = 2)
        b.presets.forEach { (id, name) ->
            RowDivider()
            SettingRow(name, if (id == b.active) "In use" else null, onClick = { session.setActive(id) }) {
                if (id == b.active) Icon(DashIcons.check, Dash.accentText, 16.dp)
            }
        }
    }
}

@Composable
private fun DashboardPage(showOverlay: ((@Composable () -> Unit)?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val actions = LocalDashActions.current
    val cfg by remember { DisplaySettings.config(context) }.collectAsStateWithLifecycle(null)
    val boards by BoardStore.boards.collectAsStateWithLifecycle()
    val c = cfg ?: return
    Section("Layout") {
        Txt(
            "Long-press any tile on the dashboard to rearrange: drag to move, drag the corner to resize, × to remove. " +
                "Each screen size keeps its own arrangement.",
            Type.meta, Dash.muted, maxLines = 4,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniButton("Edit layout", Dash.ink, Dash.accent) { actions?.editLayout?.invoke() }
            if (!context.isRemote) MiniButton("Reset to default", Dash.muted) { BoardStore.resetActive() }
        }
    }
    (context as? RemoteContext)?.let { RemotePresets(it.session) } ?: Section("Presets") {
        Txt("Saved dashboards you can switch between. The one you pick is the dashboard.", Type.meta, Dash.muted, maxLines = 2)
        val b = boards ?: return@Section
        b.presets.forEach { p ->
            RowDivider()
            SettingRow(p.name, if (p.id == b.activeId) "In use" else null, onClick = { BoardStore.setActive(p.id) }) {
                if (p.id == b.activeId) Icon(DashIcons.check, Dash.accentText, 16.dp)
                else if (b.presets.size > 1) IconButton(DashIcons.trash, size = 30.dp, iconSize = 13.dp) { BoardStore.delete(p.id) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniButton("Ready-made", Dash.ink, Dash.accent) { showOverlay { ReadyMadePicker(onClose = { showOverlay(null) }) } }
            MiniButton("Duplicate current", Dash.ink) { BoardStore.create("${b.active.name} copy", copyCurrent = true) }
            MiniButton("New from default", Dash.ink) { BoardStore.create("Preset ${b.presets.size + 1}", copyCurrent = false) }
        }
    }
    Section("Top bar") {
        SwitchRow("Show the top bar", checked = c.topBar) { scope.launch { DisplaySettings.setTopBar(context, !c.topBar) } }
        if (c.topBar) {
            SwitchRow("Battery", checked = c.barBattery) { scope.launch { DisplaySettings.setBarBattery(context, !c.barBattery) } }
            SwitchRow("Volume and brightness sliders", "Shown on wide screens", c.barSliders) { scope.launch { DisplaySettings.setBarSliders(context, !c.barSliders) } }
            SwitchRow("Lock button", checked = c.barLock) { scope.launch { DisplaySettings.setBarLock(context, !c.barLock) } }
        }
        if (!c.topBar) Txt("Without the bar, open settings and edit mode by long-pressing a tile.", Type.meta, Dash.muted, maxLines = 2)
    }
    Section("Screen") {
        SettingRow("Orientation", "Auto turns with the device") {
            Segmented(listOf("landscape", "portrait", "auto"), c.orientation, { it.replaceFirstChar(Char::uppercase) }) { o ->
                scope.launch { DisplaySettings.setOrientation(context, o) }
            }
        }
    }
}

@Composable
private fun NightExtras(showOverlay: ((@Composable () -> Unit)?) -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    val cfg by remember { DisplaySettings.config(context) }.collectAsStateWithLifecycle(null)
    val c = cfg ?: return
    Section("Night screen") {
        SwitchRow("Next alarm", checked = c.nightAlarm) { scope.launch { DisplaySettings.setNightAlarm(context, !c.nightAlarm) } }
        SwitchRow("Next event", "From your calendars", c.nightEvent) { scope.launch { DisplaySettings.setNightEvent(context, !c.nightEvent) } }
        SwitchRow("Seconds", checked = c.nightSeconds) { scope.launch { DisplaySettings.setNightSeconds(context, !c.nightSeconds) } }
        RowDivider()
        SettingRow("Preview", "Hold the button to see the night screen at night brightness") {
            HoldButton("Hold to preview") { held ->
                if (held) {
                    setWindowBrightness(activity, c.nightBrightness)
                    showOverlay { NightScreen(c, onTap = {}) }
                } else {
                    showOverlay(null)
                    // Back to this screen's own brightness (a tablet's night hours don't apply to a phone controlling it).
                    setWindowBrightness(activity, if (!context.isRemote && c.isNight(java.time.LocalTime.now())) c.nightBrightness else null)
                }
            }
        }
    }
}

/** A button that reports press and release: [onHold] gets true while a finger is on it. */
@Composable
private fun HoldButton(text: String, onHold: (Boolean) -> Unit) {
    val hold by androidx.compose.runtime.rememberUpdatedState(onHold)
    var pressed by remember { mutableStateOf(false) }
    Txt(
        text.caps(), Type.meta.copy(letterSpacing = Type.small.letterSpacing), if (pressed) Dash.onAccent else Dash.ink,
        Modifier.clip(Dash.smallShape)
            .background(if (pressed) Dash.accent else androidx.compose.ui.graphics.Color.Transparent)
            .border(1.dp, Dash.accent, Dash.smallShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    pressed = true
                    hold(true)
                    waitForUpOrCancellation()
                    pressed = false
                    hold(false)
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun BackupPage(showOverlay: ((@Composable () -> Unit)?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = runCatching { com.desk.dashboard.data.Backup.export(context, uri) }
                .fold({ "Exported" }, { "Export failed: ${it.message}" })
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) showOverlay {
            Overlay(onDismiss = { showOverlay(null) }, width = 460.dp) {
                PanelHeader("Replace your setup?", { showOverlay(null) })
                Txt(
                    "Your presets and layouts, settings and alarm are replaced with the backup's. Important dates and iCal links " +
                        "from the backup are added to yours.",
                    Type.body, Dash.muted, maxLines = 4,
                )
                Spacer(Modifier.height(16.dp))
                Row { Spacer(Modifier.weight(1f)); PrimaryButton("Import") {
                    showOverlay(null)
                    status = "Importing…"
                    scope.launch { status = com.desk.dashboard.data.Backup.import(context, uri) ?: "Imported" }
                } }
            }
        }
    }
    Section(null) {
        Txt(
            "Saves your presets and layouts, appearance, dashboard, night and display settings, weather place, calendar " +
                "choices, alarm, important dates and iCal links to one file. Use it to move to a new device or keep a copy.",
            Type.meta, Dash.muted, maxLines = 4,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniButton("Export", Dash.ink, Dash.accent) { exporter.launch("deskdash-backup-${java.time.LocalDate.now()}.json") }
            MiniButton("Import", Dash.ink) { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        }
        status?.let { Spacer(Modifier.height(10.dp)); Txt(it, Type.meta, if (it.contains("fail") || it.startsWith("That") || it.startsWith("Couldn")) Dash.danger else Dash.accentText) }
        Spacer(Modifier.height(10.dp))
        Txt(
            "Not included: custom font files, imported .ics files, Google sign-in (reconnect after importing) and running timers.",
            Type.meta, Dash.muted, maxLines = 3,
        )
    }
}

@Composable
private fun AboutPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val update by Updates.state.collectAsStateWithLifecycle()
    var automatic by remember { mutableStateOf(Updates.automatic(context)) }
    Section("Deskdash") {
        SettingRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        RowDivider()
        val available = update.status == Updates.Status.AVAILABLE
        SettingRow(
            if (available) "Version ${update.latest} is available" else "Updates",
            when (update.status) {
                Updates.Status.AVAILABLE -> "Download the APK from GitHub and open it to update. Your setup stays."
                Updates.Status.CURRENT -> "You have the latest version"
                Updates.Status.CHECKING -> "Checking…"
                Updates.Status.FAILED -> "Couldn't reach GitHub"
                Updates.Status.UNKNOWN -> "Not checked yet"
            },
        ) {
            if (available) MiniButton("Get it", Dash.ink, Dash.accent) { Updates.open(context) }
            else MiniButton("Check now", Dash.ink) { if (update.status != Updates.Status.CHECKING) scope.launch { Updates.check(context) } }
        }
        SwitchRow("Check for updates", "Asks GitHub once a day, when you open Settings", automatic) {
            automatic = !automatic
            Updates.setAutomatic(context, automatic)
        }
        RowDivider()
        NavRow("Source code and releases", "GitHub") {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/jupist/Deskdash")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
    Section("Credits") {
        Txt(
            "Weather: Open-Meteo (CC BY 4.0). Place search: Photon by Komoot, © OpenStreetMap contributors (ODbL). " +
                "Rain recording: “October rain in Nepal” by Nirmal Dulal (CC BY-SA 4.0). " +
                "Fonts: Share Tech Mono, Space Mono, Space Grotesk, DM Serif Display, DM Sans and Figtree (SIL Open Font License). " +
                "iCalendar parsing: biweekly (BSD).",
            Type.meta, Dash.muted, maxLines = 12,
        )
    }
}
