package com.leo.arperso

import org.junit.Assert.assertEquals
import org.junit.Test

/** Les exemples chiffrés de D9. */
class ScoringTest {
    private val none = emptySet<Ev>()
    private fun s(c: Creature, guess: Creature?, checked: Set<Ev>, shown: Set<Ev> = checked, film: Double = 0.0) =
        Scoring.score(c, guess, checked, shown, film, contacts = 0, ranked = true).score

    /** Moyenne sur les trois créatures (et, au besoin, sur toutes les réponses au hasard). */
    private fun average(guesses: (Creature) -> List<Creature>, score: (Creature, Creature) -> Int) =
        Creature.entries.flatMap { c -> guesses(c).let { l -> List(6 / l.size) { l }.flatten() }.map { score(c, it) } }.average()

    private val anyone = { _: Creature -> Creature.entries.toList() }

    @Test fun reponseAuHasard() = assertEquals(13.3, average(anyone) { c, g -> s(c, g, none) }, 0.1)

    @Test fun toutCocherSansRienAvoirVu() =
        assertEquals(13.3, average(anyone) { c, g -> s(c, g, Ev.entries.toSet(), none) }, 0.1)

    /** Un seul outil : il voit le signe (deux candidates) ou le faux ami (une seule). */
    private fun oneTool(ev: Ev, film: Double) = average({ c -> Creature.entries.filter { (ev in it.evidences) == (ev in c.evidences) } }) { c, g ->
        s(c, g, if (ev in c.evidences) setOf(ev) else none, film = film)
    }

    @Test fun campeurAuMieux() = assertEquals(36.7, oneTool(Ev.STEPS, 0.0), 0.1)
    @Test fun emfSeul() = assertEquals(36.7, oneTool(Ev.EMF5, 0.0), 0.1)
    @Test fun camescopeSeul() = assertEquals(56.7, oneTool(Ev.CAMERA, 60.0), 0.1)

    @Test fun mauvaiseCreature() = assertEquals(40, s(Creature.PALE, Creature.RED, setOf(Ev.EMF5, Ev.LIGHT), film = 5.0))

    @Test fun bonneCreatureAvecUneErreur() {
        // Caméra + pas vont ensemble : ils ne concluent pas. Caméra + EMF 5 ne laissent que la pâle.
        assertEquals(70, s(Creature.PALE, Creature.PALE, setOf(Ev.CAMERA, Ev.STEPS, Ev.COLD), film = 5.0))
        assertEquals(130, s(Creature.PALE, Creature.PALE, setOf(Ev.CAMERA, Ev.EMF5, Ev.COLD), film = 5.0))
    }

    @Test fun deuxIndicesConcluants() = assertEquals(138, s(Creature.RED, Creature.RED, setOf(Ev.EMF5, Ev.COLD), film = 4.0))
    @Test fun troisIndices() = assertEquals(159, s(Creature.BLACK, Creature.BLACK, setOf(Ev.CAMERA, Ev.STEPS, Ev.COLD), film = 7.0))
    @Test fun enqueteComplete() {
        for (c in Creature.entries) assertEquals(Scoring.MAX, s(c, c, c.evidences, film = 99.0))
    }

    @Test fun unIndiceVraiMaisJamaisVuNeComptePas() =
        assertEquals(40, s(Creature.PALE, Creature.PALE, setOf(Ev.CAMERA, Ev.EMF5), none))

    @Test fun jeNeSaisPas() = assertEquals(30, s(Creature.PALE, null, setOf(Ev.CAMERA, Ev.EMF5)))

    @Test fun lesContactsNeCoutentRien() {
        fun v(n: Int) = Scoring.score(Creature.RED, Creature.RED, setOf(Ev.EMF5), setOf(Ev.EMF5), 3.0, n, true).score
        assertEquals(v(0), v(4))
    }
}
