package com.desk.dashboard.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.desk.dashboard.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteOrder
import kotlin.random.Random

enum class AmbientMode(val label: String, val short: String) {
    OFF("Off", "OFF"), NOISE("Noise", "NOISE"), RAIN("Rain", "RAIN");

    fun next() = entries[(ordinal + 1) % entries.size]
}

/**
 * Ambient sound through one AudioTrack on the music stream (so the Vol slider controls it).
 *  - Rain: a real recording (res/raw/rain.ogg, see CREDITS.md), prepared offline as a seamless
 *    loop (its end is crossfaded into its start), decoded the first time it's played and looped sample-exact.
 *  - Noise: soft pink/brown noise generated live, decorrelated per channel. Generated rather than
 *    recorded because a recording of noise is the same signal, only with a loop seam.
 * Mode changes and stops fade over [FADE_S]. Not saved: always starts Off.
 */
object Ambient {
    private const val TAG = "Ambient"
    private const val RATE = 44_100
    private const val FADE_S = 1.0
    private const val KEEP_RAIN_MS = 60_000L
    private const val FRAMES = 1024 // per write; stereo, so 2 × this many samples

    private val _mode = MutableStateFlow(AmbientMode.OFF)
    val mode: StateFlow<AmbientMode> = _mode

    @Volatile private var target = AmbientMode.OFF
    private var thread: Thread? = null
    private lateinit var app: Context

    /** The rain, decoded only once it's picked: several MB, and seconds of work on an old tablet. */
    @Volatile private var rain: Recording? = null

    /** Interleaved stereo that can be played while the rest of it is still being decoded. */
    internal class Recording {
        @Volatile private var data = ShortArray(RATE * 2 * 50)
        /** Samples ready to play. Written after the samples themselves, so a reader never gets ahead. */
        @Volatile var size = 0
            private set
        @Volatile var complete = false
        /** Enough to start on: a second, by when decoding is well ahead of playing. */
        val playable get() = size >= RATE * 2 || complete && size > 0

