# Found Footage 👁️

Jeu Android d'enquête paranormale en extérieur. Tu marches jusqu'à un lieu réel, quelque chose s'y manifeste,
et tu as dix minutes de bande pour comprendre ce que c'est. Elle ne peut pas te faire de mal.

- **Cinq outils, un seul en main à la fois** : caméscope, EMF, lampe, radio, thermomètre. Ou les mains vides, pour écouter.
- **Six signes, trois créatures** : chaque signe appartient à deux créatures sur trois. Il faut en croiser plusieurs.
- **Le carnet** termine l'enquête : tu coches, tu déduis, tu conclus. Score sur 180 et classement.

Règles complètes : [docs/game-design.md](docs/game-design.md). Concepts passés en revue : [docs/audit-concepts.tsv](docs/audit-concepts.tsv).

## Installer sur le téléphone

Télécharger le dernier APK : **[ar-perso.apk](../../releases/latest/download/ar-perso.apk)**, l'ouvrir et autoriser
l'installation d'applications inconnues. Chaque push de l'appli sur `main` publie une nouvelle version.

## Version iPhone

Apple impose d'installer le fichier depuis un ordinateur : voir [ios/INSTALLER.md](ios/INSTALLER.md).
Détails techniques : [ios/README.md](ios/README.md).

## Technique

- Appli : Kotlin, Jetpack Compose, CameraX, [SceneView](https://github.com/SceneView/sceneview-android) 2.2.1. Sans ARCore :
  gyroscope pour l'image, podomètre, boussole et GPS pour la position.
- Règles du jeu en Kotlin pur (`Mission.kt` et voisins), vérifiées par des robots qui jouent des centaines d'enquêtes à
  chaque compilation (`BotSimulationTest`).
- Serveur : FastAPI + SQLite dans `server/` (zones, enquêtes, classement, réglages, page admin). Tests : `cd server && pytest`.
- Modèle 3D et sons générés par le code (`tools/`, `HorrorAudio.kt`).
