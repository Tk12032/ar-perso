package com.leo.arperso

/**
 * Toutes les phrases de mission, au même endroit.
 * Règle : rien ne doit se lire comme une mort, une perte ou un échec, et on ne dit jamais « indice trouvé ».
 */
object Texts {
    // ---- Pendant la mission

    fun hint(id: HintId, tool: Tool? = null): String = when (id) {
        HintId.ENTER -> "Quelque chose est ici. Ça ne peut pas te blesser. Découvre ce que c'est."
        HintId.USE_EMF -> "Sors l'EMF, baisse le téléphone et suis les bips."
        HintId.STOP_NEAR -> "Elle est proche. Arrête-toi."
        HintId.FIRST_MANIFEST -> "Le caméscope te la montre. Les autres outils te disent ce qu'elle est."
        HintId.FIRST_TELEGRAPH -> "Elle va passer. Filme-la, ou laisse-la faire."
        HintId.FIRST_RETREAT -> "Elle s'éloigne. Ouvre le carnet."
        HintId.WALK_A_BIT -> "Elle ne viendra pas tant que tu restes là. Marche un peu."
        HintId.TRY_TOOL -> "Tu n'as pas encore essayé : ${toolName(tool)}."
        HintId.PASSED_THROUGH -> "Elle vient de te traverser."
        HintId.LEAVING_ZONE -> "Tu t'éloignes du lieu. Reviens sur tes pas pour continuer."
        HintId.TAPE_2MIN -> "Il reste 2 minutes de bande."
        HintId.SLOW_DOWN -> "Ralentis."
    }

    /** Raison affichée quand le carnet s'ouvre tout seul. */
    fun end(reason: EndReason): String = when (reason) {
        EndReason.LEFT_ZONE -> "Tu as quitté le lieu. Qu'as-tu vu ?"
        EndReason.TAPE_FULL -> "La bande est pleine. Qu'as-tu vu ?"
    }

    fun toolName(tool: Tool?): String = when (tool) {
        Tool.CAMCORDER -> "le caméscope"
        Tool.EMF -> "l'EMF"
        Tool.LAMP -> "la lampe"
        Tool.RADIO -> "la radio"
        Tool.THERMO -> "le thermomètre"
        Tool.NONE, null -> "les mains vides, sans bouger"
    }

    const val WALKING = "Regarde où tu marches"
    const val TOO_FAST = "Ralentis"
    const val TOO_FAST_WHY = "Rien ne presse : elle est plus lente que toi."

    const val HERE = "◉ ELLE EST LÀ"
    const val LEAVING = "◌ ELLE S'ÉLOIGNE"

    const val NOTICE_TITLE = "Avant de commencer"
    const val NOTICE_BODY = "L'image grésille, la lampe vacille et des sons arrivent sans prévenir. Évite si tu es " +
        "sensible aux lumières qui clignotent.\n\nMarche téléphone baissé, reste sur les chemins ouverts au public, " +
        "et joue à plusieurs la nuit."
    const val NOTICE_YES = "C'EST PARTI"
    const val NOTICE_NO = "RETOUR À LA CARTE"

    const val SEND_TITLE = "Ton carnet n'est pas parti"
    const val SEND_RETRY = "RÉESSAYER"
    const val SEND_LATER = "ENVOYER PLUS TARD"
    fun sendBody(why: String) = "$why\n\nTu peux réessayer, ou voir le résultat maintenant : " +
        "le carnet sera envoyé à ta prochaine enquête."

    const val QUIT_TITLE = "Quitter l'enquête ?"
    const val QUIT_BODY = "Rien ne sera enregistré. Pour garder ton enquête, conclus-la dans le carnet."
    const val QUIT_YES = "QUITTER"
    const val QUIT_NO = "CONTINUER"

    // ---- Outils

    /** Passage, changement d'outil ou course : une seule formule qui convient aux trois. */
    const val NO_READING = "PAS DE LECTURE"
    const val EMF_HELP = "Tourne sur toi-même : plus tu vises juste, plus ça monte."
    const val THERMO_HELP = "Il est lent : laisse-lui quelques secondes."
    const val THERMO_BELOW = "SOUS ZÉRO"
    const val THERMO_ABOVE = "AU-DESSUS DE ZÉRO"
    const val RADIO_ASK = "POSER UNE QUESTION"
    const val RADIO_LISTEN = "ÉCOUTE…"
    const val RADIO_HELP = "Elle t'entend, et ça l'attire."
    const val LAMP_BATTERY = "BATTERIE"
    const val LAMP_EMPTY = "LA BATTERIE EST VIDE"

    // ---- Carnet

