package com.desk.dashboard.modules

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.desk.dashboard.board.Module
import com.desk.dashboard.board.Size
import com.desk.dashboard.board.TileScope
import com.desk.dashboard.system.rememberSlideshow
import com.desk.dashboard.ui.Dash
import com.desk.dashboard.ui.DashIcons
import com.desk.dashboard.ui.Icon
import com.desk.dashboard.ui.MiniButton
import com.desk.dashboard.ui.Segmented
import com.desk.dashboard.ui.SettingRow
import com.desk.dashboard.ui.SwitchRow
import com.desk.dashboard.ui.Txt
import com.desk.dashboard.ui.Type
import com.desk.dashboard.ui.pressable
import com.desk.dashboard.ui.tc

object PhotoModule : Module(
    "photos", "Photo frame", "A slideshow from a folder on the device.",
    DashIcons.image, Size(4, 3), Size(1, 1),
) {
    @Composable
    override fun Content(t: TileScope) {
        val context = LocalContext.current
        val folder = t.strOrNull("folder")?.let(Uri::parse)
        val pick = rememberFolderPicker(t)
        if (folder == null) {
            Column(Modifier.fillMaxSize().pressable({ pick() }), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                Icon(DashIcons.image, tc.muted, 26.dp)
                Spacer(Modifier.height(8.dp))
                Txt("Choose a photo folder", Type.bodySmall, tc.muted)
            }
            return
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val px = with(LocalDensity.current) { maxOf(maxWidth, maxHeight).roundToPx() }
            val show = rememberSlideshow(folder, t.bool("shuffle", true), t.int("every", 60), px)
            if (show.empty == true) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Txt("No photos in that folder", Type.meta, tc.muted) }
            }
            Crossfade(show.image, Modifier.fillMaxSize().pressable(show.next, 0.99f), animationSpec = tween(900), label = "photo") { img ->
                if (img != null) Image(
                    img, null, Modifier.fillMaxSize(),
                    contentScale = if (t.str("fit", "crop") == "crop") ContentScale.Crop else ContentScale.Fit,
                )
            }
        }
    }

    @Composable
    private fun rememberFolderPicker(t: TileScope): () -> Unit {
        val context = LocalContext.current
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                t.set("folder", uri.toString())
            }
        }
        return { launcher.launch(null) }
    }

    @Composable
    override fun Settings(t: TileScope) {
        val pick = rememberFolderPicker(t)
        SettingRow("Folder", t.strOrNull("folder")?.let { Uri.parse(it).lastPathSegment?.substringAfterLast(':') } ?: "None") {
            MiniButton("Choose", Dash.ink, Dash.accent) { pick() }
        }
        SettingRow("Change every") {
            Segmented(listOf(15, 60, 300, 900), t.int("every", 60), { if (it < 60) "${it}s" else "${it / 60}m" }) { t.set("every", it) }
        }
        SettingRow("Framing") {
            Segmented(listOf("crop", "fit"), t.str("fit", "crop"), { if (it == "crop") "Fill" else "Fit" }) { t.set("fit", it) }
        }
        SwitchRow("Shuffle", checked = t.bool("shuffle", true), onToggle = { t.set("shuffle", !t.bool("shuffle", true)) })
    }
}
