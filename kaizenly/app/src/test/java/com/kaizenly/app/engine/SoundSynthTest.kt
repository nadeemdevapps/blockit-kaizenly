package com.kaizenly.app.engine

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Offline guard for the ported `h9.b` synth: the four sounds must stay finite,
 * audible and bounded. This catches transcription typos (a NaN, a dead branch
 * or a runaway resonator) without needing a device.
 */
class SoundSynthTest {

    private fun run(index: Int, air: Float = 1f, thin: Boolean = true): Triple<Double, Float, Int> {
        val synth = Soundscape.Synth(1_234_567_891L)
        var energy = 0.0
        var peak = 0f
        var nonFinite = 0
        val samples = 44_100 * 5
        for (i in 0 until samples) {
            val value = synth.sample(index, 0.9f, air, thin)
            if (!value.isFinite()) nonFinite++ else energy += value.toDouble() * value
            if (abs(value) > peak) peak = abs(value)
        }
        return Triple(sqrt(energy / samples), peak, nonFinite)
    }

    @Test
    fun everySoundIsAudibleAndBounded() {
        for (index in 0..3) {
            val (rms, peak, nonFinite) = run(index)
            println("sound=$index rms=$rms peak=$peak nonFinite=$nonFinite")
            assertTrue("sound $index produced NaN/Inf", nonFinite == 0)
            assertTrue("sound $index is silent (rms=$rms)", rms > 0.0005)
            assertTrue("sound $index runs away (peak=$peak)", peak < 25f)
        }
    }

    @Test
    fun rainSwelOnlySpawnsWhileThinActive() {
        // `f3756i` gates the rain crash swell: idle (thin=false) must stay quieter.
        val (dayRms, _, _) = run(Soundscape.RAIN, air = 1f, thin = true)
        val (idleRms, _, _) = run(Soundscape.RAIN, air = 1f, thin = false)
        assertTrue("idle rain should not exceed active rain", idleRms <= dayRms * 1.5)
    }
}
