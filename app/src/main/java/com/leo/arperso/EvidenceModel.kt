package com.leo.arperso

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.random.Random

/** Ce que le modèle d'indices doit savoir à chaque pas. */
data class EvidenceContext(
    val dt: Double,
    /** Outil réellement en main. */
    val tool: Tool,
    /** L'outil lit quelque chose : ni brouillé, ni en cours de changement, ni vide. */
    val ready: Boolean,
    /** Manifestation, en rencontre, joueur immobile, carnet fermé : les signes sont possibles. */
    val active: Boolean,
    val distance: Double,
    val relDeg: Double,
    val framed: Boolean,
)

/**
 * Les six signes et leurs faux amis (D5).
 * Chaque signe demande un geste tenu assez longtemps. Si la créature possède l'indice, le vrai signe se
 * produit ; sinon, un faux ami, reconnaissable quand on sait quoi chercher.
 * Seul hasard : la première question à la radio peut rester sans réponse.
 */
class EvidenceModel(private val creature: Creature, private val tuning: Tuning, private val rnd: Random) {

    private val held = DoubleArray(Ev.entries.size)
    private val rest = DoubleArray(Ev.entries.size)
    private val _shown = linkedSetOf<Ev>()
    /** Les vrais signes joués jusqu'ici. */
    val shown: Set<Ev> get() = _shown.toSet()

    /** Une lecture est en cours : la manifestation peut se prolonger un peu. */
    var reading = false
        private set

    // --- thermomètre
    private val ambient = 9.0 + rnd.nextDouble() * 5.0
    private var coldTarget = drawCold()
    var temperature = ambient
        private set

    // --- EMF : niveau imposé pendant un signe ou son faux ami
    private var forcedTime = 0.0
    private var forcedLevel = 0

    // --- bande du caméscope : retard du compteur sur le temps réel
    private var rewind = 0.0
    private var freeze = 0.0
    private var tapeLag = 0.0

    // --- radio
    private var answerIn = -1.0
    private var answerHeard = false
    private var validQuestions = 0

    /** Nouvelle manifestation : le froid est retiré au sort, et les gestes repartent de zéro. */
    fun newManifestation() { coldTarget = drawCold(); resetGestures() }

    /** La rencontre commence ou s'arrête : les gestes en cours sont perdus. */
    fun resetGestures() { held.fill(0.0) }

    /** Le joueur pose une question. [canAnswer] : manifestation en rencontre, joueur immobile. */
    fun ask(canAnswer: Boolean, distance: Double) {
        answerIn = 1.5 + rnd.nextDouble() * 2.5
        answerHeard = canAnswer && distance <= 12.0
        if (answerHeard) {
            validQuestions++
            // Même hasard pour toutes : un premier silence ne doit rien révéler.
            if (validQuestions == 1 && rnd.nextDouble() >= tuning.voiceFirst) answerHeard = false
        }
    }

    fun tick(c: EvidenceContext): List<MissionEvent> {
        val out = ArrayList<MissionEvent>(1)
        reading = false
        for (i in rest.indices) rest[i] = maxOf(0.0, rest[i] - c.dt)
        forcedTime = maxOf(0.0, forcedTime - c.dt)
        tickTape(c.dt)
        tickTemperature(c)

        val on = c.active && c.ready
        // Une fois la visée prise, on tolère un petit écart (boussole nerveuse, créature qui bouge).
        fun aimed(ev: Ev, deg: Double) = abs(c.relDeg) <= deg + if (held[ev.ordinal] > 0) 6.0 else 0.0

        gesture(Ev.CAMERA, c, on && c.tool == Tool.CAMCORDER && c.framed && c.distance <= 10.0, 3.0, decay = false, out = out)
        gesture(Ev.EMF5, c, on && c.tool == Tool.EMF && c.distance <= 7.0 && aimed(Ev.EMF5, 30.0), 2.0, out = out)
        gesture(Ev.LIGHT, c, on && c.tool == Tool.LAMP && c.distance <= 10.0 && aimed(Ev.LIGHT, 25.0), 1.5, out = out)
        gesture(Ev.STEPS, c, on && c.tool == Tool.NONE && c.distance <= 14.0, 4.0, out = out)
        // Le thermomètre doit aussi avoir eu le temps de descendre jusqu'à une valeur sans ambiguïté.
        val coldRead = if (Ev.COLD in creature.evidences) temperature < 0 else temperature <= coldTarget + 1.2
        gesture(Ev.COLD, c, on && c.tool == Tool.THERMO && c.distance <= 8.0, 5.0, extra = coldRead, out = out)
        tickVoice(c, out)
        return out
    }

