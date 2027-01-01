package com.leo.arperso

import org.json.JSONObject

/** Les six indices. [key] = nom utilisé par le serveur. */
enum class Ev(val key: String, val label: String) {
    CAMERA("camera", "La bande recule"),
    EMF5("emf5", "EMF niveau 5"),
    LIGHT("light", "Réagit à la lumière"),
    VOICE("voice", "Une voix répond"),
    COLD("cold", "Froid sous zéro"),
    STEPS("steps", "Des pas");

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } }
}

/** Les trois créatures : chaque indice appartient à exactement deux d'entre elles. */
enum class Creature(val key: String, val label: String, val color: Long, val evidences: Set<Ev>) {
    PALE("pale", "Ghoule pâle", 0xFF9FB59A, setOf(Ev.CAMERA, Ev.STEPS, Ev.EMF5, Ev.LIGHT)),
    RED("red", "Ghoule rouge", 0xFF8A1C1C, setOf(Ev.EMF5, Ev.LIGHT, Ev.VOICE, Ev.COLD)),
    BLACK("black", "Ghoule noire", 0xFF1D2433, setOf(Ev.CAMERA, Ev.STEPS, Ev.VOICE, Ev.COLD));

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: PALE }
}

/** Rythme de la mission (voir MissionDirector). */
enum class Phase { CALM, APPROACH, MANIFEST, RETREAT }

/** Indications données au joueur ; le texte est dans Texts. */
enum class HintId {
    ENTER, USE_EMF, STOP_NEAR, FIRST_MANIFEST, FIRST_TELEGRAPH, FIRST_RETREAT, // première mission seulement
    WALK_A_BIT, TRY_TOOL, PASSED_THROUGH, LEAVING_ZONE, TAPE_2MIN, SLOW_DOWN,
}

enum class EndReason { LEFT_ZONE, TAPE_FULL }

/** Réglages de jeu. Valeurs par défaut identiques côté serveur, qui peut les remplacer sans republier l'appli. */
data class Tuning(
    val startMin: Double = 20.0, val startMax: Double = 40.0, val leash: Double = 45.0,
    val calm: Double = 25.0, val calmFirst: Double = 40.0, val approachMax: Double = 75.0,
    val manifest: Double = 50.0, val manifestMax: Double = 65.0, val retreat: Double = 25.0,
    val retreatDist: Double = 18.0, val retreatSpeed: Double = 1.2, val approachHold: Double = 15.0,
    val minSteps: Int = 12, val near: Double = 10.0, val encounterLeave: Double = 14.0,
    val contactDist: Double = 2.5, val contactFirst: Double = 90.0, val contactGap: Double = 75.0,
    val contactAfter: Double = 15.0, val contactMax: Int = 4, val telegraph: Double = 3.0, val jam: Double = 5.0,
    val holdMax: Double = 6.0, val holdBack: Double = 3.0, val switchTime: Double = 0.8,
    val emfReach: Double = 45.0, val battery: Double = 45.0,
    val questionCd: Double = 8.0, val voiceFirst: Double = 0.6,
    val tape: Double = 600.0, val tapeWarn: Double = 480.0, val exitMargin: Double = 10.0, val exitTime: Double = 30.0,
    val runSpeed: Double = 2.2, val hintGap: Double = 90.0,
    /** true = même teinte pour toutes en mission, vraie couleur au récapitulatif. */
    val neutralTint: Boolean = true,
    /** Durée minimale de l'approche : le creux entre deux manifestations. */
    val approachMin: Double = 50.0,
    /** Mètres à parcourir depuis le dernier retrait, en plus des pas : piétiner ou tourner en rond ne suffit pas. */
    val minMove: Double = 6.0,
) {
    companion object {
        /** Lit les clés en snake_case du serveur ; une clé absente garde sa valeur par défaut. */
        fun from(o: JSONObject?): Tuning {
            if (o == null) return Tuning()
            val d = Tuning()
            fun v(k: String, def: Double) = o.optDouble(k, def)
            return Tuning(
                v("start_min", d.startMin), v("start_max", d.startMax), v("leash", d.leash),
                v("calm", d.calm), v("calm_first", d.calmFirst), v("approach_max", d.approachMax),
                v("manifest", d.manifest), v("manifest_max", d.manifestMax), v("retreat", d.retreat),
                v("retreat_dist", d.retreatDist), v("retreat_speed", d.retreatSpeed), v("approach_hold", d.approachHold),
                o.optInt("min_steps", d.minSteps), v("near", d.near), v("encounter_leave", d.encounterLeave),
                v("contact_dist", d.contactDist), v("contact_first", d.contactFirst), v("contact_gap", d.contactGap),
                v("contact_after", d.contactAfter), o.optInt("contact_max", d.contactMax), v("telegraph", d.telegraph), v("jam", d.jam),
                v("hold_max", d.holdMax), v("hold_back", d.holdBack), v("switch_time", d.switchTime),
                v("emf_reach", d.emfReach), v("battery", d.battery),
                v("question_cd", d.questionCd), v("voice_first", d.voiceFirst),
                v("tape", d.tape), v("tape_warn", d.tapeWarn), v("exit_margin", d.exitMargin), v("exit_time", d.exitTime),
                v("run_speed", d.runSpeed), v("hint_gap", d.hintGap),
                o.optBoolean("neutral_tint", d.neutralTint), v("approach_min", d.approachMin),
                v("min_move", d.minMove),
            )
        }
    }
}

