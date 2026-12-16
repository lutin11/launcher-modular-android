# Contexte du projet — Launcher Modular (Android)

**À maintenir à jour** après chaque grosse fonctionnalité ou changement
d'architecture. Carte du projet ; le détail vit dans `docs/`.

## Quoi

Lanceur d'applications Android natif (Kotlin + Jetpack Compose) inspiré de
Launcher Modular pour Ubuntu Touch. Il affiche des « pages » que
l'utilisateur ajoute, déplace et retire : accueil, horloge, notes, todo,
calendrier, médias locaux, RSS, TV, Kodi, etc. Public : utilisateurs Android
8.0+ ; l'interface est en français et en anglais.

## Documentation et sources de vérité

- `docs/README.md` : index de la documentation.
- `docs/ARCHITECTURE.md` : architecture de référence (modules, pages,
  persistance, sécurité, build, conventions). **Faire foi** en cas de doute.
- `docs/work/<fonctionnalité>/` : spécifications, design, tâches et
  avancement d'un chantier.
- `PROGRESS.md` : reprise en cas d'interruption, actions restantes.
- `README.md` : présentation utilisateur et build.
- `ANGENTS.md` : consignes de développement du dépôt.

Ne pas dupliquer ici ce qui est déjà dans `docs/ARCHITECTURE.md` : y renvoyer.

## Arborescence

```
app/src/main/java/org/launchermodular/
├── MainActivity.kt, LauncherApplication.kt   point d'entrée, application
├── LauncherApp.kt, LauncherViewModel.kt      pager, page bar, liste des pages
├── DefaultLauncher.kt, NotificationListener.kt
├── AppLog.kt
├── data/    stores, clients réseau, caches, modèles, sauvegarde
└── ui/      écrans Compose, widgets, dialogues, thème
app/src/main/res/values{,-fr}/strings.xml     chaînes EN et FR
app/src/test/java/...                          tests JVM (JUnit 4, Robolectric)
docs/                                          documentation
fastlane/, fdroid/                             métadonnées de publication
```

## Flux principal

`MainActivity` choisit l'onboarding ou `LauncherApp`. `LauncherViewModel`
fournit la liste ordonnée de `PageId` (type + instance) et la persiste.
Chaque page est un Composable ; ses réglages propres sont stockés par
identifiant d'instance. Les pages migrées prennent un ViewModel construit
depuis `AppContainer`, exposent un `StateFlow<UiState>` et délèguent les
accès données à un repository testable.

## Packages et conventions

- `data/` : aucune dépendance à Compose, sauf les modèles observables des
  ViewModels ; un store = un fichier `SharedPreferences`, une clé préfixée
  `launcher_`.
- `ui/` : Compose Material 3, textes via `R.string`, cibles tactiles 48 dp,
  `contentDescription` pour les icônes-actions.
- `AppContainer` : injection manuelle, entrées `lazy`, une instance par
  store/client/cache. Aucun écran ne construit son store dans la
  composition (`appContainer(context).<store>`).
- Migration : un ancien format de préférence est relu une fois puis réécrit
  au nouveau format ; conserver le store historique tant que la migration
  existe.
- Tests : un test par comportement, KDoc « quoi / comment / attendu /
  pourquoi », données dédiées dans la classe de test.
- Documentation : fichiers Markdown ≤ 80 caractères par ligne, sauf
  tableaux, URL et blocs de code.

## Dépendances externes

Kotlin, Jetpack Compose (BOM), Material 3, lifecycle/ViewModel, OkHttp
(WebDAV/CalDAV, JSON-RPC), JUnit 4 + Robolectric + MockWebServer en test.
Absents volontairement : Hilt/KSP (démarrage rapide, build simple), NDK,
bibliothèque de tests de coroutines (`kotlinx-coroutines-test`), framework
Compose UI en test versionné.

## Licence

GPL-3.0-or-later (`LICENSE`). Les fichiers source existants n'ont pas d'en-tête de
licence : ne pas en ajouter sans décision explicite.

## Build, tests, contrôles

```bash
./gradlew :app:testDebugUnitTest     # tests JVM
./gradlew :app:lintDebug             # lint (baseline app/lint-baseline.xml)
./gradlew :app:assembleDebug         # APK debug
./gradlew :app:assembleRelease       # APK release minifié
```

SDK requis : JDK 17, `platforms;android-37.1`, `build-tools;36.0.0`,
`compileSdk 37.1`, `minSdk 26`, `targetSdk 36`. La CI
(`.github/workflows/android-build.yml`) lance tests, lint et builds.

Version de l'app : une seule ligne, `VERSION_NAME=AA.MM.JJ.H` dans
`gradle.properties` (date de publication + compteur de hot-fix) ; `versionCode`
en est dérivé en retirant les points (`26.12.16.0` → `2612160`). Le protocole
de publication complet est dans `docs/ARCHITECTURE.md` §12.

## État

Le code est stable ; les chantiers en cours sont listés dans `PROGRESS.md`
et `docs/work/`.
