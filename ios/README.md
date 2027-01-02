# Version iPhone

Le jeu n'est pas réécrit : ce dossier compile **les mêmes fichiers Kotlin que l'appli Android** (`app/src/main/java`) avec
Kotlin Multiplatform et Compose Multiplatform. Une règle, un texte ou un écran changé côté Android change donc aussi ici.

| Dossier | Contenu |
|---|---|
| `compat/` | Petits remplaçants des classes Android, SceneView et org.json que le jeu utilise |
| `compat-native/` | Remplaçants des classes Java (format, HTTP, fils…) |
| `native/` | Liens Kotlin vers iOS : réglages, sortie son, vues |
| `app/` | Partie Swift : caméra et effet caméscope, scène 3D (SceneKit + GLTFKit2), capteurs, GPS, carte |
| `preview/` | `./gradlew preview` dessine quelques écrans sans Mac |

Si le code Android se sert d'une nouvelle classe Android, la compilation iPhone échoue en nommant ce qui manque : il faut
l'ajouter dans `compat/`. Seuls `MainActivity.kt`, `ZoneMap.kt` et `FootageCamera.kt` ont une version iPhone à part.

Pas besoin de Mac : GitHub compile `found-footage.ipa` à chaque push (`.github/workflows/ios.yml`). Le fichier n'est pas
signé, car chaque joueur le signe avec son identifiant Apple : voir [INSTALLER.md](INSTALLER.md).