/** Ce que le téléphone dit à la mission à chaque pas de temps (0,1 s). */
data class MissionInput(
    val dt: Double,
    val player: Vec,
    val heading: Float,
    val moving: Boolean,
    val steps: Int,
    val speed: Double,
    val tool: Tool,
    /** Caméscope en main et créature dans le cadre (calculé par la scène 3D). */
    val framed: Boolean = false,
    /** Le joueur vient d'appuyer sur « Poser une question ». */
    val ask: Boolean = false,
    /** Carnet ouvert : le temps continue, aucun signe ne se produit. */
    val notebookOpen: Boolean = false,
)

/** Ce qui vient de se produire, à jouer une seule fois (sons, vibration, effets, textes). */
sealed interface MissionEvent {
    data class PhaseChanged(val phase: Phase, val cycle: Int) : MissionEvent
    data object EncounterStart : MissionEvent
    data object EncounterEnd : MissionEvent
    /** Signal de 3 s avant qu'elle ne traverse le joueur. */
    data object TelegraphStart : MissionEvent
    data object TelegraphCancel : MissionEvent
    /** Elle traverse le joueur. Aucune perte. */
    data object PassThrough : MissionEvent
    /** Un vrai signe se produit. */
    data class Sign(val ev: Ev) : MissionEvent
    /** Un faux ami se produit (elle n'a pas cet indice). */
    data class Decoy(val ev: Ev) : MissionEvent
    /** Radio : question posée, aucune réponse. */
    data object Silence : MissionEvent
    data object HoldBroken : MissionEvent
    data class Hint(val id: HintId, val tool: Tool? = null) : MissionEvent
    /** Ouvrir le carnet pour conclure. */
    data class End(val reason: EndReason) : MissionEvent
}

/** État continu de la mission, lu par l'écran à chaque pas. */
data class MissionState(
    val phase: Phase = Phase.CALM,
    val cycle: Int = 1,
    val elapsed: Double = 0.0,
    val encounter: Boolean = false,
    /** Position du joueur utilisée par le jeu (figée pendant une rencontre). */
    val anchor: Vec = Vec(0.0, 0.0),
    val creature: Vec = Vec(0.0, 0.0),
    val creatureSpeed: Double = 0.0,
    val activity: String = "",
    val distance: Double = 99.0,
    /** Angle entre la visée et la créature, -180..180, positif à droite. */
    val relDeg: Double = 0.0,
    val emfLevel: Int = 0,
    /** Force du signal EMF, 0..1, pour les bips. */
    val emf: Double = 0.0,
    val temperature: Double = 12.0,
    /** Batterie de la lampe, 0..1. À 0 la lampe s'éteint. */
    val battery: Double = 1.0,
    /** Emprise du caméscope, 0..1. */
    val hold: Double = 1.0,
    /** Outils brouillés (après un passage, pendant un changement d'outil ou si le joueur court). */
    val jammed: Boolean = false,
    /** Recharge de la question à la radio, 0..1 (1 = prête). */
    val questionReady: Double = 1.0,
    val telegraph: Boolean = false,
    /** Compteur de la bande affiché au caméscope, en secondes ; recule pendant le signe CAMERA. */
    val tapeSeconds: Double = 0.0,
    val tooFast: Boolean = false,
    val contacts: Int = 0,
    val filmSeconds: Double = 0.0,
    val shown: Set<Ev> = emptySet(),
)

/** Résultat d'une enquête, affiché au récapitulatif. */
data class Verdict(
    val score: Int,
    val proofPoints: Int,
    val identPoints: Int,
    val filmPoints: Int,
    val creature: Creature,
    /** null = « Je ne sais pas ». */
    val guess: Creature?,
    val checked: Set<Ev>,
    val shown: Set<Ev>,
    val contacts: Int,
    /** false : hors ligne, test, ou lieu déjà classé cette heure-ci ; [note] dit pourquoi. */
    val ranked: Boolean,
    val note: String? = null,
)

data class RankRow(val pseudo: String, val total: Int, val hunts: Int, val identified: Int, val me: Boolean = false)
