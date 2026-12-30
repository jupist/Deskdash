package com.desk.dashboard.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalTime

/** Night mode and display settings. */
data class DisplayConfig(
    val nightEnabled: Boolean = true,
    val nightStart: LocalTime = LocalTime.of(23, 0),
    val nightEnd: LocalTime = LocalTime.of(7, 0),
    val nightBrightness: Float = 0.02f,
    val keepAwakeCharging: Boolean = true,
    val batteryPrompted: Boolean = false,
    /** Top bar: whole bar, and its optional parts. */
    val topBar: Boolean = true,
    val barBattery: Boolean = true,
    val barSliders: Boolean = true,
    val barLock: Boolean = true,
    /** "landscape" (the default), "portrait" or "auto" (follows the device's rotation). */
    val orientation: String = "landscape",
    /** Night screen extras. */
    val nightAlarm: Boolean = true,
    val nightEvent: Boolean = true,
    val nightSeconds: Boolean = false,
    /** Burn-in protection (OLED): "off", "shift" (move the picture), or "grid" (move + alternating pixel grid). */
    val burnIn: String = "off",
    /** Photo mode: the folder (a tree uri), and minutes without a touch before it starts (0 = never). */
    val photoFolder: String? = null,
    val photoIdle: Int = 0,
    val photoEvery: Int = 60,
    val photoFit: String = "crop",
    val photoShuffle: Boolean = true,
    val photoClock: Boolean = true,
    val photoInfo: Boolean = true,
    val photoDream: Boolean = false,
    val onboarded: Boolean = false,
) {
    /** True when [t] falls in the night window; the window may wrap past midnight. */
    val pixelShift get() = burnIn != "off"
    val pixelGrid get() = burnIn == "grid"

    fun isNight(t: LocalTime): Boolean {
        if (!nightEnabled || nightStart == nightEnd) return false
        return if (nightStart < nightEnd) t >= nightStart && t < nightEnd
        else t >= nightStart || t < nightEnd
    }
}

object DisplaySettings {
    private val nightEnabled = booleanPreferencesKey("night_enabled")
    private val nightStart = stringPreferencesKey("night_start")
    private val nightEnd = stringPreferencesKey("night_end")
    private val nightBrightness = floatPreferencesKey("night_brightness")
    private val keepAwake = booleanPreferencesKey("keep_awake_charging")
    private val batteryPrompted = booleanPreferencesKey("battery_prompted")
    private val topBar = booleanPreferencesKey("top_bar")
    private val barBattery = booleanPreferencesKey("bar_battery")
    private val barSliders = booleanPreferencesKey("bar_sliders")
    private val barLock = booleanPreferencesKey("bar_lock")
    private val orientation = stringPreferencesKey("orientation")
    private val nightAlarm = booleanPreferencesKey("night_alarm")
    private val nightEvent = booleanPreferencesKey("night_event")
    private val nightSeconds = booleanPreferencesKey("night_seconds")
    private val pixelShift = booleanPreferencesKey("pixel_shift") // before burn_in existed
    private val burnIn = stringPreferencesKey("burn_in")
    private val photoFolder = stringPreferencesKey("photo_folder")
    private val photoIdle = intPreferencesKey("photo_idle")
    private val photoEvery = intPreferencesKey("photo_every")
    private val photoFit = stringPreferencesKey("photo_fit")
    private val photoShuffle = booleanPreferencesKey("photo_shuffle")
    private val photoClock = booleanPreferencesKey("photo_clock")
    private val photoInfo = booleanPreferencesKey("photo_info")
    private val photoDream = booleanPreferencesKey("photo_dream")
    private val onboarded = booleanPreferencesKey("onboarded")

    /** Last known settings, read once at app start, so the first frame needn't wait for storage. */
    @Volatile var cached: DisplayConfig? = null