        operator fun get(i: Int) = data[i]
        fun append(samples: ShortArray, channels: Int) {
            val n = samples.size * if (channels == 1) 2 else 1
            if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n))
            if (channels == 1) samples.forEachIndexed { i, v -> data[size + 2 * i] = v; data[size + 2 * i + 1] = v }
            else samples.copyInto(data, size)
            size += n
        }
    }

    /** Call once, when the app starts. */
    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
    }

    fun cycle() = set(_mode.value.next())

    /** Fades to Off; the audio thread exits once silent. */
    fun stop() = set(AmbientMode.OFF)

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val forgetRain = Runnable { synchronized(this) { if (target != AmbientMode.RAIN) rain = null } }

    @Synchronized
    fun set(m: AmbientMode) {
        _mode.value = m
        target = m
        // About 20 MB, on a dashboard that runs for weeks: kept for a minute in case it's wanted again.
        main.removeCallbacks(forgetRain)
        if (m != AmbientMode.RAIN && rain != null) main.postDelayed(forgetRain, KEEP_RAIN_MS)
        if (m == AmbientMode.RAIN && rain == null) {
            val r = Recording().also { rain = it }
            Thread({ if (!decodeRain(r)) synchronized(this) { if (rain === r) rain = null } }, "ambient-load").start()
        }
        if (m != AmbientMode.OFF && thread == null) {
            thread = Thread(::run, "ambient").apply { priority = Thread.MAX_PRIORITY; start() }
        }
    }

    private fun run() {
        val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, FRAMES * 4 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()

        val buf = ShortArray(FRAMES * 2)
        val step = (1.0 / (RATE * FADE_S)).toFloat()
        val noise = SoftNoise()
        var rainPos = 0
        var lastRain: Recording? = null
        var playing = AmbientMode.OFF // what's currently audible
        var gain = 0f
        try {
            while (true) {
                val rain = rain
                // Decoded afresh: from the top, as it may not have got as far as the old position yet.
                if (rain !== lastRain) { lastRain = rain; rainPos = 0 }
                // Until there's rain to play, keep playing what's playing rather than going silent.
                val want = target.let { if (it == AmbientMode.RAIN && rain?.playable != true) playing else it }
                for (i in 0 until FRAMES) {
                    // Fade out whatever is playing before switching; then fade the new one in.
                    if (playing != want) {
                        gain -= step
                        if (gain <= 0f) { gain = 0f; playing = want }
                    } else if (playing != AmbientMode.OFF && gain < 1f) {
                        gain = minOf(1f, gain + step)
                    }
                    var l = 0f
                    var r = 0f
                    when (playing) {
                        AmbientMode.NOISE -> { l = noise.left(); r = noise.right() }
                        AmbientMode.RAIN -> if (rain != null) {
                            if (rainPos + 1 >= rain.size && rain.complete) rainPos = 0
                            // Silent for a moment if decoding ever falls behind.
                            if (rainPos + 1 < rain.size) {
                                l = rain[rainPos] / 32768f
                                r = rain[rainPos + 1] / 32768f
                                rainPos += 2
                            }
                        }
                        AmbientMode.OFF -> {}
                    }
                    buf[2 * i] = (l * gain * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    buf[2 * i + 1] = (r * gain * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                }
                track.write(buf, 0, buf.size)
                // Exit once silent, unless a new mode was picked meanwhile (checked under the lock
                // [set] uses, so a pick can't slip in between this check and the exit).
                if (playing == AmbientMode.OFF && synchronized(this) {
                        (target == AmbientMode.OFF).also { if (it) thread = null }
                    }) break
            }
        } finally {
            track.stop()
            track.release()
        }
    }

    /** Decodes res/raw/rain.ogg (16-bit at [RATE]) into [out]. False if it can't be decoded. */
    private fun decodeRain(out: Recording): Boolean = try {
        val fd = app.resources.openRawResourceFd(R.raw.rain)
        val ex = MediaExtractor().apply { setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
        fd.close()
        ex.selectTrack(0)
        val fmt = ex.getTrackFormat(0)
        val channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(fmt, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        while (true) {
            if (!inputDone) {
                val ii = codec.dequeueInputBuffer(10_000)
                if (ii >= 0) {
                    val n = ex.readSampleData(codec.getInputBuffer(ii)!!, 0)
                    if (n < 0) {
                        codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(ii, 0, n, ex.sampleTime, 0)
                        ex.advance()
                    }
                }
            }
            val oi = codec.dequeueOutputBuffer(info, 10_000)
            if (oi >= 0) {
                val sb = codec.getOutputBuffer(oi)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                val samples = ShortArray(info.size / 2).also { sb.get(it) }
                out.append(samples, channels)
                codec.releaseOutputBuffer(oi, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
        codec.stop(); codec.release(); ex.release()
        out.complete = true
        true
    } catch (e: Exception) {
        Log.w(TAG, "rain decode failed", e)
        false
    }

    /**
     * Soft noise: mostly pink (Paul Kellet's filter) with some brown for body, gently low-passed so
     * there's no hiss. Each ear gets its own noise, which sounds wide rather than inside the head.
     */
    private class SoftNoise {
        private val rnd = Random(System.nanoTime())
        private val l = Channel()
        private val r = Channel()
        fun left() = l.next(rnd)
        fun right() = r.next(rnd)

        private class Channel {
            private var b0 = 0f; private var b1 = 0f; private var b2 = 0f
            private var b3 = 0f; private var b4 = 0f; private var b5 = 0f; private var b6 = 0f
            private var brown = 0f
            private var lp = 0f

            fun next(rnd: Random): Float {
                val w = rnd.nextFloat() * 2f - 1f
                b0 = 0.99886f * b0 + w * 0.0555179f
                b1 = 0.99332f * b1 + w * 0.0750759f
                b2 = 0.96900f * b2 + w * 0.1538520f
                b3 = 0.86650f * b3 + w * 0.3104856f
                b4 = 0.55000f * b4 + w * 0.5329522f
                b5 = -0.7616f * b5 - w * 0.0168980f
                val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362f) * 0.11f
                b6 = w * 0.115926f
                brown = (brown + w * 0.02f) / 1.02f
                val mix = pink * 0.75f + brown * 2.2f
                lp += (mix - lp) * 0.32f // ~3.5 kHz one-pole low-pass at 44.1 kHz
                return lp * 0.45f
            }
        }
    }
}
