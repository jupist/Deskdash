package com.desk.dashboard.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desk.dashboard.board.LocalDashActions
import com.desk.dashboard.calendar.CalendarHub
import com.desk.dashboard.calendar.Event
import com.desk.dashboard.data.DisplayConfig
import com.desk.dashboard.data.DisplaySettings
import com.desk.dashboard.data.WeatherRepo
import com.desk.dashboard.data.conditionWord
import com.desk.dashboard.modules.timeText
import com.desk.dashboard.system.is24h
import com.desk.dashboard.system.rememberMinute
import com.desk.dashboard.system.rememberPixelShift
import com.desk.dashboard.system.rememberSlideshow
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Photo mode: the user's photos over the whole screen, with the time on them. [onTap] leaves it. */
@Composable
fun PhotoScreen(c: DisplayConfig, onTap: () -> Unit) {
    val folder = remember(c.photoFolder) { c.photoFolder?.let(Uri::parse) } ?: return
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val px = with(LocalDensity.current) { maxOf(maxWidth, maxHeight).roundToPx() }
        val show = rememberSlideshow(folder, c.photoShuffle, c.photoEvery, px, fullColour = true)
        PhotoView(c, show.image, show.empty == true, onTap)
    }
}

@Composable
internal fun PhotoView(c: DisplayConfig, image: ImageBitmap?, empty: Boolean, onTap: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
    ) {
        Crossfade(image, animationSpec = tween(1500), label = "photo") { img ->
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = if (c.photoFit == "crop") ContentScale.Crop else ContentScale.Fit)
        }
        if (empty) Txt("No photos in that folder. Choose another in Settings › Photos.", Type.body, Color.White.copy(alpha = 0.7f), Modifier.align(Alignment.Center))
        if (c.photoClock) {
            // Shades the bottom just enough for white text, easing in so no edge shows.
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.5f).align(Alignment.BottomCenter).background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Black.copy(alpha = 0.08f), 0.7f to Color.Black.copy(alpha = 0.36f), 1f to Color.Black.copy(alpha = 0.62f))))
            // The same words stay up for hours, so they always wander a little.
            val shift by rememberPixelShift(true, radius = 6.dp)
            PhotoCaption(c, Modifier.align(Alignment.BottomStart).offset(shift.x, shift.y))
        }
    }
}

/** Time and date at the left; weather and the next event, if wanted, at the right. */
@Composable
private fun PhotoCaption(c: DisplayConfig, modifier: Modifier) {
    val context = LocalContext.current
    val now by rememberMinute()
    val h24 = is24h(context)
    val (time, ampm) = timeText(now, h24)
    val white = Color.White
    val soft = Color.White.copy(alpha = 0.82f)
    val weather = WeatherRepo.get(context).state.collectAsStateWithLifecycle().value.forecast
    var next by remember { mutableStateOf<Event?>(null) }
    LaunchedEffect(now, c.photoInfo) {
        next = if (c.photoInfo) CalendarHub.events(context, 1).firstOrNull { !it.allDay && it.start.isAfter(LocalDateTime.now()) } else null
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val big = (maxWidth * 0.1f).coerceIn(56.dp, 128.dp)
        val wide = maxWidth > 560.dp
        Row(Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 30.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    val sample = if (h24) "00:00" else time
                    if (Look.style == Style.CLASSIC) FitText(time, Type.clock, white, Modifier.height(big), sample, maxSize = 200f)
                    else MatrixText(time, white, Modifier.height(big * 0.72f), sample)
                    if (ampm != null) Txt(ampm, Type.title, soft, Modifier.padding(start = 10.dp, bottom = if (Look.style == Style.CLASSIC) 18.dp else 0.dp))
                }
                Spacer(Modifier.height(if (Look.style == Style.CLASSIC) 6.dp else 16.dp))
                Txt(now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())).caps(), Type.title, soft)
            }
            if (c.photoInfo && wide) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (weather != null) Txt("${weather.current.temp.roundToInt()}°  ${conditionWord(weather.current.code)}", Type.title, white)
                next?.let { e -> Txt(timeText(e.start, h24).let { (a, b) -> a + (b?.let { " ${it.lowercase()}" } ?: "") } + "  " + e.title, Type.title, soft) }
            }
        }
    }
}

/** Settings › Photos. */
@Composable
internal fun PhotosPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val actions = LocalDashActions.current
    val cfg by remember { DisplaySettings.config(context) }.collectAsStateWithLifecycle(null)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            scope.launch { DisplaySettings.setPhotoFolder(context, uri.toString()) }
        }
    }
    val c = cfg ?: return
    Section("Photo mode") {
        Txt("Turns the screen into a photo frame with the time on it. Tap to come back to the dashboard.", Type.meta, Dash.muted, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        SettingRow("Folder", c.photoFolder?.let { Uri.parse(it).lastPathSegment?.substringAfterLast(':')?.ifEmpty { "Storage" } } ?: "Choose a folder of photos on this device") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (c.photoFolder != null) MiniButton("Show now", Dash.ink) { actions?.showPhotos?.invoke() }
                MiniButton(if (c.photoFolder == null) "Choose" else "Change", Dash.ink, Dash.accent) { pick.launch(null) }
            }
        }
        if (c.photoFolder != null) {
            RowDivider()
            SettingRow("Start by itself", "After this long without a touch") {
                Segmented(listOf(0, 1, 5, 15, 30), c.photoIdle, { if (it == 0) "Off" else "${it}m" }) { scope.launch { DisplaySettings.setPhotoIdle(context, it) } }
            }
            SwitchRow("Use as the screensaver", "Photos instead of the dashboard, when Deskdash is Android's screensaver", c.photoDream) { scope.launch { DisplaySettings.setPhotoDream(context, !c.photoDream) } }
        }
    }
    if (c.photoFolder != null) Section("Slideshow") {
        SettingRow("Change every") {
            Segmented(listOf(15, 60, 300, 900), c.photoEvery, { if (it < 60) "${it}s" else "${it / 60}m" }) { scope.launch { DisplaySettings.setPhotoEvery(context, it) } }
        }
        SettingRow("Framing", "Fill crops the edges; Fit shows the whole photo") {
            Segmented(listOf("crop", "fit"), c.photoFit, { if (it == "crop") "Fill" else "Fit" }) { scope.launch { DisplaySettings.setPhotoFit(context, it) } }
        }
        SwitchRow("Shuffle", checked = c.photoShuffle) { scope.launch { DisplaySettings.setPhotoShuffle(context, !c.photoShuffle) } }
        SwitchRow("Time and date", checked = c.photoClock) { scope.launch { DisplaySettings.setPhotoClock(context, !c.photoClock) } }
        if (c.photoClock) SwitchRow("Weather and next event", checked = c.photoInfo) { scope.launch { DisplaySettings.setPhotoInfo(context, !c.photoInfo) } }
    }
}
