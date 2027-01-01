package com.leo.arperso

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Des joueurs artificiels pour vérifier l'équilibre (section 7 de docs/game-design.md).
 *
 * Un robot ne voit que [Percept] : ce qu'un joueur entend ou lit sur l'écran. Ni la position de la créature,
 * ni sa distance, ni la phase, ni les vrais indices n'y figurent.
 */
class Percept(
    val events: List<MissionEvent>,
    val encounter: Boolean,
    /** EMF en main : force des bips. */
    val emf: Double,
    val jammed: Boolean,
    val telegraph: Boolean,
    val questionReady: Boolean,
    /** Angle de la créature à l'image, seulement quand elle est dans le cadre du caméscope. */
    val onScreen: Double?,
    /** Sa propre position sur la carte (GPS, donc bruitée). */
    val gps: Vec,
    val elapsed: Double,
)

class ZoneSpec(val name: String, val radius: Double, val inside: (Vec) -> Boolean, val entry: (Random) -> Vec) {
    companion object {
        /** Zone ronde ; le joueur entre quelque part dans les 80 % centraux. */
        fun round(r: Double) = ZoneSpec("ronde $r m", r, { it.length <= r }) { rnd ->
            unit(rnd.nextDouble() * 360) * (r * 0.8 * sqrt(rnd.nextDouble()))
        }
        /** Zone en L (deux bras de 50 m sur 16 m). */
        val L = ZoneSpec("en L", 45.0, { v -> v.x in -25.0..25.0 && v.y in -25.0..25.0 && (v.x < -9 || v.y < -9) }) { Vec(-17.0, 20.0) }
    }
}

/** Le corps du joueur et son téléphone : pas, visée qui tremble, GPS qui dérive. */
class World(val creature: Creature, val zone: ZoneSpec, seed: Int, val tuning: Tuning = Tuning()) {
    val rnd = Random(seed * 31 + creature.ordinal)
    var truePos = zone.entry(rnd)
    private var drift = gaussVec() * 3.0
    private var wobble = 0.0
    var steps = 0
    private var stepClock = 0.0
    private var sinceStep = 99.0
    private val recent = ArrayDeque<Double>()
    var time = 0.0
    var heading = rnd.nextDouble() * 360
    var walking = false
    var tool = Tool.NONE
    var ask = false
    var notebook = false
    var pace = 1.2

    /** Box-Muller, sur la graine de la mission : tout reste reproductible. */
    private fun gauss() = sqrt(-2 * ln(1 - rnd.nextDouble())) * cos(2 * Math.PI * rnd.nextDouble())
    private fun gaussVec() = Vec(gauss(), gauss())

    val gps get() = truePos + drift

    val mission = Mission(
        creature, Behavior.forCreature(creature.key), tuning, zone.inside, zone.radius, gps,
        firstMission = false, rnd = Random(seed * 7919 + creature.ordinal),
    )

    fun tick(): MissionInput {
        time += DT
        // Dérive lente du GPS, écart type 3 m, corrélée sur une vingtaine de secondes.
        val k = DT / 20
        drift = drift * (1 - k) + gaussVec() * (3.0 * sqrt(2 * k))
        wobble = wobble * 0.9 + gauss() * 1.7 // main qui tremble : environ 4°
        sinceStep += DT
        if (walking) {
            stepClock += DT
            if (stepClock >= STEP / pace) {
                stepClock = 0.0; sinceStep = 0.0; steps++; recent.addLast(time)
                truePos += unit(heading) * STEP
            }
        }
        while (recent.isNotEmpty() && time - recent.first() > 3) recent.removeFirst()
        val h = heading + wobble
        val s = mission.state
        val rel = angleDiff(h, (s.creature - s.anchor).bearing)
        val framed = tool == Tool.CAMCORDER && s.encounter && abs(rel) < 20
        return MissionInput(
            DT, gps, h.toFloat(), sinceStep < 1.5, steps, recent.size * STEP / 3, tool, framed, ask, notebook,
        ).also { ask = false }
    }

    companion object { const val DT = 0.1; const val STEP = 0.75 }
}

class Outcome(
    val creature: Creature, val verdict: Verdict, val seconds: Double, val end: EndReason?,
    val firstManifest: Double?, val manifests: Int, val contacts: Int, val faults: List<String>,
)

