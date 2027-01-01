package com.leo.arperso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/** Un vrai signe et son faux ami doivent rester distincts à l'oreille : mesuré ici, faute de pouvoir écouter. */
class HorrorAudioTest {
    private fun rms(x: FloatArray) = sqrt(x.sumOf { (it * it).toDouble() } / x.size)

    /** 1 = note tenue (hauteur de voix, 80-400 Hz), 0 = bruit. Mesuré sur la partie la plus forte. */
    private fun pitched(x: FloatArray): Double {
        val n = 1024
        val at = (0 until x.size - 2 * n step n / 2).maxBy { i -> (i until i + n).sumOf { abs(x[it]).toDouble() } }
        return (Synth.RATE / 400..Synth.RATE / 80).maxOf { lag ->
            var ab = 0.0; var aa = 0.0; var bb = 0.0
            for (i in at until at + n) { ab += x[i] * x[i + lag]; aa += x[i] * x[i]; bb += x[i + lag] * x[i + lag] }
            ab / sqrt(aa * bb + 1e-12)
        }
    }

    /** Passages par zéro par seconde, pondérés par le niveau : grave ou aigu. */
    private fun brightness(x: FloatArray): Double {
        var w = 0.0; var c = 0.0
        for (i in 1 until x.size) { val a = abs(x[i] - x[i - 1]).toDouble(); c += a; w += abs(x[i]) }
        return c / w
    }

    private fun attacks(x: FloatArray): Int {
        val win = Synth.RATE / 50
        val env = (0 until x.size / win).map { k -> (k * win until (k + 1) * win).sumOf { abs(x[it]).toDouble() } }
        val limit = env.max() * 0.35
        return env.indices.count { env[it] > limit && (it == 0 || env[it - 1] <= limit) }
    }

    @Test fun niveaux() {
        val all = listOf(
            Synth.telegraph(), Synth.passThrough(), Synth.steps(), Synth.crack(), Synth.voiceWord(),
            Synth.voiceChopped(), Synth.cry(), Synth.growl(), Synth.glitch(), Synth.heartbeat(),
        )
        for (x in all) assertTrue(x.all { it.isFinite() } && x.maxOf { abs(it) } in 0.5f..0.97f)
    }

    @Test fun voix() {
        assertTrue(pitched(Synth.voiceWord()) > 0.9)
        assertTrue(pitched(Synth.voiceChopped()) < 0.5)
    }

    @Test fun pas() {
        assertEquals(5, attacks(Synth.steps()))
        assertEquals(1, attacks(Synth.crack()))
        assertTrue(Synth.steps().size > 15 * Synth.crack().size)
        assertTrue(brightness(Synth.crack()) > 2 * brightness(Synth.steps()))
    }

    @Test fun lumiere() {
        assertTrue("${brightness(Synth.cry())} / ${brightness(Synth.growl())}", brightness(Synth.cry()) > 2 * brightness(Synth.growl()))
        assertTrue(Synth.growl().size > 2 * Synth.cry().size)
    }

    @Test fun `hush coupe tout, puis les sons repartent`() {
        val m = HorrorMixer()
        val out = ShortArray(Synth.RATE / 50)
        fun level(): Int { var max = 0; repeat(10) { max = maxOf(max, m.render(out).maxOf { abs(it.toInt()) }) }; return max }
        m.radioOn = true; m.jamOn = true; m.beepInterval = 0.1f; m.growl.play(); m.telegraph.play()
        assertTrue(level() > 3000)
        m.hush()
        level()
        assertTrue(level() < 30)
        m.steps.play()
        assertTrue(level() > 3000)
        assertTrue(rms(Synth.steps()) > 0.03)
    }
}
