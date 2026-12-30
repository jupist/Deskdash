package com.desk.dashboard.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.desk.dashboard.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Whether a newer Deskdash is out. It isn't in an app store, so it asks GitHub for the latest
 * release: at most once a day, when Settings is opened, and only if left on in Settings › About.
 * Nothing is downloaded or installed; [open] shows the release's page.
 */
object Updates {
    private const val RELEASES = "https://github.com/jupist/Deskdash/releases"
    private const val API = "https://api.github.com/repos/jupist/Deskdash/releases/latest"
    private const val DAY = 24 * 60 * 60_000L

    enum class Status { UNKNOWN, CHECKING, CURRENT, AVAILABLE, FAILED }
    data class State(val status: Status = Status.UNKNOWN, val latest: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private val json = Json { ignoreUnknownKeys = true }
    private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("updates", Context.MODE_PRIVATE)

    fun automatic(c: Context) = sp(c).getBoolean("automatic", true)
    fun setAutomatic(c: Context, on: Boolean) = sp(c).edit().putBoolean("automatic", on).apply()

    /** The daily check; in between, what it last found. */
    suspend fun checkDaily(c: Context) {
        if (!automatic(c)) return
        val last = sp(c).getString("latest", null)
        if (last != null && _state.value.status == Status.UNKNOWN) _state.value = found(last)
        if (System.currentTimeMillis() - sp(c).getLong("at", 0) !in 0 until DAY) check(c)
    }

    suspend fun check(c: Context) {
        val before = _state.value
        _state.value = before.copy(status = Status.CHECKING)
        try {
            val latest = withContext(Dispatchers.IO) {
                http.newCall(Request.Builder().url(API).header("Accept", "application/vnd.github+json").build()).execute().use { r ->
                    check(r.isSuccessful) { "HTTP ${r.code}" }
                    version(r.body?.string().orEmpty()) ?: error("no version")
                }
            }
            sp(c).edit().putString("latest", latest).putLong("at", System.currentTimeMillis()).apply()
            _state.value = found(latest)
        } catch (e: CancellationException) {
            _state.value = before
            throw e
        } catch (e: Exception) {
            // A version already known to be out is still worth showing.
            _state.value = if (before.status == Status.AVAILABLE) before else State(Status.FAILED)
        }
    }

    private fun found(latest: String) = State(if (newer(latest, BuildConfig.VERSION_NAME)) Status.AVAILABLE else Status.CURRENT, latest)

    /** The version of a release, from its tag ("v1.2.0"). */
    internal fun version(body: String): String? = runCatching {
        json.parseToJsonElement(body).jsonObject["tag_name"]?.jsonPrimitive?.contentOrNull?.removePrefix("v")?.takeIf { it.firstOrNull()?.isDigit() == true }
    }.getOrNull()

    /** Compares number by number, so 1.10 is newer than 1.9. */
    internal fun newer(a: String, b: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    fun open(c: Context) {
        val latest = _state.value.latest?.takeIf { _state.value.status == Status.AVAILABLE }
        val page = if (latest != null) "$RELEASES/tag/v$latest" else RELEASES
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