/** Fait jouer un robot et surveille les règles de sécurité à chaque pas. */
fun play(w: World, bot: Bot): Outcome {
    val m = w.mission
    val faults = mutableListOf<String>()
    fun check(ok: Boolean, what: () -> String) { if (!ok && faults.size < 5) faults += "${w.creature} t=%.1f : ${what()}".format(m.state.elapsed) }
    var end: EndReason? = null
    var firstManifest: Double? = null
    var manifests = 0
    var telegraphAt: Double? = null
    var lastPass = -1e9
    var passes = 0
    var passThisManifest = 0
    var pos = m.state.creature
    while (end == null && !bot.done) {
        val input = w.tick()
        val events = m.tick(input)
        val s = m.state
        for (e in events) when (e) {
            is MissionEvent.PhaseChanged -> if (e.phase == Phase.MANIFEST) {
                manifests++; passThisManifest = 0
                if (firstManifest == null) firstManifest = s.elapsed
            }
            MissionEvent.TelegraphStart -> telegraphAt = s.elapsed
            MissionEvent.TelegraphCancel -> telegraphAt = null
            MissionEvent.PassThrough -> {
                check(telegraphAt != null && s.elapsed - telegraphAt!! >= w.tuning.telegraph - 1e-6) { "contact sans signal complet" }
                check(s.elapsed >= w.tuning.contactFirst) { "contact trop tôt" }
                check(s.elapsed - lastPass >= w.tuning.contactGap - 1e-6) { "contacts trop rapprochés" }
                passes++; passThisManifest++
                check(passThisManifest == 1 && passes <= w.tuning.contactMax) { "trop de contacts" }
                telegraphAt = null; lastPass = s.elapsed
            }
            is MissionEvent.Sign -> {
                check(e.ev in w.creature.evidences) { "faux signe ${e.ev}" }
                check(s.encounter && !input.moving) { "signe hors rencontre ou en marchant" }
            }
            is MissionEvent.Decoy -> check(e.ev !in w.creature.evidences) { "faux ami à tort ${e.ev}" }
            is MissionEvent.End -> end = e.reason
            else -> Unit
        }
        check(w.zone.inside(s.creature)) { "créature hors zone" }
        val v = (s.creature - pos).length / World.DT
        check(v <= 1.2 + 1e-6 || s.activity == "traverse") { "vitesse %.2f (${s.activity})".format(v) }
        pos = s.creature
        // Le cadre du caméscope, recalculé après le mouvement : c'est ce que le joueur voit.
        val rel = s.relDeg
        val seen = if (w.tool == Tool.CAMCORDER && s.encounter && !s.jammed && abs(rel) < 20) rel else null
        bot.sense(Percept(events, s.encounter, s.emf, s.jammed, s.telegraph, s.questionReady >= 1, seen, input.player, s.elapsed))
    }
    val st = m.state
    val v = Scoring.score(w.creature, bot.guess(), bot.believed, st.shown, st.filmSeconds, st.contacts, true)
    return Outcome(w.creature, v, st.elapsed, end, firstManifest, manifests, passes, faults)
}

/** Base des robots : le script avance d'un pas de temps à chaque [step]. */
abstract class Bot(protected val w: World) {
    protected val rnd = Random(w.rnd.nextInt())
    /** Les indices que le robot croit avoir vus, et ceux qu'il croit avoir écartés. */
    val believed = mutableSetOf<Ev>()
    val rejected = mutableSetOf<Ev>()
    var done = false
        private set
    /** Probabilité de prendre un faux ami pour un vrai signe. */
    protected open val gullible = 0.0

    protected lateinit var see: Percept
    private var script: Iterator<Unit>? = null
    /** Dernière direction où il pense qu'elle est. */
    protected var guessBearing = 0.0
    protected var defends = true
    private var defending = false
    protected var films = 0.0

    abstract suspend fun SequenceScope<Unit>.live()

    fun sense(p: Percept) {
        see = p
        if (p.onScreen != null) films += World.DT
        for (e in p.events) when (e) {
            is MissionEvent.Sign -> { believed += e.ev; rejected -= e.ev }
            is MissionEvent.Decoy -> if (e.ev !in believed && e.ev !in rejected) {
                if (rnd.nextDouble() < gullible) believed += e.ev else rejected += e.ev
            }
            else -> Unit
        }
        val s = script ?: iterator { live(); done = true }.also { script = it }
        if (s.hasNext()) s.next()
    }

    /** Raisonnement du joueur avec la table du carnet sous les yeux. */
    fun guess(): Creature {
        val fit = Creature.entries.associateWith { c -> believed.count { it in c.evidences } * 2 + rejected.count { it !in c.evidences } }
        val best = fit.values.max()
        return fit.filterValues { it == best }.keys.random(rnd)
    }

