package com.leo.arperso

/**
 * Metteur en scène (D3) : CALME, puis APPROCHE → MANIFESTATION → RETRAIT en boucle.
 * Il ne connaît ni la position de la créature ni les outils : seulement des distances, des pas et du temps.
 */
class MissionDirector(private val tuning: Tuning, firstMission: Boolean, immediate: Boolean) {
    var phase = if (immediate) Phase.MANIFEST else Phase.CALM
        private set
    var cycle = 1
        private set
    /** Secondes passées dans la phase actuelle. */
    var clock = 0.0
        private set
    /** Pas faits depuis le début du retrait (ou de la mission) : règle anti-camping. */
    var steps = 0
        private set
    /** Secondes écoulées depuis la remise à zéro de [steps]. */
    var sinceSteps = 0.0
        private set
    var contacts = 0
        private set

    private val calm = if (firstMission) tuning.calmFirst else tuning.calm
    private var lastContact = Double.NEGATIVE_INFINITY
    private var postponedUntil = 0.0
    private var contactAfter = tuning.contactAfter

    private var from: Vec? = null // position au début du retrait (ou de la mission)
    private var moved = 0.0

    /** Assez de pas, et assez de chemin : tourner en rond sur place ne la fait pas revenir. */
    val walkedEnough get() = steps >= tuning.minSteps && moved >= tuning.minMove

    /** Position du joueur : retient jusqu'où il s'est éloigné de son point de départ. */
    fun move(player: Vec) {
        val f = from ?: player.also { from = it }
        moved = maxOf(moved, (player - f).length)
    }
    /**
     * Elle a assez rôdé : elle peut venir se manifester. Sans ce minimum, un joueur qui marche vers elle
     * la rejoint en quelques secondes et il n'y a plus de creux entre deux manifestations.
     */
    val lingered get() = clock >= tuning.approachMin
    val rescue get() = phase == Phase.APPROACH && walkedEnough && clock > tuning.approachMax
    val approachFactor get() = when (cycle) { 1 -> 0.8; 2 -> 1.0; else -> 1.1 }

    /**
     * @param distance créature–joueur ; [newSteps] = pas faits depuis le dernier appel
     * @param busy une lecture ou un signal de contact est en cours : la manifestation se prolonge
     * @param held le joueur vient de courir : elle ne s'approche plus
     * @return true si la phase vient de changer
     */
    fun tick(dt: Double, distance: Double, newSteps: Int, busy: Boolean, held: Boolean): Boolean {
        clock += dt
        sinceSteps += dt
        steps += newSteps
        when (phase) {
            Phase.CALM -> if (clock >= calm) return go(Phase.APPROACH)
            Phase.APPROACH ->
                if (walkedEnough && !held && lingered && distance <= tuning.near) return go(Phase.MANIFEST)
            Phase.MANIFEST -> if (clock >= if (busy) tuning.manifestMax else tuning.manifest) return retreat()
            Phase.RETREAT -> if (clock >= tuning.retreat) { cycle++; return go(Phase.APPROACH) }
        }
        return false
    }

    /** Met fin à la manifestation (durée écoulée, contact, ou lampe). */
    fun retreat(): Boolean {
        if (phase == Phase.RETREAT) return false
        steps = 0
        sinceSteps = 0.0
        from = null
        moved = 0.0
        return go(Phase.RETREAT)
    }

    private fun go(p: Phase): Boolean {
        phase = p
        clock = 0.0
        if (p == Phase.MANIFEST) contactAfter = tuning.contactAfter
        return true
    }

    // ------------------------------------------------------------------ contact

    /** Le signal de contact peut-il commencer maintenant ? Les plafonds portent donc aussi sur le contact lui-même. */
    fun contactAllowed(elapsed: Double) = phase == Phase.MANIFEST && contacts < tuning.contactMax &&
        clock >= contactAfter && elapsed >= tuning.contactFirst && elapsed >= postponedUntil &&
        elapsed - lastContact >= tuning.contactGap