    /** Niveau affiché par l'EMF (0 à 5) pour une force [value] entre 0 et 1. */
    fun emfLevel(value: Double): Int =
        if (forcedTime > 0) forcedLevel else ceil(value * 4).toInt().coerceIn(0, 4)

    /** Compteur de bande affiché, pour [elapsed] secondes réellement enregistrées. */
    fun tape(elapsed: Double) = maxOf(0.0, elapsed - tapeLag)

    private fun gesture(
        ev: Ev, c: EvidenceContext, ok: Boolean, need: Double,
        decay: Boolean = true, extra: Boolean = true, out: MutableList<MissionEvent>,
    ) {
        val i = ev.ordinal
        if (rest[i] > 0) { held[i] = 0.0; return }
        if (!ok) {
            // On perd vite le geste commencé, mais pas d'un coup : un tremblement ne remet pas à zéro.
            if (decay) held[i] = if (c.active) maxOf(0.0, held[i] - 2 * c.dt) else 0.0
            return
        }
        held[i] += c.dt
        reading = true
        if (held[i] >= need - 1e-6 && extra) { held[i] = 0.0; happen(ev, out) }
    }

    private fun happen(ev: Ev, out: MutableList<MissionEvent>) {
        val real = ev in creature.evidences
        rest[ev.ordinal] = SAME_SIGN_GAP
        when (ev) {
            Ev.CAMERA -> if (real) rewind = 4.0 else freeze = 2.0
            Ev.EMF5 -> { forcedTime = 3.0; forcedLevel = if (real) 5 else 4 }
            else -> Unit
        }
        if (real) { _shown += ev; out += MissionEvent.Sign(ev) } else out += MissionEvent.Decoy(ev)
    }

    private fun tickVoice(c: EvidenceContext, out: MutableList<MissionEvent>) {
        if (answerIn < 0) return
        val listening = c.active && c.ready && c.tool == Tool.RADIO && c.distance <= 14.0
        if (answerHeard && listening) reading = true
        answerIn -= c.dt
        if (answerIn > 0) return
        answerIn = -1.0
        if (answerHeard && listening) happen(Ev.VOICE, out) else if (c.tool == Tool.RADIO) out += MissionEvent.Silence
    }

    private fun tickTemperature(c: EvidenceContext) {
        if (c.tool == Tool.THERMO && !c.ready) return // brouillé : l'affichage ne veut rien dire
        val goal = when {
            c.tool != Tool.THERMO || !c.active || c.distance > 14.0 -> ambient
            c.distance > 8.5 -> ambient - 3.0 // toutes refroidissent un peu
            else -> coldTarget
        }
        temperature += (goal - temperature) * (1 - exp(-c.dt / 3.0))
    }

    private fun tickTape(dt: Double) {
        when {
            rewind > 0 -> { rewind -= dt; tapeLag += 3 * dt } // le compteur recule de 2 s par seconde
            freeze > 0 -> { freeze -= dt; tapeLag += dt; if (freeze <= 0) tapeLag = maxOf(0.0, tapeLag - 2.0) }
            // Il rattrape ensuite son retard discrètement, sans saut qui ressemblerait au faux ami.
            else -> tapeLag = maxOf(0.0, tapeLag - 0.3 * dt)
        }
    }

    private fun drawCold() =
        if (Ev.COLD in creature.evidences) -3.0 - rnd.nextDouble() * 2.0 else 2.0 + rnd.nextDouble() * 3.0

    companion object {
        const val SAME_SIGN_GAP = 8.0

        /** Force du signal EMF, 0..1 : plus on est près et mieux on pointe, plus c'est fort. */
        fun emfStrength(distance: Double, relDeg: Double, reach: Double): Double {
            val proximity = (1.0 - distance / reach).coerceIn(0.0, 1.0)
            val align = cos(Math.toRadians(relDeg)).coerceAtLeast(0.0)
            return proximity * (0.3 + 0.7 * align * align)
        }
    }
}
