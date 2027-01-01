# Found Footage – Spécification de gameplay du MVP

Base : code au commit b127a08. Unités : mètres, secondes, m/s. « Immobile » = aucun pas depuis 1,5 s (`PlayerTracker.isMoving()` faux).

## 1. Diagnostic de la boucle actuelle

**La mission n'a pas de but.** On localise, on voit, puis rien : l'appli n'affiche ni carnet ni score, et n'appelle jamais `/notebook` ni `/leaderboard`. La seule fin est de quitter la zone.

**Stratégies dominantes ou dégénérées**

| Stratégie | Pourquoi elle gagne aujourd'hui |
|---|---|
| Filmer sans arrêt | Filmée, la créature se fige sans limite. La pâle ne saute même pas : risque nul. |
| EMF tout le temps | L'EMF donne direction et distance sur toute la zone ; aucun autre outil n'apporte d'information. |
| Ne pas bouger | La rouge et la noire viennent d'elles-mêmes ; marcher ne sert à rien. |
| Deviner tout de suite | Le barème du serveur donne 73 points en moyenne à qui répond au hasard après 5 s, 88 en cochant tous les indices. |
| Courir | Le serveur récompense la rapidité et la rouge (1,6 m/s) oblige à courir, la nuit, dehors. |

**Problèmes de lecture**
- Trois indices (lumière, froid, pas) n'appartiennent qu'à une créature : en voir un seul suffit.
- L'indice « caméra » ne veut rien dire : toutes les créatures sont visibles au caméscope.
- La couleur donne la réponse, même atténuée par le filtre.
- Le contact (hurlement de 1,9 s, visage plein cadre, disparition, compteur rouge « BANDE ENDOMMAGÉE ») se lit comme une mort.

**Bugs bloquants** (à corriger avant tout le reste)
1. `GhoulDirector.target()` renvoie toujours `null` en mission : `spawned` n'est mis à vrai que dans la branche non externe. En rencontre, l'EMF tombe donc à 0 et le niveau 5 est impossible.
2. `if (d > 35.0 …) outcome = "escaped"` : la créature démarre n'importe où à 20 m ou plus. Dans une zone de 40 m ou plus, la mission peut finir dès la première seconde avec « TU AS QUITTÉ LA ZONE ».
3. `CreatureSim` : une fois `activity == "observe"`, la pâle n'erre plus jamais, même en répit.
4. Les chasses de test comptent au classement, et une même zone garde la même créature pendant une heure : on peut rejouer une réponse connue.

## 2. Piliers

1. **Enquêter, pas survivre.** La peur vient de devoir rester près d'elle pour comprendre. On ne perd jamais.
2. **Un outil, un sens.** Sortir un outil, c'est renoncer aux autres. C'est le choix permanent.
3. **Elle est quelque part.** Elle a une position, des habitudes, un trajet. On marche téléphone baissé, à l'oreille ; on s'arrête pour regarder.

## 3. Boucles

**Instant (10-30 s)** : écouter les bips → marcher → s'arrêter → choisir un outil → tenir assez longtemps pour obtenir un signe → la voir ou l'entendre approcher → filmer, éclairer, reculer ou encaisser le contact.

**Mission (5-10 min)** : entrée → calme → 2 à 4 cycles *approche / manifestation / retrait* → carnet → verdict.

**Méta (entre missions)** : récapitulatif → ce qu'on a appris sur les créatures → classement → autre lieu. La progression est la connaissance du joueur ; aucun objet à débloquer.

## 4. Décisions

### D1 – Le contact remplace l'attaque : « elle te traverse »
**Règle.** À moins de 2,5 m, quand le contact est autorisé (D3) :
- 3 s avant : cœur qui s'emballe et souffle qui monte. C'est le signal pour réagir.
- Contact : souffle fort, une vibration de 250 ms, image tordue 0,7 s. Au caméscope, elle passe **à travers** l'objectif et continue ; elle ne s'arrête pas devant.
- L'outil en main grésille et ne lit plus rien pendant **5 s**. On peut en changer, mais le brouillage suit.
- Elle ressort **derrière le joueur**, continue en ligne droite et passe en RETRAIT (D3).
- Texte, 3 s : « Elle vient de te traverser. »

