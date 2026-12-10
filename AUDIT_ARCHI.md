# Audit architectural — Launcher Modular (Android)

Date : 2026-12-08. Reference : [Recommended Android app
architecture](https://developer.android.com/topic/architecture?hl=fr).

## 1. Périmètre et méthode

- Documents lus : `README.md`, `ANGENTS.md`, `docs/ARCHITECTURE.md`,
  `docs/README.md`, `PROGRESS.md` (journal).
- Code analysée : 46 fichiers Kotlin (~21 000 lignes) dans
  `app/src/main/java/io/github/lutin11/launchermodular/`, `AndroidManifest.xml`
  (+ variante debug), `app/build.gradle.kts`, `gradle/libs.versions.toml`,
  workflow CI, `app/lint-baseline.xml`, ressources (`values`, `values-fr`,
  `fastlane/`).
- Vérifications externes : documentation Weblate (formats « Android string
  resources » et « App store metadata files », intégration VCS, localisation
  continue).
- Non fait : exécution de l'app sur appareil/émulateur, exécution des builds.
  Les constats viennent de la lecture du code et des rapports existants.

## 2. Synthèse

L'application est bien tenue pour un projet porté par un petit noyau :
documentation d'architecture à jour, i18n de base solide (507 clés EN/FR
identiques, zéro chaîne française en dur), posture sécurité documentée, builds
reproductibles, CI avec lint. Les deux écarts majeurs avec l'architecture
recommandée sont **l'absence totale de tests** et **l'absence de couche de
données** (logique réseau/fichiers/providers appelée directement dans les
Composables, trois patterns d'état qui coexistent). L'exigence Weblate n'est
pas couverte : le dépôt n'a aucune intégration, le workflow de traduction du
projet parent (Ubuntu Touch) étant le seul documenté.

| Recommandation du guide | État |
| --- | --- |
| Séparation des couches (UI / données) | **Partiel** — ViewModels sur 3 écrans, le reste en Composable + Store |
| Source unique de vérité (dépôt, Flux) | **Manquant** — SharedPreferences éclatées, cache singleton global |
| UI State immuable + flux de données unidirectionnel | **Partiel** |
| Injection de dépendances | **Manquant** — `remember { Store(context) }` (45 sites) |
| Modularisation | **Manquant** — module unique, package à plat de 46 fichiers |
| Stratégie de test | **Manquant** — aucun test unitaire ni UI |
| Internationalisation | **Bon** — mais **zéro intégration Weblate** |
| Sécurité (permissions, secrets, backup) | **Bon** — trade-offs documentés |
| Publication (F-Droid, Fastlane, reproductibilité) | **Bon** |

## 3. Points forts à conserver

- i18n propre : `stringResource` partout, clés `values`/`values-fr` identiques
  (507/507), `supportsRtl=true`, placeholders `%1$s` sur la majorité des
  chaînes formatées ; RELEASE_NOTES passe par des ressources.
- `HomeViewModel`, `LauncherViewModel`, `MusicViewModel` : `AndroidViewModel` +
  `StateFlow`, travail hors main-thread (`Dispatchers.IO`), `onCleared()` pour
  le `MediaPlayer`.
- Sécurité : permissions toutes optionnelles et demandées par la fonction qui
  en a besoin, `NetworkGuard.SameHostRedirectGuard` sur les clients avec
  credentials, exclusions de backup pour les fichiers à secrets, pas de WebView.
- Conventions documentées (`docs/ARCHITECTURE.md` §13) et appliquées : états
  loading/empty/error/success, cibles tactiles 48 dp, caches rafraîchis sur
  action explicite.
- CI reproductible (debug + release + lint avec baseline), Fastlane et recette
  `fdroid/` en place.

## 4. Recommandations par ordre de priorité

Estimations : S ≈ < ½ journée, M ≈ 1–3 jours, L ≈ > 1 semaine.

### P1-1 — Aucun test (guide : testing strategy) — effort M, à étaler

**Statut (lot suivant, 2026-12-08)** : étape 1 achevée. API publiques :
`CalculatorTest`, `MarkdownToPlainTextTest`, `SameHostRedirectGuardTest` ;
parseurs et stores : `XmltvParsingTest` (15 cas), `RssParsingTest` (26),
`NextcloudWebDavTest` (27 : WebDAV, CalDAV/ICS, Notes) et `StoreMappingTest`
(22), plus `AndroidEnvironmentSmokeTest` (3) qui vérifie le montage — 116 tests,
0 échec, `testDebugUnitTest` en CI. Les parseurs étant liés à
`android.util.Xml`, `Uri.decode` et `SharedPreferences`, ils sont couverts sur
JVM sous Robolectric (SDK simulé 35) plutôt qu'en extrayant un `parse(raw)`
sans `Context` : les helpers atteints par les tests passent de `private` à
`internal`, aucun comportement n'est changé. Les quatre limites relevées par
l'étape 1 ont été corrigées depuis : dates RSS entourées de blancs comprises,
lien d'article choisi selon `rel`, réponse HTML refusée comme « Not a feed »,
note locale reprenant son fichier distant au lieu de le dupliquer. Reste les
étapes 2 (ViewModel) et 3 (UI Compose).

`app/src/` ne contient que `main` et `debug` : pas de `test/`, pas
d'`androidTest/`. Tout comportement non trivial (calculatrice, parseurs
XMLTV/RSS/CalDAV, stores JSON, garde de redirection, découpage Markdown) est
sans filet de non-régression, alors que ce sont des fonctions pures ou presque.

