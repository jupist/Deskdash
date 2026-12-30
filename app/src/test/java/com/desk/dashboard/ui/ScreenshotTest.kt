package com.desk.dashboard.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.test.core.app.ApplicationProvider
import com.desk.dashboard.alarm.Alarms
import com.desk.dashboard.board.BoardStore
import com.desk.dashboard.board.Boards
import com.desk.dashboard.board.DashActions
import com.desk.dashboard.board.GridLayout
import com.desk.dashboard.board.LocalDashActions
import com.desk.dashboard.board.Preset
import com.desk.dashboard.board.TileSpec
import com.desk.dashboard.calendar.CalendarHub
import com.desk.dashboard.data.Category
import com.desk.dashboard.data.DashDb
import com.desk.dashboard.data.DisplayConfig
import com.desk.dashboard.data.Forecast
import com.desk.dashboard.data.UpcomingDate
import com.desk.dashboard.data.WeatherRepo
import com.desk.dashboard.data.WeatherState
import com.desk.dashboard.media.MediaRepo
import com.desk.dashboard.media.NowPlaying
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.TimeZone

/**
 * Renders the app's real screens with sample data and saves them as PNGs, no device needed:
 *
 *     ./gradlew testDebugUnitTest --tests '*ScreenshotTest*' -Pscreenshots=build/screenshots
 *
 * Skipped unless `-Pscreenshots` is given.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = TABLET)
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val dir get() = System.getProperty("deskdash.screenshots")

    @Before fun onlyWhenAsked() = assumeTrue(dir != null)

    // Classic
    @Test fun evening() = dashboard("evening", "17:05")
    @Test fun light() = dashboard("light", "10:15", look = Appearance(mode = ThemeMode.LIGHT))
    @Test fun ember() = dashboard("ember", "15:30", look = Appearance(family = "ember"))
    @Test fun empty() = dashboard("empty", "14:00", sample = false)
    @Test fun allTiles() = dashboard("tiles", "16:20", layout = everyTile)
    @Test @Config(qualifiers = PORTRAIT) fun portrait() = dashboard("portrait", "17:05")
    @Test @Config(qualifiers = PHONE) fun phone() = dashboard("phone", "17:05")
    @Test fun settings() = screen("settings", "17:05") { SettingsScreen(null, onDone = {}) }
    @Test fun dashboardPage() = screen("page-dashboard", "17:05") { SettingsScreen("dashboard", onDone = {}) }
    @Test fun photosPage() = screen("page-photos", "17:05") { SettingsScreen("photos", onDone = {}) }
    @Test fun about() = screen("about", "17:05") { SettingsScreen("about", onDone = {}) }
    @Test fun night() = screen("night", "23:40") { NightScreen(DisplayConfig(), onTap = {}) }

    // Adding a tile to a full dashboard
    private fun addWhenFull(name: String, tile: String, type: String) {
        var editing by androidx.compose.runtime.mutableStateOf(true)
        var sheet by androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)?>(null)
        screen("$name-1-editing", "17:05") {
            CompositionLocalProvider(com.desk.dashboard.board.LocalOverlay provides { sheet = it }) {
                DashboardScreen(DisplayConfig(), editing, onEditing = { editing = it })
                sheet?.invoke()
            }
        }
        fun shot(step: String) { settle(); rule.onRoot().captureRoboImage(File(dir, "$name-$step.png")) }
        fun types() = BoardStore.boards.value!!.active.layouts.values.single().tiles.map { it.type }
        rule.onNodeWithText("ADD TILE").performClick(); shot("2-picker")
        rule.onNodeWithText(tile).performClick(); shot("3-waiting")
        rule.onNodeWithText("DONE").performClick(); settle()
        assert(editing) // no room yet
        // Remove the agenda.
        rule.runOnUiThread {
            val l = shown()
            BoardStore.saveLayout(l.copy(tiles = l.tiles.filter { it.type != "agenda" }))
        }
        shot("4-room")
        rule.onNodeWithText("DONE").performClick(); shot("5-added")
        assert(!editing)
        org.junit.Assert.assertEquals(type, types().last())
        assert("agenda" !in types())
    }
    @Test fun addWhenFullTablet() = addWhenFull("full-tablet", "World clocks", "worldclock")
    @Test @Config(qualifiers = SMALL_PHONE) fun addWhenFullPhone() = addWhenFull("full-phone", "Important dates", "countdown")

    // Every tile one row high on a phone, at its narrowest and with more width
    private val zones = "zones" to JsonArray(listOf("Europe/London", "America/New_York", "Asia/Tokyo").map(::JsonPrimitive))
    private val memo = "text" to JsonPrimitive("Ask about the lease before Friday")
    private val narrowRows = GridLayout(8, 4, listOf(
        tile("weather", 0, 0, 1, 1), tile("system", 1, 0, 1, 1), tile("timer", 2, 0, 1, 1), tile("note", 3, 0, 1, 1, memo), tile("ambient", 4, 0, 1, 1),
        tile("shortcut", 5, 0, 1, 1), tile("favapps", 6, 0, 1, 1), tile("recentapps", 7, 0, 1, 1),
        tile("clock", 0, 1, 2, 1), tile("worldclock", 2, 1, 2, 1, zones), tile("agenda", 4, 1, 2, 1), tile("countdown", 6, 1, 2, 1),
        tile("alarm", 0, 2, 2, 1), tile("quote", 2, 2, 2, 1), tile("music", 4, 2, 2, 1), tile("controls", 6, 2, 2, 1),
        tile("dayline", 0, 3, 2, 1), tile("weather", 2, 3, 2, 1).copy(id = "w2"), tile("system", 4, 3, 2, 1).copy(id = "s2"), tile("timer", 6, 3, 2, 1).copy(id = "t2"),
    ))
    private val wideRows = GridLayout(8, 4, listOf(
        tile("weather", 0, 0, 3, 1), tile("system", 3, 0, 3, 1), tile("note", 6, 0, 2, 1, memo),
        tile("worldclock", 0, 1, 3, 1, zones), tile("music", 3, 1, 3, 1), tile("photos", 6, 1, 2, 1),
        tile("alarm", 0, 2, 3, 1), tile("quote", 3, 2, 5, 1),
        tile("agenda", 0, 3, 4, 1), tile("timer", 4, 3, 2, 1), tile("ambient", 6, 3, 2, 1),
    ))
    @Test @Config(qualifiers = SMALL_PHONE) fun rowsNarrow() = dashboard("rows-narrow", "17:05", layout = narrowRows)
    @Test @Config(qualifiers = SMALL_PHONE) fun rowsNarrowEmpty() = dashboard("rows-narrow-empty", "17:05", layout = narrowRows, sample = false)
    @Test @Config(qualifiers = SMALL_PHONE) fun rowsWide() = dashboard("rows-wide", "17:05", layout = wideRows, look = Appearance(fonts = "grotesk"))
    @Test @Config(qualifiers = SMALL_PHONE) fun rowsWideEmpty() = dashboard("rows-wide-empty", "17:05", layout = wideRows, look = Appearance(fonts = "grotesk"), sample = false)

    // Now playing at in-between sizes on a phone
    private val players = GridLayout(8, 4, listOf(
        tile("music", 0, 0, 2, 2), tile("music", 2, 0, 3, 2).copy(id = "m2"), tile("music", 5, 0, 3, 3).copy(id = "m3"),
        tile("music", 0, 2, 2, 2).copy(id = "m4", config = JsonObject(mapOf("art" to JsonPrimitive(false)))), tile("music", 2, 2, 1, 2).copy(id = "m5"),
        tile("music", 3, 2, 2, 2).copy(id = "m6"), tile("music", 5, 3, 3, 1).copy(id = "m7"),
    ))
    private val tallPlayers = GridLayout(8, 4, listOf(
        tile("music", 0, 0, 2, 3), tile("music", 2, 0, 3, 3).copy(id = "m2"), tile("music", 5, 0, 3, 4).copy(id = "m3"), tile("music", 0, 3, 5, 1).copy(id = "m4"),
    ))
    @Test @Config(qualifiers = SMALL_PHONE) fun players() = dashboard("players", "17:05", layout = players)
    @Test @Config(qualifiers = SMALL_PHONE) fun playersTall() = dashboard("players-tall", "17:05", layout = tallPlayers)
    @Test @Config(qualifiers = SMALL_PHONE) fun playersCells() = dashboard("players-cells", "17:05", layout = players, look = cells)
    @Test @Config(qualifiers = SMALL_PHONE) fun playersDots() = dashboard("players-dots", "17:05", layout = tallPlayers, look = dots)

    /** The layout on screen. */
    private fun shown() = Class.forName("com.desk.dashboard.ui.CurrentGrid").let { c ->
        c.getDeclaredMethod("getValue").apply { isAccessible = true }.invoke(c.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)) as GridLayout
    }

    // What a new install sees on a phone
    @Test @Config(qualifiers = SMALL_PHONE) fun phoneSetup() = screen("phone-setup", "17:05") { OnboardingScreen(onDone = {}) }
    @Test @Config(qualifiers = SMALL_PHONE) fun phoneEmpty() = dashboard("phone-empty", "14:00", look = Appearance(fonts = "editorial"), sample = false)
    @Test @Config(qualifiers = SMALL_PHONE) fun phone12Hour() = dashboard("phone-12h", "17:05", hours = "12")
    @Test @Config(qualifiers = SMALL_PHONE) fun phoneCellsEmpty() = dashboard("phone-cells-empty", "14:00", look = cells, sample = false)
    @Test @Config(qualifiers = SMALL_PHONE) fun phoneDotsEmpty() = dashboard("phone-dots-empty", "14:00", look = dots, sample = false)
    @Test @Config(qualifiers = SMALL_PHONE) fun phoneCells() = dashboard("phone-cells", "17:05", look = cells)
    @Test @Config(qualifiers = SMALL_PHONE) fun phoneDots() = dashboard("phone-dots", "17:05", look = dots)

    @Test fun updateAvailable() {
        val s = state(com.desk.dashboard.system.Updates)
        com.desk.dashboard.system.Updates.setAutomatic(app, false)
        s.value = com.desk.dashboard.system.Updates.State(com.desk.dashboard.system.Updates.Status.AVAILABLE, "9.9.0")
        try { screen("about-update", "17:05") { SettingsScreen("about", onDone = {}) } } finally { s.value = com.desk.dashboard.system.Updates.State() }
    }

    /** A Todoist project with subtasks, from a stand-in server. */
    @Test fun subtasks() {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        fun task(id: String, title: String, parent: String?, done: Boolean = false) =
            """{"id":"$id","content":"$title","checked":$done,"parent_id":${parent?.let { "\"$it\"" }},"child_order":${id.drop(1)}}"""
        val body = listOf(task("t1", "Plan the trip", null), task("t2", "Book train tickets", "t1", true), task("t3", "Find a place to stay near the station", "t1"), task("t4", "Ask Sam", "t3"), task("t5", "Call the bank", null))
            .joinToString(",", """{"results":[""", """],"next_cursor":null}""").toByteArray()
        server.createContext("/") { ex -> ex.sendResponseHeaders(200, body.size.toLong()); ex.responseBody.use { it.write(body) } }
        server.start()
        val base = com.desk.dashboard.tasks.Todoist.base
        com.desk.dashboard.tasks.Todoist.base = "http://127.0.0.1:${server.address.port}"
        com.desk.dashboard.tasks.Tasks.accounts(app).edit().putString("todoist_token", "t").apply()
        try {
            dashboard("subtasks", "17:05", layout = GridLayout(12, 6, listOf(
                tile("checklist", 0, 0, 4, 4, "tasks" to JsonPrimitive("todoist:p"), "tasksName" to JsonPrimitive("Home")),
                tile("checklist", 4, 0, 2, 4, "tasks" to JsonPrimitive("todoist:p"), "tasksName" to JsonPrimitive("Home"), "hideDone" to JsonPrimitive(true)).copy(id = "c2"),
            )))
        } finally { server.stop(0); com.desk.dashboard.tasks.Todoist.base = base }
    }

    // For the README, at the size of the other pictures there
    @Test @Config(qualifiers = README) fun readmeCells() = dashboard("readme-cells", "17:05", look = cells)
    @Test @Config(qualifiers = README) fun readmeDots() = dashboard("readme-dots", "17:05", look = dots)
    @Test @Config(qualifiers = README) fun readmeDotsLight() = dashboard("readme-dots-light", "10:15", look = dots.copy(mode = ThemeMode.LIGHT))
    @Test @Config(qualifiers = README) fun readmePhotos() = screen("readme-photos", "17:05", look = Appearance(fonts = "grotesk")) {
        PhotoView(DisplayConfig(photoFolder = "x"), landscape().asImageBitmap(), false, onTap = {})
    }

    // Ready-made presets
    @Test fun studyDesk() = ready("Study desk", Appearance())
    @Test fun work() = ready("Work", Appearance())
    @Test fun bedside() = ready("Bedside", Appearance())
    @Test fun kitchen() = ready("Kitchen", Appearance())
    @Test fun music() = ready("Music", Appearance())
    @Test fun studyDeskDots() = ready("Study desk", dots)
    @Test fun workCells() = ready("Work", cells)
    @Test fun bedsideDots() = ready("Bedside", dots)
    @Test fun kitchenCells() = ready("Kitchen", cells)
    @Test fun musicDots() = ready("Music", dots)
    @Test @Config(qualifiers = PORTRAIT) fun studyDeskPortrait() = ready("Study desk", Appearance(), "-portrait")
    @Test @Config(qualifiers = PORTRAIT) fun kitchenPortrait() = ready("Kitchen", Appearance(), "-portrait")
    @Test fun picker() = screen("ready-picker", "17:05") { ReadyMadePicker(onClose = {}) }
    private fun ready(name: String, look: Appearance, suffix: String = "") {
        val r = com.desk.dashboard.board.ReadyMade.all.first { it.name == name }
        fun fill(l: GridLayout) = l.copy(tiles = l.tiles.map { t ->
            val items = when (t.type) { "checklist" -> if (name == "Kitchen") listOf("1|Olive oil", "0|Lemons", "0|Sourdough", "0|Coffee") else listOf("1|Read chapter 4", "0|Past paper 2021", "0|Email Dr Shah"); else -> null }
            if (items != null) t.copy(config = JsonObject(t.config + ("items" to JsonArray(items.map(::JsonPrimitive)))))
            else if (t.type == "note") t.copy(config = JsonObject(mapOf("text" to JsonPrimitive("Ask about the lease before Friday")))) else t
        })
        screen("ready-${name.lowercase().replace(' ', '-')}-${look.style.name.lowercase()}$suffix", "17:05", look = look, layouts = listOf(fill(r.landscape), fill(r.portrait))) {
            DashboardScreen(DisplayConfig(), editing = false, onEditing = {})
        }
    }

    // Photo mode
    @Test fun photos() = photo("photos", Appearance())
    @Test fun photosDots() = photo("photos-dots", dots)
    @Test fun photosCells() = photo("photos-cells", cells)
    private fun photo(name: String, look: Appearance) =
        screen(name, "17:05", look = look) { PhotoView(DisplayConfig(photoFolder = "x"), cover().asImageBitmap(), false, onTap = {}) }

    // Cells
    private val cells = Appearance(style = Style.CELLS)
    @Test fun cells() = dashboard("cells", "17:05", look = cells)
    @Test fun cellsForest() = dashboard("cells-forest", "17:05", look = cells.copy(family = "forest", corners = Corners.ROUND, fonts = "grotesk"))
    @Test fun cellsEmpty() = dashboard("cells-empty", "14:00", look = cells, sample = false, hours = "12")
    @Test @Config(qualifiers = PORTRAIT) fun cellsPortrait() = dashboard("cells-portrait", "17:05", look = cells)

    // Dots
    private val dots = Appearance().withStyle(Style.DOTS)
    @Test fun dots() = dashboard("dots", "17:05", look = dots)
    @Test fun dotsLight() = dashboard("dots-light", "10:15", code = 0, look = dots.copy(mode = ThemeMode.LIGHT))
    @Test fun dotsEmpty() = dashboard("dots-empty", "14:00", look = dots, sample = false, hours = "12", battery = 100)
    @Test fun dotsTiles() = dashboard("dots-tiles", "16:20", look = dots, layout = everyTile)
    @Test fun dotsSettings() = screen("dots-settings", "17:05", look = dots) { SettingsScreen(null, onDone = {}) }
    @Test fun dotsNight() = screen("dots-night", "23:40", look = dots) { NightScreen(DisplayConfig(), onTap = {}) }
    @Test @Config(qualifiers = PORTRAIT) fun dotsPortrait() = dashboard("dots-portrait", "17:05", look = dots)
    @Test @Config(qualifiers = PHONE) fun dotsPhone() = dashboard("dots-phone", "17:05", look = dots)

    /** The clock turning over at the top of the hour, frame by frame. */
    @Test fun flip() {
        dashboard("flip-start", "17:59", look = cells)
        rule.mainClock.autoAdvance = false
        setLocalTime(LocalTime.of(18, 0))
        app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        repeat(24) { i ->
            rule.mainClock.advanceTimeBy(48)
            rule.onRoot().captureRoboImage(File(dir, "flip/%02d.png".format(i)))
        }
    }

    private fun dashboard(name: String, at: String, code: Int = 2, look: Appearance = Appearance(), sample: Boolean = true, layout: GridLayout? = null, hours: String = "24", battery: Int = 80) =
        screen(name, at, code, look, sample, layout, hours, battery) { DashboardScreen(DisplayConfig(), editing = false, onEditing = {}) }

    private fun screen(
        name: String, at: String, code: Int = 2, look: Appearance = Appearance(), sample: Boolean = true, layout: GridLayout? = null, hours: String = "24", battery: Int = 80,
        layouts: List<GridLayout> = listOfNotNull(layout), content: @Composable () -> Unit,
    ) {
        setLocalTime(LocalTime.parse(at))
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, hours)
        app.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, battery).putExtra(BatteryManager.EXTRA_SCALE, 100)
                .putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING).putExtra(BatteryManager.EXTRA_PLUGGED, 1)
        )
        Look.apply(app, look)
        val preset = Preset("p", "Desk", layouts.associateBy { it.key }, layouts.firstOrNull()?.key)
        BoardStore.replaceAll(Boards(listOf(preset), "p"))
        // Stores are singletons that outlive a test; each one starts clean.
        CalendarHub.disconnectGoogle(app)
        DashDb::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        state(WeatherRepo.get(app)).value = WeatherState(loaded = true)
        if (sample) sampleData(code)
        val actions = DashActions({}, {}, {}, {})
        rule.setContent {
            CompositionLocalProvider(LocalDashActions provides actions) {
                Box(Modifier.fillMaxSize().background(Dash.frame)) { content() }
            }
        }
        rule.waitForIdle()
        if (sample) { samplePlaying(); settle() }
        settle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    /** Lets IO-backed flows (database, files) reach the screen. */
    private fun settle() = repeat(6) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.waitForIdle() }

    /** Shifts the default time zone so that the current moment reads as [t]. */
    private fun setLocalTime(t: LocalTime) {
        val utc = LocalDateTime.now(ZoneOffset.UTC)
        val mins = (t.toSecondOfDay() / 60 - (utc.hour * 60 + utc.minute)).let { if (it > 720) it - 1440 else if (it < -720) it + 1440 else it }
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%s%02d:%02d".format(if (mins < 0) "-" else "+", Math.abs(mins) / 60, Math.abs(mins) % 60)))
    }

    private fun sampleData(code: Int) = runBlocking {
        val now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        val today = LocalDate.now()
        // Calendar: a connected account whose events are already on disk.
        fun ev(i: Int, title: String, start: LocalDateTime, color: Int, mins: Long = 60) =
            """{"key":"$i","title":"$title","start":"$start","end":"${start.plusMinutes(mins)}","allDay":false,"color":$color,"calendar":"Personal","location":"Studio 4"}"""
        val round = now.withMinute(0).plusHours(1).plusMinutes(30)
        File(app.filesDir, "calendars.json").writeText("""{"google":{"email":"me","lastSync":${System.currentTimeMillis()}}}""")
        File(app.filesDir, "google_events.json").writeText(
            listOf(
                ev(1, "Coffee with Sam", round, 0xFF5B8DEF.toInt()),
                ev(2, "Call Mum", round.plusMinutes(90), 0xFFE58A6A.toInt()),
                ev(3, "Design review", today.plusDays(1).atTime(10, 0), 0xFF7BC49A.toInt()),
                ev(4, "Lunch with Priya", today.plusDays(1).atTime(13, 0), 0xFFE58A6A.toInt()),
            ).joinToString(",", "[", "]")
        )
        CalendarHub::class.java.getDeclaredField("loaded").apply { isAccessible = true }.setBoolean(CalendarHub, false)
        val dao = DashDb.get(app).dates()
        listOf(
            UpcomingDate(1, "Mia's birthday", today.plusDays(5), category = Category.PERSONAL),
            UpcomingDate(2, "Thesis due", today.plusDays(11), LocalTime.of(17, 0), Category.DEADLINE),
            UpcomingDate(3, "Lisbon to Tokyo", today.plusDays(24), LocalTime.of(9, 40), Category.TRIP),
            UpcomingDate(4, "Driving test", today.plusDays(38), category = Category.EXAM),
        ).forEach { dao.upsert(it) }
        Alarms.setEnabled(app, true)
        Alarms.setTime(app, LocalTime.of(7, 0))

        val temps = listOf(15, 14, 13, 13, 12, 12, 11, 11, 11, 12, 13, 15, 17, 18, 19, 19, 18, 17, 16, 15, 14, 14, 13, 13, 12)
        val hour = now.withMinute(0)
        val forecast = Forecast(
            Forecast.Current(17.0, code, 15.0, 62.0, 11.0, if (now.hour in 7..17) 1 else 0),
            Forecast.Daily(
                (0L..6L).map { today.plusDays(it).toString() }, listOf(18.0, 15.0, 17.0, 20.0, 16.0, 14.0, 15.0), listOf(11.0, 9.0, 10.0, 12.0, 11.0, 8.0, 7.0),
                listOf(code, 61, 2, 0, 3, 80, 2), listOf(10, 80, 20, 0, 20, 70, 10),
            ),
            Forecast.Hourly((0L..24L).map { hour.plusHours(it).toString() }, temps.map { it.toDouble() }, temps.map { code }, temps.map { 5 }, temps.map { 1 }),
        )
        state(WeatherRepo.get(app)).value = WeatherState(loaded = true, city = "Lisbon", forecast = forecast, fetchedAt = System.currentTimeMillis())
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "${app.packageName}/com.desk.dashboard.media.MediaListener")
    }

    private fun samplePlaying() {
        // Installed, so that the tile can show its name.
        org.robolectric.Shadows.shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply {
            packageName = "com.example.music"
            applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.example.music"; name = "Music"; nonLocalizedLabel = "Music" }
        })
        state(MediaRepo.get(app)).value = NowPlaying(
            "com.example.music", "Golden Hour Drive", "Harbour Lights", "Coastline", cover().asImageBitmap(), 214_000, false, 67_000, SystemClock.elapsedRealtime(), 1f,
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun state(repo: Any) = repo.javaClass.getDeclaredField("_state").apply { isAccessible = true }.get(repo) as MutableStateFlow<Any?>

    /** A stand-in album cover: sun over hills. */
    private fun cover(): Bitmap {
        val s = 512f
        val b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, s, intArrayOf(0xFFF3C08A.toInt(), 0xFFDE7B62.toInt(), 0xFF8C4A63.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, p)
        p.shader = null
        p.color = 0xFFFCE0A8.toInt(); c.drawCircle(256f, 250f, 96f, p)
        fun hill(color: Int, vararg pts: Float) {
            p.color = color
            val path = Path().apply { moveTo(0f, s); for (i in pts.indices step 2) lineTo(pts[i], pts[i + 1]); lineTo(s, s); close() }
            c.drawPath(path, p)
        }
        hill(0xFF3A2F50.toInt(), 0f, 340f, 130f, 285f, 260f, 340f, 400f, 265f, 512f, 330f)
        hill(0xFF211C35.toInt(), 0f, 410f, 180f, 360f, 360f, 410f, 512f, 370f)
        return b
    }

    /** A stand-in photo for photo mode: ridges fading into evening haze. */
    private fun landscape(): Bitmap {
        val w = 1340
        val h = 800
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.7f, intArrayOf(0xFF52688F.toInt(), 0xFFB48FA0.toInt(), 0xFFF2B98C.toInt(), 0xFFFBD9A6.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = android.graphics.RadialGradient(900f, 330f, 420f, intArrayOf(0xFFFFF3D6.toInt(), 0x66FFE3B0, 0x00FFE3B0), floatArrayOf(0f, 0.12f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        val ridges = intArrayOf(0xFFD9A08F.toInt(), 0xFFB07F88.toInt(), 0xFF80657F.toInt(), 0xFF534A6B.toInt(), 0xFF2E2E4C.toInt(), 0xFF181A30.toInt())
        ridges.forEachIndexed { i, color ->
            val random = java.util.Random(40L + i)
            val waves = List(7) { k -> Triple(random.nextFloat() * 6.28f, (k + 1) * (0.0016f + 0.0009f * i), (46f + 7f * i) / (k + 1)) }
            val path = Path().apply {
                moveTo(0f, h.toFloat())
                for (x in 0..w step 2) lineTo(x.toFloat(), 370f + 72f * i - waves.sumOf { (ph, f, a) -> (Math.abs(Math.sin((x * f + ph).toDouble())) * a) }.toFloat() + 40f)
                lineTo(w.toFloat(), h.toFloat()); close()
            }
            p.shader = LinearGradient(0f, 300f + 72f * i, 0f, 520f + 72f * i, color, ridges.getOrElse(i - 1) { 0xFFF2C39A.toInt() }.let { androidx.core.graphics.ColorUtils.blendARGB(color, it, 0.45f) }, Shader.TileMode.CLAMP)
            c.drawPath(path, p)
        }
        return b
    }

    private val everyTile = GridLayout(
        12, 6,
        listOf(
            tile("worldclock", 0, 0, 3, 3, "zones" to JsonArray(listOf("Europe/London", "America/New_York", "Asia/Tokyo").map(::JsonPrimitive))),
            tile("checklist", 3, 0, 3, 3, "items" to JsonArray(listOf("1|Water the plants", "0|Book train tickets", "0|Call the bank", "0|Pick up parcel").map(::JsonPrimitive))),
            tile("quote", 6, 0, 3, 3),
            tile("system", 9, 0, 3, 3),
            tile("timer", 0, 3, 4, 2),
            tile("note", 4, 3, 2, 3, "text" to JsonPrimitive("Ask about the lease before Friday")),
            tile("controls", 6, 3, 3, 2),
            tile("ambient", 9, 3, 3, 2),
            tile("countdown", 0, 5, 4, 1),
            tile("weather", 6, 5, 2, 1),
            tile("clock", 8, 5, 2, 1),
            tile("alarm", 10, 5, 2, 1),
        ),
    )

    private fun tile(type: String, x: Int, y: Int, w: Int, h: Int, vararg cfg: Pair<String, kotlinx.serialization.json.JsonElement>) =
        TileSpec("$type-t", type, x, y, w, h, "PLAIN", JsonObject(cfg.toMap()))
}

private const val PORTRAIT = "w800dp-h1280dp-port-hdpi"
private const val PHONE = "w840dp-h390dp-land-xhdpi"
private const val SMALL_PHONE = "w780dp-h360dp-land-xxhdpi"
private const val README = "w1005dp-h600dp-land-tvdpi"
private const val TABLET = "w1280dp-h800dp-land-hdpi"
