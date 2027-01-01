package com.leo.arperso

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Ce que la mise en scène demande à la créature. */
enum class Order {
    /** Errer, sans s'occuper du joueur (mais sans jamais le perdre). */
    WANDER,
    /** Venir vers le joueur, chacune à sa façon. */
    APPROACH,
    /** Venir droit sur lui, à vitesse maximale (secours quand l'approche traîne). */
    APPROACH_DIRECT,
    /** Attirée par une question à la radio. */
    LURED,
    /** Rôder à distance : le joueur campe. */
    PROWL,
    /** Rester où elle est : le joueur vient de courir. */
    WAIT,
    /** Se tenir près du joueur, pendant la manifestation. */
    HOLD,
    /** Venir au contact. */
    CLOSE_IN,
    /** S'éloigner. */
    RETREAT,
}

/**
 * La créature, avec une vraie position dans la zone (repère local en mètres).
 * Elle obéit aux ordres de la mission, et sa personnalité (D7) décide de la manière.
 * Elle ne sort jamais de sa zone et, hors traversée, ne dépasse jamais [Tuning.retreatSpeed].
 */
class CreatureSim(
    start: Vec,
    private val creature: Creature,
    behavior: Behavior,
    private val tuning: Tuning,
    private val inZone: (Vec) -> Boolean,
    private val zoneRadius: Double,
    private val rnd: Random = Random.Default,
) {
    var position = start
        private set
    /** Vitesse réelle au dernier pas (m/s), pour l'animation. */
    var speed = 0.0
        private set
    /** Ce que fait la créature, en clair (écran de réglage). */
    var activity = "erre"
        private set
    /** Elle est en train de traverser le joueur. */
    val crossing get() = crossLeft > 0

    /** Vitesse maximale : toujours plus lente qu'un marcheur, même si un vieux serveur en annonce davantage. */
    val maxSpeed = behavior.speed.toDouble().coerceIn(0.2, WALKER_SAFE)
    private val wanderSpeed = behavior.wander.toDouble().coerceIn(0.1, maxSpeed)

    private var target: Vec? = null
    private var targetTime = 0.0
    private var lastOrder: Order? = null
    /** Horloge de l'ordre en cours (à-coups de la rouge, va-et-vient de la pâle). */
    private var clock = 0.0
    /** Côté préféré pour contourner un bord ou tourner autour du joueur. */
    private var side = if (rnd.nextBoolean()) 1.0 else -1.0
    private var closing = false
    private var crossDir = Vec(0.0, 0.0)
    private var crossLeft = 0.0

    /** Place la créature entre [min] et [max] m du joueur, dans la zone ; à défaut, au plus près de cet intervalle. */
    fun relocateBetween(player: Vec, min: Double, max: Double) {
        pickPoint(player, min, max)?.let { position = it }
        target = null
    }

    /** Place la créature à un endroit précis (bouton de test). */
    fun place(p: Vec) { position = p; target = null }

    /** Lance la traversée : tout droit à travers [player], pour ressortir de l'autre côté. */
    fun cross(player: Vec) {
        val to = player - position
        crossDir = if (to.length > 0.01) to.normalized() else unit(rnd.nextDouble() * 360)
        crossLeft = to.length + CROSS_BEYOND
        target = null
    }

    /**
     * Avance de [dt] secondes.
     * @param player position du joueur ; [heading] = où il regarde (degrés)
     * @param frozen figée par le caméscope
     * @param factor multiplicateur de la vitesse d'approche (montée en tension)
     */
    fun update(dt: Double, order: Order, player: Vec, heading: Double, frozen: Boolean = false, factor: Double = 1.0) {
        if (dt <= 0) return
        val before = position
        if (order != lastOrder) { clock = 0.0; target = null; closing = false; lastOrder = order }
        if (crossing) {
            activity = "traverse"
            val step = min(CROSS_SPEED * dt, crossLeft)
            crossLeft -= step
            if (!advance(crossDir, step, player, 0.0)) crossLeft = 0.0
        } else if (frozen) {
            activity = "figée (filmée)"
        } else {
            clock += dt
            val d = (player - position).length
            when (order) {
                Order.WANDER -> wander(dt, player, d)
                Order.APPROACH -> approach(dt, player, heading, d, factor)
                Order.APPROACH_DIRECT -> { activity = "vient droit"; if (d > DIRECT_STOP) go(toward(player), maxSpeed, dt, player) }
                Order.LURED -> { activity = "attirée par la radio"; if (d > DIRECT_STOP) go(toward(player), tuning.retreatSpeed, dt, player) }
                Order.PROWL -> prowl(dt, player, d)
                Order.WAIT -> activity = "aux aguets"
                Order.HOLD -> hold(dt, player, d)
                Order.CLOSE_IN -> { activity = "vient au contact"; if (d > CLOSEST) go(toward(player), min(maxSpeed, (d - CLOSEST) / dt), dt, player, CLOSEST) }
                Order.RETREAT -> retreat(dt, player, d)
            }
        }
        speed = (position - before).length / dt
    }

    // ------------------------------------------------------------------ ordres

    private fun wander(dt: Double, player: Vec, d: Double) {
        activity = "erre"
        if (d > tuning.leash) { activity = "revient"; go(toward(player), maxSpeed, dt, player); return }
        targetTime -= dt
        val t = target
        if (t == null || (t - position).length < 1.0 || targetTime <= 0) {
            target = randomPoint(WANDER_GAP, player)
            targetTime = 10.0 + rnd.nextDouble() * 10.0
        }
        if (!go(toward(target!!), wanderSpeed, dt, player, WANDER_GAP)) target = null
    }

    private fun approach(dt: Double, player: Vec, heading: Double, d: Double, factor: Double) {
        val v = maxSpeed * factor
        val rel = angleDiff(heading, (position - player).bearing)
        when (creature) {
            Creature.PALE -> {
                if (d < 8.0 && abs(rel) < 60) { activity = "s'arrête, on la regarde"; return }
                // Elle se décale vers le dos du joueur tout en avançant.
                activity = "approche par le dos"
                val toBack = angleDiff(rel, 180.0)
                val turn = min(40.0, abs(toBack) / 2) * if (toBack >= 0) 1 else -1
                // Vue du joueur, augmenter le cap de la créature = tourner sa marche vers la gauche.
                go(rotate(toward(player), -turn), v, dt, player)
            }
            Creature.RED -> {
                val walking = clock % 6.0 < 4.0
                activity = if (walking) "approche par à-coups" else "s'arrête un instant"
                if (walking) go(toward(player), v, dt, player)
            }
            Creature.BLACK -> { activity = "avance"; go(toward(player), v, dt, player) }
        }
    }

    /** Autour de 15 m, avec une bande morte : le bruit du GPS ne la fait pas piétiner. */
    private fun prowl(dt: Double, player: Vec, d: Double) {
        activity = "rôde à distance"
        val h = tuning.approachHold
        if (d > h + 4) closing = true else if (d <= h) closing = false
        when {
            d < h - 4 -> { activity = "se dérobe"; go(toward(player) * -1.0, tuning.retreatSpeed, dt, player, 0.0) }
            d < h - 1 -> go(toward(player) * -1.0, maxSpeed * 0.7, dt, player, 0.0)
            closing -> go(toward(player), maxSpeed * 0.7, dt, player)
            else -> go(rotate(toward(player), 90 * side), wanderSpeed, dt, player)
        }
    }

    private fun hold(dt: Double, player: Vec, d: Double) {
        when (creature) {
            Creature.PALE -> {
                // Va-et-vient : longtemps tout près de 6 m, puis un peu plus loin.
                val near = clock % 22.0 < 15.0
                activity = "observe"
                keepAt(dt, player, d, if (near) 6.4 else 9.0, maxSpeed)
            }
            Creature.RED -> {
                activity = "tourne autour"
                if (d > 7.0) go(toward(player), maxSpeed, dt, player)
                else {
                    val radial = ((d - 5.5) / 1.5).coerceIn(-1.0, 1.0)
                    val dir = (rotate(toward(player), 90 * side) + toward(player) * radial).normalized()
                    if (!go(dir, maxSpeed * 0.5, dt, player, 3.0)) side = -side
                }
            }
            Creature.BLACK -> {
                activity = "avance lentement"
                keepAt(dt, player, d, 4.3, if (d > 9) maxSpeed else maxSpeed * 0.6)
            }
        }
    }

    private fun keepAt(dt: Double, player: Vec, d: Double, want: Double, v: Double) {
        val gap = d - want
        if (abs(gap) > 0.3) go(toward(player) * if (gap > 0) 1.0 else -1.0, v, dt, player, 3.0)
    }

    private fun retreat(dt: Double, player: Vec, d: Double) {
        activity = "s'éloigne"
        targetTime -= dt
        val t = target
        if (t == null || (d < tuning.retreatDist && ((t - position).length < 1.0 || targetTime <= 0))) {
            target = retreatPoint(player)
            targetTime = 8.0
        }
        if (d >= tuning.retreatDist) { activity = "se tient au loin"; return }
        val to = target!! - position
        if (to.length > 0.5) go(to.normalized(), tuning.retreatSpeed, dt, player, 3.0)
    }

    /** Un point assez loin, de préférence sans repasser par le joueur ; au pire le plus éloigné de la zone. */
    private fun retreatPoint(player: Vec): Vec {
        val away = (position - player).bearing
        var best = position
        var bestScore = -1e9
        repeat(60) { i ->
            val p = if (i % 2 == 0) player + unit(rnd.nextDouble() * 360) * (tuning.retreatDist + 1 + rnd.nextDouble() * 6)
            else randomInDisc(Vec(0.0, 0.0), zoneRadius)
            if (!inZone(p)) return@repeat
            val turn = abs(angleDiff(away, (p - player).bearing))
            val s = min((p - player).length, tuning.retreatDist + 1) * 10 - turn / 3 - (p - position).length * 0.5
            if (s > bestScore) { bestScore = s; best = p }
        }
        return best
    }

    // ------------------------------------------------------------------ déplacements

    private fun toward(p: Vec) = (p - position).normalized()

    private fun go(dir: Vec, v: Double, dt: Double, player: Vec, gap: Double = MIN_GAP) =
        advance(dir, min(v, tuning.retreatSpeed) * dt, player, gap)

    /**
     * Avance en restant dans la zone et à plus de [gap] m du joueur ; contourne si c'est bloqué.
     * Le côté du contournement est mémorisé, pour suivre un bord au lieu d'hésiter.
     */
    private fun advance(dir: Vec, dist: Double, player: Vec, gap: Double): Boolean {
        if (dist <= 0 || dir.length < 1e-9) return true
        val stray = !inZone(position)
        val d = (position - player).length
        for (a in DETOURS) for (s in SIDES) {
            if (a == 0.0 && s < 0) continue
            val cand = position + rotate(dir, a * s * side) * dist
            val cd = (cand - player).length
            if ((inZone(cand) || stray) && (cd >= gap || cd >= d)) {
                position = cand
                if (a != 0.0 && s < 0) side = -side
                return true
            }
        }
        return false
    }

    private fun randomPoint(gap: Double, player: Vec): Vec {
        var best = position
        var bestD = -1.0
        repeat(30) {
            val p = randomInDisc(position, 15.0)
            if (inZone(p)) {
                val d = (p - player).length
                if (d >= gap && d <= tuning.leash) return p
                if (d > bestD && d <= tuning.leash) { bestD = d; best = p }
            }
        }
        return best
    }

    private fun pickPoint(player: Vec, min: Double, max: Double): Vec? {
        var best: Vec? = null
        var bestMiss = Double.MAX_VALUE
        repeat(400) { i ->
            // D'abord autour du joueur (grande zone), puis partout (petite zone, ou joueur dehors).
            val p = if (i < 200) player + unit(rnd.nextDouble() * 360) * (min + rnd.nextDouble() * (max - min))
            else randomInDisc(Vec(0.0, 0.0), zoneRadius)
            if (inZone(p)) {
                val d = (p - player).length
                val miss = if (d < min) min - d else if (d > max) d - max else return p
                if (miss < bestMiss) { bestMiss = miss; best = p }
            }
        }
        return best
    }

    private fun randomInDisc(c: Vec, r: Double) = c + unit(rnd.nextDouble() * 360) * (r * sqrt(rnd.nextDouble()))

    private companion object {
        /** Le marcheur va plus vite que toutes : on n'a jamais besoin de courir. */
        const val WALKER_SAFE = 1.1
        const val CROSS_SPEED = 2.5
        const val CROSS_BEYOND = 4.0
        const val DIRECT_STOP = 9.0
        const val CLOSEST = 2.0
        const val MIN_GAP = 3.5
        const val WANDER_GAP = 12.0
        val DETOURS = doubleArrayOf(0.0, 25.0, 50.0, 75.0, 95.0)
        val SIDES = doubleArrayOf(1.0, -1.0)
    }
}

/** Écart signé entre deux caps, entre -180 et 180 degrés. */
fun angleDiff(a: Double, b: Double): Double = ((b - a) % 360 + 540) % 360 - 180

/** Vecteur unité dans la direction du cap [deg] (0 = nord, sens horaire). */
fun unit(deg: Double): Vec = Math.toRadians(deg).let { Vec(sin(it), cos(it)) }

/** Tourne un vecteur de [deg] degrés dans le sens horaire. */
fun rotate(v: Vec, deg: Double): Vec {
    if (deg == 0.0) return v
    val a = Math.toRadians(deg)
    return Vec(v.x * cos(a) + v.y * sin(a), v.y * cos(a) - v.x * sin(a))
}
