package com.leo.arperso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** Règles de la mission, avec un joueur piloté à la main. */
class MissionTest {

    private class Game(
        // minMove = 0 : ici le joueur piétine sur place ; la règle de distance a son propre test.
        val creature: Creature = Creature.RED, tuning: Tuning = Tuning(minMove = 0.0), radius: Double = 40.0,
        var player: Vec = Vec(0.0, 0.0), start: Vec? = null, immediate: Boolean = false, first: Boolean = false,
        seed: Int = 1, val inZone: (Vec) -> Boolean = { it.length <= radius },
    ) {
        val m = Mission(creature, Behavior.forCreature(creature.key), tuning, inZone, radius, player, first, start, immediate, Random(seed))
        val s get() = m.state
        var tool = Tool.NONE
        var heading = 0.0
        var steps = 100 // le podomètre ne part pas de zéro
        var speed = 0.0
        var moving = false
        var ask = false
        var notebook = false
        var film = false
        /** Regarde toujours vers la créature, décalé de cet angle. */
        var lookAt: Double? = null
        val log = mutableListOf<Pair<Double, MissionEvent>>()

        init { if (!immediate) tick(0.0) } // les pas se comptent à partir du premier appel

        fun tick(dt: Double = 0.1): List<MissionEvent> {
            lookAt?.let { heading = (s.creature - s.anchor).bearing + it }
            val e = m.tick(MissionInput(dt, player, heading.toFloat(), moving, steps, speed, tool, film, ask, notebook))
            ask = false
            e.forEach { log += s.elapsed to it }
            return e
        }
        fun run(seconds: Double, each: () -> Unit = {}) = repeat((seconds * 10).toInt()) { tick(); each() }
        fun until(limit: Double, what: () -> Boolean): Boolean {
            repeat((limit * 10).toInt()) { if (what()) return true; tick() }
            return what()
        }
        fun count(e: MissionEvent) = log.count { it.second == e }
        fun hints() = log.map { it.second }.filterIsInstance<MissionEvent.Hint>()
    }

    /** Rencontre immédiate où le contact est permis tout de suite. */
    private fun contactGame(c: Creature, look: Double) =
        Game(c, Tuning(contactFirst = 0.0, contactAfter = 1.0), immediate = true).apply { lookAt = look }

    // ------------------------------------------------------------------ départ

    @Test fun departEntre20Et40m() = repeat(200) { seed ->
        val r = Random(seed)
        val p = unit(r.nextDouble() * 360) * (r.nextDouble() * 60)
        val g = Game(radius = 60.0, player = p, seed = seed)
        assertTrue("${g.s.distance}", g.s.distance in 20.0..40.0)
        assertTrue(g.inZone(g.s.creature))
    }

    @Test fun pointDuServeurGardeOuRemplace() {
        assertEquals(Vec(0.0, 25.0), Game(start = Vec(0.0, 25.0)).s.creature)
        for (bad in listOf(Vec(0.0, 5.0), Vec(0.0, 55.0), Vec(0.0, 290.0))) {
            val g = Game(radius = 50.0, start = bad)
            assertTrue("$bad → ${g.s.distance}", g.s.distance in 20.0..40.0)
        }
    }

    @Test fun petiteZoneDepartAuPlusLoin() = repeat(50) {
        assertTrue(Game(radius = 10.0, player = Vec(0.0, 8.0), seed = it).s.distance > 15)
    }

    @Test fun apparitionImmediate() {
        for (c in Creature.entries) for (p in listOf(Vec(0.0, 0.0), Vec(0.0, 39.0), Vec(900.0, 0.0))) {
            val g = Game(c, player = p, immediate = true)
            g.heading = 90.0; g.moving = true
            val e = g.tick()
            assertTrue(MissionEvent.PhaseChanged(Phase.MANIFEST, 1) in e && MissionEvent.EncounterStart in e)
            assertTrue(g.s.encounter)
            assertEquals(5.0, g.s.distance, 0.3)
            assertTrue("devant : ${g.s.relDeg}", abs(g.s.relDeg) < 10)
            g.moving = false
            g.lookAt = 0.0
            g.tool = Tool.CAMCORDER; g.film = true
            g.run(5.0)
            assertEquals(1, g.count(if (Ev.CAMERA in c.evidences) MissionEvent.Sign(Ev.CAMERA) else MissionEvent.Decoy(Ev.CAMERA)))
        }
    }

    // ------------------------------------------------------------------ rythme