Plan par ordre de rentabilité :

1. Tests JVM des fonctions pures : `Calculator.kt`, `Markdown.kt`, le parseur
   XMLTV de `TvGuide.kt`, `NetworkGuard.kt`, le mapping JSON des stores
   (extraire au besoin une fonction `parse(raw)` sans `Context`).
2. Tests de ViewModel (injecter un dépôt derrière une interface,
   `kotlinx-coroutines-test` + Turbine).
3. Tests UI Compose ciblés (`createComposeRule`) : gestion des pages,
   ajout/suppression d'une page Home.
   → vérif : `./gradlew testDebugUnitTest` vert, ajouté au workflow CI.

### P1-2 — Pas de couche de données : trois patterns d'état coexistent

**Statut (lots 6 à 15, 2026-12-08)** : engagé selon l'option 1 (container
manuel, aucun Hilt). Fondations : `LauncherApplication` (déclaré dans le
manifeste)
expose un `AppContainer` paresseux (`data/AppContainer.kt`) ; helper
`appContainer(context)` ; chaque dépendance ajoutée au container est lazy,
le démarrage du HOME ne paie rien. Deux pages migrées en modèle :
**Todo** (pattern local — `ui/TodoViewModel.kt`, la liste est l'état,
persistance à chaque action) et **RSS** (pattern réseau — le store et les
parseurs sortent de `RssPage.kt` vers `data/RssStore.kt` et
`data/RssParsing.kt`, l'orchestration du fetch vers
`data/RssRepository.kt`, état `StateFlow<RssViewModel.UiState>` ; la
garde anti-course par compteur devient une annulation de job, plafond
documenté dans `fetch`). Troisième page, **Notes** (lot 7 — store local +
synchro WebDAV : `data/NotesRepository.kt` et `ui/NotesViewModel.kt` ; les
réglages de synchro restent adossés au compte Nextcloud partagé, la demande
d'ouverture du dialogue de réglages (compte non configuré) passe
désormais par l'état ; `MarkdownTutorialStore` descendu de `ui/Markdown.kt`
dans `data/` pour que le dépôt ne dépende pas de `ui`). Quatrième page,
**Kodi** (lot 8 — serveurs multiples + sondes JSON-RPC :
`data/KodiRepository.kt` (allers-retours du store, cache du client par
réglages — remplacement du `remember(settings)`) et `ui/KodiViewModel.kt`)
; la boucle de sondes de trois secondes **reste dans le composable** — le
ViewModel survit à la page alors que la boucle doit s'arrêter quand la page
quitte le pager — et redémarre sur un signal inclus dans l'état ; les
règles de l'éditeur de serveurs (nom vierge replié sur l'hôte puis
« Kodi », suppression du serveur sélectionné replié sur le premier) et la
garde « aucun lecteur connu ⇒ commande ignorée » passent dans le ViewModel
; l'écho du volume et le drapeau de glisser restent à la page pour qu'une
sonde n'écrase pas un doigt en cours de glisse, et le bouton de test du
dialogue reste dans le dialogue (il sonde la saisie en cours, pas l'état
sauvegardé). Cinquième page, **Nextcloud dossiers** (lot 9 — compte
partagé + cache de listing : `data/NextcloudFoldersRepository.kt` et
`ui/NextcloudFoldersViewModel.kt`) ; le cache de listing, jusqu'ici
`object` global du fichier de page (`pattern C` de l'audit), devient une
classe `data/NextcloudFoldersCache.kt` tenue par le container — premier pas
de ce pattern ; les téléchargements (archive d'un dossier, fichiers
sélectionnés) passent par le dépôt sous `Dispatchers.IO`, l'intention de
partage reste dans la page (sa chooser porte déjà son drapeau de tâche) ;
la sauvegarde des réglages n'efface le cache que si le compte ou le dossier
de départ a réellement changé, comme avant. Sixième page, **Tvheadend**
(lot 10 — serveur enregistré + HTTP : `data/TvheadendRepository.kt` et
`ui/TvheadendViewModel.kt`) ; le cache mémoire du guide et des
enregistrements, autre `object` global du fichier de page, devient la classe
`data/TvheadendCache.kt` tenue par le container (deuxième pas du pattern C) ;
le dialogue du programme et les deux confirmations d'enregistrement passent
dans l'état car une action réussie les ferme ; l'effet de démarrage
(`LaunchedEffect` sur réglages et onglet) reste observateur de l'état, comme
pour les dossiers. Septième page, **calendrier Nextcloud** (lot 11 — compte
partagé + cache d'événements : `data/NextcloudCalendarRepository.kt` et
`ui/NextcloudCalendarViewModel.kt`) ; le client CalDAV descend tel quel en
`data/NextcloudCalendarClient.kt` (les 27 tests
`NextcloudWebDavTest` le suivent), le cache mémoire+disque du fichier de
page devient la classe `data/NextcloudCalendarCache.kt` tenue par le
container (troisième pas du pattern C) et l'effacement au suppression de
page passe par lui ; le compteur anti-réponse-tardive de la page devient un
champ du ViewModel ; le dialogue de création d'événement passe dans l'état
(une création réussie le ferme), le mode jour/semaine/mois, le jour courant
et le dialogue de réglages restent visuels ; la sauvegarde des réglages
n'efface les événements que si l'endpoint ou la sélection a réellement
changé, comme avant. Huitième page, **guide XMLTV** (lot 12 — source
enregistrée + guide analysé depuis le disque : `ui/TvGuideViewModel.kt` ;
le dépôt et le magasin descendaient déjà en `data/TvGuide.kt`, c'est le
dépôt que le container tient désormais, son magasin devenant accessible à
la page ; le dialogue de réglages garde sa prospection de canaux propre,
avec le dépôt du container). Lot 13, les trois petits magasins locaux
restants — arbre des dossiers (SAF), style de l'horloge, filtres du
calendrier de l'appareil — descendent tels quels en `data/` et remontent
dans le container ; pas de ViewModel pour eux : leur état est purement
visuel et leur aller-retour est épinglé dans `StoreMappingTest`. Lot 14,
les cinq magasins que `LauncherApp` construisait encore dans sa composition
(pages, notes de version, onboarding, compte partagé, fond d'écran) passent
au container ; `ReleaseNotesStore` et `OnboardingStore` descendent en
`data/`. Lot 15, dernier pas du pattern C : `PageCache` devient la classe
`data/PageCache.kt` tenue par le container (le `RefreshableBox` reste seul
dans `ui/Refreshable.kt`) et `NotificationFeed` devient une instance du
container — le service d'écoute l'atteint par `LauncherApplication`,
l'accueil par `appContainer(context)`, la vérification de l'accès et
l'ouverture des réglages systèmes restent des fonctions sans état.
Au passage, correction d'un test faux depuis le lot 6 :
`TodoViewModelTest` comparait la relecture du magasin à l'ordre mémoire alors
que `TodoStore.load` re-trie par date avec l'id pour départage — deux ajouts
dans la même milliseconde rendaient l'assertion aléatoire ; elle pingle
désormais l'ordre mémoire et le contenu persisté. Sites
`remember { Store(context) }` : 18 → 0.
Déviation assumée : pas d'interface par dépôt — l'injection par
constructeur suffit à la testabilité (testée : `RssRepositoryTest` avec
MockWebServer sur dispatcher par chemin, `TodoViewModelTest`,
`NotesRepositoryTest`, `NotesViewModelTest`, `KodiViewModelTest` et
`NextcloudFoldersViewModelTest`, `TvheadendViewModelTest`,
`NextcloudCalendarViewModelTest` et `TvGuideViewModelTest`
pour leur moitié synchrone,
`KodiRepositoryTest`, `NextcloudFoldersRepositoryTest`,
`TvheadendRepositoryTest`, `NextcloudCalendarRepositoryTest`).
P1-2 est terminé : plus aucun magasin construit dans une
composition et plus aucun objet global muable. Voir §3 de
`docs/ARCHITECTURE.md` pour le patron et l'état de migration.

Effort L, à faire converger progressivement.

Constat :

- Pattern A (conforme au guide) : `AndroidViewModel` + `StateFlow` — Home,
  applications, musique (3 écrans seulement).
- Pattern B (dominant) : dans les Composables, `remember { Store(context) }`
  (45 sites) + `var x by remember { mutableStateOf(store.load()) }` +
  `LaunchedEffect`/`produceState` qui appellent OkHttp, les ContentProviders ou
  les parseurs. Le code de données vit dans les fichiers d'écran
  (`NextcloudFolders.kt`, `Tvheadend.kt`, `Kodi.kt`, `RssPage.kt`…).
- Pattern C : singletons globaux mutables `PageCache` (`PageCache.kt`, HashMap
  `@Synchronized`) et `NotificationFeed` (`NotificationListener.kt:31`), qui
  servent de cache inter-écrans faute de vraie source de vérité.

Conséquences : pas de source unique de vérité (l'écran recrée son état à
chaque remontage, `PageCache` est un contournement), données invisibles hors
de la composition, écrans non testables, dépendances cachées (un Composable
construit lui-même ses `OkHttpClient` — 16 sites d'instanciation).

Recommandation (à valider, 3 options) :

1. **Recommandée — convergence par écran, container manuel** : créer une classe
   `App : Application` exposant un `AppContainer` (dépôts : notes, todo, feeds
   RSS, clients Nextcloud/Kodi/Tvheadend/XMLTV, fournisseurs système). Chaque
   Store devient un dépôt derrière une interface, exposant `Flow<UiState>` ;
   chaque page obtient un `ViewModel(container)` via une factory. `PageCache`
   et `NotificationFeed` deviennent des dépôts injectés. `remember` ne garde
   que l'état purement visuel (scroll, dialog ouverte). Aucun Hilt : pas de
   surcoût au démarrage du launcher, pas de KSP dans la chaîne de builds
   reproductibles.
2. Hilt/KSP : plus d'outillage, moins de code manuel, mais dépendance
   de build plus lourde et démarrage à surveiller pour un HOME.
3. Minimal : ne converger que les 5 pages réseau les plus exposées (Notes,
   Nextcloud calendar, Tvheadend, Kodi, RSS) et assumer publiquement le pattern
   « écran autonome » pour les autres.

   → vérif : une page migrée = ViewModel + `StateFlow<UiState>` + dépôt
   testable ; la liste `remember { …Store… }` décroît à chaque lot.

### P1-3 — Intégration Weblate absente (exigence du projet) — effort S/M

**Statut (lots 1 et 5, 2026-12-08)** : étapes 1, 4 et 5 faites. Ressources :
`translatable="false"` sur les chaînes techniques, 6 `<plurals>`, 8
commentaires « Translators: ». Étape 4 : l'étape CI « Cohérence des clés
de traduction » compare `values-<lang>/strings.xml` à la source (hors
non-traduisibles) sur chaque push. Étape 5 : README (section
Translations), `docs/WEBLATE.md`, `docs/ARCHITECTURE.md` §11 et règle de
release §12 (les retours Weblate et suppressions de chaînes appartiennent
au lot de publication). Reste à créer côté mainteneur : le projet
hosted.weblate.org (étape 2) et l'app GitHub « Hosted Weblate » en mode
pull requests (étape 3) ; la chaîne dédiée `translator_credits` est
remise avec le projet — la page About pointe déjà vers Weblate
(`contributors_weblate`) mais il n'y a encore personne à créditer.

État vérifié : aucune configuration Weblate dans le dépôt (ni `.weblate`, ni
composant, ni workflow de traduction pour *ce* dépôt — le README ne pointe que
vers le projet parent Ubuntu Touch). Pas de crédit traducteur, aucun commentaire
pour traducteurs dans `strings.xml` (0 `<!-- -->`), 4 chaînes candidates à un
`plurals` laissées dans la baseline lint, aucune chaîne `translatable="false"`.
Pré requis technique : le format « Android string resources » de Weblate attend
exactement l'arborescence déjà en place (`values/strings.xml` source +
`values-<lang>/`), et le format « App store metadata files » couvre
`fastlane/metadata/android/<lang>/`.

Plan en 5 étapes :

1. **Préparer les ressources** : ajouter `translatable="false"` sur
   `app_name` et les chaînes techniques (URL d'exemple, unités météo) ;
   convertir les 4 `PluralsCandidate` en `<plurals>` ; ajouter des commentaires
   `<!-- Translators: … -->` sur les chaînes ambiguës ; ajouter une chaîne
   `translator_credits` à afficher dans la page About.
2. **Créer le projet Weblate** (hosted.weblate.org, comme le projet parent) :
   composant « UI strings », format *Android string resources*, dépôt
   `https://github.com/lutin11/launcher-modular-android.git`, masque
   `app/src/main/res/values-*/strings.xml`, langue source `en` ; composant
   « Store metadata », format *App store metadata files*, composant lié
   (`weblate://…`) pour partager le checkout. Évaluer aussi le fichier
   `.weblate` d'auto-découverte des composants (doc Weblate « Discoverable
   components » — syntaxe exacte à vérifier à la création).
3. **Localisation continue** : utiliser l'app GitHub « Hosted Weblate » pour
   que Weblate ouvre des **pull requests** de traduction au lieu de pousser
   directement (compatible avec `ANGENTS.md` : jamais de push direct sur
   `main`/`master` ni vers le remote `weblate`) ; webhook vers Weblate à chaque
   fusion pour qu'il récupère les nouvelles chaînes source.
4. **Verrouiller la cohérence en CI** : job vérifiant que les clés de
   `values-fr` (et de tout futur `values-<lang>`) sont identiques à
   `values/strings.xml` (trivialement faisable en comparant les noms
   d'attributs `name=` ; un diff « manuel » est déjà utilisé pendant cet audit
   et passe).
5. **Documenter** : section « Translations » du README pointant vers le projet
   Weblate du dépôt (et non plus seulement celui du parent), règle de release
   §12 mise à jour : la suppression d'une chaîne et l'ajout des traductions
   remontées par Weblate font partie du lot de publication.

   → vérif : composant Weblate vert (tous checks), une PR de traduction type
   fusionnée de bout en bout, README et `docs/ARCHITECTURE.md` §11 à jour.

Effet de bord favorable : le README dit actuellement « available in French and
English only » ; après l'étape 2, les langues additionnelles créées par Weblate
s'ajoutent sans toucher au code. Prévoir `android:localeConfig` (Android 13+,
langue par appli) le jour où plus de 2 langues existent.

### P2-4 — Fichiers « dieu » : HomePage.kt, LauncherApp.kt — effort M

**Statut (lot 4, 2026-12-08)** : fait pour les deux fichiers nommés.
`LauncherApp.kt` est descendu à 616 lignes (coquille, barre de pages,
`launchApp`/`openAppInfo`) — Notes extraites dans `ui/NotesPage.kt`,
`ui/NotesSettings.kt`, `ui/NoteEditor.kt`, tiroir dans `ui/AppDrawer.kt`,
gestion des pages dans `ui/ManagePages.kt`. `HomePage.kt` est descendu à
644 lignes — recherche dans `ui/HomeSearch.kt`, horloge/météo dans
`ui/HomeClockWeather.kt`, widgets dans `ui/HomeWidgets.kt`, écran de
réglages dans `ui/HomeSettingsScreen.kt`. Découpage à blanc : mêmes lignes
de code, seules des `private` devenus `internal` (portée entre fichiers du
lot). Restent au-dessus de 800 lignes des pages mono-fonction
(`NextcloudCalendarPage.kt` 1518, `TvGuidePage.kt` 1075, `KodiPage.kt`
1047, `TvheadendPage.kt` 1006, `NextcloudFoldersPage.kt` 963,
`MusicPage.kt` 897, `data/TvGuide.kt` 809) : leur découpage naturel passe
par la convergence des couches (P1-2), pas par une coupe à l'emporte-pièce.

`HomePage.kt` fait 2 216 lignes, `LauncherApp.kt` 1 720.

`LauncherApp.kt` contient la coquille **et toute la fonctionnalité Notes** :
`NotesPage` (ligne 531), dialogue de réglages de synchro (ligne 874), éditeur
Markdown (ligne 1128), cartes de note, gestion des pages, tiroir
d'applications. `HomePage.kt` mélange barre de recherche, horloge, météo et 7
widgets. Conséquence : conflits de fusion probables (notamment sur les clés de
chaînes lors des lots de traduction), aucune réutilisation possible, écrans
indocumentables par fichier.

- Extraire la fonctionnalité Notes dans ses propres fichiers
  (`NotesPage.kt`, `NotesSettings.kt`, `NoteEditor.kt`) comme les autres pages
  l'ont déjà (`RssPage.kt`, `TvheadendPage.kt`…).
- Décomposer `HomePage.kt` par widget (recherche, horloge/météo, widgets
  gauche/droite, favoris, grille) sans changer le comportement.
  → vérif : pas de fichier > ~800 lignes ; `assembleDebug` et captures
  d'écran inchangés.

### P2-5 — Package unique à plat (46 fichiers) — effort S

**Statut (lot 4, 2026-12-08)** : fait. `ui/` (30 écrans et composants,
dont les ViewModels et `PageCache`), `data/` (17 stores, clients réseau,
caches et passerelles système), racine réduite à la coquille (5 fichiers :
`MainActivity.kt`, `LauncherApp.kt`, `LauncherViewModel.kt`,
`NotificationListener.kt`, `DefaultLauncher.kt`). Tests JVM déplacés dans
les sous-packages correspondants. Déplacement pur : aucune ligne de
logique touchée, imports explicites ajoutés, 6 entrées du baseline lint
repointées. Les deux fichiers référencés par le manifeste restent à la
racine, seul paquet déclaré dans `build.gradle.kts`.

Réorganiser en sous-packages — minimum `ui/` (écrans), `data/` (stores,
clients réseau, caches), racine pour la coquille. C'est le prérequis
matériel de P1-2 et cela rend l'arborescence lisible sans réécrire le guide
à chaque fichier. À faire dans le même lot que P2-4, avant si possible
(déplacement pur, sans changement de code).

### P2-6 — Lectures disque synchrones au main thread — effort S/M

**Statut (lot 20, 2026-12-10)** : fait selon l'option 1, mesure à
l'appui. Coût réel mesuré sur API 30 (`Displayed` après `bg-dexopt-job`,
5 échantillons à profil ART égal) : démarrage complet ~700 ms, dont **5 ms**
pour `loadPages()` (premier accès au fichier de préférences) et 0 ms pour les
quatre autres lectures de la coquille (`onboarding`, `releaseNotes`,
`currentPage`, `wallpaper`). La migration ne change pas le cold start de
façon mesurable (698 → 708 ms, bruit) ; elle supprime la relecture disque à
chaque retour par swipe sur `ClockPage` et `CalendarPage` (ViewModel dédiés)
et donne le fond d'écran à `LauncherViewModel`. Les lectures restantes de la
coquille (pages, onboarding, notes de version, page courante) restent dans
la composition mais pèsent < 1 % du budget : « synchro assumée au
démarrage », option du guide. Pas de préchauffage des magasins sur un thread
d'arrière-plan : ≤ 5 ms gagnables, le fil et ses garde-fous ne les valent
pas. L'option 2 (DataStore) reste écartée, comme motivée ci-dessous.

