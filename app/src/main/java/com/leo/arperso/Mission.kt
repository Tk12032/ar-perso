package com.leo.arperso

import kotlin.math.abs
import kotlin.random.Random

/**
 * Une mission complète, sans Android : l'écran lui donne ce que le téléphone mesure, elle rend ce qui se passe.
 * Ordre à chaque pas : phase, créature, contact, indices, indications.
 *
 * On ne peut pas y perdre : un contact brouille les outils quelques secondes, rien de plus.
 */
class Mission(
    private val creature: Creature,
    behavior: Behavior,
    private val tuning: Tuning,
    inZone: (Vec) -> Boolean,
    zoneRadius: Double,
    player: Vec,
    firstMission: Boolean,
    start: Vec? = null,
    private val immediate: Boolean = false,
    rnd: Random = Random.Default,
) {
    /** Test « Apparition maintenant » : jouable même hors d'un lieu, donc un cercle autour du joueur s'ajoute à la zone. */
    private val area: (Vec) -> Boolean =
        if (immediate) { v -> inZone(v) || (v - player).length <= IMMEDIATE_RADIUS } else inZone

    private val director = MissionDirector(tuning, firstMission, immediate)
    private val evidence = EvidenceModel(creature, tuning, rnd)
    private val hints = HintSystem(tuning, firstMission)
    private val sim = CreatureSim(
        start ?: player, creature, behavior, tuning, area,
        if (immediate) maxOf(zoneRadius, player.length + IMMEDIATE_RADIUS) else zoneRadius, rnd,
    )

    var state = MissionState()
        private set

    private var started = false
    private var ended = false
    private var elapsed = 0.0
    private var lastSteps = 0
    private var lastTool = Tool.NONE
    private val used = mutableSetOf<Tool>()

    private var anchor: Vec? = null // position du joueur, figée pendant la rencontre
    private var encounterSteps = 0

    private var switching = 0.0
    private var jam = 0.0
    private var tooFast = false
    private var noApproach = 0.0
    private var rescueFor = 0.0
    private var battery = tuning.battery
    private var questionWait = 0.0
    private var lure = 0.0

    private var hold = tuning.holdMax
    private var holdBroken = false
    private var film = 0.0

    private var telegraph = -1.0 // secondes depuis le début du signal, ou négatif
    private var telegraphSteps = 0
    private var lit = 0.0
    private var faced = 0.0

    private var beenInside = false
    private var outside = 0.0
    private var backInside = 0.0
    private var leavingSaid = false
    private var tapeSaid = false

    init {
        // Le point du serveur ne sert que s'il convient ; sinon, on en cherche un à bonne distance.
        val d = (sim.position - player).length
        if (start == null || !area(start) || d < tuning.startMin || d > tuning.startMax) {
            sim.relocateBetween(player, tuning.startMin, tuning.startMax)
        }
        state = snapshot(player, 0.0, false)
    }

    /** Un pas de temps. Après [MissionEvent.End], la mission est finie et ne bouge plus. */
    fun tick(input: MissionInput): List<MissionEvent> {
        if (ended) return emptyList()
        val out = ArrayList<MissionEvent>(2)
        // Appli en pause, téléphone qui rame : le temps perdu ne compte pas, et aucune phase n'est sautée.
        val dt = if (input.dt.isNaN()) 0.0 else input.dt.coerceIn(0.0, MAX_DT)
        val heading = input.heading.toDouble()
        val first = !started
        if (first) start(input, heading, out)

        elapsed += dt
        val newSteps = maxOf(0, input.steps - lastSteps)
        lastSteps = input.steps
        tickTools(input, dt)
        tickSpeed(input.speed, dt)
        val tool = if (input.notebookOpen) Tool.NONE else input.tool

        // 1. Phase et rencontre
        val before = anchor ?: input.player
        director.move(input.player)
        var phaseChanged = director.tick(
            dt, (sim.position - before).length, newSteps, evidence.reading || telegraph >= 0, noApproach > 0
        )
        if (phaseChanged) onPhase(out) else if (first) phaseChanged = true
        tickEncounter(input, newSteps, out)
        val here = anchor ?: input.player

        // 2. Créature
        val ready = !jammed()
        val filming = input.framed && tool == Tool.CAMCORDER && anchor != null && ready && !sim.crossing
        val frozen = filming && !holdBroken && hold > 0
        val distance0 = (sim.position - here).length
        val rel0 = angleDiff(heading, (sim.position - here).bearing)
        val back = creature != Creature.PALE || abs(rel0) > if (telegraph >= 0) 100.0 else 110.0
        val mayTouch = anchor != null && noApproach <= 0 && back && (telegraph >= 0 || director.contactAllowed(elapsed))
        sim.update(dt, order(mayTouch, distance0, dt), here, heading, frozen, director.approachFactor)
        rescueFor = if (director.rescue && noApproach <= 0 && distance0 > 16) rescueFor + dt else 0.0
        if (rescueFor > LAST_RESORT && area(input.player)) {
            // Ultime secours (zone biscornue, joueur qui s'éloigne sans cesse) : elle n'est pas visible à ce moment.
            sim.relocateBetween(input.player, 11.0, 14.0)
            rescueFor = 0.0
        }
        tickHold(filming, dt, out)

        // 3. Contact
        val d = (sim.position - here).length
        val rel = angleDiff(heading, (sim.position - here).bearing)
        if (tickContact(dt, d, rel, newSteps, tool, ready, filming, frozen, mayTouch, here, out)) phaseChanged = true

        // 4. Indices
        if (filming && d <= FILM_DISTANCE) film += dt
        val active = director.phase == Phase.MANIFEST && anchor != null && !input.moving && !input.notebookOpen
        val canRead = !jammed() && (tool != Tool.LAMP || battery > 0)
        if (input.ask && !input.notebookOpen && tool == Tool.RADIO && !jammed() && questionWait <= 0) {
            questionWait = tuning.questionCd
            evidence.ask(active, d)
            if (director.phase == Phase.APPROACH && director.walkedEnough) lure = LURE_DISTANCE / tuning.retreatSpeed
            if (anchor != null) director.hurryContact(HURRY)
        }
        for (e in evidence.tick(EvidenceContext(dt, tool, canRead, active, d, rel, filming))) {
            out += e
            // Repoussée par la lampe : la manifestation est finie.
            if (e is MissionEvent.Sign && e.ev == Ev.LIGHT && director.retreat()) { onPhase(out); phaseChanged = true }
        }

        // 5. Indications et fin
        tickEnd(input.player, dt, out)
        out += hints.tick(
            HintContext(
                dt, director.phase, phaseChanged, d, anchor != null, telegraph >= 0,
                director.walkedEnough, director.sinceSteps, evidence.shown.size, used,
            )
        )
        state = snapshot(here, heading, tool == Tool.EMF)
        return out
    }

    private fun start(input: MissionInput, heading: Double, out: MutableList<MissionEvent>) {
        started = true
        lastSteps = input.steps
        lastTool = input.tool
        out += MissionEvent.PhaseChanged(director.phase, director.cycle)
        if (immediate) {
            val p = input.player + unit(heading) * 5.0
            sim.place(if (area(p)) p else input.player)
            if (!area(p)) sim.relocateBetween(input.player, 4.0, 7.0)
            beginEncounter(input.player, out)
        }
    }

    // ------------------------------------------------------------------ outils

    private fun jammed() = jam > 0 || switching > 0 || tooFast

    private fun tickTools(input: MissionInput, dt: Double) {
        switching = maxOf(0.0, switching - dt)
        jam = maxOf(0.0, jam - dt)
        questionWait = maxOf(0.0, questionWait - dt)
        lure = maxOf(0.0, lure - dt)
        if (input.tool != lastTool) { lastTool = input.tool; switching = tuning.switchTime }
        used += input.tool
        if (input.tool == Tool.LAMP && !input.notebookOpen && !jammed()) battery = maxOf(0.0, battery - dt)
    }

    private fun tickSpeed(speed: Double, dt: Double) {
        noApproach = maxOf(0.0, noApproach - dt)
        // Hystérésis : la vitesse estimée au podomètre avance par paliers.
        val fast = speed > if (tooFast) tuning.runSpeed - 0.3 else tuning.runSpeed
        if (fast && !tooFast && noApproach <= 0) hints.push(HintId.SLOW_DOWN)
        tooFast = fast
        if (fast) noApproach = NO_APPROACH
    }

    private fun tickHold(filming: Boolean, dt: Double, out: MutableList<MissionEvent>) {
        if (filming) {
            if (!holdBroken) {
                hold = maxOf(0.0, hold - dt)
                if (hold <= 1e-9) { hold = 0.0; holdBroken = true; out += MissionEvent.HoldBroken }
            }
        } else {
            hold = minOf(tuning.holdMax, hold + dt)
            if (hold >= tuning.holdBack) holdBroken = false
        }
    }

    // ------------------------------------------------------------------ phases et rencontre

    private fun onPhase(out: MutableList<MissionEvent>) {
        out += MissionEvent.PhaseChanged(director.phase, director.cycle)
        if (director.phase == Phase.MANIFEST) evidence.newManifestation()
        if (director.phase != Phase.MANIFEST) cancelTelegraph(out)
    }

    /** Commence à 10 m ou moins, joueur immobile ; s'arrête à 4 pas ou au-delà de 14 m. */
    private fun tickEncounter(input: MissionInput, newSteps: Int, out: MutableList<MissionEvent>) {
        val a = anchor
        if (a != null) {
            encounterSteps += newSteps
            // Dans une zone minuscule elle ne peut pas s'éloigner de 14 m : l'approche suivante clôt la rencontre.
            val over = director.phase == Phase.APPROACH || encounterSteps >= LEAVE_STEPS ||
                (sim.position - a).length > tuning.encounterLeave
            if (over) {
                cancelTelegraph(out)
                anchor = null
                evidence.resetGestures()
                out += MissionEvent.EncounterEnd
            }
        } else if (director.phase == Phase.MANIFEST && !input.moving && !tooFast &&
            (sim.position - input.player).length <= tuning.near
        ) beginEncounter(input.player, out)
    }

    private fun beginEncounter(p: Vec, out: MutableList<MissionEvent>) {
        anchor = p
        encounterSteps = 0
        evidence.resetGestures()
        out += MissionEvent.EncounterStart
    }

    private fun order(mayTouch: Boolean, distance: Double, dt: Double): Order = when (director.phase) {
        Phase.CALM -> Order.WANDER
        Phase.APPROACH -> when {
            noApproach > 0 -> Order.WAIT
            !director.walkedEnough -> Order.PROWL
            lure > dt -> Order.LURED
            director.rescue -> Order.APPROACH_DIRECT
            !director.lingered && distance < tuning.approachHold + 2 -> Order.PROWL
            else -> Order.APPROACH
        }
        Phase.MANIFEST -> when {
            noApproach > 0 -> Order.WAIT
            mayTouch -> Order.CLOSE_IN
            telegraph >= 0 -> Order.WAIT // la pâle vient d'être regardée en face : elle hésite
            else -> Order.HOLD
        }
        Phase.RETREAT -> Order.RETREAT
    }

    // ------------------------------------------------------------------ contact

    /** Signal de 3 s, puis traversée. Retourne true si la phase a changé. */
    private fun tickContact(
        dt: Double, d: Double, rel: Double, newSteps: Int, tool: Tool, ready: Boolean,
        filming: Boolean, frozen: Boolean, mayTouch: Boolean, here: Vec, out: MutableList<MissionEvent>,
    ): Boolean {
        if (telegraph < 0) {
            // On ne lance le signal que si elle peut arriver au contact à peu près à la fin des 3 s.
            if (mayTouch && !frozen && d <= tuning.contactDist + sim.maxSpeed * tuning.telegraph) {
                telegraph = 0.0; telegraphSteps = 0; lit = 0.0; faced = 0.0
                out += MissionEvent.TelegraphStart
            }
            return false
        }
        telegraph += dt
        telegraphSteps += newSteps
        val beam = tool == Tool.LAMP && ready && battery > 0 && d <= 10.0 && abs(rel) <= 25.0
        lit = if (beam && creature != Creature.BLACK) lit + dt else 0.0
        faced = if (creature == Creature.PALE && abs(rel) <= 100.0) faced + dt else 0.0
        val cancelled = (filming && !holdBroken && hold >= CANCEL_HOLD) || telegraphSteps >= LEAVE_STEPS ||
            lit >= LIT || faced >= FACED || noApproach > 0 || telegraph > tuning.telegraph + LATE
        if (cancelled) { cancelTelegraph(out); return false }
        if (telegraph < tuning.telegraph - 1e-6 || d > tuning.contactDist || frozen) return false

        telegraph = -1.0
        jam = tuning.jam
        sim.cross(here)
        out += MissionEvent.PassThrough
        hints.push(HintId.PASSED_THROUGH)
        director.contactDone(elapsed)
        onPhase(out)
        return true
    }

    private fun cancelTelegraph(out: MutableList<MissionEvent>) {
        if (telegraph < 0) return
        telegraph = -1.0
        director.contactCancelled(elapsed)
        out += MissionEvent.TelegraphCancel
    }

    // ------------------------------------------------------------------ fin de mission

    private fun tickEnd(p: Vec, dt: Double, out: MutableList<MissionEvent>) {
        if (elapsed >= tuning.tapeWarn && !tapeSaid) { tapeSaid = true; hints.push(HintId.TAPE_2MIN) }

        if (!farOutside(p)) {
            if (!beenInside) { beenInside = true; outside = 0.0 } // première entrée : le compte part d'ici
            backInside += dt
            // Il faut être revenu pour de bon : un point GPS isolé ne remet pas le compte à zéro.
            if (backInside >= BACK_FOR || outside < OUT_HINT) { outside = 0.0; leavingSaid = false }
        } else {
            backInside = 0.0
            outside += dt
            if (outside >= OUT_HINT && !leavingSaid) { leavingSaid = true; hints.push(HintId.LEAVING_ZONE) }
        }
        val reason = when {
            elapsed >= tuning.tape -> EndReason.TAPE_FULL
            // Qui commence la mission dehors a le temps de rejoindre le lieu.
            beenInside && outside >= tuning.exitTime -> EndReason.LEFT_ZONE
            else -> return
        }
        ended = true
        cancelTelegraph(out)
        out += MissionEvent.End(reason)
    }

    /** À plus de [Tuning.exitMargin] m de la zone, d'après des points pris autour du joueur. */
    private fun farOutside(p: Vec): Boolean {
        if (area(p)) return false
        for (r in MARGIN_RINGS) for (a in 0 until 360 step 15) {
            if (area(p + unit(a.toDouble()) * (tuning.exitMargin * r))) return false
        }
        return true
    }

    private fun snapshot(here: Vec, heading: Double, emfInHand: Boolean): MissionState {
        val to = sim.position - here
        val rel = angleDiff(heading, to.bearing)
        val jammed = jammed()
        val near = anchor != null
        val emf = if (!emfInHand || jammed) 0.0
        else EvidenceModel.emfStrength(to.length, rel, tuning.emfReach)
        return MissionState(
            phase = director.phase, cycle = director.cycle, elapsed = elapsed, encounter = near,
            anchor = here, creature = sim.position, creatureSpeed = sim.speed, activity = sim.activity,
            distance = to.length, relDeg = rel,
            emfLevel = if (!emfInHand || jammed) 0 else evidence.emfLevel(emf), emf = emf,
            temperature = evidence.temperature, battery = battery / tuning.battery, hold = hold / tuning.holdMax,
            jammed = jammed, questionReady = 1 - questionWait / tuning.questionCd, telegraph = telegraph >= 0,
            tapeSeconds = evidence.tape(elapsed + if (immediate) IMMEDIATE_TAPE else 0.0), tooFast = tooFast,
            contacts = director.contacts, filmSeconds = film, shown = evidence.shown,
        )
    }

    private companion object {
        const val MAX_DT = 0.5
        const val IMMEDIATE_RADIUS = 30.0
        /** La bande a déjà tourné un peu, sinon le compteur ne pourrait pas reculer. */
        const val IMMEDIATE_TAPE = 60.0
        const val FILM_DISTANCE = 10.0
        const val LEAVE_STEPS = 4
        const val NO_APPROACH = 10.0
        const val LURE_DISTANCE = 5.0
        const val HURRY = 5.0
        const val CANCEL_HOLD = 2.0
        const val LIT = 0.3
        const val FACED = 1.0
        /** Elle n'a pas réussi à venir assez près : le signal s'éteint. */
        const val LATE = 5.0
        /** Secondes d'approche directe sans résultat avant de la rapprocher d'un coup. */
        const val LAST_RESORT = 75.0
        const val OUT_HINT = 3.0
        const val BACK_FOR = 2.0
        val MARGIN_RINGS = doubleArrayOf(1.0, 0.75, 0.5, 0.25)
    }
}