    @Test fun calmePuisApproche() {
        for ((first, calm) in listOf(false to 25.0, true to 40.0)) {
            val g = Game(first = first)
            assertTrue(g.until(60.0) { g.s.phase == Phase.APPROACH })
            assertEquals(calm, g.s.elapsed, 0.2)
        }
    }

    @Test fun campeurJamaisVisite() {
        for (c in Creature.entries) for (r in listOf(10.0, 40.0)) {
            val g = Game(c, radius = r)
            g.run(200.0) { assertTrue(g.s.phase == Phase.CALM || g.s.phase == Phase.APPROACH) }
            if (r > 20) assertTrue("rôde à ${g.s.distance} m", g.s.distance in 12.0..21.0)
            assertTrue(g.hints().any { it.id == HintId.WALK_A_BIT })
            g.steps += 12
            assertTrue("$c $r : elle vient après 12 pas", g.until(60.0) { g.s.encounter })
        }
    }

    /** Piétiner ou tourner dans un rond de 2 m ne suffit pas ; marcher 7 m, oui. */
    @Test fun tournerEnRondNeLaFaitPasVenir() {
        for (c in Creature.entries) {
            val g = Game(c, Tuning())
            g.run(150.0) { g.steps += 1; g.player = unit(g.s.elapsed * 40) * 2.0 }
            assertEquals("$c", 0, g.count(MissionEvent.EncounterStart))
            g.player = Vec(0.0, 7.5)
            assertTrue("$c vient après un vrai déplacement", g.until(90.0) { g.s.encounter })
        }
    }

    /** L'EMF ne doit pas chuter au moment où la rencontre commence : on croirait qu'elle est partie. */
    @Test fun lEmfNeChutePasALaRencontre() {
        for (c in Creature.entries) {
            val g = Game(c); g.tool = Tool.EMF; g.lookAt = 0.0; g.steps += 12
            var before = 0
            assertTrue(g.until(150.0) { if (!g.s.encounter) before = g.s.emfLevel; g.s.encounter })
            g.tick()
            assertTrue("$c : $before puis ${g.s.emfLevel}", before >= 3 && g.s.emfLevel >= before)
        }
    }

    /** Un joueur qui piétine 12 pas à chaque retrait enchaîne les cycles, même dans 10 m de rayon. */
    @Test fun lesCyclesSEnchainentPartout() {
        for (c in Creature.entries) for (r in listOf(10.0, 15.0, 40.0, 300.0)) {
            val g = Game(c, radius = r, player = Vec(0.0, -r * 0.7))
            var last = Phase.CALM
            g.steps += 12
            while (g.s.elapsed < 590) {
                g.tick()
                if (g.s.phase == Phase.RETREAT && last != Phase.RETREAT) g.steps += 12
                last = g.s.phase
            }
            val manifests = g.log.count { (it.second as? MissionEvent.PhaseChanged)?.phase == Phase.MANIFEST }
            assertTrue("$c $r m : $manifests manifestations", manifests in 3..6)
            assertTrue("$c $r m : rencontres", g.count(MissionEvent.EncounterStart) >= manifests - 1)
        }
    }

    @Test fun bruitDePositionSansClignotement() {
        for (c in Creature.entries) {
            val g = Game(c, seed = 4)
            val r = Random(5)
            g.steps += 12
            g.run(120.0) { g.player = Vec(r.nextDouble() * 6 - 3, r.nextDouble() * 6 - 3) }
            assertTrue("$c : ${g.count(MissionEvent.EncounterStart)}", g.count(MissionEvent.EncounterStart) == 1)
            assertTrue(g.count(MissionEvent.EncounterEnd) <= 1)
        }
    }

    @Test fun quatrePasTerminentLaRencontre() {
        val g = Game(immediate = true)
        g.run(1.0); g.steps += 3; g.tick()
        assertTrue(g.s.encounter)
        g.steps += 1; g.moving = true; g.tick()
        assertFalse(g.s.encounter)
        g.run(1.0); assertFalse(g.s.encounter)
        g.moving = false; g.tick()
        assertTrue("elle reprend à l'arrêt", g.s.encounter)
    }

    // ------------------------------------------------------------------ contact

