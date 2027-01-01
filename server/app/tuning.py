"""Réglages de jeu modifiables depuis la page admin (docs/game-design.md, section 5).

Clés et valeurs par défaut identiques à Tuning.from dans MissionTypes.kt. Seules les valeurs changées
sont en base (table tuning) : une nouvelle valeur par défaut s'applique donc à tout ce qui n'a pas été touché.
"""
from typing import NamedTuple


class Setting(NamedTuple):
    key: str
    label: str
    unit: str
    default: float | int | bool  # le type du défaut est le type du réglage
    min: float = 0
    max: float = 1
    step: float = 1


GROUPS = [
    ("Départ et déplacements", [
        Setting("start_min", "Distance de départ minimale", "m", 20.0, 5, 100),
        Setting("start_max", "Distance de départ maximale", "m", 40.0, 10, 150),
        Setting("leash", "Éloignement maximal du joueur", "m", 45.0, 20, 200),
        Setting("run_speed", "Vitesse jugée trop rapide (« Ralentis »)", "m/s", 2.2, 1.5, 3, 0.1),
    ]),
    ("Rythme de la mission", [
        Setting("calm", "Durée du calme au début", "s", 25.0, 0, 180),
        Setting("calm_first", "Calme à la toute première mission", "s", 40.0, 0, 240),
        Setting("approach_min", "Durée minimale de l'approche", "s", 50.0, 0, 240),
        Setting("approach_max", "Durée maximale de l'approche", "s", 75.0, 20, 300),
        Setting("manifest", "Durée d'une manifestation", "s", 50.0, 15, 300),
        Setting("manifest_max", "Manifestation prolongée, au plus", "s", 65.0, 15, 360),
        Setting("retreat", "Durée du retrait", "s", 25.0, 5, 180),
        Setting("retreat_dist", "Distance du retrait", "m", 18.0, 10, 60),
        Setting("retreat_speed", "Vitesse du retrait", "m/s", 1.2, 0.3, 1.5, 0.1),
        Setting("min_steps", "Pas à faire pour qu'elle revienne", "pas", 12, 0, 100),
        Setting("approach_hold", "Elle attend à cette distance sans ces pas", "m", 15.0, 8, 45),
    ]),
    ("Rencontre", [
        Setting("near", "Début de la rencontre", "m", 10.0, 4, 20, 0.5),
        Setting("encounter_leave", "Fin de la rencontre", "m", 14.0, 5, 40, 0.5),
    ]),
    ("Contact (elle te traverse)", [
        Setting("contact_dist", "Distance du contact", "m", 2.5, 1, 6, 0.1),
        Setting("contact_first", "Aucun contact avant", "s", 90.0, 0, 600),
        Setting("contact_after", "Délai après le début d'une manifestation", "s", 15.0, 3, 120),
        Setting("contact_gap", "Délai entre deux contacts", "s", 75.0, 10, 600),
        Setting("contact_max", "Contacts par mission, au plus", "fois", 4, 0, 20),
        Setting("telegraph", "Signal avant le contact", "s", 3.0, 3, 10, 0.5),
        Setting("jam", "Brouillage des outils ensuite", "s", 5.0, 0, 30, 0.5),
    ]),
    ("Outils", [
        Setting("switch_time", "Changement d'outil", "s", 0.8, 0, 5, 0.1),
        Setting("hold_max", "Caméscope : emprise complète", "s", 6.0, 1, 30, 0.5),
        Setting("hold_back", "Caméscope : emprise qui la fige de nouveau", "s", 3.0, 0.5, 30, 0.5),
        Setting("emf_reach", "EMF : portée en marchant", "m", 45.0, 10, 200),
        Setting("emf_reach_near", "EMF : portée en rencontre", "m", 12.0, 5, 60),
        Setting("battery", "Lampe : batterie pour la mission", "s", 45.0, 5, 600),
        Setting("question_cd", "Radio : délai entre deux questions", "s", 8.0, 2, 60),
        Setting("voice_first", "Radio : chance de réponse à la 1re question", "0 à 1", 0.6, 0, 1, 0.05),
    ]),
    ("Fin de mission", [
        Setting("tape", "Durée de la bande", "s", 600.0, 120, 3600, 10),
        Setting("tape_warn", "Annonce de fin de bande à", "s", 480.0, 60, 3590, 10),
        Setting("exit_margin", "Marge autour de la zone", "m", 10.0, 0, 100),
        Setting("exit_time", "Temps hors zone avant le carnet", "s", 30.0, 5, 300),
    ]),
    ("Affichage", [
        Setting("hint_gap", "Délai entre deux indications", "s", 90.0, 10, 600),
        Setting("neutral_tint", "Même teinte pour toutes (sinon la couleur donne la réponse)", "", True),
    ]),
]
SETTINGS = {s.key: s for _, items in GROUPS for s in items}
DEFAULTS = {k: s.default for k, s in SETTINGS.items()}