`remember { mutableStateOf(store.load()) }` déclenche le premier accès
`SharedPreferences` (lecture disque synchrone) pendant la composition, sur un
**launcher** où le cold start est l'expérience utilisateur principale.
`SharedPreferences` est de plus déprécié au profit de DataStore.

Options :

1. **Recommandée** : charger les préférences en mémoire à l'initialisation du
   ViewModel/dépôt (Pattern A généralisé), l'UI n'observe qu'un `StateFlow`.
   Garde SharedPreferences (rapides, synchro assumée au démarrage), cohérent
   avec les builds reproductibles et le coût de démarrage.
2. DataStore Preferences : conforme aux recommandations Google mais lecture
   asynchrone imposée — à évaluer avec mesures au démarrage, pas à chaud.

### P2-7 — Baseline lint de 47 issues supprimées — effort M

**Statut (lot 5, 2026-12-08)** : fait. La baseline est passée de 63
entrées (dont 23 devenues obsolètes) à 32, chacune commentée dans le XML
par sa justification : 21 `GradleDependency` + 3
`AndroidGradlePluginVersion` (montée de stack = lot dédié P3-11),
5 `IconLauncherShape` (bitmaps hérités du projet parent ; l'adaptative
v26 fournit la forme moderne), 1 `PermissionImpliesUnsupportedChromeOsHardware`
(scan des dossiers sur terminaux anciens, ChromeOS non ciblé),
1 `InsecureBaseConfiguration` (Nextcloud/Kodi/Tvheadend en HTTP local),
1 `ObsoleteSdkInt` (le qualificateur `anydpi-v26` est redondant avec
minSdk 26 mais rend licite la coexistence adaptative + bitmaps : fusionner
déclenche `IconXmlAndPng`, vérifié en le faisant).
Corrections livrées : 16 chaînes inutilisées supprimées (source et fr),
`ic_launcher_foreground.xml` ( remplacé par `ic_launcher_logo`) et le
doublon `ic_page_nextcloud_calendar.png` supprimés, 10
`AutoboxingStateCreation` convertis en `mutableIntStateOf` /
`mutableLongStateOf` / `mutableFloatStateOf`, et `NewApi` de
`windowLightNavigationBar` traité par `tools:ignore` documenté sur
l'attribut (no-op prouvé sous API 27) plutôt que par duplication du thème
en `values-v27` — déviation assumée à l'invitation de l'audit, pour
garder un thème source unique. `ProduceStateDoesNotAssignValue` et
`PluralsCandidate` ne remontent plus (les 4 plurals ont été convertis au
lot Weblate).