    @Test fun contactAnnonceEtSansPerte() {
        for ((c, look) in listOf(Creature.PALE to 180.0, Creature.RED to 90.0, Creature.BLACK to 90.0)) {
            val g = contactGame(c, look)
            g.tool = Tool.EMF
            assertTrue("$c", g.until(30.0) { g.count(MissionEvent.TelegraphStart) > 0 })
            val from = g.s.elapsed
            val side = g.s.creature - g.s.anchor
            val shown = g.s.shown
            assertTrue("$c", g.until(9.0) { g.count(MissionEvent.PassThrough) > 0 })
            assertTrue("$c signal de ${g.s.elapsed - from} s", g.s.elapsed - from >= 3.0 - 1e-6)
            assertEquals(Phase.RETREAT, g.s.phase)
            assertEquals(1, g.s.contacts)
            assertEquals(shown, g.s.shown)
            assertTrue(g.hints().any { it.id == HintId.PASSED_THROUGH })
            g.lookAt = null
            g.run(4.5)
            assertTrue("brouillé 5 s", g.s.jammed)
            val out = g.s.creature - g.s.anchor
            assertTrue("$c ressort derrière : ${g.s.distance}", out.x * side.x + out.y * side.y < 0 && g.s.distance > 3)
            g.run(0.8)
            assertFalse(g.s.jammed)
        }
    }

    private fun telegraphed(c: Creature, look: Double = 90.0) = contactGame(c, look).also { g ->
        assertTrue(g.until(30.0) { g.s.telegraph })
        g.log.clear()
    }
    private fun cancelled(g: Game, seconds: Double = 3.0): Boolean {
        g.run(seconds)
        return g.count(MissionEvent.TelegraphCancel) > 0 && g.count(MissionEvent.PassThrough) == 0
    }

    @Test fun filmerAnnule() {
        for (c in listOf(Creature.RED, Creature.BLACK)) {
            val g = telegraphed(c)
            g.tool = Tool.CAMCORDER; g.film = true; g.lookAt = 0.0
            assertTrue("$c", cancelled(g, 1.5))
            assertEquals("la manifestation continue", Phase.MANIFEST, g.s.phase)
            g.film = false
            g.run(13.0)
            assertEquals("repoussé de 15 s", 0, g.count(MissionEvent.TelegraphStart))
        }
    }

    @Test fun filmerSansEmpriseNAnnulePas() {
        val g = Game(Creature.BLACK, Tuning(contactFirst = 0.0, contactAfter = 7.0), immediate = true)
        g.tool = Tool.CAMCORDER; g.film = true; g.lookAt = 0.0
        g.run(6.5)
        assertEquals(1, g.count(MissionEvent.HoldBroken))
        assertTrue("le contact arrive quand même", g.until(15.0) { g.s.telegraph })
        // Toujours filmée, emprise à zéro : rien ne la retient.
        assertFalse(cancelled(g, 2.9))
    }

    @Test fun quatrePasAnnulent() {
        val g = telegraphed(Creature.RED); g.steps += 4
        assertTrue(cancelled(g, 1.0))
    }

    @Test fun laLampeAnnuleSaufPourLaNoire() {
        for (c in listOf(Creature.RED, Creature.BLACK)) {
            val g = telegraphed(c); g.tool = Tool.LAMP; g.lookAt = 0.0
            assertEquals("$c", c == Creature.RED, cancelled(g, 2.9))
        }
    }

    @Test fun laPaleNAttaqueQueDansLeDos() {
        val facing = contactGame(Creature.PALE, 0.0)
        facing.run(45.0)
        assertEquals(0, facing.count(MissionEvent.TelegraphStart))
        val g = telegraphed(Creature.PALE, 180.0); g.lookAt = 0.0
        assertTrue("se retourner la fait renoncer", cancelled(g, 2.0))
    }

    @Test fun plafondsDeContact() {
        for (c in Creature.entries) repeat(30) { seed ->
            val g = Game(c, seed = seed)
            g.lookAt = 180.0; g.steps += 12
            var last = Phase.CALM
            while (g.s.elapsed < 599) {
                g.tick()
                if (g.s.phase == Phase.RETREAT && last != Phase.RETREAT) g.steps += 12
                last = g.s.phase
            }
            val at = g.log.filter { it.second == MissionEvent.PassThrough }.map { it.first }
            assertTrue("$c : $at", at.size in 2..4 && at.first() >= 90)
            at.zipWithNext().forEach { (a, b) -> assertTrue(b - a >= 75) }
        }
    }

    // ------------------------------------------------------------------ outils

    @Test fun changerDOutilPrend08s() {
        val g = Game()
        g.run(1.0); assertFalse(g.s.jammed)
        g.tool = Tool.EMF; g.tick(); assertTrue(g.s.jammed); assertEquals(0, g.s.emfLevel)
        g.run(0.6); assertTrue(g.s.jammed)
        g.run(0.3); assertFalse(g.s.jammed)
    }

