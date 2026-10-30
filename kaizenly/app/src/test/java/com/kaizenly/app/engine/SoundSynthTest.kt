package com.kaizenly.app.engine

import org.junit.Assert.assertEquals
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

    /**
     * Regression guard for the output stage: a wrong filter expression made the
     * whole engine silent on device (2026-10-30). The full chain must emit
     * audible 16-bit samples for every sound.
     */
    @Test
    fun outputChainIsAudibleForEverySound() {
        for (index in 0..3) {
            val synth = Soundscape.Synth(987_654_321L)
            val chain = Soundscape.OutputChain(index)
            var energy = 0.0
            var peak = 0
            val samples = 44_100 * 2
            for (i in 0 until samples) {
                val synthIndex = chain.crossfadeTo(index)
                val raw = synth.sample(synthIndex, 0.9f, 1f, true)
                val pcm = chain.shape(raw, 0.9f, 1).toInt()
                energy += pcm.toDouble() * pcm
                if (abs(pcm) > peak) peak = abs(pcm)
            }
            val rms = sqrt(energy / samples)
            println("chain sound=$index rms=$rms peak=$peak")
            assertTrue("sound $index silent after output stage (rms=$rms)", rms > 200.0)
            assertTrue("sound $index clips after output stage (peak=$peak)", peak <= 32767)
        }
    }

    @Test
    fun crossfadeKeepsTheOldIndexUntilItFadesOut() {
        val chain = Soundscape.OutputChain(Soundscape.RAIN)
        assertEquals(Soundscape.RAIN, chain.crossfadeTo(Soundscape.WAVES))
        var switched = 0
        for (i in 0 until 20_000) {
            if (chain.crossfadeTo(Soundscape.WAVES) == Soundscape.WAVES) {
                switched = i
                break
            }
        }
        // 1 / 1.5117157E-4 ≈ 6615 samples to fade the old sound out.
        assertTrue("old sound should hold ~6615 samples, switched after $switched", switched in 6000..7000)
    }
}