`app/lint-baseline.xml` enregistre notamment :

- 4 × `ProduceStateDoesNotAssignValue` : à rouvrir, de faux positifs sont
  possibles (affectation dans un `let`) mais un `produceState` qui n'affecte
  pas `value` dans une branche est un vrai bug d'état bloqué ;
- 4 × `PluralsCandidate` : voir P1-3 (i18n) ;
- 1 × `NewApi` : `android:windowLightNavigationBar` dans `themes.xml` avec
  minSdk 26 — innocent en pratique (attribut ignoré < API 27) mais se corrige
  en le déplaçant dans `values-v27/themes.xml` ;
- 1 × `IconDuplicates` : `ic_page_nextcloud_calendar.png` **et**
  `ic_page_nextcloudcalendar.png` coexistent dans `drawable-xxxhdpi` —
  supprimer le doublon non référencé ;
- 18 × `UnusedResources` : supprimer ou justifier ;
- 10 × `AutoboxingStateCreation` : `mutableStateOf(Int/Long/Boolean)` sans
  lambda — corrections mécaniques (p. ex. `mutableIntStateOf`).

Objectif : baseline réduite aux seuls trade-offs assumés et commentés, pour
que lint redevienne un signal utile sur les nouveaux lots.

**Statut (lot 22, 2026-12-10)** : objectif atteint, baseline régénérée à 2
entrées (58 → 2). Corrections livrées : 46 `UseKtx` (34 `edit()` →
`edit {}` de `core-ktx`, 10 `Uri.parse` → `toUri()`, 2
`Bitmap.createScaledBitmap` → `scale`), `EmptySuperCall` (`Music`),
`ConfigurationScreenWidthHeight` (cadran analogique de l'accueil : capteur
de taille lu via `LocalWindowInfo` + densité, plus observable que
`Configuration`), `PermissionImpliesUnsupportedChromeOsHardware`
(téléphonie déclarée `required="false"` : l'app s'installe désormais
sans téléphone, les widgets appel/SMS restant simplement indisponibles —
le motif « non ciblé » du lot 5 ne justifiait pas de se priver des
tablettes), `ObsoleteSdkInt` et
les 5 `IconLauncherShape` (les PNG denses `mipmap-*/ic_launcher.png` sont
supprimés — non ronds, c'est exactement ce que signalait lint, et caducs
depuis l'adaptative —
et `mipmap-anydpi-v26` fusionné dans `mipmap-anydpi` : ce que le lot 5
avait tenté et bloqué par `IconXmlAndPng` ; c'est la suppression des PNG
qui débloquait la fusion). Restent les deux trade-offs commentés :
`OldTargetApi` (cible 36, dernière version stable testable — compileSdk
37.1 est pré-release) et `InsecureBaseConfiguration` (HTTP local en debug
seulement). `android:roundIcon` supprimé du manifeste : sous API 26+,
l'adaptative fournit la forme ronde, l'attribut pointait sur le même
mipmap non rond ; rendu vérifié sur API 26 et 36 (screenshot sélecteur
d'accueil, icône circulaire correcte).


### P3-8 — Thème : sombre uniquement, sans `values-night` — effort S/M

Hérité du design d'origine, mais le guide recommande de supporter le mode
clair/sombre (`Theme.Material3.DayNight` côté Compose : suivi de
`isSystemInDarkTheme()`). Pour un launcher, l'argument « fond d'écran
personnel » se défend ; à trancher comme décision produit et à consigner dans
`docs/ARCHITECTURE.md` §14 (écarts assumés) plutôt que de laisser un
`Theme.Material` sombre en dur dans `themes.xml`.

**Statut (2026-12-09)** : tranché, pas de mode clair/sombre pour
l'instant — l'app reste sombre, décision consignée en §14 de
`docs/ARCHITECTURE.md`.

### P3-9 — R8 désactivé (`isMinifyEnabled = false`) — effort S

Justification actuelle : reproductibilité F-Droid. Mais les deux causes
réelles d'instabilité sont déjà traitées séparément (`vcsInfo.include = false`,
tâches `ArtProfile` désactivées) et R8 est déterministe. À tester : activer
minify + shrinkResources, refaire la vérification des trois builds identiques
(protocole §12). Si la reproductibilité tient, gain de taille d'APK et
obfuscation de base ; sinon, documenter l'échec dans ARCHITECTURE et refermer
la question.

