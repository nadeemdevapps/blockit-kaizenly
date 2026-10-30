package com.kaizenly.app.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Exact port of blockit's live session synth (`h9/c.java` + its state object
 * `h9/b.java`). No audio assets exist in either app: the four sounds are
 * generated sample by sample.
 *
 * Faithful details that differ from a "clean" reimplementation and are
 * therefore kept on purpose (each one is verified in the decompiled source):
 *
 *  - 2048 mono samples are generated per block and written straight into a
 *    stereo [AudioTrack], so Android plays sample[n] as left and sample[n + 1]
 *    as right of each frame. blockit does exactly this (`short[2048]` filled
 *    one sample per loop iteration, then `write(sArr, 0, 2048)`).
 *  - The synthesis index lags the requested index: `f14` fades the old sound
 *    out over ~6.6 k samples, then switches and ramps the new one in over
 *    ~11 k samples.
 *  - Per-sound gain is {0.6, 0.28, 0.37, 2.2}; output is multiplied by 0.5,
 *    then by a slow gain smoother (`x += (target - x) * 0.0012`), then by a
 *    peak follower (0.99993 decay, 0.22 ceiling) and finally soft-clipped
 *    around 0.35 with tanh.
 *  - The output feedback filter coefficient depends on the routed device:
 *    speaker ⇒ 0.969150, anything else (headset/earpiece) ⇒ 0.988666.
 *  - Rain's droplet bank only spawns while random < ((20 * air) + 25) * gust
 *    / 44100; when it does not spawn, that sample skips the bank entirely and
 *    goes straight to the summation (seen as `goto :cond_8` in smali).
 *
 * `Synth` keeps blockit's field letters (a..z, pA..j0) 1:1 so this file can be
 * diffed against `h9/b.java`; the comments group them by sound.
 */
object Soundscape {

    const val RAIN = 0
    const val WAVES = 1
    const val NOISE = 2
    const val CITY = 3

    private const val SAMPLE_RATE = 44_100

    /** h9.c: `static final float[] f3746w`. */
    private val SOUND_GAIN = floatArrayOf(0.6f, 0.28f, 0.37f, 2.2f)

    /** h9.c: `f3747x` (non speaker) and `f3748y` (speaker). */
    private const val POLE_OTHER = 0.988666f
    private const val POLE_SPEAKER = 0.969150f

    @Volatile private var running = false
    @Volatile private var sound = RAIN
    @Volatile private var focusGain = 1f
    @Volatile private var lostTransient = false
    @Volatile private var lastTransientAt = 0L
    @Volatile private var lastRetryAt = 0L
    @Volatile private var masterVolume = 1f
    @Volatile private var endAtMillis = 0L
    @Volatile private var fadeWindowMillis = 15_000f
    @Volatile private var airFactor = 1f
    @Volatile private var thinActive = true

    @Volatile private var track: AudioTrack? = null
    @Volatile private var focusRequest: AudioFocusRequest? = null
    @Volatile private var audioManager: AudioManager? = null
    @Volatile private var worker: Thread? = null

    /** h9.c.a(float): 40 dB fade curve with a soft knee under 8 %. */
    private fun fadeCurve(f: Float): Float {
        if (f >= 1f) return 1f
        if (f <= 0f) return 0f
        val powed = Math.pow(10.0, ((1f - f) * -40f) / 20.0).toFloat()
        return if (f < 0.08f) (f / 0.08f) * powed else powed
    }

    /** n7.d.c: `(target - current) * coefficient + current`. */
    private fun pole(target: Float, current: Float, coefficient: Float): Float =
        (target - current) * coefficient + current

    private fun clamp01(value: Float): Float = max(0f, min(1f, value))

