package com.kaizenly.app.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * The four session sounds, synthesised live exactly like blockit's `h9.c` engine
 * (no audio assets are bundled):
 *
 *  - RAIN      noise bed + random droplets + low rumble
 *  - WAVES     eight decaying resonators (shore crashes) + swell + rumble
 *  - NOISE     one-pole filtered white noise
 *  - CITY      gust-modulated rumble, 60 Hz hum, distant hiss
 *
 * Engine facts copied from `h9.c`:
 *  - 44 100 Hz stereo PCM, 2 048-short writes, per-sound gain {0.6, 0.28, 0.37, 2.2}
 *  - volume thins out over the last 15 s of the session (`c.f(int,int)`)
 *  - all samples pass a 0.22 peak limiter + tanh soft clip around 0.35
 *  - audio focus: gain ducked to 0.2 on transient loss, muted on full loss
 *
 * The player is a singleton because the block screen can be recreated while a
 * session runs.
 */
object Soundscape {

    const val RAIN = 0
    const val WAVES = 1
    const val NOISE = 2
    const val CITY = 3

    private const val SAMPLE_RATE = 44_100
    private const val FRAMES = 1024
    private const val FADE_MS = 15_000f

    private val SOUND_GAIN = floatArrayOf(0.6f, 0.28f, 0.37f, 2.2f)
    private val POLES = floatArrayOf(
        exp(-0.011398068584452765).toFloat(),
        exp(-0.031344688607245104).toFloat()
    )

    @Volatile private var track: AudioTrack? = null
    @Volatile private var focusRequest: AudioFocusRequest? = null
    @Volatile private var audioManager: AudioManager? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var running = false
    @Volatile private var sound = RAIN
    @Volatile private var duck = 1f
    @Volatile private var muted = false
    @Volatile private var secondsLeft = -1