    @Test fun laBatterieTient45s() {
        val g = Game(); g.tool = Tool.LAMP
        g.run(44.0); assertTrue(g.s.battery > 0)
        g.run(2.0); assertEquals(0.0, g.s.battery, 1e-9)
    }

    @Test fun empriseDe6sPuisRecharge() {
        val g = Game(Creature.BLACK, immediate = true)
        g.tool = Tool.CAMCORDER; g.film = true; g.lookAt = 0.0
        g.tick()
        val at = g.s.creature
        g.run(5.8); assertEquals(at, g.s.creature)
        g.run(1.5); assertEquals(1, g.count(MissionEvent.HoldBroken))
        assertTrue("elle repart, même filmée", g.s.creature != at)
        g.film = false; g.run(3.2)
        assertEquals(0.5, g.s.hold, 0.06)
        g.film = true; g.tick()
        val held = g.s.creature
        g.run(1.0); assertEquals("de nouveau retenue", held, g.s.creature)
        assertEquals(8.5, g.s.filmSeconds, 0.9)
    }

    @Test fun laLampeLaRepousseSaufLaNoire() {
        for (c in Creature.entries) {
            val g = Game(c, immediate = true); g.tool = Tool.LAMP; g.lookAt = 0.0
            g.run(3.0)
            val real = c != Creature.BLACK
            assertEquals(if (real) 1 else 0, g.count(MissionEvent.Sign(Ev.LIGHT)))
            assertEquals(if (real) Phase.RETREAT else Phase.MANIFEST, g.s.phase)
            if (real) { val d = g.s.distance; g.run(6.0); assertTrue("recule d'au moins 6 m", g.s.distance >= d + 6) }
        }
    }

    @Test fun laRadioAttireEnApproche() {
        fun distance(ask: Boolean): Double {
            val g = Game(Creature.BLACK, radius = 60.0, start = Vec(0.0, 38.0)); g.tool = Tool.RADIO; g.steps += 12
            g.run(26.0); val d = g.s.distance; g.ask = ask; g.run(4.2)
            return d - g.s.distance
        }
        assertEquals(5.0, distance(true), 0.4)
        assertTrue(distance(false) < 2.5)
    }

    @Test fun carnetOuvertAucunSigneMaisLeTempsPasse() {
        val g = Game(Creature.PALE, immediate = true); g.notebook = true
        g.run(12.0)
        assertTrue(g.log.none { it.second is MissionEvent.Sign || it.second is MissionEvent.Decoy })
        assertEquals(12.0, g.s.elapsed, 0.01)
    }

    @Test fun aucunSigneEnMarchant() {
        val g = Game(Creature.PALE, immediate = true); g.moving = true
        g.run(12.0)
        assertTrue(g.log.none { it.second is MissionEvent.Sign || it.second is MissionEvent.Decoy })
    }

    @Test fun courirNApporteRien() {
        val g = Game(Creature.BLACK, Tuning(calm = 1.0), start = Vec(0.0, 35.0)); g.steps += 20; g.tool = Tool.EMF
        g.run(5.0)
        g.speed = 2.5; g.tick()
        assertTrue(g.s.tooFast && g.s.jammed && g.hints().any { it.id == HintId.SLOW_DOWN })
        g.speed = 2.1; g.tick(); assertTrue("hystérésis", g.s.tooFast)
        g.speed = 1.0; g.tick(); assertFalse(g.s.tooFast)
        val at = g.s.creature
        g.run(9.5); assertEquals("elle n'avance plus", at, g.s.creature)
        g.run(3.0); assertTrue(g.s.creature != at)
    }

    // ------------------------------------------------------------------ fins et incidents

    @Test fun bandePleine() {
        val g = Game()
        g.run(650.0)
        assertEquals(480.0, g.log.first { (it.second as? MissionEvent.Hint)?.id == HintId.TAPE_2MIN }.first, 0.2)
        val ends = g.log.filter { it.second is MissionEvent.End }
        assertEquals(listOf<MissionEvent>(MissionEvent.End(EndReason.TAPE_FULL)), ends.map { it.second })
        assertEquals(600.0, ends[0].first, 0.2)
        assertEquals(600.0, g.s.elapsed, 0.2)
    }