    fun play(context: Context, index: Int) {
        sound = index.coerceIn(0, 3)
        if (running) {
            if (lostTransient) retryFocus()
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
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> focusGain = 0.2f
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        focusGain = 0f
                        lostTransient = true
                        lastTransientAt = SystemClock.uptimeMillis()
                        lastRetryAt = lastTransientAt - 14_000
                    }
                    AudioManager.AUDIOFOCUS_LOSS -> {
                        focusGain = 0f
                        stop()
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        focusGain = 1f
                        lostTransient = false
                    }
                }
            }
            .build()

        if (manager != null && manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return
        }
        audioManager = manager
        focusRequest = focus

        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)

        val audio = try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuffer)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            abandonFocus()
            return
        }

        track = audio
        focusGain = 1f
        running = true

        try {
            audio.play()
        } catch (_: Throwable) {
            running = false
            audio.release()
            track = null
            abandonFocus()
            return
        }

        worker = Thread({ render(audio, Synth(System.nanoTime() or 1L)) }, "kaizen-soundscape").apply {
            isDaemon = true
            priority = 4
            start()
        }
    }

    fun setSound(index: Int) {
        sound = index.coerceIn(0, 3)
    }

    /**
     * h9.c.e(float): a drag-style attenuation, `1 - x * 0.95`. blockit calls it
     * with 0.35 while its sound sheet is open and 0 when it closes.
     */
    fun setProgress(value: Float) {
        masterVolume = 1f - clamp01(value) * 0.95f
    }

    /**
     * h9.c.f(int remaining, int total): fade window = total * 1 % clamped to
     * 15..90 s, so the last few seconds thin out. Also derives the "air"
     * factor (0.25..1) and the rain swell flag (remaining > 60 %).
     */
    fun setTiming(remainingSeconds: Int, totalSeconds: Int) {
        if (totalSeconds <= 0) return
        val remaining = remainingSeconds.toFloat()
        val total = totalSeconds.toFloat()
        thinActive = clamp01(remaining / total) > 0.6f
        val fadeSeconds = max(15f, min(90f, total * 0.01f))
        fadeWindowMillis = 1000f * fadeSeconds
        endAtMillis = (remainingSeconds * 1000L) + System.currentTimeMillis()
        val ratio = clamp01(remaining / fadeSeconds)
        airFactor = ratio * 0.75f + 0.25f
    }

    /** Convenience for callers that only know the remaining seconds. */
    fun setRemainingSeconds(seconds: Int) {
        if (endAtMillis == 0L) {
            fadeWindowMillis = 15_000f
            endAtMillis = seconds * 1000L + System.currentTimeMillis()
            val ratio = clamp01(seconds * 1000f / fadeWindowMillis)
            airFactor = ratio * 0.75f + 0.25f
        } else {
            endAtMillis = seconds * 1000L + System.currentTimeMillis()
        }
    }

    /** h9.c.d(): retry a transiently lost focus at most every 20 s (6 s settle). */
    private fun retryFocus() {
        if (!running || !lostTransient) return
        val manager = audioManager ?: return
        val request = focusRequest ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastTransientAt < 6000 || now - lastRetryAt < 20000) return
        lastRetryAt = now
        val granted = try {
            manager.requestAudioFocus(request)
        } catch (_: Throwable) {
            return
        }
        if (granted == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            lostTransient = false
            focusGain = 1f
        }
    }

    fun stop() {
        if (!running) {
            abandonFocus()
            return
        }
        running = false
        val thread = worker
        worker = null
        if (thread != null && thread != Thread.currentThread()) {
            try {
                thread.join(300)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        val audio = track
        track = null
        if (audio != null) {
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
            val request = focusRequest
            if (manager != null && request != null) manager.abandonAudioFocusRequest(request)
        } catch (_: Throwable) {
            // Nothing to abandon.
        }
        audioManager = null
        focusRequest = null
    }

    private fun render(audio: AudioTrack, synth: Synth) {
        val out = ShortArray(2048)
        val chain = OutputChain(sound)
        var speaker = 1 // i10
        var blocks = 0 // i11

        while (running) {
            val index = sound // i13
            val endAt = endAtMillis
            val fadeGain = if (endAt == 0L) 1f else fadeCurve(
                clamp01((endAt - System.currentTimeMillis()) / fadeWindowMillis)
            )
            val blockGain = fadeGain * masterVolume * focusGain * 0.9f // f21
            val air = airFactor // f22
            val thin = thinActive

            for (i in 0 until 2048) {
                val synthIndex = chain.crossfadeTo(index)
                val raw = synth.sample(synthIndex, blockGain, air, thin)
                if (raw.isNaN()) synth.reset()
                out[i] = chain.shape(raw, blockGain, speaker)
            }

            blocks++
            if ((blocks and 31) == 0) {
                speaker = try {
                    val routed: AudioDeviceInfo? = audio.routedDevice
                    if (routed == null ||
                        routed.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
                        routed.type == AudioDeviceInfo.TYPE_HDMI
                    ) 1 else 0
                } catch (_: Throwable) {
                    1
                }
            }

            val written = try {
                audio.write(out, 0, out.size)
            } catch (_: Throwable) {
                -1
            }
            if (written < 0) {
                stop()
                return
            }
        }
    }

    /**
     * h9/c.c() output stage, extracted so it can be exercised by unit tests.
     * Field letters match the decompiled locals (i8/fC/f14/f15/fC2/f10/f16/f17/
     * f18/f19/f20).
     */
    internal class OutputChain(startIndex: Int) {

        var synthIndex = startIndex // i8, lags the requested index
        private var filterC = POLE_SPEAKER // fC, starts at f3748y
        private var cross = 1f // f14
        private val fade = 1f // f15: the fade-out flag is never set in blockit
        private var gainSmooth = 0f // fC2
        private var prevFiltered = 0f // f10 = previous f107 (step)
        private var prevRaw = 0f // f17 carried across samples (v73)
        private var lastOut = 0f // f16 = previous step
        private var rawSample = 0f // f17
        private var acc = 0f // f18
        private var accPrev = 0f // f19 = previous step
        private var peak = 0f // f20

        /** Advances the old→new crossfade and returns the index to synthesise. */
        fun crossfadeTo(index: Int): Int {
            if (synthIndex != index) {
                cross -= 1.5117157E-4f
                if (cross <= 0f) {
                    synthIndex = index
                    cross = 0f
                }
            } else if (cross < 1f) {
                cross += 9.0702946E-5f
                if (cross > 1f) cross = 1f
            }
            return synthIndex
        }

        /**
         * Mix, filter, limit and quantise one sample.
         *
         * smali line ~4439 is `(f10 + f17) - v73`, where v73 is the raw sample
         * saved at the previous branch entry (i.e. raw[n-1]). jadx printed
         * `- f17`, which cancels to zero and made the engine silent on device
         * (regression found 2026-10-30). The faithful chain is a cascade of two
         * DC blockers:
         *   step[n] = (step[n-1] + raw[n] - raw[n-1]) * c
         *   acc[n]  = (acc[n-1] + step[n] - step[n-1]) * c
         */
        fun shape(raw: Float, blockGain: Float, speaker: Int): Short {
            if (raw.isNaN()) {
                reset()
                return 0
            }
            rawSample = raw
            prevFiltered = lastOut

            gainSmooth = pole(blockGain, gainSmooth, 0.0012f)
            filterC = pole(if (speaker != 0) POLE_SPEAKER else POLE_OTHER, filterC, 5.0E-4f)

            val step = ((prevFiltered + rawSample) - prevRaw) * filterC
            acc = ((acc + step) - accPrev) * filterC

            var sample = SOUND_GAIN[synthIndex] * acc * 0.5f * gainSmooth * cross * fade
            val magnitude = abs(sample)
            peak = if (magnitude > peak) magnitude else peak * 0.99993f
            if (peak > 0.22f) sample *= 0.22f / peak
            if (sample > 0.35f) {
                sample = tanh((sample - 0.35f) / 0.15f) * 0.15f + 0.35f
            } else if (sample < -0.35f) {
                sample = -0.35f - (tanh((-sample - 0.35f) / 0.15f) * 0.15f)
            }

            prevRaw = rawSample
            lastOut = step
            accPrev = step
            return (sample * 32000f).toInt().toShort()
        }

        fun reset() {
            rawSample = 0f
            prevFiltered = 0f
            prevRaw = 0f
            acc = 0f
            accPrev = 0f
            peak = 0f
            lastOut = 0f
        }
    }

    /**
     * h9/b: one instance per playback thread. Field letters match the original
     * object so every constant below can be checked against the decompile.
     */
    internal class Synth(seed: Long) {

        var a = seed // xorshift64 state

        // Rain (default branch): gust, timer, two resonators, droplet bank.
        var b = 0.7f
        var c = 0.7f
        var d = 0
        var e = 0f
        var f = (cos(0.2564565431501872) * 1.100000023841858).toFloat()
        var g = (cos(0.3419420575335829) * 1.399999976158142).toFloat()
        var h = 0f
        var i = 0f
        var j = 0f
        var k = 0f
        var l = 0f
        val m = FloatArray(8)
        val n = FloatArray(8)
        val o = FloatArray(8)
        val p = FloatArray(8)
        val q = FloatArray(8)
        val r = FloatArray(8)
        val s = IntArray(8)
        var t = 0f
        var u = 0f
        var v = 0f
        var w = 0f
        var x = 0f
        var y = 0f
        var z = 0f
        var pA = 0f
        var pB = 529200L
        var pC = 0f

        // Waves.
        var pD = 9f
        var pE = 0.9f
        var pF = 0f
        var pG = 0f
        var pH = 0f
        var pI = 0f
        var pJ = 0f
        var pK = 0f
        var pL = 0f
        var pM = 0f
        var pN = 0f
        var pO = 0f
        var pP = 0f
        var pQ = 0f
        var pR = 0f
        var pS = 0f
        var pT = 0f
        var pU = 0f
        var pV = 0f
        var pW = 0f
        var pX = (cos(0.35618964326414887) * 1.600000023841858).toFloat()
        var pY = 0f
        var pZ = 0f

        // Noise.
        var a0 = 0f

        // City.
        var b0 = 0f
        var c0 = 0f
        var d0 = 0.6f
        var e0 = 0.6f
        var f0 = 0
        var g0 = 0f
        var h0 = 0f
        var i0 = 132300
        var j0 = 0f

        private fun next(): Long {
            var value = a
            value = value xor (value shl 13)
            value = value xor (value ushr 7)
            value = value xor (value shl 17)
            a = value
            return value
        }

        /** `((rand & 65535) / 32768.0f) - 1f`, exactly as `f25` in h9.c. */
        private fun white(): Float = ((next() and 65535L) / 32768f) - 1f

        private fun unit(raw: Long, shift: Int, mask: Long = 1023L): Float =
            (((raw ushr shift) and mask) / 1024f)

        fun reset() {
            b = 0f; c = 0f; d = 0; e = 0f; h = 0f; i = 0f; j = 0f; k = 0f; l = 0f
            t = 0f; u = 0f; v = 0f; w = 0f; x = 0f; y = 0f; z = 0f; pA = 0f
            for (slot in 0 until 8) s[slot] = 0
            pP = 0f; pO = 0f; pN = 0f; pM = 0f; pT = 0f; pS = 0f; pR = 0f; pQ = 0f
            pJ = 0f; pI = 0f; pH = 0f; pG = 0f; pF = 0f; pL = 0f; pK = 0f
            pW = 0f; pV = 0f; pU = 0f; pZ = 0f; pY = 0f
            a0 = 0f
            c0 = 0f; b0 = 0f; g0 = 0f
        }

        fun sample(index: Int, gain: Float, air: Float, thin: Boolean): Float {
            val noise = white()
            return when (index) {
                WAVES -> waves(noise, air)
                NOISE -> {
                    a0 = pole(noise, a0, 0.55f)
                    a0 * (air * 0.12f + 0.26f)
                }
                CITY -> city(noise, air)
                else -> rain(noise, air, thin)
            }
        }

        /** h9.c case 1 (rain/thunder bed). */
        private fun rain(noise: Float, air: Float, thin: Boolean): Float {
            d--
            if (d <= 0) {
                val raw = next()
                val t63 = unit(raw, 10)
                c = t63 * 0.45f + 0.55f
                d = ((t63 * 5f + 4f) * 44100f).toInt()
            }
            b = pole(c, b, 2.0E-5f)
            val gust = b * 0.6f + 0.4f
            e = pole(noise, e, 0.0012f)
            val shaped = (e * 4f + 1f) * gust

            val r70 = (noise * 0.45f) + ((f * h) - (i * 0.3025f))
            i = h
            h = r70

            val j27 = next()
            if ((((j27 ushr 8) and 65535L) / 65536f) < (((500f * air) + 2000f) * gust) / 44100f) {
                val h71 = (((j27 ushr 30) and 1023L) / 1024f)
                l += h71 * h71 * 0.4f + 0.3f
            }
            l *= 0.9f

            val r74 = j
            val r75 = (l * noise * 0.3f) + ((g * r74) - (k * 0.49f))
            k = r74
            j = r75

            val j30 = next()
            if ((((j30 ushr 8) and 65535L) / 65536f) < (((20f * air) + 25f) * gust) / 44100f) {
                for (slot in 0 until 8) {
                    if (s[slot] <= 0) {
                        val j34 = next()
                        val decay = unit(j34, 20) * 0.035f + 0.93f
                        val freq = 3000f * unit(j34, 8) + 2500f
                        o[slot] = (cos((freq * 6.283185307179586) / 44100.0) * (decay * 2f)).toFloat()
                        p[slot] = decay * decay
                        q[slot] = 1f - decay
                        m[slot] = 0f
                        n[slot] = 0f
                        r[slot] = unit(j34, 40) * 0.7f + 0.5f
                        s[slot] = 220
                        break
                    }
                }
            }

            var sum = 0f
            for (slot in 0 until 8) {
                if (s[slot] > 0) {
                    s[slot]--
                    val first = o[slot] * m[slot]
                    val second = first - (p[slot] * n[slot])
                    val amp = r[slot]
                    val value = (noise * amp * q[slot]) + second
                    r[slot] = amp * 0.985f
                    n[slot] = m[slot]
                    m[slot] = value
                    sum += value
                }
            }

            v = pole(noise, v, 0.06f)
            w = pole(v, w, 0.02f)
            val body = (r75 * 0.9f * 0.25f) + (0.16f * r70 * shaped)
            val band = (v - w) * 0.05f * gust
            t = pole(band + (sum * 0.5f * 0.4f) + body, t, 0.45f)
            u = pole(t, u, 0.02f)
            val tone = t - u

            var crash = 0f
            if (z > 0.001f) {
                x = ((noise * 0.06f) + x) * 0.997f
                y = pole(x, y, 0.012f)
                crash = y * z * 2.4f
                z *= pA
            } else if (thin) {
                pB--
                if (pB <= 0) {
                    val j39 = next()
                    val r95 = (((j39 ushr 16) and 1023L) / 1024f)
                    z = 0.2f * r95 + 0.8f
                    pA = 0.99996f - (r95 * 2.0E-5f)
                    pB = (((r95 * 45f) + 25f) * 44100f).toLong()
                }
            }
            return tone + crash
        }

        /** h9.c case 2 (waves). */
        private fun waves(noise: Float, air: Float): Float {
            pC += 1f / (pD * 44100f)
            if (pC >= 1f) {
                pC -= 1f
                val j16 = next()
                pD = unit(j16, 10) * 7f + 6f
                pE = ((air * 0.6f) + 0.4f) * (unit(j16, 22) * 0.5f + 0.5f)
            }

            val crashEnvelope = if (pC < 0.22f) pE * Math.pow((pC / 0.22f).toDouble(), 1.6).toFloat() else 0f
            pF = pole(crashEnvelope, pF, if (crashEnvelope > pF) 1.2E-4f else 4.0E-5f)

            val band = if (pC < 0.22f || pC >= 0.28f) 0f else pE
            pG = pole(band, pG, if (band > pG) 8.0E-5f else 6.0E-5f)

            val mid = if (pC < 0.22f || pC >= 0.4f) 0f else pE
            pH = pole(mid, pH, if (mid > pH) 6.0E-5f else 3.0E-5f)

            val tail = if (pC < 0.48f || pC >= 0.75f) 0f else pE * 0.8f
            pI = pole(tail, pI, if (tail <= pI) 5.0E-5f else 1.2E-4f)

            pJ = pole(noise, pJ, (pG * 0.03f) + (pH * 0.06f) + (pF * 0.03f) + 0.04f)
            pK = pole(noise, pK, 0.07f)
            pL = pole(pK, pL, 0.03f)
            val lowBand = pK - pL

            pR = pole(noise, pR, 0.06f)
            pS = pole(pR, pS, 0.06f)
            pT = pole(pS, pT, 0.03f)
            val highBand = pS - pT

            pQ = pole(pG, pQ, if (pG > pQ) 3.0E-5f else 6.0E-5f)
            pM = pole(noise, pM, (pQ * 0.25f) + 0.04f)
            pN = pole(pM, pN, 0.03f)
            val shimmer = pM - pN

            pO = pole(noise, pO, 0.15f)
            pP = pole(pO, pP, 0.06f)
            val spray = pO - pP

            val j20 = next()
            if ((((j20 ushr 8) and 65535L) / 65536f) < ((600f * pI) + 300f) / 44100f) {
                val h56 = (((j20 ushr 30) and 1023L) / 1024f)
                pU += h56 * h56 * 1.5f + 0.3f
            }
            pU *= 0.95f

            val v59 = pV
            val v60 = (pU * noise * 0.2f) + ((pX * v59) - (pW * 0.64f))
            pW = v59
            pV = v60

            pY = ((noise * 0.02f) + pY) * 0.995f
            pZ = pole(pY, pZ, 0.02f)

            return (((pF + pI) * 0.3f + 0.7f) * lowBand * 0.35f) +
                (v60 * 0.1f * pI) +
                (spray * 0.15f * pQ) +
                (shimmer * 0.22f * pQ) +
                (8f * highBand * pG) +
                (((0.4f * pG) + (pH * 1f) + (2f * pF) + 0.6f) * pJ) +
                (((pH * 0.6f) + pF + 0.25f) * pZ * 1.3f)
        }

        /** h9.c case 3 (city). */
        private fun city(noise: Float, air: Float): Float {
            f0--
            if (f0 <= 0) {
                val j42 = next()
                val r96 = unit(j42, 10)
                e0 = r96 * 0.55f + 0.45f
                f0 = ((r96 * 4f + 2f) * 44100f).toInt()
            }
            d0 = pole(e0, d0, 2.0E-5f)

            if (h0 > 0f) {
                g0 = pole(h0, g0, 4.0E-5f)
                if (g0 > h0 * 0.92f) h0 = 0f
            } else {
                g0 = pole(0f, g0, 2.0E-5f)
                i0--
                if (i0 <= 0) {
                    val j46 = next()
                    val r101 = (((j46 ushr 16) and 1023L) / 1024f)
                    h0 = r101 * 0.6f * air + 0.4f
                    i0 = ((r101 * 7f + 3f) * 44100f).toInt()
                }
            }

            b0 = ((noise * 0.02f) + b0) * 0.995f
            c0 = pole(b0, c0, 0.03f)
            val rumble = ((g0 * 0.6f) + (d0 * 0.45f) + 0.55f) * c0 * 1.6f

            j0 += 0.008548551f
            if (j0 > 6.283185307179586) j0 -= 6.283185307179586f
            val hum = ((d0 * 0.5f) + 0.5f) * (sin(j0 * 2f) * 0.012f + sin(j0) * 0.035f)
            return hum + rumble
        }
    }
}