**Statut (analyse de faisabilité, 2026-12-09)** : l'inventaire des points
sensibles est vierge — aucune réflexion (méthodes ou champs par nom), aucun
nom de ressource dynamique (`getIdentifier`), JSON manuel via `org.json`
(API framework, hors champ de R8), surface de composants minuscule
(`MainActivity`, `LauncherApplication`, `LauncherNotificationListener`,
`FileProvider`) gardée par les règles injectées depuis le manifeste, Compose
et OkHttp livrent leurs propres règles, `proguard-rules.pro` reste vide.
Mesure sur l'APK release non signé : 8 213 948 o sans R8 → 2 099 968 o avec
`minify + shrinkResources` (−74 %), build vert sans aucun avertissement R8,
`mapping.txt` généré. Reproductibilité vérifiée config activée : trois
builds propres au même sha256 (`fecc281c…`) — la crainte d'origine
(nondéterminisme de R8) est donc écartée. Inconnue restante : la
vérification runtime de l'APK minifié (démarrage HOME, alarmes, listener
de notifications, SAF) suppose un appareil.

**Décision (2026-12-09)** : ne pas activer pour l'instant. Le gain mesuré
est réel (−5,8 Mo au téléchargement) mais l'application n'est pas prête
pour une release officielle, et l'obfuscation complique le debug : les
traces de crash ne se relisent qu'avec le `mapping.txt` archivé pour le
build correspondant. Réévaluer à la préparation de la release, avec la
vérification appareil de l'APK minifié.