    protected fun known(ev: Ev) = ev in believed || ev in rejected

    protected suspend fun SequenceScope<Unit>.step() {
        yield(Unit)
        if (see.telegraph && defends && !defending) {
            defending = true
            defend()
            defending = false
        }
    }

    protected suspend fun SequenceScope<Unit>.pause(seconds: Double) {
        var t = 0.0
        while (t < seconds) { step(); t += World.DT }
    }

    /** Tourne le téléphone, à [speed] degrés par seconde au plus. */
    protected fun turn(to: Double, speed: Double = 120.0) {
        val d = angleDiff(w.heading, to)
        w.heading += d.coerceIn(-speed * World.DT, speed * World.DT)
    }

    /** Signal de contact : il réagit, prend le caméscope et cherche à la cadrer. */
    private suspend fun SequenceScope<Unit>.defend() {
        w.walking = false
        pause(0.5 + rnd.nextDouble() * 0.7)
        val had = w.tool
        w.tool = Tool.CAMCORDER
        var sweep = 0.0
        var t = 0.0
        while (see.telegraph && t < 6) { lookFor(sweep); sweep += World.DT; t += World.DT; yield(Unit) }
        pause(0.5)
        w.tool = had
    }

    /** Suit la créature à l'image, sinon balaie de plus en plus large autour de la dernière direction connue. */
    protected fun lookFor(t: Double) {
        val rel = see.onScreen
        if (rel != null) { guessBearing = w.heading + rel; turn(guessBearing) }
        else turn(guessBearing + sweepAngle(t), 110.0)
    }

    private fun sweepAngle(t: Double): Double {
        // 0 → +90 → -90 → +180 …
        val s = t * 90
        return when { s < 60 -> s; s < 180 -> 120 - s; s < 420 -> s - 240; else -> (s - 240) % 360 }
    }

    /** Tour complet avec l'EMF ; retourne la force au meilleur cap. */
    protected suspend fun SequenceScope<Unit>.scan(inEncounter: Boolean = false): Double {
        w.walking = false
        w.tool = Tool.EMF
        while (see.jammed) step()
        var turned = 0.0
        var best = -1.0
        while (turned < 360 && see.encounter == inEncounter) {
            w.heading += 9.0; turned += 9.0
            step()
            if (see.emf > best) { best = see.emf; guessBearing = w.heading }
        }
        return best
    }

    private fun free(dir: Double, m: Double) = w.zone.inside(see.gps + unit(dir) * m)

    /** Marche vers [dir] pendant [seconds], sans sortir du lieu ; s'arrête dès que la rencontre commence. */
    private suspend fun SequenceScope<Unit>.walk(dir: Double, seconds: Double, stopAt: Double) {
        var t = 0.0
        while (t < seconds && !see.encounter && free(dir, 2.0)) {
            turn(dir)
            w.walking = abs(angleDiff(w.heading, dir)) < 20
            step(); t += World.DT
            if (see.emf >= stopAt) break
        }
        w.walking = false
    }

    /** Piste la créature à l'EMF jusqu'à ce qu'une rencontre commence. */
    protected suspend fun SequenceScope<Unit>.track() {
        while (!see.encounter) {
            val best = scan()
            if (see.encounter) break
            val dir = guessBearing
            if (best >= 0.76) { // bips très rapides : elle est tout près, on l'attend
                turn(dir)
                var t = 0.0
                while (t < 10 && !see.encounter) { turn(dir); step(); t += World.DT }
                if (see.encounter) break
                // Rien : il fait quelques pas ailleurs, comme le conseille l'appli.
                stroll()
            } else if (free(dir, 2.0)) walk(dir, 9.0, 0.78)
            else stroll()
        }
        w.walking = false
    }

    /** Une douzaine de pas dans une direction libre. */
    private suspend fun SequenceScope<Unit>.stroll() {
        val options = (0 until 360 step 30).map { it.toDouble() }.filter { free(it, 7.0) }
            .ifEmpty { listOf(((Vec(0.0, 0.0) - see.gps).bearing)) }
        walk(options.random(rnd), 7.5, 2.0)
    }

    protected fun toolFor(ev: Ev) = when (ev) {
        Ev.CAMERA -> Tool.CAMCORDER; Ev.EMF5 -> Tool.EMF; Ev.LIGHT -> Tool.LAMP
        Ev.VOICE -> Tool.RADIO; Ev.COLD -> Tool.THERMO; Ev.STEPS -> Tool.NONE
    }