    /** Une question à la radio l'attire : le contact possible avance. */
    fun hurryContact(seconds: Double) { if (phase == Phase.MANIFEST) contactAfter = maxOf(0.0, contactAfter - seconds) }

    fun contactCancelled(elapsed: Double) { postponedUntil = elapsed + POSTPONE }

    /** Elle a traversé le joueur : retrait immédiat. Un seul contact par manifestation. */
    fun contactDone(elapsed: Double): Boolean { contacts++; lastContact = elapsed; return retreat() }

    private companion object {
        const val POSTPONE = 15.0
    }
}

/** Ce que les indications regardent, et que le joueur pourrait remarquer lui-même. */
data class HintContext(
    val dt: Double,
    val phase: Phase,
    val phaseChanged: Boolean,
    val distance: Double,
    val encounter: Boolean,
    val telegraph: Boolean,
    val walkedEnough: Boolean,
    val sinceSteps: Double,
    val shownCount: Int,
    val used: Set<Tool>,
)

/** Indications au joueur (D11) : une à la fois, celles de la première mission jamais répétées. */
class HintSystem(private val tuning: Tuning, private val firstMission: Boolean) {
    private val given = mutableSetOf<HintId>()
    private val urgent = ArrayDeque<MissionEvent.Hint>()
    private var busy = 0.0
    private var sinceRescue = Double.MAX_VALUE
    private var shownAtManifest = 0
    private var met = false
    private var tryTool: Tool? = null

    /** Indication liée à un fait précis (bande, sortie de zone…) : elle passe devant les autres. */
    fun push(id: HintId) { urgent += MissionEvent.Hint(id) }

    fun tick(c: HintContext): List<MissionEvent.Hint> {
        busy = maxOf(0.0, busy - c.dt)
        sinceRescue += c.dt
        if (c.phaseChanged) {
            if (c.phase == Phase.MANIFEST) { shownAtManifest = c.shownCount; met = false; tryTool = null }
            if (c.phase == Phase.RETREAT && met && c.shownCount == shownAtManifest) {
                tryTool = BAR.firstOrNull { it !in c.used }
            }
        }
        if (c.encounter) met = true

        if (firstMission && c.telegraph && given.add(HintId.FIRST_TELEGRAPH)) urgent += MissionEvent.Hint(HintId.FIRST_TELEGRAPH)
        if (urgent.isNotEmpty()) { busy = SHOW; return urgent.toList().also { urgent.clear() } }
        if (busy > 0) return emptyList()

        if (firstMission) for ((id, now) in listOf(
            HintId.ENTER to true,
            HintId.USE_EMF to (c.phase == Phase.CALM || c.phase == Phase.APPROACH),
            HintId.FIRST_MANIFEST to (c.phase == Phase.MANIFEST && c.encounter),
            HintId.STOP_NEAR to (c.distance <= 12.0 && !c.encounter && c.phase == Phase.MANIFEST),
            HintId.FIRST_RETREAT to (c.phase == Phase.RETREAT),
        )) if (now && given.add(id)) { busy = SHOW; return listOf(MissionEvent.Hint(id)) }

        if (sinceRescue < tuning.hintGap) return emptyList()
        val rescue = when {
            tryTool != null && c.phase != Phase.MANIFEST -> MissionEvent.Hint(HintId.TRY_TOOL, tryTool).also { tryTool = null }
            !c.walkedEnough && c.sinceSteps >= NO_STEPS && c.phase != Phase.MANIFEST -> MissionEvent.Hint(HintId.WALK_A_BIT)
            else -> return emptyList()
        }
        busy = SHOW
        sinceRescue = 0.0
        return listOf(rescue)
    }

    private companion object {
        const val SHOW = 6.0
        const val NO_STEPS = 60.0
        val BAR = listOf(Tool.CAMCORDER, Tool.EMF, Tool.LAMP, Tool.RADIO, Tool.THERMO)
    }
}