**Fait (lot 21, 2026-12-10)** : activé (`isMinifyEnabled` +
`isShrinkResources`), avec la création de `proguard-rules.pro` — le fichier
référencé par le build n'existait jamais, inerte tant que R8 était éteint.
Reproductibilité rejouée config activée : trois builds propres au même
sha256 (`7a8247ea…`, targetSdk 36 inclus), APK 2 348 171 o (−71 %). Runtime
vérifié sur l'APK minifié signé d'une clé temporaire : démarrage complet
(onboarding → sélection des pages → accueil) sur API 36, démarrage sans
`FATAL` sur la seconde borne. Publication : archiver `mapping.txt` avec
l'APK signé.

**Erratum + suite (lot 22, 2026-12-10)** : la « seconde borne » du lot 21
était en réalité `lm30` (API 30), pas API 26 — erreur d'étiquetage relevée
en vérifiant `ro.build.version.sdk` par appareil. L'APK minifié (lot 22,
même clé temporaire) a été vérifié depuis sur le vrai `lm26` (API 26) :
démarrage resumed sans `FATAL`. Rôle HOME également vérifié par le moyen
supporté, `cmd package set-home-activity`, sur les trois bornes 26, 30 et
36 : HOME fait reprendre `MainActivity`, défaut persistant. La limite « le
rôle HOME n'est pas vérifié » du lot 21 est donc levée.