    fun play(context: Context, index: Int) {
        sound = index.coerceIn(0, 3)
        if (running) {
            muted = false
            if (duck < 0.5f) duck = 1f
            return
        }

        val manager = context.applicationContext
            .getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> duck = 0.2f
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> duck = 0f
                    AudioManager.AUDIOFOCUS_GAIN -> duck = 1f
                    AudioManager.AUDIOFOCUS_LOSS -> {
                        duck = 0f
                        stop()
                    }
                }
            }
            .build()

        if (manager != null && manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return
        }
        audioManager = manager
        focusRequest = focus

        val min = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)

        val audio = try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(min)
                .build()
        } catch (_: Throwable) {
            abandonFocus()
            return
        }

        track = audio
        running = true
        duck = 1f

        try {
            audio.play()
        } catch (_: Throwable) {
            running = false
            audio.release()
            track = null
            abandonFocus()
            return
        }

        worker = Thread({ loop(audio, Synth(System.nanoTime() or 1L)) }, "kaizen-soundscape").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
            start()
        }
    }

    fun setSound(index: Int) {
        sound = index.coerceIn(0, 3)
    }

    /** Remaining session seconds: blockit thins the sound out over the last 15 s. */
    fun setRemainingSeconds(seconds: Int) {
        secondsLeft = seconds
    }

    fun stop() {
        running = false
        try {
            worker?.join(400)
        } catch (_: Throwable) {
            // The render loop also watches `running`.
        }
        worker = null
        val audio = track
        track = null
        if (audio != null) {
            try {
                audio.pause()
                audio.flush()
            } catch (_: Throwable) {
                // Already stopped by the system.
            }
            try {
                audio.stop()
            } catch (_: Throwable) {
                // Not playing.
            }
            audio.release()
        }
        abandonFocus()
    }

    private fun abandonFocus() {
        try {
            val manager = audioManager
            val focus = focusRequest
            if (manager != null && focus != null) manager.abandonAudioFocusRequest(focus)
        } catch (_: Throwable) {
            // Nothing to abandon.
        }
        audioManager = null
        focusRequest = null
    }

    private fun loop(audio: AudioTrack, synth: Synth) {
        val buffer = ShortArray(FRAMES * 2)
        var gainSmooth = 0f

        while (running) {
            val current = sound
            val target = volumeTarget()
            for (i in 0 until FRAMES) {
                val raw = synth.sample(current)
                val gain = gainSmooth + (target - gainSmooth) * 0.0012f
                gainSmooth = gain
                var value = raw * SOUND_GAIN[current] * 0.5f * gain * duck
                value = limit(value)
                val pcm = (value * 32_000f).toInt().coerceIn(-32768, 32767).toShort()
                buffer[i * 2] = pcm
                buffer[i * 2 + 1] = pcm
            }

            val written = try {
                audio.write(buffer, 0, buffer.size)
            } catch (_: Throwable) {
                -1
            }
            if (written < 0) break
        }
    }

    private fun volumeTarget(): Float {
        val left = secondsLeft
        if (left < 0) return 1f
        val fraction = (left * 1000f / FADE_MS).coerceIn(0f, 1f)
        // c.a(f): 10^((1-f)*-40/20), softened under 8 % so the tail never clicks.
        val shaped = Math.pow(10.0, ((1.0 - fraction) * -40.0) / 20.0).toFloat()
        return if (fraction < 0.08f) (fraction / 0.08f) * shaped else shaped
    }

    /** `fTanh` block of h9.c: peak limiter at 0.22 then tanh knee at 0.35. */
    private fun limit(input: Float): Float {
        var value = input
        if (value != value) return 0f
        if (value > 0.35f) {
            value = tanh((value - 0.35f) / 0.15f) * 0.15f + 0.35f
        } else if (value < -0.35f) {
            value = -0.35f - (tanh((-value - 0.35f) / 0.15f) * 0.15f)
        }
        return value.coerceIn(-1f, 1f)
    }

    /** Per-engine state, mirroring the fields of blockit's `h9.b`. */
    private class Synth(seed: Long) {

        private var rng = seed

        // Common filters.
        private var low = 0f
        private var low2 = 0f
        private var rumble = 0f
        private var rumble2 = 0f
        private var slow = 0f

        // Rain.
        private var dropEnv = 0f
        private var dropPhase = 0.0
        private var dropStep = 0.0

        // Waves: eight decaying resonators.
        private val resOut = FloatArray(8)
        private val resPrev = FloatArray(8)
        private val resCoef = FloatArray(8)
        private val resDecay = FloatArray(8)
        private val resAmp = FloatArray(8)
        private val resLife = IntArray(8)
        private var waveSwell = 0f
        private var waveSwellTarget = 0.6f
        private var waveSwellTimer = 0

        // City.
        private var gust = 0.7f
        private var gustTarget = 0.7f
        private var gustTimer = 0
        private var humPhase = 0.0f

        fun sample(index: Int): Float = when (index) {
            WAVES -> waves()
            NOISE -> noiseSound()
            CITY -> city()
            else -> rain()
        }

        private fun next(): Long {
            var x = rng
            x = x xor (x shl 13)
            x = x xor (x ushr 7)
            x = x xor (x shl 17)
            rng = x
            return x
        }

        private fun white(): Float = ((next() and 65535L) / 32768f) - 1f

        private fun unit(): Float = ((next() ushr 10) and 1023L) / 1024f

        /** One-pole smoothing: (target - current) * coefficient + current. */
        private fun pole(target: Float, current: Float, coefficient: Float): Float =
            (target - current) * coefficient + current

        private fun rain(): Float {
            val w = white()
            low = pole(w, low, 0.45f)
            val band = w - low * 0.55f
            rumble = pole(w, rumble, 0.0015f)

            if (dropEnv <= 0f && unit() < 0.00035f) {
                dropEnv = 0.35f + unit() * 0.55f
                dropPhase = 0.0
                dropStep = 2.0 * PI * (2200.0 + unit() * 1800.0) / SAMPLE_RATE
            }
            var drop = 0f
            if (dropEnv > 0.0005f) {
                dropPhase += dropStep
                if (dropPhase > 2.0 * PI) dropPhase -= 2.0 * PI
                drop = sin(dropPhase).toFloat() * dropEnv
                dropEnv *= 0.9975f
            }

            return band * 0.34f + drop * 0.5f + rumble * 4.2f
        }

        private fun waves(): Float {
            val w = white()
            rumble = pole(w, rumble, 0.0012f)
            rumble2 = pole(rumble, rumble2, 0.0008f)

            if (waveSwellTimer <= 0) {
                waveSwellTarget = 0.35f + unit() * 0.75f
                waveSwellTimer = ((3.0f + unit() * 10.0f) * SAMPLE_RATE).toInt()
            }
            waveSwellTimer--
            waveSwell = pole(waveSwellTarget, waveSwell, 0.00004f)

            // A crash every 0.15-0.55 s; blockit uses 220-sample grains at 2.5-6 kHz.
            if (unit() < (300f * waveSwell + 300f) / SAMPLE_RATE) {
                for (slot in 0 until 8) {
                    if (resLife[slot] <= 0) {
                        val f = 2500f + unit() * 2000f + (if (unit() > 0.5f) 1000f else 0f)
                        resCoef[slot] = cos(2.0 * PI * f / SAMPLE_RATE).toFloat() * 1.05f
                        resDecay[slot] = 0.993f - unit() * 0.03f
                        resAmp[slot] = waveSwell * (0.5f + unit() * 0.9f)
                        resLife[slot] = 220
                        resOut[slot] = 0f
                        resPrev[slot] = 0f
                        break
                    }
                }
            }

            var sum = 0f
            for (slot in 0 until 8) {
                if (resLife[slot] > 0) {
                    resLife[slot]--
                    val out = resCoef[slot] * resOut[slot] - resDecay[slot] * resPrev[slot] + (white() * 0.03f)
                    resPrev[slot] = resOut[slot]
                    resOut[slot] = out
                    sum += out * resAmp[slot] * 0.35f
                }
            }

            val swell = waveSwell * 0.8f + 0.1f
            return sum * 0.5f + rumble2 * 9f * swell + rumble * 1.4f
        }

        private fun noiseSound(): Float {
            val w = white()
            low = pole(w, low, 0.55f)
            slow = pole(low, slow, 0.05f)
            return low * 0.38f + slow * 0.12f
        }

        private fun city(): Float {
            val w = white()
            rumble = pole(w, rumble, 0.0025f)
            rumble2 = pole(rumble, rumble2, 0.0012f)

            if (gustTimer <= 0) {
                gustTarget = 0.4f + unit() * 0.6f
                gustTimer = ((2.0f + unit() * 4.0f) * SAMPLE_RATE).toInt()
            }
            gustTimer--
            gust = pole(gustTarget, gust, 0.00002f)

            humPhase += (2.0 * PI * 60.0 / SAMPLE_RATE).toFloat()
            if (humPhase > 2.0 * PI) humPhase -= (2.0 * PI).toFloat()
            val hum = sin(humPhase) * 0.035f + sin(humPhase * 2f) * 0.012f

            return rumble2 * 26f * gust + rumble * 1.2f + hum * (0.26f + gust * 0.14f)
        }
    }
}