Aucun point perdu, aucun compteur, aucun écran, aucune téléportation, aucun indice effacé, mission jamais interrompue.

**Supprimer** : `catches`, « BANDE ENDOMMAGÉE », `OutcomeScreen(catches)`, `relocateFar` après contact, le hurlement de 1,9 s dans ce contexte, la position abaissée à −1,72 m.

**Pourquoi ça fait encore peur** : on sait qu'elle vient, on ne sait pas quand, et l'outil qui la montrait lâche pendant 5 s alors qu'elle est dans le dos.

*Écarté : une jauge de peur ou de santé mentale. À zéro, c'est une mort sous un autre nom.*

Fichiers : `HorrorScreen.kt` (`jumpscare` → `passThrough`), `HorrorAudio.kt` (souffle).

### D2 – Mission bornée, qui ne se termine que par le carnet
**Règle.**
- Départ de la créature dans la zone, entre **20 et 40 m** du joueur (petite zone : au plus loin possible).
- Son errance reste à 45 m ou moins du joueur, toujours dans la zone. Une zone de 300 m se joue donc comme une zone de 40 m.
- La distance ne termine plus jamais la mission.
- Le bouton **CARNET** est toujours disponible. Valider le carnet termine la mission.
- Hors de la zone de plus de **10 m** pendant **30 s** : « Tu t'éloignes du lieu », puis le carnet s'ouvre. Revenir avant annule.
- La bande dure **10 min**. À 8 min : « Il reste 2 minutes de bande ». À 10 min, le carnet s'ouvre : « La bande est pleine. Qu'as-tu vu ? »
- **QUITTER** demande confirmation et n'enregistre rien.

**Pourquoi.** Toutes les fins mènent au même endroit : conclure. Quitter tôt avec un bon carnet est un choix valable.

*Écarté : départ uniforme dans toute la zone. Dans un grand cimetière, on marcherait 200 m avant qu'il se passe quelque chose.*

Fichiers : `HorrorScreen.kt`, `CreatureSim.kt` (`relocateBetween(min, max)`, laisse), `server/app/main.py` (`random_point_in_zone` : ajouter une distance max de 40 m).

### D3 – Metteur en scène à quatre états
Nouveau fichier `MissionDirector.kt`, en Kotlin pur, sans Android, testable.

| État | Durée | Créature | Indices | Contact |
|---|---|---|---|---|
| CALME | 25 s (40 s à la 1re mission), une seule fois | erre | non | non |
| APPROCHE | jusqu'à d ≤ 10 m, 75 s max | va vers le joueur selon sa personnalité | non | non |
| MANIFESTATION | 50 s, prolongée jusqu'à 65 s si une lecture est en cours | reste entre 4 et 10 m | **oui** | oui, après 15 s |
| RETRAIT | 25 s | s'éloigne jusqu'à 18 m à 1,2 m/s | non | non |

RETRAIT revient à APPROCHE. Un cycle dure environ 2 min.

**Plafonds** : pas de contact avant 90 s de mission ; 1 par manifestation ; 75 s entre deux ; 4 par mission.

**Règle anti-camping** : si le joueur a fait moins de **12 pas** depuis le début du RETRAIT, l'APPROCHE s'arrête à 15 m et la créature rôde. Elle reprend dès que les 12 pas sont faits. À la 1re approche, les 12 pas se comptent depuis le début de mission.

**Secours à 75 s** : si les 12 pas sont faits mais que d > 10 m, la créature vient droit vers le joueur à sa vitesse max jusqu'à 9 m.

**Montée** : vitesse d'approche ×0,8 au cycle 1, ×1,0 au 2, ×1,1 ensuite. Volume des sons d'approche ×0,7 puis ×1,0.

**Pourquoi.** La tension a besoin de creux. Les retraits donnent le temps de réfléchir, de marcher et d'ouvrir le carnet.

**Ordre à chaque pas de 0,1 s** : état, puis créature, puis contact, puis indices, puis indications.

