package com.kaizenly.app.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * The four block sounds, generated live as the shipped app does
 * (rain / distant city / white noise / waves). No audio assets are bundled.
 *
 * Rain is free; the other three come with the sounds add-on. The player is a
 * singleton because the block screen can be recreated while the session runs.
 */
object Soundscape {

    private const val SAMPLE_RATE = 22_050
    private const val RAIN = 0
    private const val WAVES = 1
    private const val NOISE = 2
    private const val CITY = 3

    @Volatile private var track: AudioTrack? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var running = false
    @Volatile private var sound = RAIN

    fun play(context: Context, index: Int) {
        sound = index.coerceIn(0, 3)
        if (running) return

        val min = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)
        val audio = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(min * 4)
                .build()
        } catch (_: Throwable) {
            return
        }

        track = audio
        running = true
        try {
            audio.play()
        } catch (_: Throwable) {
            running = false
            audio.release()
            track = null
            return
        }

        worker = Thread({ loop(audio) }, "kaizen-soundscape").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
            start()
        }
    }

    fun setSound(index: Int) {
        sound = index.coerceIn(0, 3)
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
    }

    private fun loop(audio: AudioTrack) {
        val random = Random(System.nanoTime())
        val buffer = ShortArray(1024)

        var low = 0f        // one-pole low-pass memory
        var brown = 0f      // integrated noise for the city
        var wavePhase = 0.0
        var waveLfo = 0.0
        var humPhase = 0.0
        var drop = 0f

        while (running) {
            val current = sound
            for (i in buffer.indices) {
                val white = random.nextFloat() * 2f - 1f
                low += 0.06f * (white - low)
                brown = (brown + white * 0.015f).coerceIn(-1f, 1f)

                val value = when (current) {
                    RAIN -> {
                        // Soft hiss plus occasional droplets.
                        if (random.nextFloat() < 0.00035f) drop = 0.5f + random.nextFloat() * 0.5f
                        drop *= 0.9985f
                        val hiss = low * 0.62f + white * 0.05f
                        val droplet = sin(dropPhase(drop)).toFloat() * drop * 0.22f
                        hiss + droplet
                    }

                    CITY -> {
                        // Low traffic rumble with a faraway hum.
                        humPhase += 2.0 * PI * 58.0 / SAMPLE_RATE
                        if (humPhase > 2.0 * PI) humPhase -= 2.0 * PI
                        val rumble = brown * 0.55f + low * 0.10f
                        val hum = sin(humPhase).toFloat() * 0.035f
                        val horn = if (random.nextFloat() < 0.00002f) 0.18f else 0f
                        rumble + hum + horn * sin(humPhase * 3.1).toFloat()
                    }

                    NOISE -> white * 0.34f + low * 0.18f

                    else -> {
                        waveLfo += 2.0 * PI * 0.055 / SAMPLE_RATE
                        if (waveLfo > 2.0 * PI) waveLfo -= 2.0 * PI
                        val swell = 0.16f + 0.5f * (0.5f + 0.5f * sin(waveLfo).toFloat())
                        (low * 0.9f + white * 0.08f) * swell
                    }
                }

                val softened = (value * 0.55f).coerceIn(-1f, 1f)
                buffer[i] = (softened * Short.MAX_VALUE).toInt().toShort()
            }

            val written = try {
                audio.write(buffer, 0, buffer.size)
            } catch (_: Throwable) {
                -1
            }
            if (written < 0) break
        }
    }

    private var dropPhaseValue = 0.0

    private fun dropPhase(drop: Float): Double {
        dropPhaseValue += 2.0 * PI * (420.0 + 260.0 * drop) / SAMPLE_RATE
        if (dropPhaseValue > 2.0 * PI) dropPhaseValue -= 2.0 * PI
        return dropPhaseValue
    }
}
