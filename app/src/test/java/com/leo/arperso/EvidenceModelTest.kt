package com.leo.arperso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EvidenceModelTest {
    private val tools = mapOf(
        Ev.CAMERA to Tool.CAMCORDER, Ev.EMF5 to Tool.EMF, Ev.LIGHT to Tool.LAMP,
        Ev.VOICE to Tool.RADIO, Ev.COLD to Tool.THERMO, Ev.STEPS to Tool.NONE,
    )

    /** Fait le bon geste pendant [seconds] s et rend les évènements avec leur date. */
    private fun gesture(
        m: EvidenceModel, ev: Ev, seconds: Double = 30.0, d: Double = 6.0, rel: Double = 5.0,
        active: Boolean = true, ready: Boolean = true, framed: Boolean = ev == Ev.CAMERA,
        each: (Double, List<MissionEvent>) -> Unit = { _, _ -> },
    ): List<Pair<Double, MissionEvent>> {
        val out = mutableListOf<Pair<Double, MissionEvent>>()
        for (i in 1..(seconds * 10).toInt()) {
            if (ev == Ev.VOICE && (i - 1) % 80 == 0) m.ask(active && ready, d)
            val e = m.tick(EvidenceContext(0.1, tools.getValue(ev), ready, active, d, rel, framed))
            e.forEach { out += i / 10.0 to it }
            each(i / 10.0, e)
        }
        return out
    }

    private fun model(c: Creature, seed: Int = 1) = EvidenceModel(c, Tuning(), Random(seed))

    @Test fun deuxCreaturesParIndice() {
        for (ev in Ev.entries) assertEquals("$ev", 2, Creature.entries.count { ev in it.evidences })
        // Aucun indice seul n'identifie, trois indices justes concluent toujours, 4 paires sur 6 aussi.
        for (c in Creature.entries) {
            val l = c.evidences.toList()
            assertEquals(4, l.size)
            val pairs = l.flatMap { a -> l.filter { it > a }.map { setOf(a, it) } }
            assertEquals(4, pairs.count { Scoring.candidates(it) == listOf(c) })
            for (x in l) assertEquals(listOf(c), Scoring.candidates(c.evidences - x))
        }
    }

    /** La table de vérité : 3 créatures × 6 gestes, vrai signe ou faux ami, jamais l'autre. */
    @Test fun tableDeVerite() {
        val table = mapOf(
            Ev.CAMERA to "P.N", Ev.STEPS to "P.N", Ev.EMF5 to "PR.", Ev.LIGHT to "PR.", Ev.VOICE to ".RN", Ev.COLD to ".RN",
        )
        for ((ev, row) in table) for ((i, c) in Creature.entries.withIndex()) repeat(20) { seed ->
            val got = gesture(model(c, seed), ev).map { it.second }.filter { it != MissionEvent.Silence }.toSet()
            val want = if (row[i] != '.') MissionEvent.Sign(ev) else MissionEvent.Decoy(ev)
            assertEquals("$c $ev", setOf(want), got)
        }
    }

    @Test fun dureeDesGestesEtRepetition() {
        val need = mapOf(Ev.CAMERA to 3.0, Ev.EMF5 to 2.0, Ev.LIGHT to 1.5, Ev.STEPS to 4.0, Ev.COLD to 5.0)
        for ((ev, t) in need) for (c in Creature.entries) {
            val times = gesture(model(c), ev, 40.0).map { it.first }
            assertTrue("$c $ev trop tôt : ${times.first()}", times.first() >= t - 1e-6)
            assertTrue("$c $ev trop tard : ${times.first()}", times.first() <= t + 3)
            assertTrue("$c $ev doit se répéter", times.size >= 2)
            times.zipWithNext().forEach { (a, b) -> assertTrue("$ev : ${b - a} s", b - a >= 8.0 - 1e-6) }
        }
    }

    @Test fun rienSansLesBonnesConditions() {
        val limits = mapOf(Ev.CAMERA to 10.0, Ev.EMF5 to 7.0, Ev.LIGHT to 10.0, Ev.VOICE to 12.0, Ev.COLD to 8.0, Ev.STEPS to 14.0)
        fun quiet(what: String, l: List<Pair<Double, MissionEvent>>) =
            assertTrue("$what : $l", l.all { it.second == MissionEvent.Silence })
        for (c in Creature.entries) for (ev in Ev.entries) {
            quiet("$c $ev trop loin", gesture(model(c), ev, d = limits.getValue(ev) + 0.5))
            quiet("$c $ev hors rencontre", gesture(model(c), ev, active = false))
            quiet("$c $ev brouillé", gesture(model(c), ev, ready = false))
        }
        quiet("EMF mal visé", gesture(model(Creature.PALE), Ev.EMF5, rel = 40.0))
        quiet("lampe mal visée", gesture(model(Creature.PALE), Ev.LIGHT, rel = -35.0))
        quiet("pas cadrée", gesture(model(Creature.PALE), Ev.CAMERA, framed = false))
    }

    @Test fun laBandeNeReculeQuePourLeVraiSigne() {
        for (c in Creature.entries) {
            val m = model(c)
            var last = m.tape(100.0)
            var back = 0.0
            gesture(m, Ev.CAMERA, 40.0) { t, _ ->
                val now = m.tape(100 + t)
                if (now < last - 1e-9) back += 0.1
                last = now
            }
            if (Ev.CAMERA in c.evidences) assertTrue("$c recule $back s", back >= 3.9) else assertEquals(0.0, back, 1e-9)
        }
    }

    @Test fun emfCinqOuPlafondAQuatre() {
        for (c in Creature.entries) {
            val m = model(c)
            var max = 0
            var atMax = 0
            gesture(m, Ev.EMF5, 8.0) { _, _ -> val l = m.emfLevel(0.4); if (l > max) { max = l; atMax = 0 }; if (l == max) atMax++ }
            assertEquals("$c", if (Ev.EMF5 in c.evidences) 5 else 4, max)
            assertTrue("$c : ${atMax / 10.0} s", atMax in 28..31)
        }
    }

    @Test fun leFroidPasseSousZeroOuNon() {
        for (c in Creature.entries) repeat(30) { seed ->
            val m = model(c, seed)
            assertTrue(m.temperature in 9.0..14.0)
            gesture(m, Ev.COLD, 20.0)
            val range = if (Ev.COLD in c.evidences) -5.0..-1.0 else 2.0..5.1
            assertTrue("$c ${m.temperature}", m.temperature in range)
        }
    }

    @Test fun laPremiereQuestionPeutResterSansReponse() {
        for (c in Creature.entries) {
            val first = (0 until 1000).count { seed -> gesture(model(c, seed), Ev.VOICE, 7.0).none { it.second == MissionEvent.Silence } }
            // Même taux pour les trois : le silence ne trahit rien.
            assertTrue("$c répond $first fois sur 1000", first in 550..650)
            repeat(100) { seed ->
                val l = gesture(model(c, seed), Ev.VOICE, 15.0)
                assertTrue("la 2e question répond toujours", l.any { it.first > 8 && it.second != MissionEvent.Silence })
                assertTrue(l.first().first in 1.5..4.1)
            }
        }
    }
}