### P3-10 — 31 `catch (Exception)` silencieux — effort S

Les erreurs réseau/provider sont avalées sans log (ex. `loadWeather`, caches
JSON). Ajouter un log central minimal (objet `AppLog` avec garde
`BuildConfig.DEBUG` selon la politique du projet) et vérifier que chaque écran
affiche bien son état d'erreur existant. Pas besoin de dépendance type Timber.

**Statut (lot 17, 2026-12-09)** : fait. `AppLog` (racine, garde
`BuildConfig.DEBUG`, génération activée dans `buildFeatures`) — 23 sites
instrumentés : la météo, les six conversions en échec typé de
`NextcloudFolders`, les quatre de `NotesSync` (dont l'erreur XML ré-emballée
sans cause), les six lectures de cache du guide, les quatre magasins dont un
document JSON abîmé vidait l'écran sans trace, et les deux partages/ouvertures
en échec. Volontairement muets de calcul normal : les dix replis
`ActivityNotFoundException` (destination optionnelle absente = état attendu),
la validation de saisie de la calculatrice, et les trois lancements d'intents
qui rendent un booléen consommé par l'écran. Vérification des écrans : les
états d'erreur existent partout (migrés par les lots 6 à 15 ; toast sur la
page d'information).
**Complément (validation émulateur, 2026-12-09)** : les six lectures de cache
du guide journalisaient un stack `ENOENT` au premier lancement, alors qu'un
cache absent est l'état normal d'une installation neuve. `TvGuideStore` lit
désormais par un seul `cacheText()` : null sans log si le fichier n'existe
pas, `AppLog.warn` seulement si le fichier existe mais reste illisible. Test
dédié dans `StoreMappingTest` (absence silencieuse vs document tronqué).

### P3-11 — Divers — effort S

- Docs : ARCHITECTURE.md §1 annonce « Material 2 » alors que la dépendance est
  `androidx.compose.material3` — corriger ; indexer le présent audit dans
  `docs/README.md` s'il y est déplacé. **Fait (lot 16, 2026-12-09)** : §1 dit
  « Material 3 » (29 fichiers importent `androidx.compose.material3` ; seul
  `material-icons-core`, partagé entre les générations, vient de l'ancien
  paquet).
- Absence de `.editorconfig` à la racine — en ajouter un (UTF-8, LF, 4 espaces)
  pour fixer les conventions. **Fait (lot 16, 2026-12-09)** : racine = 4
  espaces, yml = 2 (workflows et recette F-Droid en place), md = pas de
  rognage des fins de ligne.
- Stack en retard de ~2 ans (Compose BOM 2024.10, AGP 8.7.3, Kotlin 2.0.21,
  OkHttp 4.12) : planifier un lot de montée de versions annuel, avec les
  mêmes vérifications de reproductibilité ; pas urgent mais à budgéter.
  **Fait (lot 18, 2026-12-09)** : AGP 9.5.3 et Gradle 9.9.3 — AGP 9 embarque
  Kotlin, donc plugin `kotlin-android` retiré (plugin Compose conservé) et
  `kotlinOptions` remplacé par le DSL `compilerOptions` ; Kotlin 2.5,
  Compose BOM 2026.12 (material3 1.5), core 1.19.1, lifecycle 2.11.1,
  activity 1.13.0, OkHttp 5.5.1. `compileSdk` 37.1 (exigé par les androidx
  2026) ; `targetSdk` volontairement 35 — la cible 36 impose l'edge-to-edge
  et réclame une vérification appareil, reportée au lot de release.
  200 tests JVM verts, trois builds release propres au même sha256
  (5c6b8295…), lint vert hors baseline. Comportement Compose et OkHttp 5
  non vérifiés sur appareil : à valider avant la prochaine release. Taille
  d'APK +37 % (8,2 → 11,2 Mo), que R8 absorbera à son activation.