Fichiers : `MissionDirector.kt` (nouveau), `CreatureSim.kt` (reçoit un ordre : errer, approcher, tenir, traverser, se retirer).

### D4 – Cinq outils, ou les mains vides
Barre de 5 icônes : CAMÉSCOPE, EMF, LAMPE, RADIO, THERMO. Toucher l'outil en main le range. Changer d'outil prend **0,8 s** sans lecture.

| Outil | Il donne | Il coûte | Parade de la créature |
|---|---|---|---|
| Caméscope | la voir, la figer (D6), l'indice caméra | aucune mesure pendant ce temps | emprise limitée à 6 s |
| EMF | direction et distance, seul outil lisible à l'oreille en marchant ; EMF 5 | rien ne la retient | portée 45 m ; ne prouve rien sous le niveau 5 |
| Lampe | fait réagir, repousse certaines créatures | 45 s de batterie pour toute la mission ; repousser met fin à la manifestation | sans effet sur la noire |
| Radio | l'attire, et la fait parler | l'attire : avance le contact | silence, ou mots hachés trompeurs |
| Thermo | froid, sans viser | lent (5 s), ne dit pas où elle est | toutes refroidissent un peu |
| Mains vides | entendre les pas | aucune mesure, aucune défense | elle s'arrête dès qu'on bouge |

Les mains vides deviennent un vrai choix : tous les outils font du bruit et masquent les pas.

**Détails**
- **EMF** : formule actuelle, portée fixe de 45 m en déplacement, 12 m en rencontre. Plafond au niveau 4 sauf indice.
- **Lampe** : vraie lampe du téléphone. Éteinte d'elle-même à 0 s de batterie.
- **Radio** : bouton « POSER UNE QUESTION », une fois toutes les 8 s. Hors manifestation et hors CALME, chaque question rapproche la créature de 5 m (APPROCHE seulement, dans le respect de la règle des 12 pas). En manifestation, elle avance le contact possible de 5 s.
- **Thermo** : ambiante tirée entre 9 et 14 °C. Inertie : 63 % de l'écart en 3 s.

*Écarté : caméscope + EMF seuls. Quatre indices sur six resteraient inobservables, donc pas de déduction.*

