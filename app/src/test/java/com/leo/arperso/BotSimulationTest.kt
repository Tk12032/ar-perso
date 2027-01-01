package com.leo.arperso

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.stream.IntStream
import kotlin.math.ceil

/**
 * Équilibre du jeu, vérifié par robots (section 7 de docs/game-design.md).
 * 300 graines × 3 créatures par robot. Les mesures sont affichées dans la sortie du test.
 */
class BotSimulationTest {
    private val seeds = 300

    private fun run(zone: ZoneSpec, creatures: List<Creature> = Creature.entries, bot: (World) -> Bot): List<Outcome> =
        IntStream.range(0, seeds * creatures.size).parallel().mapToObj { i ->
            val w = World(creatures[i % creatures.size], zone, i / creatures.size)
            play(w, bot(w))
        }.toList()

    private fun List<Double>.quantile(q: Double) = sorted()[(ceil(size * q).toInt() - 1).coerceIn(indices)]
    private fun List<Outcome>.right() = count { it.verdict.guess == it.creature } * 100.0 / size
    private fun List<Outcome>.mean() = map { it.verdict.score }.average()
    private fun List<Outcome>.median() = map { it.verdict.score.toDouble() }.quantile(0.5)

    private fun report(name: String, r: List<Outcome>) {
        val first = r.map { it.firstManifest ?: 999.0 }
        println(
            "%-22s juste %5.1f %% | score moy %5.1f méd %3.0f | durée méd %3.0f s | 1re manif. p95 %3.0f s | contacts %.2f | fin forcée %4.1f %% | par créature %s".format(
                name, r.right(), r.mean(), r.median(), r.map { it.seconds }.quantile(0.5), first.quantile(0.95),
                r.map { it.contacts }.average(), r.count { it.end != null } * 100.0 / r.size,
                r.groupBy { it.creature }.toSortedMap().map { (c, l) -> "${c.key} %.0f".format(l.right()) },
            )
        )
    }

    /** Critères 1 à 3 : valables pour tous les robots et toutes les zones. */
    private fun safe(name: String, r: List<Outcome>) {
        val faults = r.flatMap { it.faults }
        assertTrue("$name : ${faults.size} fautes, dont ${faults.take(5)}", faults.isEmpty())
        // Aucun robot ne quitte le lieu : seule la bande pleine peut finir la mission à sa place.
        val out = r.count { it.end == EndReason.LEFT_ZONE }
        assertTrue("$name : $out missions finies hors zone", out == 0)
    }

    private fun investigate(zone: ZoneSpec): List<Outcome> {
        val name = "enquêteur ${zone.name}"
        val r = run(zone, bot = ::Investigator)
        report(name, r)
        safe(name, r)
        assertTrue("$name : ${r.right()} % de bonnes réponses", r.right() >= 90)
        assertTrue("$name : score médian ${r.median()}", r.median() >= 130)
        return r
    }

    @Test fun enqueteur() {
        val r = investigate(ZoneSpec.round(40.0))
        val duration = r.map { it.seconds }.quantile(0.5)
        assertTrue("durée médiane $duration s", duration in 240.0..540.0)
        val early = r.count { (it.firstManifest ?: 999.0) < 150 } * 100.0 / r.size
        println("   première manifestation avant 2 min 30 : %.1f %%".format(early))
        assertTrue("première manifestation à temps : $early %", early >= 95)
        val rates = r.groupBy { it.creature }.values.map { it.right() }
        assertTrue("écart entre créatures : $rates", rates.max() - rates.min() <= 10)
    }

    @Test fun enqueteurDansUneZoneDe15m() { investigate(ZoneSpec.round(15.0)) }
    @Test fun enqueteurDansUneZoneDe300m() { investigate(ZoneSpec.round(300.0)) }
    @Test fun enqueteurDansUneZoneMinuscule() { investigate(ZoneSpec.round(10.0)) }
    @Test fun enqueteurDansUneZoneEnL() { investigate(ZoneSpec.L) }

    private fun lazy(name: String, limit: Double, bot: (World) -> Bot) {
        val r = run(ZoneSpec.round(40.0), bot = bot)
        report(name, r)
        safe(name, r)
        assertTrue("$name : moyenne ${r.mean()}", r.mean() < limit)
    }

    @Test fun devineur() = lazy("devineur", 45.0, ::Guesser)
    @Test fun campeur() = lazy("campeur", 45.0, ::Camper)
    @Test fun emfSeul() = lazy("EMF seul", 45.0, ::EmfOnly)
    @Test fun cameraman() = lazy("caméraman", 65.0, ::Cameraman)

    @Test fun maladroit() {
        val r = run(ZoneSpec.round(40.0), bot = ::Clumsy)
        report("maladroit", r)
        safe("maladroit", r)
        assertTrue("maladroit : ${r.right()} %", r.right() in 55.0..90.0)
    }

    /** Critère 7 : le bon geste suffit, en moins de 3 manifestations. */
    @Test fun chaqueIndiceSObtient() {
        val bad = mutableListOf<String>()
        for (c in Creature.entries) for (ev in c.evidences) {
            val r = run(ZoneSpec.round(40.0), listOf(c)) { Specialist(it, ev) }
            safe("$c $ev", r)
            val ok = r.count { ev in it.verdict.shown && it.manifests < 3 } * 100.0 / r.size
            val one = r.count { ev in it.verdict.shown && it.manifests < 2 } * 100.0 / r.size
            println("indice %-7s %-6s : %5.1f %% en moins de 3 manifestations (%5.1f %% dès la première)".format(c.key, ev.key, ok, one))
            if (ok < 95) bad += "$c $ev $ok %"
        }
        assertTrue("indices trop rares : $bad", bad.isEmpty())
    }
}
