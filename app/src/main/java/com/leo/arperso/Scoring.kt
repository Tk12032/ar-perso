package com.leo.arperso

/** Le score d'une enquête, sur 180 (D9). Mêmes formules que le serveur. */
object Scoring {
    const val MAX = 180

    fun score(
        creature: Creature, guess: Creature?, checked: Set<Ev>, shown: Set<Ev>,
        filmSeconds: Double, contacts: Int, ranked: Boolean, note: String? = null,
    ): Verdict {
        val truth = creature.evidences
        // Un indice n'est étayé que s'il est coché, vrai, et s'il s'est réellement produit devant le joueur.
        val backed = checked intersect shown intersect truth
        val wrong = checked - truth
        val proof = maxOf(0, 15 * minOf(4, backed.size) - 10 * wrong.size)
        val ident = if (guess != creature) 0 else 40 + if (candidates(backed) == listOf(creature)) 60 else 0
        // Le petit epsilon évite de perdre un point à cause de la somme de pas de 0,1 s.
        val film = (2 * filmSeconds.coerceIn(0.0, 10.0) + 1e-6).toInt()
        return Verdict(
            score = proof + ident + film, proofPoints = proof, identPoints = ident, filmPoints = film,
            creature = creature, guess = guess, checked = checked, shown = shown,
            contacts = contacts, ranked = ranked, note = note,
        )
    }

    /** Les créatures qui possèdent tous ces indices. */
    fun candidates(evidences: Set<Ev>): List<Creature> = Creature.entries.filter { it.evidences.containsAll(evidences) }
}