Fichiers : `Tools.kt`, `HorrorScreen.kt`, `HorrorAudio.kt`, `FootageCamera.kt` (garder l'objet `Camera` renvoyé par `bindToLifecycle` pour `cameraControl.enableTorch` ; rallumer après chaque rebranchement).

### D5 – Six indices, deux créatures par indice
**Table de vérité** (à remplacer dans `CREATURES`, côté serveur et `Behavior`/secours hors ligne)

| Indice | Pâle | Rouge | Noire | Le voir exclut |
|---|---|---|---|---|
| Caméra (`camera`) | ✔ | – | ✔ | rouge |
| Pas (`steps`) | ✔ | – | ✔ | rouge |
| EMF 5 (`emf5`) | ✔ | ✔ | – | noire |
| Lumière (`light`) | ✔ | ✔ | – | noire |
| Voix (`voice`) | – | ✔ | ✔ | pâle |
| Froid (`cold`) | – | ✔ | ✔ | pâle |

Vérifié par script : aucun indice seul n'identifie ; 4 paires sur 6 concluent pour chaque créature, les 2 autres ne font que confirmer ; 3 indices justes concluent toujours.

**Comment chaque indice s'observe.** Toujours en MANIFESTATION, en rencontre, immobile, hors brouillage.

| Indice | Geste | Si la créature l'a | Si elle ne l'a pas (faux ami) |
|---|---|---|---|
| Caméra | la cadrer 3 s cumulées, d ≤ 10 | le compteur de la bande **recule** 4 s | le compteur se fige ou saute, il ne recule pas |
| EMF 5 | viser à ±30°, d ≤ 7, 2 s | niveau 5 pendant 3 s | plafonne à 4 |
| Lumière | éclairer à ±25°, d ≤ 10, 1,5 s | cri bref, la lampe vacille 3 fois, elle recule de 6 m puis RETRAIT | grognement sourd : elle est dans le faisceau, sans réagir |
| Voix | poser une question, d ≤ 12 | un mot traînant répond en 1,5 à 4 s ; 60 % à la 1re question, 100 % à la 2e | souffles hachés, sans voyelle |
| Froid | thermo en main 5 s, d ≤ 8 | descend **sous 0 °C** (−1 à −5) | descend entre 2 et 5 °C |
| Pas | mains vides, immobile 4 s, d ≤ 14 | 4 à 6 pas lourds et réguliers | un craquement isolé |

**Erreurs possibles mais honnêtes** : le faux ami est toujours distinguable si on sait quoi chercher. Ne rien obtenir ne prouve rien tant que les conditions ne sont pas tenues. L'appli ne dit jamais « indice trouvé ».

**Anti-malchance** : chaque signe se répète à volonté si on refait le geste (8 s minimum entre deux signes identiques). Aucun hasard, sauf la 1re question à la radio.

**Journal interne** : l'appli note dans `shown` les vrais signes effectivement joués ; ils servent au score, pas à l'affichage.

Fichiers : `EvidenceModel.kt` (nouveau, Kotlin pur), `FootageOverlay.kt` (temps de bande fourni par la mission au lieu de `start` local, qui repart à zéro à chaque sortie du caméscope), `main.py`.

### D6 – Filmer la retient 6 s, pas plus
**Règle.** Emprise de 6 s, consommée quand elle est cadrée, rechargée de 1 s par seconde hors cadre. À 0, l'image sature et elle bouge de nouveau, même filmée, jusqu'à ce que l'emprise remonte à 3 s. Affichage : les barres « SP ▮▮▯ » déjà présentes. Les « sauts » dans les glitchs disparaissent.

Filmer pendant le signal de 3 s **annule** le contact s'il reste au moins 2 s d'emprise. Faire 4 pas l'annule aussi. La lampe l’annule pour la pâle et la rouge. Un contact annulé est repoussé de 15 s ; la manifestation continue (sauf lampe).

**Pourquoi.** Filmer reste la défense, mais ne remplace plus l'enquête.

Fichiers : `CreatureSim.kt`, `FootageOverlay.kt`.

### D7 – Trois personnalités, à vitesse de marche, sans couleur révélatrice
| | Vitesse max | Approche | En manifestation |
|---|---|---|---|
| Pâle | 0,7 | par le dos ; s'arrête à 8 m si on la regarde | tient 6 à 10 m ; contact seulement dans le dos (> 110°) |
| Rouge | **1,1** (était 1,6) | tout droit, par à-coups : 4 s d'avance, 2 s d'arrêt | tient 4 à 7 m et tourne autour |
| Noire | 0,5 | tout droit, sans pause | avance lentement jusqu'à 4 m |

1,1 m/s est plus lent qu'un marcheur : **on n'a jamais besoin de courir**. Le retrait à 1,2 m/s fait exception, mais elle s'éloigne.

**Teinte neutre identique pendant la mission** (celle de la pâle). La vraie couleur et le nom apparaissent au récapitulatif. Le comportement reste un indice informel, jamais noté.

*Écarté : garder les couleurs en jeu. On lirait la réponse à l'écran dès la première image.*

Fichiers : `main.py`, `HorrorScreen.kt` (`tintSkin`).

### D8 – Le carnet
**Règle.** Ouvrable à tout moment ; il coupe l'outil en main mais ne met pas la mission en pause. Une page :
1. six lignes à cocher, à la main ;
2. la table de D5, toujours visible (c'est l'aide à la déduction) ;
3. quatre choix : Pâle, Rouge, Noire, **Je ne sais pas** ;
4. « CONCLURE L'ENQUÊTE », avec une confirmation.

L'appli ne grise pas les créatures exclues : c'est au joueur de raisonner.

**Envoi** : `guess`, `evidences` (cochés), `shown`, `film_s`, `contacts`. Hors ligne ou en test : verdict calculé sur le téléphone, « enquête non classée ».

Fichiers : `NotebookScreen.kt` (nouveau), `Api.kt`, `main.py` (`guess: "unknown"` accepté ; champs nouveaux facultatifs).

### D9 – Score sur 180
```
étayés  = cochés ∩ montrés ∩ vrais
faux    = cochés qui ne sont pas vrais
preuves = max(0, 15 × min(4, étayés) − 10 × faux)
identification = 40 si la créature est juste, + 60 si les étayés n'admettent qu'elle
film    = 2 points par seconde cadrée à 10 m ou moins, 20 max
score   = preuves + identification + film
```
Pas de bonus de vitesse, pas de bonus de survie, aucun malus de contact.

| Partie | Score |
|---|---|
| Réponse au hasard, tout de suite | 13 en moyenne |
| Tout cocher, réponse au hasard | 13 en moyenne |
| Campeur (pas seuls) | 37 en moyenne au mieux |
| EMF seul, en déduisant même l'absence | 37 en moyenne |
| Caméscope seul, film au max | 57 en moyenne |
| Mauvaise créature, 2 indices justes, 10 points de film | 40 |
| Bonne créature, 2 indices étayés, 1 faux, 10 points de film | 70 ou 130 selon que les deux concluent |
| 2 indices concluants, 8 points de film | 138 |
| 3 indices, 14 points de film | 159 |
| Enquête complète | 180 |

**Classement** : somme des **10 meilleures** enquêtes de chaque joueur. Une seule enquête classée par joueur, par zone et par heure. Les tests ne comptent pas (colonne `test` dans `hunts`). À égalité : moins d'enquêtes d'abord, puis ordre alphabétique du pseudo.

*Écarté : somme de toutes les missions. Elle récompense le nombre de sorties, pas la qualité.*

Fichier : `main.py` (`score_notebook`, `leaderboard`, migration).

### D10 – Marcher téléphone baissé
**Règle.**
- En marche, l'écran s'assombrit à 25 % avec « Regarde où tu marches ». Les bips EMF continuent.
- Aucun indice ne se lit en marchant.
- Au-delà de **2,2 m/s** : tous les outils se taisent, « Ralentis », et la créature ne s'approche plus pendant 10 s. Courir n'apporte rien.
- Aucun clignotement plein écran au-dessus de 3 par seconde. Le flash blanc/rouge aléatoire de `FootageOverlay` (glitch > 0,85) doit être remplacé par des barres.

Fichiers : `HorrorScreen.kt`, `FootageOverlay.kt`.

### D11 – Ce qu'on dit au joueur, et quand
**Première mission** (une indication à la fois, 6 s, jamais répétée) :
1. Entrée : « Quelque chose est ici. Ça ne peut pas te blesser. Découvre ce que c'est. »
2. CALME : « Sors l'EMF, baisse le téléphone et suis les bips. »
3. d ≤ 12 : « Elle est proche. Arrête-toi. »
4. 1re manifestation : « Le caméscope te la montre. Les autres outils te disent ce qu'elle est. »
5. 1er signal de contact : « Filme-la, ou éloigne-toi. »
6. 1er retrait : « Elle s'éloigne. Ouvre le carnet. »

**Indications de secours**, 1 toutes les 90 s au plus :
- 60 s sans les 12 pas : « Elle ne viendra pas tant que tu restes là. Marche un peu. »
- Une manifestation entière sans nouveau signe : « Tu n'as pas encore essayé : *outil jamais sorti* ». Jamais un outil qui donnerait la réponse : on choisit le premier non utilisé, dans l'ordre de la barre.

**Récapitulatif**
- Nom et couleur de la créature, « Tu avais raison » ou « C'était autre chose ».
- Six lignes : ce que tu as coché / ce qui s'est vraiment produit / ce qu'elle possède.
- Détail du score, ligne par ligne.
- Une phrase utile, par exemple : « Les pas et la caméra disent la même chose. Il fallait un indice d'une autre famille. »
- « Elle t'a traversé 2 fois. » Ton neutre, sans point.
- Dix premiers du classement, puis « Retour à la carte ».

Fichiers : `HintSystem` dans `MissionDirector.kt`, `NotebookScreen.kt`, `Texts.kt` (toutes les phrases de mission au même endroit).

### D12 – Réglages sur le serveur, équilibre vérifié par robots
Les nombres de la section 5 sont renvoyés par `POST /api/hunts` dans un objet `tuning`, avec les mêmes valeurs par défaut dans l'appli. Les robots de la section 7 tournent à chaque compilation.

## 5. Réglages

| Clé | Défaut | Clé | Défaut |
|---|---|---|---|
| start_min / start_max | 20 / 40 m | leash | 45 m |
| calm / calm_first | 25 / 40 s | approach_max | 75 s |
| manifest / manifest_max | 50 / 65 s | retreat | 25 s |
| retreat_dist / retreat_speed | 18 m / 1,2 | approach_hold | 15 m |
| min_steps | 12 | near | 10 m |
| encounter_leave | 14 m | contact_dist | 2,5 m |
| contact_first | 90 s | contact_gap | 75 s |
| contact_after | 15 s | contact_max | 4 |
| telegraph | 3 s | jam | 5 s |
| hold_max / hold_back | 6 / 3 s | switch_time | 0,8 s |
| emf_reach | 45 m, partout (12 m en rencontre écarté : l'EMF semblait dire qu'elle partait) | battery | 45 s |
| question_cd | 8 s | voice_first | 0,6 |
| approach_min | 50 s (ajouté après simulation) | min_move | 6 m (ajouté après relecture) |
| tape / tape_warn | 600 / 480 s | exit_margin / exit_time | 10 m / 30 s |
| run_speed | 2,2 | hint_gap | 90 s |

La rencontre commence à d ≤ 10 m, joueur immobile, et s'arrête à 4 pas ou à d > 14 m.

## 6. Hors MVP, volontairement
Jauge de peur ou de vie ; objets, monnaie, boutique ; niveaux et arbre de compétences ; difficulté réglable ; défi du jour ; nouvelles créatures et modèles ; voix enregistrées par le groupe (la radio est prête à les recevoir) ; multijoueur synchronisé ; exorcisme ou capture ; photos exportées ; dialogues ; comportements différents selon le type de lieu ; météo et heure ; ARCore.

## 7. Tests
Simulation pure Kotlin : `MissionDirector` + `CreatureSim` + `EvidenceModel` + score, pas de 0,1 s, zone ronde de 40 m, 300 graines × 3 créatures par robot. Bruit de position : 3 m.

| Robot | Comportement |
|---|---|
| Enquêteur | suit l'EMF, s'arrête, essaie les outils à tour de rôle, conclut à 3 indices |
| Devineur | conclut à 5 s, au hasard |
| Campeur | immobile, change d'outil toutes les 20 s, conclut à 10 min |
| EMF seul | suit l'EMF, ne change jamais |
| Caméraman | caméscope dès la rencontre |
| Maladroit | comme l'enquêteur, mais prend un faux ami pour vrai 20 % du temps |

**Critères**
1. Aucune mission interrompue autrement que par le carnet, la sortie de zone ou la fin de bande.
2. La créature ne sort jamais de la zone et ne dépasse jamais 1,2 m/s (hors traversée).
3. Plafonds de contact respectés ; jamais de contact sans 3 s de signal.
4. Enquêteur : ≥ 90 % de bonnes réponses, score médian ≥ 130, durée médiane entre 4 et 9 min.
5. Devineur, campeur, EMF seul : moyenne < 45. Caméraman : < 65.
6. Maladroit : 55 à 90 % de bonnes réponses.
7. Chaque indice possédé est obtenu en moins de 3 manifestations par un robot qui fait le bon geste, dans 95 % des cas.
8. Première manifestation avant 2 min 30 pour l'enquêteur, dans 95 % des cas.
9. Écart de réussite entre créatures ≤ 10 points.
10. Zones de 15 m et de 300 m : mêmes critères 1 à 4, sauf la durée.

Côté serveur : table de D5 (chaque indice chez exactement 2 créatures), exemples de score de D9, `unknown`, test non classé, une enquête classée par zone et par heure, base existante migrée.

**Terrain** : 3 joueurs, 2 missions chacun. Réussi si chacun peut dire sans aide ce qu'il cherchait, si personne ne parle de mort ou de défaite, et si au moins 2 sur 3 veulent recommencer.
