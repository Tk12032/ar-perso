# Contrat entre modules (MVP enquête)

Règles du jeu : `docs/game-design.md`. Types partagés : `MissionTypes.kt` (ne pas modifier sans prévenir).

## Logique (`Mission.kt`, `MissionDirector.kt`, `CreatureSim.kt`, `EvidenceModel.kt`, `Scoring.kt`) – Kotlin pur
- `class Mission(creature: Creature, behavior: Behavior, tuning: Tuning, inZone: (Vec) -> Boolean, zoneRadius: Double, player: Vec, firstMission: Boolean, start: Vec? = null, immediate: Boolean = false, rnd: Random = Random.Default)`
  - `fun tick(input: MissionInput): List<MissionEvent>` ; `val state: MissionState`
  - `start` = point proposé par le serveur ; replacé entre start_min et start_max s'il ne convient pas.
  - `immediate` (bouton de test « Apparition maintenant ») : créature à 5 m devant, MANIFESTATION tout de suite.
  - `inZone` / `zoneRadius` : zone centrée sur (0, 0), en mètres (est, nord).
- `object Scoring { fun score(creature, guess: Creature?, checked: Set<Ev>, shown: Set<Ev>, filmSeconds: Double, contacts: Int, ranked: Boolean, note: String?): Verdict }` – mêmes formules que le serveur.

## Écrans
- `ToolBar(current: Tool, battery: Double, onSelect: (Tool) -> Unit, modifier)`
- `EmfScreen(level: Int, jammed: Boolean)` · `ThermoScreen(temperature: Double, jammed: Boolean)`
- `RadioScreen(ready: Double, jammed: Boolean, onAsk: () -> Unit)` · `LampOverlay(battery: Double, jammed: Boolean)`
- `FootageOverlay(glitch: () -> Float, tapeSeconds: Double, hold: Double, jammed: Boolean, modifier)`
- `WalkingVeil(tooFast: Boolean)` (écran assombri en marche)
- `HintBanner(text: String?)`
- `NotebookScreen(checked: Set<Ev>, guess: Creature?, undecided: Boolean, forced: String?, sending: Boolean, onToggle: (Ev) -> Unit, onGuess: (Creature?) -> Unit, onConclude: () -> Unit, onClose: () -> Unit)` – `onGuess(null)` = « Je ne sais pas » ; `forced` = raison affichée quand le carnet s'ouvre seul (alors pas de bouton fermer)
- `RecapScreen(verdict: Verdict, ranking: List<RankRow>, onExit: () -> Unit)`
- `LeaderboardScreen(rows: List<RankRow>?, error: String?, onClose: () -> Unit)`
- `object Texts` : toutes les phrases de mission, dont `hint(id: HintId, tool: Tool?): String`

## Sons (`HorrorAudio`) – synthétisés
Fonctions ponctuelles : `telegraph(volume)`, `telegraphStop()`, `passThrough()`, `steps()`, `crack()`, `voiceWord()`, `voiceChopped()`, `growl()`, `cry()`, `glitch()`.
Sons continus (variables) : `staticOn`, `radioOn`, `jamOn`, `beepInterval`, `beepPitch`, `heartbeatInterval`, `heartbeatVolume`, `muted`. `scream()` disparaît.

## Caméra (`FootageCameraView`)
`var torch: Boolean` – vraie lampe via `cameraControl`, rallumée après chaque rebranchement.

## Serveur
- `POST /api/hunts` : réponse existante + `"tuning": {...}` (clés snake_case de `Tuning.from`).
- `POST /api/hunts/{id}/notebook` : corps `{guess: "pale|red|black|unknown", evidences: [...], shown: [...], film_s: number, contacts: int}` (champs nouveaux facultatifs).
  Réponse : `{score, proof, ident, film, creature, correct, truth, ranked, note}`.
- `GET /api/leaderboard?limit=` : `{players: [{pseudo, total, hunts, identified}]}` (10 meilleures enquêtes).