# Couples qui n'ont de sens que dans cet ordre : (plus petit, plus grand, égalité permise).
ORDER = [
    ("start_min", "start_max", False), ("start_max", "leash", True), ("manifest", "manifest_max", True),
    ("approach_min", "approach_max", False), ("near", "encounter_leave", False), ("near", "approach_hold", False), ("near", "retreat_dist", False),
    ("contact_dist", "near", False), ("telegraph", "contact_after", True), ("contact_after", "manifest_max", False),
    ("hold_back", "hold_max", True), ("emf_reach_near", "emf_reach", True), ("tape_warn", "tape", False),
]


def _fr(x) -> str:
    return f"{x:g}".replace(".", ",")


def parse(key: str, value):
    """Valeur convertie dans le type du réglage ; ValueError avec un message en français sinon."""
    s = SETTINGS.get(key)
    if s is None:
        raise ValueError(f"Réglage inconnu : {key[:40]}")
    if isinstance(s.default, bool):
        if not isinstance(value, bool):
            raise ValueError(f"{s.label} : oui ou non attendu")
        return value
    if isinstance(value, bool) or not isinstance(value, (int, float)) or value != value:
        raise ValueError(f"{s.label} : nombre attendu")
    if not s.min <= value <= s.max:
        raise ValueError(f"{s.label} : entre {_fr(s.min)} et {_fr(s.max)} {s.unit}")
    if isinstance(s.default, int):
        if value != int(value):
            raise ValueError(f"{s.label} : nombre entier attendu")
        return int(value)
    return float(value)


def load(con) -> dict:
    """Réglages en vigueur. Une valeur en base devenue inconnue ou hors limites est ignorée."""
    values = dict(DEFAULTS)
    for key, raw in con.execute("SELECT key, value FROM tuning"):
        try:
            values[key] = parse(key, bool(raw) if isinstance(DEFAULTS.get(key), bool) else raw)
        except ValueError:
            pass
    return values


def save(con, changes: dict) -> None:
    """Enregistre tout ou rien. None = remettre ce réglage par défaut."""
    errors, values = [], load(con)
    for key, value in changes.items():
        try:
            values[key] = DEFAULTS[key] if value is None and key in DEFAULTS else parse(key, value)
        except ValueError as e:
            errors.append(str(e))
    if not errors:
        for low, high, equal in ORDER:
            if values[low] > values[high] or (values[low] == values[high] and not equal):
                errors.append(f"« {SETTINGS[low].label} » ({_fr(values[low])}) doit être "
                              f"{'au plus égal' if equal else 'inférieur'} à « {SETTINGS[high].label} » "
                              f"({_fr(values[high])})")
    if errors:
        raise ValueError(". ".join(errors[:5]))
    for key in changes:
        if values[key] == DEFAULTS[key]:
            con.execute("DELETE FROM tuning WHERE key = ?", (key,))
        else:
            con.execute("INSERT OR REPLACE INTO tuning (key, value) VALUES (?, ?)", (key, float(values[key])))


def describe(con) -> dict:
    """Tout ce qu'il faut à la page admin pour dessiner le formulaire."""
    values = load(con)
    return {"groups": [{"title": title, "settings": [
        {**s._asdict(), "value": values[s.key],
         "type": "bool" if isinstance(s.default, bool) else "int" if isinstance(s.default, int) else "float"}
        for s in items]} for title, items in GROUPS]}