    /** Fait le geste d'un indice, jusqu'au résultat, la fin de la rencontre ou [limit] secondes. */
    protected suspend fun SequenceScope<Unit>.attempt(ev: Ev, limit: Double, until: () -> Boolean = { known(ev) }) {
        val tool = toolFor(ev)
        var t = 0.0
        var dir = if (rnd.nextBoolean()) 1 else -1
        var peak = 0.0
        while (t < limit && see.encounter && !until()) {
            w.tool = tool
            when (ev) {
                Ev.CAMERA -> lookFor(t)
                Ev.EMF5 -> { // à l'oreille : on dépasse un peu le maximum, puis on revient
                    if (see.emf >= peak) { peak = see.emf; guessBearing = w.heading } else peak -= 0.0005
                    if (see.emf < peak - 0.04) { dir = -dir; peak = see.emf }
                    w.heading += dir * 3.0
                }
                Ev.LIGHT -> turn(guessBearing + 30 * sin(t * 0.8), 90.0)
                Ev.VOICE -> if (see.questionReady && !see.jammed) w.ask = true
                Ev.COLD, Ev.STEPS -> Unit
            }
            step(); t += World.DT
        }
    }

    /** Ouvre le carnet, le remplit, puis conclut. */
    protected suspend fun SequenceScope<Unit>.fillNotebook() {
        w.walking = false
        w.notebook = true
        defends = false
        pause(20 + rnd.nextDouble() * 15)
    }
}

/** Suit l'EMF, s'arrête, essaie les outils à tour de rôle, conclut à 3 indices. */
open class Investigator(w: World) : Bot(w) {
    override suspend fun SequenceScope<Unit>.live() {
        val queue = ArrayDeque(Ev.entries.shuffled(rnd))
        step()
        while (believed.size < 3) {
            track()
            pause(1 + rnd.nextDouble() * 2)
            while (see.encounter && believed.size < 3) {
                val ev = queue.removeFirst()
                queue.addLast(ev)
                if (known(ev)) { if (queue.all { known(it) }) break; continue }
                attempt(ev, 14.0)
                // Il laisse le signe (3 à 4 s) se jouer jusqu'au bout, puis choisit la suite.
                // La durée médiane en dépend : 250 s ainsi, 226 s avec une pause de 2 à 5 s.
                pause(4 + rnd.nextDouble() * 4)
            }
            if (believed.size < 3 && queue.all { known(it) }) break
            while (see.encounter && believed.size < 3) step()
        }
        fillNotebook()
    }
}

/** Comme l'enquêteur, mais prend un faux ami pour un vrai signe une fois sur cinq. */
class Clumsy(w: World) : Investigator(w) { override val gullible = 0.2 }

/** Conclut à 5 s, au hasard. */
class Guesser(w: World) : Bot(w) {
    override suspend fun SequenceScope<Unit>.live() = pause(5.0)
}

/** Ne bouge pas, change d'outil toutes les 20 s, conclut à la fin de la bande. */
class Camper(w: World) : Bot(w) {
    override suspend fun SequenceScope<Unit>.live() {
        defends = false
        val tools = Tool.entries.shuffled(rnd)
        var i = 0
        while (true) {
            w.tool = tools[i++ % tools.size]
            var t = 0.0
            while (t < 20) {
                if (w.tool == Tool.RADIO && see.questionReady) w.ask = true
                turn(w.heading + 30)
                step(); t += World.DT
            }
        }
    }
}

/** Suit l'EMF et n'utilise jamais rien d'autre. */
class EmfOnly(w: World) : Bot(w) {
    override suspend fun SequenceScope<Unit>.live() {
        defends = false
        while (!known(Ev.EMF5)) { track(); attempt(Ev.EMF5, 120.0) }
    }
}

/** Piste à l'EMF, puis filme pendant toutes les rencontres. */
class Cameraman(w: World) : Bot(w) {
    override suspend fun SequenceScope<Unit>.live() {
        while (!known(Ev.CAMERA) || films < 12) {
            track()
            attempt(Ev.CAMERA, 120.0) { known(Ev.CAMERA) && films >= 12 }
        }
    }
}

/** Ne cherche qu'un seul indice, avec le bon geste. */
class Specialist(w: World, private val ev: Ev) : Bot(w) {
    override suspend fun SequenceScope<Unit>.live() {
        while (!known(ev)) {
            track()
            // La lampe se vise sans rien voir, et sa batterie est comptée : il la retrouve d'abord à l'EMF.
            if (ev == Ev.LIGHT) { scan(inEncounter = true); attempt(ev, 6.0) } else attempt(ev, 120.0)
        }
    }
}