- Dette créée par cette montée (2026-12-09) : les vérifications neuves de
  la toolchain 2026 ajoutent 29 erreurs au baseline lint — 23
  `LocalContextGetResourceValueCall`, 5 `NonObservableLocale`, 1
  `LocalContextResourcesRead` : ressources et locale lues via
  `LocalContext` dans des composables, un réel problème de recomposition.
  Les 24 entrées de retard de stack ont de fait disparu. À corriger écran
  par écran (lire dans le `composable`, pas avant ; locale observable)
  puis décrotter le baseline. Le baseline passe de 32 à 87 entrées.
  **Corrigé (lot 19, 2026-12-09)** : les 29 sites sont traités dans les 11
  écrans concernés — `stringResource`/`pluralStringResource` hissés avant
  la fonction locale ou l'effet qui les utilise, `LocalResources.current`
  quand la valeur dépend d'un état (pluriel, code HTTP), et un helper
  `ui/ComposeLocale.kt` (`currentLocale`) pour la locale. Le remplacement
  annoncé par lint (`LocalLocale.current`) n'existe pas dans Compose
  1.13.1 : `LocalResources` porte la Configuration et reste observable.
  Deux captures `remember { Locale.getDefault() }` de
  `NextcloudCalendarViews.kt`, que lint ne voyait pas, sont tombées avec
  elles. Les 29 entrées sont retirées du baseline (87 → 58, sans entrée
  ajoutée) ; `lintDebug` ne remonte plus rien hors baseline. Les lectures
  hors composition (`context.getString` des ViewModel, formateurs de date
  en fonctions privées) sont consenties : `MainActivity` ne déclare aucun
  `configChanges`, donc un changement de locale recrée l'activité.
- `Music` : `MediaPlayer` sans `MediaSession` (gap documenté §14) ; si la
  lecture hors app devient une demande, viser Media3 plutôt que d'étendre le
  player actuel. **Tranché (2026-12-09)** : pas de lecture hors app, le
  player actuel est assumé ; Media3 seulement si la demande revient.
- Ouvert pour la release effective (lot 21, 2026-12-10) : le batch de
  publication reste à jouer quand l'utilisateur décide de publier —
  `versionName`/`versionCode`, entrée `RELEASE_NOTES` + chaînes, recette
  `fdroid/`, changelog Fastlane (protocole §12 d'`ARCHITECTURE.md`) ; et
  surveillance des « local network protections » annoncées pour une
  prochaine version d'Android (opt-in seulement en 2026) : l'accès LAN à
  Kodi/Tvheadend/Nextcloud exigera alors la permission « nearby devices ».

## 5. Feuille de route proposée

| Ordre | Quoi | Pourquoi cet ordre |
| --- | --- | --- |
| 1 | P1-3 Weblate (étapes 1–3) | Exigence produit ; indépendant du code, débloque les traducteurs |
| 2 | P1-1 tests des fonctions pures + CI | Filet de sécurité avant tout refactor |
| 3 | P2-5 packages + P2-4 découpage fichiers | Déplacements à blanc, plus faciles avant la refonte |
| 4 | P2-7 baseline lint + P1-3 étapes 4–5 | Corrections mécaniques + verrou i18n |
| 5 | P1-2 convergence couches, écran par écran | Gros morceau, sûr grâce aux étapes 2–3 |
| 6 | P2-6 préférences, puis P3 | Optimisations et hygiène |

Avancement : ordre 1 fait (lot Weblate côté dépôt, projet hosted.weblate.org
à créer par le mainteneur) ; ordre 2 fait (116 tests JVM — API publiques,
parseurs XMLTV/RSS/CalDAV/WebDAV, stores JSON — et étape « Tests unitaires JVM »
en CI) ; ordre 3 fait (paquets `ui/`/`data/`, coquille à la racine,
`HomePage.kt` et `LauncherApp.kt` découpés sous 800 lignes) ; ordre 4 fait
(baseline lint réduite à 32 entrées commentées, étapes 4–5 de P1-3
bouclées) ; ordre 5 engagé (fondations du container + pages Todo, RSS,
Notes, Kodi, Nextcloud dossiers, Tvheadend, calendrier Nextcloud et guide
XMLTV migrés, la convergence continue page par page).

## 6. Ce que cet audit ne recommande pas

- **Passer multi-module** : à 21 k lignes et un seul livrable, un module
  `:app` bien découpé en packages suffit ; le guide traite la modularisation
  comme optionnelle. Y revenir si une librairie (clients réseau) est réutilisée
  hors app.
- **Adopter Hilt tout de suite** : la solution 1 de P1-2 (container manuel)
  couvre le besoin à coût nul ; réévaluer si le nombre de dépôts dépasse ~15.
- **Réécrire l'i18n** : elle est saine ; seuls les compléments Weblate (P1-3)
  sont nécessaires.

---

*Rapport établi par lecture statique ; les builds n'ont pas été relancés pendant
l'audit. Points marqués « à vérifier » dans le texte : syntaxe du fichier
`.weblate`, branches réelles des effets `produceState` signalés par lint.*