    fun config(context: Context): Flow<DisplayConfig> = context.prefs.data.map { p ->
        val d = DisplayConfig()
        DisplayConfig(
            nightEnabled = p[nightEnabled] ?: d.nightEnabled,
            nightStart = p[nightStart]?.let(::parseTime) ?: d.nightStart,
            nightEnd = p[nightEnd]?.let(::parseTime) ?: d.nightEnd,
            nightBrightness = p[nightBrightness] ?: d.nightBrightness,
            keepAwakeCharging = p[keepAwake] ?: d.keepAwakeCharging,
            batteryPrompted = p[batteryPrompted] ?: false,
            topBar = p[topBar] ?: true,
            barBattery = p[barBattery] ?: true,
            barSliders = p[barSliders] ?: true,
            barLock = p[barLock] ?: true,
            orientation = p[orientation] ?: "landscape",
            nightAlarm = p[nightAlarm] ?: true,
            nightEvent = p[nightEvent] ?: true,
            nightSeconds = p[nightSeconds] ?: false,
            burnIn = p[burnIn] ?: if (p[pixelShift] == true) "shift" else "off",
            photoFolder = p[photoFolder],
            photoIdle = p[photoIdle] ?: d.photoIdle,
            photoEvery = p[photoEvery] ?: d.photoEvery,
            photoFit = p[photoFit] ?: d.photoFit,
            photoShuffle = p[photoShuffle] ?: d.photoShuffle,
            photoClock = p[photoClock] ?: d.photoClock,
            photoInfo = p[photoInfo] ?: d.photoInfo,
            photoDream = p[photoDream] ?: d.photoDream,
            // Installs from before onboarding existed count as set up (they have a weather place).
            onboarded = p[onboarded] ?: (p[Keys.weatherCity] != null),
        ).also { if (context !is com.desk.dashboard.remote.RemoteContext) cached = it }
    }.distinctUntilChanged()

    private fun parseTime(s: String) = runCatching { LocalTime.parse(s) }.getOrNull()

    private suspend fun <T> put(context: Context, key: Preferences.Key<T>, value: T) {
        context.prefs.edit { it[key] = value }
    }

    suspend fun setNightEnabled(c: Context, v: Boolean) = put(c, nightEnabled, v)
    suspend fun setNightStart(c: Context, t: LocalTime) = put(c, nightStart, "%02d:%02d".format(t.hour, t.minute))
    suspend fun setNightEnd(c: Context, t: LocalTime) = put(c, nightEnd, "%02d:%02d".format(t.hour, t.minute))
    suspend fun setNightBrightness(c: Context, v: Float) = put(c, nightBrightness, v.coerceIn(0.01f, 1f))
    suspend fun setKeepAwake(c: Context, v: Boolean) = put(c, keepAwake, v)
    suspend fun setBatteryPrompted(c: Context) = put(c, batteryPrompted, true)
    suspend fun setTopBar(c: Context, v: Boolean) = put(c, topBar, v)
    suspend fun setBarBattery(c: Context, v: Boolean) = put(c, barBattery, v)
    suspend fun setBarSliders(c: Context, v: Boolean) = put(c, barSliders, v)
    suspend fun setBarLock(c: Context, v: Boolean) = put(c, barLock, v)
    suspend fun setOrientation(c: Context, v: String) = put(c, orientation, v)
    suspend fun setNightAlarm(c: Context, v: Boolean) = put(c, nightAlarm, v)
    suspend fun setNightEvent(c: Context, v: Boolean) = put(c, nightEvent, v)
    suspend fun setNightSeconds(c: Context, v: Boolean) = put(c, nightSeconds, v)
    suspend fun setBurnIn(c: Context, v: String) = put(c, burnIn, v)
    suspend fun setPhotoFolder(c: Context, v: String) = put(c, photoFolder, v)
    suspend fun setPhotoIdle(c: Context, v: Int) = put(c, photoIdle, v)
    suspend fun setPhotoEvery(c: Context, v: Int) = put(c, photoEvery, v)
    suspend fun setPhotoFit(c: Context, v: String) = put(c, photoFit, v)
    suspend fun setPhotoShuffle(c: Context, v: Boolean) = put(c, photoShuffle, v)
    suspend fun setPhotoClock(c: Context, v: Boolean) = put(c, photoClock, v)
    suspend fun setPhotoInfo(c: Context, v: Boolean) = put(c, photoInfo, v)
    suspend fun setPhotoDream(c: Context, v: Boolean) = put(c, photoDream, v)
    suspend fun setOnboarded(c: Context) = put(c, onboarded, true)
}