    @Test fun sortieDeZone() {
        val g = Game(); g.run(5.0)
        g.player = Vec(0.0, 49.0); g.run(40.0)
        assertTrue("à 9 m du bord, on est encore là", g.hints().none { it.id == HintId.LEAVING_ZONE })
        g.player = Vec(0.0, 52.0); g.run(20.0)
        assertEquals(1, g.hints().count { it.id == HintId.LEAVING_ZONE })
        g.player = Vec(0.0, 30.0); g.run(5.0)
        g.player = Vec(0.0, 52.0); g.run(29.0)
        assertTrue(g.log.none { it.second is MissionEvent.End })
        g.run(1.5)
        assertEquals(1, g.count(MissionEvent.End(EndReason.LEFT_ZONE)))
    }

    @Test fun sautsDeGpsSansConsequence() {
        val g = Game(); g.run(5.0)
        repeat(20) { g.player = Vec(0.0, 80.0); g.run(2.0); g.player = Vec(0.0, 0.0); g.run(5.0) }
        assertTrue(g.log.none { it.second is MissionEvent.End } && g.hints().none { it.id == HintId.LEAVING_ZONE })
        // À l'inverse, un seul point « dedans » ne relance pas le compte de celui qui est vraiment parti.
        g.player = Vec(0.0, 60.0); g.run(20.0); g.player = Vec(0.0, 45.0); g.run(0.5); g.player = Vec(0.0, 60.0); g.run(11.0)
        assertEquals(1, g.count(MissionEvent.End(EndReason.LEFT_ZONE)))
    }

    @Test fun missionCommenceeDehors() {
        val g = Game(player = Vec(0.0, 60.0))
        g.run(60.0) { assertTrue(g.inZone(g.s.creature)) }
        assertTrue(g.log.none { it.second is MissionEvent.End })
        assertTrue(g.hints().any { it.id == HintId.LEAVING_ZONE })
        g.player = Vec(0.0, 42.0); g.steps += 20 // juste au bord, dehors
        assertTrue("elle vient jusqu'au bord", g.until(130.0) { g.s.encounter })
    }

    @Test fun pauseDUneMinute() {
        val g = Game(immediate = true)
        g.run(1.0)
        val e = g.tick(60.0) + g.tick(Double.NaN) + g.tick(-5.0)
        assertTrue("$e", e.none { it is MissionEvent.PhaseChanged || it is MissionEvent.End })
        assertTrue(g.s.elapsed < 2)
        assertEquals(Phase.MANIFEST, g.s.phase)
    }

    /** Zone en U : elle part de l'autre branche, et finit quand même par arriver. */
    @Test fun zoneBiscornue() {
        val u: (Vec) -> Boolean = { it.x in -20.0..20.0 && it.y in -40.0..40.0 && (abs(it.x) > 14 || it.y < -34) }
        for (c in Creature.entries) repeat(10) { seed ->
            val g = Game(c, radius = 45.0, player = Vec(-17.0, 30.0), start = Vec(17.0, 30.0), seed = seed, inZone = u)
            g.steps += 12
            assertTrue("$c $seed", g.until(240.0) { assertTrue(u(g.s.creature)); g.s.encounter })
        }
    }

    // ------------------------------------------------------------------ indications

    @Test fun premiereMission() {
        val g = Game(Creature.BLACK, first = true); g.lookAt = 90.0; g.steps += 12
        g.run(250.0)
        val first = setOf(HintId.ENTER, HintId.USE_EMF, HintId.STOP_NEAR, HintId.FIRST_MANIFEST, HintId.FIRST_TELEGRAPH, HintId.FIRST_RETREAT)
        val got = g.hints().map { it.id }.filter { it in first }
        assertEquals("jamais répétées : $got", got.distinct(), got)
        assertEquals(listOf(HintId.ENTER, HintId.USE_EMF), got.take(2))
        assertTrue("$got", got.containsAll(listOf(HintId.FIRST_MANIFEST, HintId.FIRST_TELEGRAPH, HintId.FIRST_RETREAT)))
        val later = Game(Creature.BLACK); later.steps += 12; later.run(250.0)
        assertTrue(later.hints().none { it.id in first })
    }

    @Test fun suggereLePremierOutilJamaisSorti() {
        // Manifestation passée à tenir l'EMF sans viser : aucun signe.
        val g = Game(Creature.RED, Tuning(contactMax = 0), immediate = true); g.tool = Tool.EMF; g.lookAt = 180.0
        g.run(60.0)
        assertEquals(listOf(MissionEvent.Hint(HintId.TRY_TOOL, Tool.CAMCORDER)), g.hints())
    }
}