    const val NOTEBOOK = "CARNET"
    const val NOTEBOOK_SIGNS = "Coche ce que tu as vu ou entendu"
    const val NOTEBOOK_RULE = "Chaque signe appartient à deux créatures sur trois."
    const val NOTEBOOK_GUESS = "Qu'est-ce que c'était ?"
    const val UNDECIDED = "Je ne sais pas"
    const val CONCLUDE = "CONCLURE L'ENQUÊTE"
    const val CONCLUDE_FIRST = "Choisis d'abord une réponse"
    const val SENDING = "ENVOI…"
    const val CONFIRM_TITLE = "Conclure l'enquête ?"
    const val CONFIRM_YES = "CONCLURE"
    const val CONFIRM_NO = "RELIRE LE CARNET"

    fun confirmBody(checked: Int, guess: Creature?): String {
        val signs = when (checked) {
            0 -> "Tu n'as coché aucun signe."
            1 -> "Tu as coché 1 signe."
            else -> "Tu as coché $checked signes."
        }
        return "$signs\nTa réponse : ${guess?.label ?: UNDECIDED}."
    }

    // ---- Récapitulatif

    const val RECAP = "L'ENQUÊTE EST BOUCLÉE"
    const val NOT_RANKED = "Enquête non classée"
    const val BACK_TO_MAP = "RETOUR À LA CARTE"

    fun verdict(v: Verdict): String = when (v.guess) {
        v.creature -> "Tu avais raison."
        null -> "Tu n'avais pas tranché. Maintenant, tu sais."
        else -> "C'était autre chose. Tu avais noté : ${v.guess.label}."
    }

    fun contacts(n: Int): String? = when {
        n <= 0 -> null
        n == 1 -> "Elle t'a traversé 1 fois."
        else -> "Elle t'a traversé $n fois."
    }

    /** Signes qui vont toujours ensemble : les deux désignent les mêmes créatures. */
    private val families = listOf(
        setOf(Ev.CAMERA, Ev.STEPS) to "Les pas et la caméra disent la même chose.",
        setOf(Ev.EMF5, Ev.LIGHT) to "L'EMF 5 et la lumière disent la même chose.",
        setOf(Ev.VOICE, Ev.COLD) to "La voix et le froid disent la même chose.",
    )

    /** La différence entre un vrai signe et son faux ami. */
    private fun lookalike(ev: Ev) = when (ev) {
        Ev.CAMERA -> "Sur la bande, seul un compteur qui recule compte : figé, ça ne suffit pas."
        Ev.EMF5 -> "L'EMF doit monter jusqu'à 5 : à 4, elle est proche, rien de plus."
        Ev.LIGHT -> "À la lumière, le vrai signe est un cri bref et aigu, pas un grognement sourd."
        Ev.VOICE -> "À la radio, une vraie voix traîne une voyelle : des souffles hachés ne comptent pas."
        Ev.COLD -> "Toutes refroidissent un peu : seul un froid sous zéro compte."
        Ev.STEPS -> "Les vrais pas sont lourds et réguliers : un craquement seul ne compte pas."
    }

    /** Une phrase utile pour la prochaine fois. */
    fun advice(v: Verdict): String {
        val truth = v.creature.evidences
        val supported = v.checked intersect v.shown intersect truth
        val wrong = Ev.entries.firstOrNull { it in v.checked && it !in truth }
        val missed = Ev.entries.firstOrNull { it in v.shown && it in truth && it !in v.checked }
        val conclusive = Creature.entries.count { it.evidences.containsAll(supported) } == 1
        return when {
            wrong != null -> lookalike(wrong)
            conclusive && v.guess == v.creature -> "Tes signes ne laissaient qu'elle. Beau travail."
            conclusive -> "Tes signes ne laissaient qu'elle : relis le tableau ligne par ligne."
            supported.size == 2 -> families.first { it.first == supported }.second +
                " Il fallait un signe d'une autre famille."
            missed != null -> "Un signe s'est produit sans que tu le coches : « ${missed.label} »."
            supported.size == 1 -> "Un signe seul laisse deux créatures. Un deuxième, d'une autre famille, peut suffire."
            else -> "Deux signes de familles différentes suffisent souvent à savoir."
        }
    }

    // ---- Classement

    const val RANKING = "CLASSEMENT"
    const val RANKING_RULE = "Total des 10 meilleures enquêtes de chacun."
    const val RANKING_LOADING = "Chargement…"
    const val RANKING_EMPTY = "Personne n'a encore conclu d'enquête. La première place est libre."
    const val RANKING_ERROR = "Le classement n'est pas joignable pour l'instant. Réessaie quand tu auras du réseau."
    const val RANKING_OFFLINE = "Le classement s'affichera quand tu auras du réseau."
}
