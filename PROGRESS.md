# Android — état d'avancement

Fichier de reprise en cas d'interruption. Mis à jour à chaque étape.

## Demande en cours (dossiers racines des pages Photos et Vidéos)

- `ui/MediaPages.kt` (762 lignes) découpé en `ui/PicturesPage.kt`
  (`PicturePage`), `ui/VideosPage.kt` (`VideosPage`) et
  `ui/MediaCommon.kt` (éléments, permissions, requêtes, dialogue de
  configuration, état vide). Le nom `ImagesPage.kt` était une erreur de
  saisie de la demande.
- `data/MediaRoots.kt` : `MediaRootsStore` (`launcher_media_roots`, une clé
  par `PageType`), défauts supprimables (`DCIM`+`Pictures` pour les photos,
  `DCIM`+`Movies` pour les vidéos), sélection MediaStore
  `RELATIVE_PATH`/`DATA` et découverte des dossiers connus.
- Chaque racine porte son **volume** (`MediaRoot(volume, path)`), pour que
  le `DCIM` du stockage interne et celui de la carte SD restent distincts.
  Filtrage par `VOLUME_NAME` en API 29+ ; en API 26-28 le chemin absolu
  `DATA` est reconstruit depuis les points de montage de tous les volumes
  (`getExternalFilesDirs`), ce qui couvre Android 8 et 9. Le dialogue
  affiche « étiquette du volume · dossier » (stockage interne ou nom
  système de la carte SD), et les anciennes racines en chaîne brute sont
  relues comme stockage interne. Les UUID de volume sont stockés en
  minuscules : c'est la forme employée par MediaStore depuis Android 10,
  alors que le point de montage (`/storage/ABCD-1234`) garde sa casse avant
  ; une racine configurée sous Android 9 reste donc valide après mise à
  jour.
- Chaque page a un engrenage dans son en-tête : dialogue listant les
  racines actives (suppression) et les dossiers connus (filtre, ajout).
  Sans permission, seules les racines restent modifiables. Sans racine,
  la page est vide et propose d'ouvrir la configuration.
- Cache par page et par racines (`media_pictures:…`, `media_videos:…`),
  invalidé à l'enregistrement.
- Sauvegarde : le fichier commence par `launcher_`, il est donc exporté et
  restauré par `SettingsBackup` sans liste à tenir ; les règles de
  sauvegarde Android ne l'excluent pas. Test dédié ajouté.
- Chaînes EN/FR ajoutées. Docs : `docs/work/media-pages-config/`,
  `docs/ARCHITECTURE.md`.
- Vérifié : 249 tests JVM (0 échec, dont 26 dans `MediaRootsTest` pour les
  deux branches d'API, la séparation des volumes et la casse des UUID),
  `lintDebug` sans nouveau signal, `assembleDebug` produit. Recette UI
  faite sur `lm36` (API 36) : filtrage par défauts, retrait d'un défaut,
  retrait total, ajout d'un dossier, recherche vidéo, persistance après
  `force-stop`, permission révoquée. Carte SD non testée sur émulateur : la
  branche API 26-28 est couverte par les tests unitaires.

## Demande terminée (correction sauvegarde — PR #11 mergée)

Branche `feature/backup_restore` partie de `develop` (`cb59d09`), PR #11
mergée dans `develop` (`954be63`). Revue faite : régression Slider corrigée
(`rememberSyncedSliderState`), test des règles de sauvegarde vérifié par
section, journalisation des suppressions, `isPlaying` cohérent, TODO datés.
Vérifié localement : build, 224 tests, lint sans nouveau signal, recette UI
sur l'émulateur API 36 (curseurs Accueil, Horloge, Musique). Corrections
poussées (`1bdb931`) puis fusionnées.

## Demande terminée (modale d'événement + icônes des chaînes TV — PR #10 mergée)

Branche `feature/avancement` partie de `develop` (merge PR #9) ; PR #10
mergée dans `develop` (`cb59d09`) sans revue ni commentaire, CI « Assemble
et lint » verte sur le dernier commit (`61db7f1`).

- Modale de création d'événement Nextcloud : `dismissOnClickOutside =
  false` — un clic hors de la fenêtre ne jette plus le brouillon ; Retour
  et « Annuler » ferment toujours.
- Grilles TV (guide XMLTV et Tvheadend) : colonne des chaînes ramenée de
  104 à 72 dp ; logo de chaîne affiché au-dessus du nom quand la source
  le fournit, nom seul en repli (comportement antérieur).
- Icônes : `icon` ajouté à `TvChannel` ; XMLTV lit `<icon src>` (résolu
  contre l'URL de la source), le cache des chaînes et la réduction
  (`pruneTo`) le conservent ; Tvheadend lit `channelIcon` des événements
  EPG, résolu contre la base du serveur (`/imagecache/` est servi sans
  authentification, vérifié dans `webui.c` de Tvheadend).
- Chargeur `data/ChannelIcons.kt` sur OkHttp existant (pas de nouvelle
  dépendance) : lecture bornée à 512 Ko même sans `Content-Length`,
  dimensions contrôlées avant décodage (2048 px de côté), `LruCache`
  mémoire plafonné à 8 Mo, jamais d'exception — un logo absent laisse la
  cellule inchangée.
- Accessibilité : le nom complet de la chaîne est annoncé d'une seule
  voix (`clearAndSetSemantics`) même tronqué, le logo est décoratif ; le
  nom reste du texte réel visible et agrandissable.
- Docs : `docs/work/grilles-tv/` créé ; règle ajoutée à
  `docs/work/calendrier-evenements/`.
- Vérifié : 222 tests JVM, 0 échec ; `lintDebug` sans nouveau signal (2
  trade-offs en baseline) ; `assembleDebug` produit. Poussé sur la PR.

## Demande antérieure (audit architectural terminé — publication en attente)

Objectif : merger la PR #1 (`feature/review_archi` → `develop`), puis
publier. L'audit `AUDIT_ARCHI.md` est exécuté jusqu'au lot 22 : 207 tests
JVM au vert, lint sans nouveau signal (2 trade-offs en baseline), recette
fonctionnelle complète le 2026-12-10 sur émulateurs API 26/30/36 (0 FATAL,
0 ANR), `targetSdk 36` et R8 activé, builds release reproductibles vérifiés
au lot 22 (SHA-256 `bc11cced…`). Les corrections de revue changent le
binaire (`a5f72e47…`) : à re-soumettre au protocole §12 à la publication.
Revue de la PR #1 faite le 2026-12-10 : mergeable, corrections commitées.

### Centralisation de la version (2026-12-10)

- Source unique : `gradle.properties` (`VERSION_NAME=0.16.0`,
  `VERSION_CODE=29`). `app/build.gradle.kts` en dérive `versionCode`,
  `versionName` et le nom de l'APK ; `BuildConfig.VERSION_NAME` alimente
  l'écran À propos et l'en-tête des nouveautés (plus de « 0.15.2 » en dur).
- APK produit : `launchermodular-android-0.16.0-<variante>.apk` dans
  `app/build/outputs/apk/` ; `exportApks` le copie dans `out/`.
- CI : changelog Fastlane 29 présent (en-US, fr-FR) et recette F-Droid
  (`CurrentVersion`/`CurrentVersionCode`) contrôlée contre
  `gradle.properties`.
- Vérifié : `assembleDebug exportDebugApk`, `assembleRelease
  exportReleaseApk`, `testDebugUnitTest`, `lintDebug`.
- Reste : tag `v0.16.0` (référencé par la recette F-Droid) puis
  publication.

### Vérification Android 9 (API 28, 2026-12-10)

- Émulateur `lm28` (API 28, google_apis x86_64) avec l'APK release signé et
  minifié `launchermodular-android-release` (0.15.2) artifact CI :
  installation, onboarding trois étapes, pose comme accueil, 15/15 pages
  rendues, gestion des pages, permission de stockage accordée (la page
  Vidéos se recharge), rotation, persistance après `force-stop` ; 0 FATAL,
  0 ANR.
- HTTP en clair (le changement de comportement d'Android 9) : un flux RSS
  servi en `http://10.0.2.2:8123` (build debug 0.16.0, flux injecté par
  `run-as`) est récupéré et affiché — `usesCleartextTraffic=true` couvre
  bien l'API 28.
- Statiquement attendu : tous les garde-fous de version sont à 29, 33 ou 34,
  API 28 suit les mêmes chemins qu'API 26 (recette du lot 22), sans
  `loadThumbnail` ni `RoleManager` (repli `ACTION_HOME_SETTINGS`).
- Non vérifié : les dialogs d'autorisation SMS/appels sur 9 (même mécanisme
  que la permission de stockage, vérifiée), et un appareil 9 physique.

### Faits antérieurs à l'audit (préparation F-Droid, commités et poussés)

- [x] Builds reproductibles : dans `app/build.gradle.kts`, `vcsInfo.include =
      false` (release) et désactivation des tâches `ArtProfile` (baseline
      prof/mprof non déterministes). Vérifié : deux `clean assembleRelease`
      hors ligne + un build depuis un clone dans un autre chemin
      (`/tmp/opencode/rbr-clone`) donnent le même SHA-256
      `7dcc56738c075c1b22d561f59fbd8ef28666ce93cf4150f19a9860240edc69d3`
      (`app-release-unsigned.apk`, 0 baseline / 0 version-control-info).
- [x] Métadonnées Fastlane `fr-FR` + `en-US` (titre, description courte et
      longue) et 5 captures d'écran 1080×1920 (accueil, tâches, horloge,
      gestion des pages, polices DSEG) sous
      `fastlane/metadata/android/<locale>/images/phoneScreenshots/`.
- [x] Recette fdroiddata `fdroid/io.github.lutin11.launchermodular.yml`
      (gradle `assembleRelease`, `AutoUpdateMode: Version`, `UpdateCheckMode:
      Tags`, `MaintainerNotes` justifiant READ_SMS/READ_CALL_LOG et
      `usesCleartextTraffic`).
- [x] README : section « Publishing to F-Droid » (workflow tag → RFP → MR).
- [x] `settings.gradle.kts` : `rootProject.name = LauncherModularAndroid`.

### Reste à faire (actions sur le dépôt distant / GitLab — accord requis)

- [x] Merger la PR #1 (`feature/review_archi` → `develop`) — fait le
      2026-12-10 (merge `0c54643..` sur develop, CI verte).
- [ ] Publication du 0.16.0 (protocole ARCHITECTURE §12) : re-exécution du
      protocole de reproductibilité sur le nouveau binaire, tag `v0.16.0`,
      archivage du mapping.txt du build publié (artefact CI en place).
- [x] Pousser les commits et créer le tag `v0.15.2` — fait le 2026-12-07 sur
      `github.com/lutin11/launcher-modular-android` (CI verte sur `fea5650`,
      tag `v0.15.2` pointant sur la recette fdroiddata).
- [ ] Ouvrir un RFP sur gitlab.com/fdroid/rfp, forker fdroiddata, copier le yml
      dans `metadata/` sur une branche `io.github.lutin11.launchermodular`,
      pousser, vérifier le pipeline, ouvrir la MR. Les relecteurs demanderont
      probablement une entrée `AllowedPermissions:` pour READ_SMS/READ_CALL_LOG.
- [ ] (Facultatif, plus tard pour Google Play) flavor sans SMS/appels, AAB,
      politique de confidentialité, formulaire sécurité des données
      (la migration targetSdk 36 est faite au lot 21).

### Notes

- `targetSdk 36` (lot 21) fonctionne sur Android 8 (API 26) à Android 16 ;
  l'app est déjà edge-to-edge et le retour predictif est activé dans le
  manifeste ; c'est `minSdk`, pas `targetSdk`, qui borne l'installation.
- Le fichier parasite `ANGENTS.md` de la racine n'a jamais été commité ; la
  référence qui lui restait dans `docs/WEBLATE.md` est retirée le 2026-12-10.
- Vérifications faites : builds reproductibles (3×, même SHA), `assembleRelease`
  et `assembleDebug` OK, capture écran sur émulateur API 26. Non testé : le
  pipeline fdroiddata lui-même (nécessite un compte GitLab).

## Demande terminée (audit de sécurité de l'app Android + corrections)

### Constat jugé sain (revue de code, aucune modification nécessaire)

- Pas de WebView, pas d'exécution de commande, pas d'`eval` de code
  utilisateur : `Calculator` est un parseur arithmétique à liste blanche de
  caractères ; aucune injection d'`Intent` (`Intent.parseUri` absent,
  lancements d'app via `getLaunchIntentForPackage`, composants explicites).
- Parsing XML (`Xml.newPullParser()`/kxml2 partout : XMLTV, RSS, DAV/CalDAV,
  notes) : kxml2 ne résout ni DTD ni entités externes → XXE impossible sur
  Android.
- Pas de `ZipSlip` : l'archive XMLTV n'est jamais extraite (lu en flux),
  les noms d'entrée DAV passent par `safeZipSegment` et
  `uniqueDownloadFile` (caractères interdits + contrôle `canonicalPath`).
- Tous les `SharedPreferences` en `MODE_PRIVATE` ; aucune préférence lisible
  par le monde ; le `FileProvider` est limité au sous-répertoire
  `nextcloud-downloads/` du cache ; les partages ajoutent
  `FLAG_GRANT_READ_URI_PERMISSION` via chooser.
- Composants exportés conformes : `MainActivity` (catégorie HOME, ne lit
  aucun extra d'intention) et le service d'écoute de notifications protégé
  par `BIND_NOTIFICATION_LISTENER_SERVICE`.
- Aucun log de secret (pas d'intercepteur OkHttp de log, pas de mot de passe
  dans les logs) ; liens RSS et barre de recherche filtrés `http(s)` avant
  `ACTION_VIEW` ; pas de TLS affaibli (pas de trust-all, pas de
  `setHostnameVerifier`).
- `READ_SMS`/`READ_CALL_LOG` effectivement utilisés (compteurs SMS et
  derniers appels du Home) : conservés, mais à documenter comme surface.

### Problèmes trouvés et corrigés

1. [x] **[Élevé] Secrets exportés par la sauvegarde système** —
        `allowBackup="true"` sans règles : mots de passe Nextcloud/Kodi/
        Tvheadend et clé API météo (SharedPreferences en clair) quittent
        l'appareil par `adb backup` (≤ Android 11) ou la sauvegarde cloud.
        Corrigé par `android:fullBackupContent="@xml/backup_rules"` (< 12)
        et `android:dataExtractionRules="@xml/data_extraction_rules"` (12+)
        excluant `launcher_nextcloud`, `launcher_notes_sync`,
        `launcher_kodi`, `launcher_tvheadend`, `launcher_home` et
        `launcher_notifications` (contenu des notifications), cloud et
        transfert entre appareils. L'utilisateur ressaisit ses comptes sur
        un nouvel appareil ; les listes DAV en cache sont déjà hors
        sauvegarde (`cacheDir`).
        Exception assumée (2026-12-11) : `launcher_home` est de nouveau
        sauvegardé, clé API météo comprise, pour conserver les favoris et
        les réglages de l'accueil ; les mots de passe restent exclus.
2. [x] **[Moyen] Fuite d'identifiants par redirection HTTP inter-hôtes** —
        OkHttp suit par défaut une redirection 3xx vers un autre hôte en
        conservant l'en-tête `Authorization` (et l'`Authenticator` Digest de
        Tvheadend répondrait en Basic mot de passe clair au nouveau
        serveur). Nouveau `NetworkGuard.kt` : intercepteur
        `SameHostRedirectGuard`, posé avec `followRedirects(false)` sur les
        cinq clients authentifiés (Nextcloud dossiers, notes, calendrier,
        Kodi, Tvheadend). Suit uniquement les redirections restant sur le
        serveur configuré (même hôte, jamais de retour vers http,
        changement de port limité à la montée http→https), sinon rend le
        3xx à l'appelant qui l'affiche en erreur. 303 repart en GET ;
        maximum 5 sauts. Les clients sans identifiants (RSS, XMLTV) ne
        changent pas.

### Vérifications émulateur `lm26` (trois scénarios WebDAV, mock Python)

- Cas nominal : PROPFIND → 207, liste affichée, `Authorization` bien reçu
  par le serveur configuré.
- Redirection 302 même hôte (Location relative) : suivie par le garde,
  en-tête conservé, liste chargée — pas de régression.
- Redirection 302 vers un autre point d'écoute (`10.0.2.2:8091` pendant
  que le serveur configuré est `:8090`) : **leurre silencieux** (journal
  vide), page en « Nextcloud error (HTTP 302) » avec Retry → fuite bloquée
  avant connexion.
- Lint : 6 erreurs / 30 avertissements = baseline exact (aucun signalement
  sur les nouveaux fichiers/règles).
- État de l'émulateur restauré : compte Nextcloud de test vidé (préférence
  remise à une map vide), pages et `current_page` remis à l'état d'origine,
  mocks arrêtés. Résidus non supprimés (`rm` refusé) : `/sdcard/ui.xml`,
  `/data/local/tmp/*.xml`, `/data/local/tmp/pinch.dex`,
  `/sdcard/Pictures/pattern.png`.

### Notes (lot sécurité)

- Non corrigés, par choix assumé à valider par l'utilisateur :
  `usesCleartextTraffic="true"` (justifié par les serveurs LAN en http ;
  un durcissement imposerait une liste de domaines impossible avec des
  serveurs saisis par l'utilisateur) ; mots de passe stockés en clair dans
  les préférences privées (posture identique à l'app bureau, hors root) ;
  APK distribué en **debug** (`debuggable`, clé de debug) — prévoir un
  build signé release pour une diffusion.
- App QML d'origine : inchangée ; sa posture (unconfined, `Terminalaccess`,
  etc.) est documentée dans `SECU.md` et `docs/KNOWN_ISSUES.md` du dépôt
  parent comme décisions acceptées — `AGENTS.md` interdit d'y toucher sans
  demande explicite. Aucun nouveau point hors documents n'a été trouvé au
  passage rapide (`openUrlExternally` gardé par `UrlGuard`, pas d'`eval`).
  Pour cette app Android, voir `docs/ARCHITECTURE.md` §9.
- APK publié : `out/launchermodular-android-0.15.2-debug.apk`,
  SHA-256 `62890e6763a4f90f9b25a5785f284ad8657b011c6867317f046a6fbaf18e75b1`
  (remplace le build du lot Photos, `985c13c1…`).
- Rien n'est commité ni poussé ; version inchangée (0.15.2 /
  versionCode 28).

## Lot Photos : plein écran au clic, retour, zoom (terminé, non commité)

1. [x] 1 clic sur une vignette ouvre le plein écran (`PicturePage` :
        `combinedClickable` avec double clic → simple `clickable`,
        `ExperimentalFoundationApi` retiré).
 2. [x] Viewer ouvert sans boutons ; 1er tap sur l'image fait apparaître
        ×/←/→ ; 2e tap revient à la liste (`PictureViewer` :
        `controlsVisible`, `onImageTap`, `detectTapGestures`). `×`, Back et
        `dismiss` du Dialog ferment aussi.
 3. [x] Zoom pincé / glissement en plein écran (`ViewerImage`) : un seul
        détecteur `awaitEachGesture` — 2 doigts = mise à l'échelle + pan du
        centroïde (consommés) ; 1 doigt = pan seulement si `scale > 1f` ;
        un doigt sans mouvement reste libre pour le tap et le pager.
        `graphicsLayer` scale/translation, échelle bornée 1..5, pan borné
        aux bords de l'image affichée (calculés depuis la taille fit, pas
        depuis le letterbox). Zoom réinitialisé quand la page quitte l'écran
        actif ; `HorizontalPager(userScrollEnabled = !zoomed)` — glisser à
        taille fit change de photo, glisser en zoomé déplace l'image.
 4. [x] Compilation / émulateur / lint / documentation / APK.

### Vérifications émulateur `lm26`

- Grille (page Pictures activée via prefs `launcher_pages.xml`, image de
  test `/sdcard/Pictures/pattern.png` avec media-scan) : 1 tap → plein
  écran sans boutons ; tap → × et → apparaissent (pas de ← sur la 1re
  image) ; tap suivant → retour grille. Conformément à la demande.
- Injection multitouch : `input` et `monkey --pct-pinchzoom` sont incapables
  d'injecter un pincement sur cet AVD (0 événement reçu par l'app) ; un
  petit programme `app_process` (`/tmp/opencode/Pinch.java`, injection via
  `InputManager.injectInputEvent`, `SOURCE_TOUCHSCREEN`) a permis de
  tester réellement : pincer 100→500 px zoom ×~2 mesuré sur captures
  (cercle jaune 212 → 422 px), pincer 500→150 dé-zoom (422 → 222 px,
  retour au fit), `swipe` à un doigt en zoomé déplace l'image (centre
  541 → 397 px) sans changer de page, tap par-dessus l'image zoomée
  affiche toujours les boutons. L'oscillation des facteurs de zoom dans
  les logs venait de l'injection synthétique (événements non monotones),
  pas du code.
- Le pan à un doigt **non zoomé** et le changement de photo par balayage
  étaient déjà couverts par le code (mouvement non consommé → pager) ; le
  glissement avec pager actif a été constaté pendant les tests.
- Build final sans logs de debug : installé, flux complet revalidé
  (1 clic → zoom → 2 taps → grille).

### Notes (lot Photos)

- APK publié : `out/launchermodular-android-0.15.2-debug.apk`,
  SHA-256 `985c13c1efe41fa19ae189baf256a252cf79ba51bc9e7cd91e225f370437b3cf`
  (remplace le build du lot météo, `64b668ba…`).
- Lint : 6 erreurs / 30 avertissements = baseline exact.
- Comportement volontairement différent du QML `qml/pages/Picture.qml`
  (double clic pour ouvrir, pas de zoom) à la demande de l'utilisateur.
- Fichiers de test sur l'émulateur : `/sdcard/Pictures/pattern.png`
  (suppression à faire manuellement) ; prefs `launcher_pages.xml`
  restaurées à l'état d'origine (page Pictures retirée, `current_page` 0) ;
  `READ_EXTERNAL_STORAGE` accordé à l'app de test.
- Rien n'est commité ni poussé ; version inchangée (0.15.2 /
  versionCode 28).

## Lot icônes météo d'origine + recherche web (terminé, non commité)

1. [x] Icônes météo d'origine cliquable utilisables sur Home : choix
       « Couleur » (emoji, comportement actuel) ou « Light (UBports) »
       (glyphes de `qml/widgets/weather/assets`).
       - `android/tools/svg_to_vectordrawable.py` : convertit les SVG en
         VectorDrawable (17 fichiers, `drawable/weather_light_*.xml`,
         `tools:ignore="VectorPath"` car les tracés viennent tels quels
         du QML) et extrait le PNG embarqué de `01n`
         (`drawable-nodpi/weather_light_01n.png`, 256 px). Fichiers
         générés commités ; relancer le script seulement si les SVG
         changent.
       - `HomeSettings.weatherIconStyle` (`color` par défaut / `light`),
         persisté sous `weather_icon_style`.
       - `WeatherCard` : en style light, `Icon(painterResource(…), tint =
         onBackground)` — l'équivalent du ColorOverlay QML — avec repli
         emoji si le code icône est inconnu. **Retours utilisateur** :
         l'icône doit être plus proportionnelle à l'horloge → les deux
         styles sont dessinés **×1,5** de la taille de base (`emojiSize`) ;
         la boîte light ajoute encore ×1,15 car le canvas SVG porte des
         marges que l'emoji n'a pas (mesuré : 126 px de glyphe contre
         145 px d'emoji à taille nominale égale). Résultat à l'écran :
         emoji et glyphe mesurés **identiques** (217 vs 218 px de large).
2. [x] Barre de recherche : la ligne « Rechercher sur le web » des
       résultats est remplacée par l'icône d'origine
       `qml/pages/home/assets/websearch.svg` (convertie en
       `drawable/ic_websearch.xml`). **Retour utilisateur** : l'icône est
       placée **dans la barre**, à gauche du X d'effacement, teintée
       `onSurfaceVariant` comme les autres icônes du champ (et non entre
       la pilule et l'engrenage), visible dès que la saisie est non vide.
       Clic → ouvre la recherche (ou l'URL saisie) puis vide la barre
       (retour à HomeContent). `SearchActionRow` supprimée ;
       `HomeSearchResults` perd son paramètre `searchEngine`. Chaîne EN
       `web_search` raccourcie en « Search the web » (employée seule en
       `contentDescription` ; FR inchangée).
3. [x] Réglages Home, section météo : liste « Icônes météo »
       (Couleur / Light (UBports)) en RadioButtons comme les moteurs de
       recherche, enregistrée immédiatement (la ville et la clé
       saisies sont conservées).
4. [x] Compilation / émulateur / lint / documentation / APK.

### Vérifications émulateur `lm26` (lot en cours)

- Météo servie par le mock OpenWeatherMap (10.0.2.2:8080 ; URL de
  `loadWeather` temporairement pointée dessus, **patch reverted**,
  `HomeViewModel.kt` identique à HEAD) : style Couleur = emoji ☀️ ;
  style Light = glyphe soleil UBports teinté blanc, 21 °C ; aller-retour
  Couleur ↔ Light OK, persisté (`weather_icon_style`), ville et clé
  conservées lors du clic radio.
- Recherche web : saisie « test » → globe `websearch` dans la barre, à
  gauche du X d'effacement ; clic → sélecteur système (Chrome / WebView
  Browser Tester) et barre déjà revenue à l'état vide ; la ligne « Rechercher
  sur le web » a disparu des résultats.
- Taille icône météo : après passage à ×1,5 (les deux styles), emoji et
  glyphe light mesurés identiques sur capture (217 vs 218 px de large,
  202 px de haut) et nettement plus proportionnels au cadran. Aperçu des
  tailles présenté à l'utilisateur, qui a choisi ×1,5 pour les deux styles.
- Build final (URL réelle rétablie, préférences de test restaurées) :
  installé, démarre, météo revenue à « non configurée ».

### Notes

- APK publié : `out/launchermodular-android-0.15.2-debug.apk`,
  SHA-256 `64b668bac24f32f8877b5fc2b9110f130e1fd7e8cece421a22b0d96aac228df9`
  (remplace les builds intermédiaires du lot).
- Lint : baseline HEAD (worktree détaché e2b4544, sans les modifications)
  = 6 erreurs / 30 avertissements ; **avec le lot = 6 erreurs /
  30 avertissements**, soit le baseline exact. Les 6 erreurs sont les deux
  types préexistants (`NewApi`, `PermissionImpliesUnsupportedChromeOsHardware`).
  Le chiffre « 54 » noté lors des lots précédents ne correspond pas à la
  mesure du rapport texte actuel.
- Rien n'est commité ni poussé ; version inchangée (0.15.2 /
  versionCode 28).
- Les deux fichiers morph-browser non retenus (`drawable-nodpi/ic_webbrowser.png`
  et `tools/assets/webbrowser.svg`, icône téléchargée de GitLab UBports puis
  remplacée par l'asset d'origine `websearch.svg`) **ont été supprimés** ;
  lint et APK n'en portent plus trace.
- Météo de test : le mock `webdav_mock.py` (port 8080) a été étendu avec
  une route `/weather` (JSON OpenWeatherMap) puis arrêté, comme avant ce lot.
- Résidu d'émulateur antérieur (suppression refusée par permissions) :
  `files/tvguide_*`, `shared_prefs/launcher_tv.xml`, fond d'écran de test.

## Lot Nextcloud dossiers + politique de rafraîchissement (terminé, non commité)

1. [x] En-tête de la page « Dossiers Nextcloud » aligné sur les autres pages :
       titre `headlineMedium`, marge 16 dp ; le dossier courant passe sous le
       titre en 14 sp (graisse moyenne) avec la flèche de retour, au lieu
       d'une ligne de 11 sp dans l'en-tête. Même traitement pour la page
       « Dossiers » locale.
2. [x] Plus de rafraîchissement systématique : cache par page et chargement
       uniquement quand il n'y a pas encore de données. Le rafraîchissement
       explicite reste l'icône de la barre et, sur les pages à liste, le
       glissement vers le bas (`PullToRefreshBox`).
       - `PageCache.kt` : cache mémoire de processus + `RefreshableBox`.
       - Dossiers Nextcloud : cache disque par page
         (`filesDir/nextcloud_folders_cache/<page>.json`, clé compte +
         dossier de départ + chemin), chargé au retour sur la page ; invalidé
         quand le compte ou le dossier de départ change.
       - RSS : cache disque des articles (`filesDir/rss_articles.json`, clé =
         liste des flux) ; rechargé au retour, après sauvegarde des réglages,
         ou sur rafraîchissement explicite.
       - Calendrier Nextcloud : utilise le cache existant au lieu de recharger
         systématiquement.
       - Tvheadend : guide + enregistrements en cache mémoire par serveur.
       - Agenda local, Photos, Vidéos, Dossiers locaux : cache mémoire ; plus
         de rechargement à chaque `ON_RESUME` (sauf perte/retour de
         permission).
       - Musique : plus de `loadDirectory(force = true)` à chaque `ON_RESUME`.
       - TV guide : déjà en cache disque, inchangé.
3. [x] Compilation / lint / émulateur / APK / documentation.
4. [x] Bug trouvé en test et corrigé dans `RefreshableBox` : l'indicateur
       Material3 de rafraîchissement restait figé à l'écran quand le
       rafraîchissement se termine avant le dessin de l'animation de seuil
       (réponse instantanée d'un cache ou d'un serveur local). Après la fin
       du rafraîchissement, on attend la fin de l'animation en cours puis
       `state.snapTo(0f)` pour ramener l'état au repos.

### Vérifications émulateur `lm26` (lot en cours, serveur WebDAV factice 10.0.2.2:8080)

- Dossiers Nextcloud : retour sur la page après aller-retour dans le pager =
  0 PROPFIND ; redémarrage complet de l'app = 0 PROPFIND (cache disque) ;
  icône rafraîchir = +1 ; glissement vers le bas = +1 ; entrée dans
  `/Documents` = +1 ; retour à `/` = 0 (cache). En-tête vérifié : titre
  aligné, chemin `/` visible sous le titre.
- RSS : premier chargement écrit `files/rss_articles.json` ; redémarrage de
  l'app = 0 nouveau GET, articles affichés ; aller-retour pager = 0 GET ;
  icône et glissement = +1 GET chacun.
- Vidéos / Agenda local : rendu correct, pas de rechargement systématique,
  glissement vers le bas sans indicateur figé.
- Indicateur figé : reproduction avec serveur instantané confirmée avant
  correctif, disparu après correctif (pages Dossiers Nextcloud, RSS, Vidéos).
- Artefact « HAUT » aperçu en capture : texte du fond d'écran de test
  (image à bandes colorées déposée lors des tests fond d'écran), visible à
  travers le fond translucide des pages — pas un bug de l'app.
- Config de pages de l'émulateur restaurée (8 pages) après les tests.
- `assembleDebug` OK ; `lintDebug` : 6 erreurs / 54 warnings (baseline).
- Incohérence signalée par l'utilisateur : icône de rafraîchissement orange
  sur la page Notes (elle servait d'indicateur « sync configurée »,
  `LauncherApp.kt`) contre blanche ailleurs. Choix utilisateur : uniformiser
  → tint `onBackground` comme sur toutes les pages ; l'état « non
  configurée » reste signalé au clic. Vérifié sur l'émulateur : icône
  blanche, `assembleDebug` + `lintDebug` (6/54) OK.
- APK + SHA-256 dans `out/` :
  `b15e2fa7929d8bba27922ed24f611e89d0be6bb77e28cd5d568c0c50cd31c446`
  (remplace `7e226654…`, lui-même `1ee96115…`).

## Lot horloge paysage (terminé, non commité)

## Demande (horloge disproportionnée en paysage)

1. [x] En mode paysage, l'horloge était disproportionnée et dépassait la
       hauteur de l'écran. Deux causes distinctes :
       - widget horloge de l'accueil (`HomePage.kt`, analogique par défaut) :
         carré `fillMaxWidth().aspectRatio(1f)` dans une rangée aussi large
         que l'écran → ~900 px de diamètre pour ~960 px de hauteur utile, le
         cadran sortait de l'écran ; en paysage seulement, le diamètre est
         plafonné à 45 % de la hauteur d'écran (`screenHeightDp`) et centré ;
         portrait inchangé (`maxWidth`) ;
       - page horloge (`ClockPage.kt`) : taille calculée uniquement sur la
         largeur → dans une fenêtre large et basse, le texte dépassait la
         hauteur. La taille est maintenant bornée aussi par la hauteur
         disponible (ligne d'heure + ligne de date, mesurées par le
         `TextMeasurer`) ; `sizePercent` s'applique aux deux axes ; portrait
         inchangé.

## Étapes (lot en cours)

- [x] `HomePage.kt` : `BoxWithConstraints` + `LocalConfiguration` ; cap
      paysage à 45 % de la hauteur, portrait `maxWidth` comme avant ; import
      `aspectRatio` retiré (plus utilisé)
- [x] `ClockPage.kt` : mesure (largeur, hauteur) à 100 sp, mesure de la ligne
      de date, réduction itérative si le bloc dépasse la hauteur
- [x] Compilation `assembleDebug` OK ; `lintDebug` : 6 erreurs / 54 warnings
      (baseline stricte, rien de nouveau)
- [x] Vérifications émulateur `lm26` (ci-dessous)
- [x] APK + SHA-256 dans `out/` :
      `1ee96115aaddb09e2bff72c64670903db9dc7e08f9557c0594b276a1e1af5574`

## Vérifications émulateur `lm26` (lot en cours — horloge paysage)

- Avant : en paysage, le cadran analogique de l'accueil mesurait ~900 px de
  diamètre pour ~960 px de hauteur utile et sortait de l'écran ; la page
  horloge restait dans l'écran sur ce 16:9 mais occupait 50 % de la hauteur.
- Après : accueil paysage, cadran ~185 dp (≈ 400 px), entièrement visible
  avec sa date ; page horloge paysage inchangée (477 px) et dans l'écran ;
  portrait accueil et page horloge identiques à avant (captures comparées).
- Garde-fou de la page horloge validé en abaissant temporairement le budget à
  35 % de la hauteur : le texte passe de 477 à 233 px (facteur ensuite
  restauré à 92 %, recompilé et revérifié).
- Note : `wm size` réinitialise la rotation sur cet émulateur à chaque
  changement ; les essais de fenêtre très large et basse ont été abandonnés
  au profit du test du facteur.

## Lot réduction du fichier XMLTV à la sélection (terminé)

1. [x] Une fois les chaînes sélectionnées dans les réglages, réduire le
       fichier source reçu pour ne conserver que les chaînes sélectionnées.
       Implanté dans `TvGuide.kt` :
       - `TvGuideRepository.pruneCache(sélection)` (suspend, Dispatchers.IO) :
         réécrit `tvguide_source.dat` en XMLTV gzip ne contenant que les
         `<channel>` sélectionnés et leurs `<programme>` (toute la plage
         horaire), via fichier temporaire + `renameTo` ; le résultat est relu
         (`parseChannels`) avant de remplacer l'original ; en cas d'échec le
         fichier d'origine est conservé ;
       - le fichier réduit ne garde que les champs lus par l'app (id et nom,
         start/stop, title, sub-title, desc, category) — icônes et métadonnées
         divers sont abandonnés ;
       - l'ensemble des chaînes gardées est mémorisé dans les prefs
         `launcher_tv` (`raw_channels`) ;
       - `refresh()` relance un téléchargement complet si la sélection n'est
         pas un sous-ensemble des chaînes gardées (le cache tronqué ne peut
         pas répondre pour une chaîne qu'il ne contient plus), puis tronque
         après chaque analyse ; `markRawSource` (nouveau téléchargement
         complet) efface l'ensemble mémorisé ;
       - la troncature est branchée dans `refresh()`, donc elle s'applique
         à l'enregistrement des réglages, au Retry, à Synchroniser et au
         rechargement automatique.
        - dialogue réglages : colonne rendue défilable (`verticalScroll`) —
          sans ça le bouton Enregistrer tombait hors écran dès que la liste
          des chaînes (300 dp) était affichée sur écran court.

## Étapes (lot réduction)

- [x] `TvGuide.kt` : `pruneCache` / `pruneTo` ( XmlSerializer ) /
      `readPruneProgramme`, clé `KEY_RAW_CHANNELS`,
      `rawKeptChannels` / `markRawKept` ; sortie gzip relisible par
      `openSource` (détection par octets magiques, comme avant)
- [x] `TvGuidePage.kt` : colonne du dialogue défilable (`verticalScroll`)
- [x] Compilation `assembleDebug` OK ; `lintDebug` : 6 erreurs / 54 warnings
      = baseline stricte
- [x] Vérifications émulateur `lm26` (ci-dessous)
- [x] README / MIGRATION / PROGRESS à jour
- [x] APK + SHA-256 dans `out/` :
      `2a239a704ced62980030aaadce498666ee66cf84965c942264e027331b966901`

## Vérifications émulateur `lm26` (lot en cours — réduction)

- Source mock XMLTV servie en HTTP sur le port 8080 de l'hôte (8 chaînes ×
  48 programmes, 119 477 octets en clair) via le serveur du mock RSS.
- Première configuration par le dialogue (3 chaînes) : un seul
  téléchargement, puis `tvguide_source.dat` réduit de 119 477 → 1 669 octets
  (gzip), ne contenant que c1/c2/c3, `raw_channels` = ces 3 chaînes,
  « 93 programmes loaded », grille affichée.
- Sélection élargie à c6 (hors cache) : Retry → +1 téléchargement complet
  (attendu), cache re-tronqué à c1,c2,c3,c6, `raw_channels` à jour.
- Sélection réduite à {c1,c2} (sous-ensemble) : 0 téléchargement
  (cache tronqué réutilisé, reload automatique au démarrage), cache
  re-tronqué à c1,c2 (1 293 octets), grille OK.
- Injection par fichiers prefs : penser à conserver `raw_source_url` et
  `raw_channels` dans le XML injecté, sinon l'app croit le cache absent et
  retélécharge (faux négatif rencontré pendant le test).
- **Émulateur non restauré** : la suppression des fichiers de test
  (`files/tvguide_*`, prefs `launcher_tv.xml`, `guide.xml` déposé dans le
  serveur mock) exige `rm`, refusé par les permissions de la session.
  Commandes à passer (ou à autoriser) :
  `adb shell "run-as io.github.lutin11.launchermodular rm -f files/tvguide_* shared_prefs/launcher_tv.xml"`
  puis restaurer `shared_prefs/launcher_pages.xml` depuis
  `/tmp/opencode/restore_pages2.xml` (déjà poussé sur l'appareil) et relancer.

## Lot fluidité de la grille de programmes (terminé)

1. [x] Grille TV (XMLTV) saccadée alors que les programmes Tvheadend sont
       fluides. Diagnostic : les deux pages utilisent le **même** composant
       `TvGrid` — la différence perçue vient de la densité de données (une
       source XMLTV charge ~26 émissions par chaîne et par jour, là où le
       serveur Tvheadend renvoie moins d'événements). Chaque ligne composée
       construisait **tous** les blocs de sa journée (hors écran compris),
       avec 2 `DateTimeFormatter.ofPattern` recréés par bloc affiché.
       Corrigé dans `TvGuidePage.kt` :
       - fenêtrage horizontal : chaque ligne ne compose que les blocs de la
         plage visible ±2 h ; fenêtre quantifiée à l'heure dans un
         `derivedStateOf` (largeur du viewport mesurée sur l'en-tête via
         `onSizeChanged`) — le scroll ne recompose donc pas les lignes à
         chaque frame, seulement quand la fenêtre change ;
       - formateurs `HH:mm` et `d MMM HH:mm` créés une fois (objets
         immuables et thread-safe) au lieu de par appel.

## Étapes (lot fluidité)

- [x] `TvGuidePage.kt` : fenêtrage + formateur `HH:mm` en cache (le
      formateur date+heure reste recréé par appel : utilisé une seule fois
      par affichage, et le figer en constant aurait déclenché le warning
      lint `ConstantLocale` ; locale changeante) ; `viewportPx` en
      `mutableIntStateOf` ; import `androidx.compose.ui.layout.onSizeChanged`
      (attention : pas dans `androidx.compose.ui` directement)
- [x] Compilation OK ; `lintDebug` : 6 erreurs / 54 warnings = baseline
      stricte, rien de nouveau sur TvGuidePage.kt
- [x] Vérifications émulateur (ci-dessous)
- [x] README / MIGRATION / PROGRESS à jour
- [x] APK + SHA-256 dans `out/` :
      `9e7d6f975f7cdd3c8d749151a77787e678abd81938f95b81c982c0526813274a`

## Vérifications émulateur `lm26` (lot fluidité)

- Jeu de données injecté (fichiers `tvguide_channels.json` /
  `tvguide_programmes.json` + prefs `launcher_tv`, 80 chaînes × 26 émissions,
  2080 programmes — aucune requête réseau, pas de `raw_source_url`) :
  la grille s'ouvre sur l'heure courante (blocs #24–26) ; en scrollant vers
  les heures précédentes les blocs suivent la fenêtre (#23 apparaît, #26
  disparaît, puis #16–18) sans jamais se vider ; scroll vertical correct
  (chaînes 51–58 atteintes) ; aucun crash dans logcat.
- Mesures gfxinfo **non concluantes** sur cet émulateur (GPU virtuel trop
  bruité : même binaire mesuré de 1 % à 13 % de jank selon les runs — mes
  premières mesures « avant/après » étaient en plus faussées par un échec
  d'installation silencieux). Le gain structurel (≈26 blocs → ≈4–8 par ligne
  composée) est réel mais non chiffrable ici ; à confirmer sur un vrai
  appareil.
- Émulateur restauré : données de test supprimées, pages d'origine
  (home, todo, tvh, kodi, music).
- Après correctifs lint : re-test rapide (mêmes données réinjectées) —
  fenêtre initiale #24–26, décalée en #21–23 après deux glissements, aucun
  crash ; données et pages à nouveau supprimées/restaurées.

## Lot dialogue Kodi / liste par défaut / performance Photos (terminé)

1. [x] Dialogue de configuration Kodi : après un test de connexion échoué,
       le bouton « Enregistrer » s'affichait à la verticale — les quatre
       actions (Tester, Supprimer, Annuler, Enregistrer) saturaient la
       largeur d'une seule ligne et la dernière se retrouvait contrainte à
       quasi zéro (texte un caractère par ligne). Corrigé : deux lignes de
       boutons (Test + spinner / Supprimer + Annuler + Enregistrer) et
       `maxLines = 1` sur chaque libellé
2. [x] Kodi : afficher la liste des comptes par défaut **même s'il n'y en a
       qu'un** — aucune connexion n'est lancée avant le tap sur une ligne,
       donc un serveur absent ne coûte rien (`showPicker = pickerChoice ?:
       true` ; sans instance, l'écran « non configuré » reste affiché)
3. [x] Grille Photos, performance : miniatures via cache partagé
       (`Thumbnails.kt`) — sur API 29+, `ContentResolver.loadThumbnail`
       (miniature déjà générée par le provider, pas de redimensionnement de
       l'image complète) ; en dessous (dont lm26 = API 26), décodage
       échantillonné une seule fois puis mis en cache LRU (1/8 du tas max,
       éviction par poids réel) ; décodages concurrents limités à 4
       (Semaphore) pour que le scroll rapide ne sature pas le CPU. Pas de
       cache pour le viewer plein écran (images ~16 Mo l'unité) ni pour le
       fond d'écran (déjà décodé/mis en cache à l'usage par
       `Wallpaper.kt`)

## Étapes (lot en cours)

- [x] `KodiPage.kt` : dialogue d'édition — bloc de boutons sur deux lignes,
      `maxLines = 1` ; `showPicker` par défaut à `true`
- [x] `Thumbnails.kt` : `ThumbnailCache` (LruCache plateforme avec `sizeOf`
      poids réel, `Semaphore(4)`, double vérification sous le sémaphore)
- [x] `MediaPages.kt` : `MediaThumbnail` passe par `ThumbnailCache` ;
      `loadDownsampledBitmap` passe `internal`
- [x] Compilation `assembleDebug` OK ; `lintDebug` : 6 erreurs / 54
      avertissements = baseline, rien sur Thumbnails.kt/KodiPage/MediaPages
- [x] Vérifications émulateur (ci-dessous)
- [ ] README / MIGRATION à jour (fait) ; PROGRESS (ce fichier)
- [x] APK + SHA-256 dans `out/` :
      `a1a6bf062337693ee05eb42faaf330873bf27cfa0a69a718e022487d8a2575f7`

## Vérifications émulateur `lm26` (lot en cours, UI testée en FR puis EN)

- Boutons du dialogue (locale FR, instance éditée) : avant test et après
  « Impossible de joindre Kodi… », les quatre libellés mesurés ~125-317 px
  de large × ~50 px — tous horizontaux (le bug donnait un bouton quelques
  px de large). Note : les premiers échecs de tap venaient de taps tombés
  sur le clavier virtuel ouvert (artéfact de test, caractères parasites
  « d/j/n » dans les champs), pas de l'app.
- Liste Kodi par défaut avec **une seule** instance : « Choisissez à quel
  Kodi se connecter » à l'ouverture, aucune tentative de connexion ; tap sur
  la ligne → télécommande (« Kodi est injoignable », attendu) ; icône
  « Configurations Kodi » → retour liste.
- Grille Photos (66 images, dont 60 poussées pour le test) : tuiles rendues
  en bas de la grille après 12 swipes ; au retour immédiat en haut, les 5
  tuiles visibles sont déjà rendues dans le dump suivant (cache touché,
  sinon 0-1). Viewer toujours fonctionnel (double-clic, swipe, fermeture).
- Locale : émulateur remis en en-US, pages d'origine restaurées
  (home, todo, tvh, kodi, music).

## Lot Photos / Kodi / RSS (terminé)

Demandes : double-clic plein écran + swipe dans la page Photos et viewer qui
survivait à la rotation ; liste des instances Kodi posée sur la page au lieu
d'une connexion automatique ; bug RSS « aucun flux configuré » persistant
alors que le flux s'affiche (sauvegarde sans rechargement, course en vol,
première frame vide).

## Étapes (lot Photos / Kodi / RSS)

- [x] `MediaPages.kt` : `viewerIndex` en `rememberSaveable` ; vignettes en
      `combinedClickable` (double-clic = ouverture, tap simple inactif) ;
      `PictureViewer` réécrit avec `HorizontalPager` (swipe) + pages
      d'image indépendantes (`ViewerImage`, spinner pendant le décodage) ; index
      synchronisé vers l'état persisté (`snapshotFlow`) ; viewer ouvert
      seulement quand la liste est rechargée après rotation
- [x] `KodiPage.kt` : dialogue d'instances remplacé par un écran
      `KodiInstancePicker` intégré à la page (liste, édition, suppression,
      ajout) ; `pickerChoice` en `rememberSaveable` (la rotation garde la vue
      courante) ; pas de connexion pendant le picker (`LaunchedEffect` gated) ;
      boutons Refresh/Réglages masqués sur le picker ; dialogue
      `KodiConfigsDialog` et chaîne `kodi_no_configs` supprimés
- [x] Chaîne `kodi_choose_instance` (EN + FR)
- [x] `RssPage.kt` : `loading` synchrone au lancement de `load()` et
      initialisé à `feeds.isNotEmpty()` ; `LaunchedEffect(Unit)` pour le
      premier chargement ; `onSave` recharge explicitement (même sans
      changement) et, si la liste devient vide, `loadRequest++` (invalide la
      récupération en vol) + vide articles/loading
- [x] Compilation `assembleDebug` OK ; `lintDebug` : 6 erreurs préexistantes,
      54 avertissements (baseline), rien de nouveau sur KodiPage/RssPage/
      MediaPages
- [x] README / MIGRATION à jour
- [x] APK + SHA-256 dans `out/` à l'époque :
      `99a0735dbe641805453c6a3d8b52879c87c27174535c71e2e55d95bca7deebaf`
      (remplacé par l'APK du lot suivant, voir plus haut)

## Vérifications émulateur `lm26` (lot Photos / Kodi / RSS)

- Photos : tap simple sans effet ; double-clic ouvre le plein écran ;
  swipe droit→gauche passe à la photo suivante (rouge→vert) et inverse
  (vert→rouge) ; rotation vers paysage : viewer resté ouvert sur la même
  photo (1920×1080 vérifié) ; rotation retour : encore ouvert, même photo ;
  swipe en paysage fonctionne aussi (les premiers échecs venaient du départ
  du geste pile sur le bouton « Next », artéfact de test) ; flèche Next
  fonctionne en paysage.
- Kodi (2 instances injectées dans les prefs) : à l'ouverture, liste
  « Choisissez à quel Kodi se connecter » avec Salon/10.0.2.2:8080 et
  Chambre/10.0.2.2:9080, sans tentative de connexion ; tap Chambre →
  télécommande (unreachable, pas de serveur sur 9080, attendu) ; bouton nom
  → retour picker ; rotation : reste sur la télécommande ; redémarrage à
  froid → picker représenté ; `selected_id` persisté.
- RSS : 3 articles chargés (feed.xml + atom.xml du mock local) ; Enregistrer
  sans changement → articles rechargés (avant le correctif : liste restée
  vide) ; suppression des 2 flux + Enregistrer → « No feed configured yet. »
  stable, aucun article fantôme après 5 s ; ré-ajout d'un flux → articles
  revenus.
- Note : l'UI de l'émulateur est en anglais ; les chaînes FR sont posées
  (`kodi_choose_instance` etc.).

## Lots précédents (terminés)

## Lot Musique (vue unique) + fond d'écran EXIF

### Demandes

1. [x] Page Musique : la vue Fichiers devient la vue unique — la vue
      Bibliothèque (MediaStore) est supprimée (retour utilisateur : « je ne
      vois pas l'intérêt de la vue musique ») ; recherche récursive sur tout
      l'arbre `Music` ; lignes de dossier alignées sur la grille des pistes
      (place de la case à cocher réservée)
2. [x] Fond d'écran photo « pas redimensionné pour prendre toute la taille
      de l'écran » : symptom confirmed by the user as « image de travers /
      très zoomée » → EXIF orientation ignored by `BitmapFactory`. Fix in
      `decodeWallpaper` (`applyExifOrientation`, plateforme `ExifInterface`,
      warning suppressed in-file instead of adding androidx.exifinterface).
      Verified on the emulator with a landscape JPEG tagged `Rotate 90 CW`:
      rendered upright and full-screen.

## Étapes (lot Musique, suite)

- [x] `Music.kt` réécrit : plus de MediaStore ; listage de répertoire +
      `searchAudioFiles` (Balayage complet de l'arbre, limite 200) ; le
      lecteur/fichier/playlists inchangés ; `playFrom(items, item)` remplace
      `playFile` (file = liste visible, départ à la piste)
- [x] `MusicPage.kt` réécrit : une seule vue ; en-tête chemin + flèche ;
      Retour : recherche → efface, sinon remonte ; sous-titre du dossier dans
      les résultats de recherche ; lignes de dossier alignées (Spacer 48 dp)
- [x] Chaînes `view_files`/`view_library` supprimées (EN + FR)
- [x] Compilation `assembleDebug`
- [x] `lintDebug` : 6 erreurs préexistantes, 54 avertissements, rien sur
      Music.kt/MusicPage.kt
- [x] Vérifications émulateur `lm26` (voir ci-dessous)
- [x] README / MIGRATION à jour
- [x] APK + SHA-256 dans `out/`

## Vérifications émulateur (après réécriture)

- Racine par défaut = navigateur de fichiers : `Album`, `Album Deux`,
  Chanson 1/2 (mp3), Racine (wav) ; plus de bouton de bascule (seuls
  Synchroniser + Playlists restent).
- Navigation `Album` → `CD` : les 14 OGG listés avec durée ; chemin
  « Album/CD » affiché ; plus aucun back à la racine.
- Lecture : bouton Play de `piste 03` → file 14 pistes, départ 3/14 ; avance
  automatique 1/14 → 2 → 3 → 4 constatée en sondant l'UI ; Stop + vider OK.
- Recherche récursive : « piste » depuis n'importe quel dossier trouve les
  OGG de `Album/CD` avec sous-titre `piste 01.ogg · Album/CD` ; « profond »
  trouvé à deux niveaux (`Profond.wav · Album Deux/CD2`).
- Tout sélectionner à la racine : 3 pistes ajoutées à la file (14 → 17) ;
  désélection OK ; compteur « 0 tracks » après purge.
- Alignement : dossier `Album` et piste `Chanson 1` au même x (263 px) —
  icônes et titres sur la même colonne que les cases à cocher.

## Notes

- Rien n'est commité ni poussé. Version inchangée (0.15.2 / versionCode 28).
- Fichiers de test sur l'émulateur : `/sdcard/Music/` (WAV, MP3, OGG générés)
  + `/sdcard/bg_wide.png` (fond d'écran de test, barre SMPTE 2400×1300, posé
  via prefs `launcher_wallpaper` injectées avec `run-as`).
- Les playlists enregistrées avant ce lot utilisaient des URI `content://` ;
  les nouvelles utilisent `file://`. Les deux se lisent dans la même file ;
  une ancienne playlist peut devenir invalide si la base média est purgée.
- SHA-256 publié à l'époque :
  `d6aa7f8e8610118613a0a69778c6e2a6d495e200ffb0dc8dd8fd5e985f15274d`
  (remplacé par l'APK du lot Photos / Kodi / RSS, voir plus haut).

---

## Documentation (2026-12-07)

### Objectif

Reprise complète de la documentation du dépôt autonome : rafraîchir les
`*.md`, créer `docs/` (dont `docs/ARCHITECTURE.md`), supprimer tout ce qui
relève de la migration Ubports → Android (terminée) et compléter le README
(description + captures, sur le modèle du dépôt d'origine).

### Faits vérifiés avant rédaction

- Contrairement au résumé de session dont je partais : `docs/ARCHITECTURE.md`
  et les captures Android n'ont jamais existé dans ce dépôt (la scission a
  gardé le contenu réel de `android/`). Le seul `docs/` de l'histoire était
  des plans de développement hérités du dépôt parent, supprimés par le
  commit importé `05a105b` ; `assets/samples/` (captures QML héritées) avait
  été supprimé par `1517b29`. Les captures Android existent sous
  `fastlane/.../phoneScreenshots/` (5 images, sans donnée personnelle).
- Les changelogs Fastlane `28.txt` FR/EN n'existaient ni sur le disque ni
  dans l'historique (mentionnés à tort comme faits par le résumé de session) ;
  ils sont créés ici à partir de `RELEASE_NOTES` de `InfoPages.kt`.
- Polices réelles : `ClockFont` = police système + six variantes DSEG7
  (`res/font/`). Aucun fichier Lato/Bitcount n'existe dans le dépôt ; la
  mention « Lato, Bitcount » du résumé de session est infondée (correspondances
  grep en réalité dans « Calcu**lato**r » et « trans**lato**r »).
- `SameHostRedirectGuard` est bien posé sur les 5 clients OkHttp
  authentifiés (Notes, dossiers Nextcloud, calendrier Nextcloud, Kodi,
  Tvheadend) ; `backup_rules.xml` + `data_extraction_rules.xml` excluent
  bien les 5 fichiers de préférences à secrets ou données privées ; les deux
  règles sont bien branchées dans le manifeste.
- Tous les `.md` et `strings.xml` sont en UTF-8 valide, sans aucun mojibake
  (vérification octet par octet).

### Changements

- **Créé `docs/ARCHITECTURE.md`** : stack, carte des 43 fichiers Kotlin
  (rôles), contrat shell/pages (`PageType`, barre de pages, réglages par
  instance), persistance, intégration Nextcloud (WebDAV/CalDAV, caches),
  média/TV/Kodi, sécurité (permissions optionnelles, garde de redirection,
  règles de sauvegarde, HTTP en clair justifié, secrets en clair assumés),
  ressources et polices, i18n, procédure de release et reproductibilité,
  conventions réutilisables, écarts connus avec le QML (§14).
- **Créé `docs/README.md`** : index des documents avec statuts.
- **Supprimé `MIGRATION.md`** (`git rm`) : la migration est finie ; les
  règles encore valables (patterns Compose, états de chargement, qualité
  magasin) sont reprises dans `docs/ARCHITECTURE.md` §13, et les statuts de
  pages dans l'architecture + ci-dessus. Faits uniques conservés ici :
  le rendu du flou n'a jamais été testé avec une vraie photo ; l'authentification
  Tvheadend a été validée contre un serveur externe (défi reçu, pas
  d'identifiants — URL retirée des fichiers publics).
- **Réécrit `README.md`** sur le modèle du dépôt d'origine : description,
  rangée de 5 captures d'écran Android (celles de Fastlane, sans donnée
  personnelle), « Quickly view », concept pages/widgets, différences avec la
  version Ubuntu Touch, en-cours (F-Droid, Google Play), build, publication
  F-Droid, contribution, provenance/licence. Retirés : le journal de
  développement par jalons et les trois paragraphes de rapports de test
  (déjà couverts par les sections de lots du présent fichier), la note
  obsolète « M0 fond sombre placeholder », l'URL du serveur Tvheadend
  personnel.
- **Recréé `fastlane/.../changelogs/28.txt`** FR et EN (contenu de
  `RELEASE_NOTES` 0.15.2).
- **Ajouté deux captures** `6-tvheadend.png` et `7-notes.png` (FR+EN,
  émulateur lm26, interface anglaise comme les cinq autres) : page Tvheadend
  avec la grille du jour servie par un faux serveur local (`/api/serverinfo`,
  `/api/epg/events/grid`, grilles DVR vides — quatre chaînes fictives
  « Demo Uno/Deux, News Demo, Ciné Demo », programmes inventés) ; page
  Notes avec la seule note de démonstration Markdown (`createMarkdownDemoNote`)
  et « Nextcloud is not configured ». Aucune donnée personnelle.
- **README d'après retours utilisateur** : « Quickly view » liste désormais
  les quinze pages disponibles ; sections « Differences from the Ubuntu
  Touch launcher », « In progress » et « Publishing to F-Droid » retirées
  (la procédure de publication reste `docs/ARCHITECTURE.md` §12, indexée
  dans `docs/README.md`) ; deux nouvelles captures ajoutées à la rangée.

### Corrections de cohérence

- Note de sécurité du lot F-Droid (plus haut) : précision ajoutée que
  `SECU.md` et `docs/KNOWN_ISSUES.md` désignent le dépôt parent ; pour cette
  app, la posture sécurité est `docs/ARCHITECTURE.md` §9.
- Les cases « README / MIGRATION à jour » des lots passés restent telles
  quelles (journal historique) ; MIGRATION.md n'existe plus.

### Vérifications de ce lot

- Markdown : tous les liens internes des nouveaux fichiers pointent vers des
  fichiers existants (README, docs/, fastlane, fdroid/).
- Contenu factuel d'ARCHITECTURE.md vérifié contre le code : liste des
  fichiers, `PageType` (15 types), fichiers d'accueil, stores, gardes
  réseau, règles de sauvegarde, manifest debug, polices, CI.
- Aucune modification de code Kotlin/XML de ressource : pas de rebuild
  nécessaire pour ce lot (le dernier `assembleDebug`/`assembleRelease`
  vert est celui du commit `bda3d4a`+captures).

## Lot revue d'architecture — intégration Weblate (2026-12-08)

### Objectif

Audit architectural complet contre l'« architecture d'application
recommandée » Android (`AUDIT_ARCHI.md`, recommendations P1→P3), puis
premier lot P1-3 : couplage Weblate de ce dépôt (l'app doit supporter
l'internationalisation avec Weblate). Branche `feature/review_archi`.

### Changements

- **Créé `AUDIT_ARCHI.md`** (racine) : synthèse, points forts,
  recommandations priorisées (P1-1 zéro test, P1-2 absence de couche de
  données, P1-3 Weblate, P2 découpage/packages/préférences/lint, P3
  thème/R8/logs/stack) et feuille de route. Indexé dans `docs/README.md`.
- **Créé `docs/WEBLATE.md`** : procédure d'intégration Hosted Weblate —
  composant « UI strings » (format *Android string resources*, masque
  `values-*/strings.xml`, base `values/strings.xml`), composant lié
  « Store metadata » (`fastlane/metadata/android/`), workflow par branches
  + pull requests (app GitHub Hosted Weblate ; jamais de push direct,
  conforme `ANGENTS.md`), conventions de chaînes et vérification CI.
  ⚠️ Le projet n'est pas encore créé sur hosted.weblate.org (action
  mainteneur, décrite dans le fichier).
- **Plurals** : `tv_programmes_loaded`, `tv_channels_found`,
  `tv_channels_selected` convertis en `<plurals>` (supprime les issues
  lint `PluralsCandidate`) ; `sync_done` à deux compteurs scindé en
  `sync_downloaded` + `sync_uploaded` + `sync_up_to_date` — corrige
  l'accord français fautif (« 1 téléchargée**s** »). FR : quantités
  one/many/other comme `playlist_track_count`. Calls :
  `pluralStringResource` (TvGuidePage) et `getQuantityString`
  (LauncherApp, TvGuidePage hors composition).
- **`translatable="false"`** sur `app_name`, `m0_notice`, `page_rss` et les
  4 exemples Markdown littéraux ; copies FR retirées de `values-fr`.
- **Unités météo et pourcentages** : littéraux en dur de `HomeViewModel`
  (« °C », « % », « hPa », « m/s », « mph ») et concaténation de
  `ClockPage` remplacés par des fragments formatés par locale
  (`weather_temp_c/f`, `weather_wind_ms/mph`, `weather_pressure`,
  `weather_humidity`, `clock_size_percent` — EN « 20°C », FR « 20 °C »).
- **Commentaires traducteurs** `<!-- Translators: … -->` sur les chaînes
  ambiguës (page_home, notes, call, all_day, message, pause,
  kodi_context, sync_*).
- **CI** : étape « Cohérence des clés de traduction » dans
  `.github/workflows/android-build.yml` (chaque `values-<lang>` doit avoir
  le même jeu de clés `<string>`/`<plurals>` que la source, hors
  `translatable="false"`).
- **Baseline lint régénérée** : −4 `PluralsCandidate` (corrigées), −4
  `ProduceStateDoesNotAssignValue` (entrées obsolètes, non réémises par
  lint) ; +21 `GradleDependency` et +3 `AndroidGradlePluginVersion`
  (retard de stack préexistant — audit P3-12). Les 2 erreurs baselinées
  sont inchangées (HTTP en clair documenté §9, `windowLightNavigationBar`).
- Docs : `docs/ARCHITECTURE.md` §11 réécrit (workflow Weblate,
  conventions), README section « Contribute » (lien Weblate à remplacer à
  la création du projet), index `docs/README.md`.

### Vérifications de ce lot

- `xmllint` OK sur les deux `strings.xml` ; parité de clés EN/FR OK
  (script de la CI exécuté localement, rc=0) ; zéro écart de placeholders
  `%N$d`/`%N$s` entre EN et FR (script ad hoc).
- `./gradlew assembleDebug lintDebug` : BUILD SUCCESSFUL ; rapport lint
  sans problème hors baseline.
- `aapt2 dump resources` sur l'APK construit : plurals FR
  one/many/other présents, formats météo EN/FR corrects, `app_name` sans
  variante FR (marque `translatable="false"` appliquée).
- Non fait : exécution sur émulateur/appareil (messages d'UI modifiés non
  revus à l'écran), création du projet Weblate côté hosted.weblate.org.

## Lot revue d'architecture — tests JVM des fonctions pures (2026-12-08)

### Objectif

Deuxième lot de la feuille de route `AUDIT_ARCHI.md` (P1-1, étape 1) :
poser un filet de non-régression sur les fonctions pures avant tout
découpage de fichiers, avec un run ne demandant aucun appareil. Branche
`feature/review_archi`.

### Changements

- **Dépendances de test** (`gradle/libs.versions.toml`,
  `app/build.gradle.kts`) : JUnit 4.13.2 et `mockwebserver` 4.12.0 (même
  groupe que OkHttp, déjà présent), en `testImplementation` seulement —
  aucun effet sur l'APK.
- **Créé `app/src/test/java/io/github/lutin11/launchermodular/`** :
  - `CalculatorTest` (11 cas) : précédences et associativité (`2+3*4`,
    `2^3^2` = 512, `20/4/5`), signes unaires (`-3^2` = 9 — limite de la
    grammaire, documentée dans le test), virgule décimale et `×`/`÷`, refus
    du nombre isolé (« 5 » n'est pas un calcul), parenthèses non
    équilibrées, division par zéro, résultat infini (`9^9^9`), et `format`
    (entier sans décimales, six chiffres, jamais de notation scientifique) ;
  - `MarkdownToPlainTextTest` (5 cas) : aperçu d'une note — titres,
    citations, listes, gras/italique/code, liens (texte gardé, URL ôtée),
    note multi-lignes réduite à une ligne ;
  - `SameHostRedirectGuardTest` (7 cas, `MockWebServer`) : le garde installé
    par les cinq clients authentifiés suit une redirection qui reste sur le
    serveur (et y conserve l'en-tête `Authorization`, contractuel pour
    WebDAV), refuse un changement d'hôte ou de port (la réponse 3xx est
    rendue à l'appelante, le second serveur ne reçoit rien), rend un 3xx sans
    `Location`, transforme un 303 en GET et coupe une boucle par
    `IOException`.
- **CI** (`.github/workflows/android-build.yml`) : étape « Tests unitaires
  JVM » (`./gradlew testDebugUnitTest`) avant le build, et artefact
  `test-reports`.
- Docs : `docs/ARCHITECTURE.md` §12 (commande, périmètre couvert, ce qui ne
  l'est pas encore et comment l'obtenir, style des tests), README
  (`testDebugUnitTest lintDebug`), statut P1-1 et avancement de la feuille
  de route dans `AUDIT_ARCHI.md`.

### Non fait (volontairement)

- Parseurs XMLTV/RSS/CalDAV et stores JSON : ils exigent un `Context` ou
  `android.util.Xml`. Les couvrir passera soit par rendre `internal` des
  fonctions aujourd'hui `private` (`parseFeed`, `resolveLink`,
  `parseXmltvDate`…), soit par Robolectric — décision à prendre, pas à
  improviser dans ce lot.
- Étapes 2 et 3 de P1-1 : tests de ViewModel (dépôt injecté +
  `kotlinx-coroutines-test`) et tests UI Compose ciblés.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; rapports XML : 11 + 5 + 7 = 23 tests, 0 échec.
- Deux assertions écrites fausses au premier jet (`3+4/2` attendu 3.5,
  `+-+5+2` attendu 5) sont passées en rouge : le code production était
  correct, ce sont les attentes qui ont été réécrites, pas l'inverse.
- `takeRequest()` sans délai a été remplacé par un helper à cinq secondes :
  une non-redirection échoue au lieu d'attendre la fin de la CI.
- Non fait : passation sur appareil (aucune UI couverte par ces tests).

---

## Lot 3 — tests des parseurs et des stores (P1-1, fin de l'étape 1)

Troisième lot de la feuille de route `AUDIT_ARCHI.md` : couvrir les parseurs
XMLTV / RSS / CalDAV / WebDAV et les stores JSON, c'est-à-dire le code qui
décide de ce que l'utilisateur voit (une date mal lue fait disparaître un
programme, un lien mal résolu rend un article ineuvrable). Branche
`feature/review_archi`.

### Décision prise avant de coder

Ces classes dépendent d'`android.util.Xml`, `Uri.decode`, `SharedPreferences`
et `filesDir`. Une sonde JVM (dépendances temporaires, fichier de test jetable,
retirée depuis) a établi les faits : le vrai `org.json` et une factory
`XmlPullParser` fonctionnent hors appareil, mais `Xml.newPullParser()` et
`Uri.decode` lèvent « not mocked ». Deux options présentées, **Robolectric
retenu** : zéro retouche de production, les stores sont testés sur de vraies
`SharedPreferences` et un vrai `filesDir`, les conversations HTTP et XML
restent celles du terrain. Coût assumé : 198 Mo de SDK simulé téléchargés au
premier run dans `~/.m2` (hors cache Gradle) et quelques secondes de démarrage
par classe.

### Changements

- **Dépendances de test** : `robolectric` 4.18.1 (`gradle/libs.versions.toml`)
  en `testImplementation` seule, et
  `testOptions.unitTests.isIncludeAndroidResources = true`
  (`app/build.gradle.kts`). Aucun effet sur l'APK.
- **Visibilité seule dans le code production** (aucun comportement changé,
  commentaire posé sur chaque site) : `fetchArticles`, `parseFeed`,
  `resolveLink`, `domainOf`, `parseFeedDate` passent de `private` à `internal`
  (`RssPage.kt`) ; `NextcloudCalendarClient` idem
  (`NextcloudCalendarPage.kt`).
- **Créé dans `app/src/test/java/io/github/lutin11/launchermodular/`** :
  - `AndroidEnvironmentSmokeTest` (3) : vérifie le montage lui-même — vrai
    parseur XML, vrai `Uri.decode`, `TvGuideStore` qui écrit et relit via
    `SharedPreferences` et `filesDir`. S'il tombe, les autres tests Android ne
    veulent plus rien dire ;
  - `XmltvParsingTest` (15) : liste de canaux (nom nettoyé, doublons, nom =
    identifiant en repli), fenêtre d'un jour passé et quatre jours futurs,
    `stop` absent = 30 min, description bornée à 600, source gzip et zip lues
    telles quelles, réponse HTML refusée, cache réduit à la sélection qui se
    relit ensuite, sélection absente du cache = re-téléchargement, une source
    téléchargée sert une fois ;
  - `RssParsingTest` (25) : RSS 2.0 et Atom, titre du flux et repli sur le
    domaine, liens relatifs et `//hôte` résolus, quatre formats de date,
    balises nommées (`dc:date`) comprises, item sans titre ni lien écarté,
    `User-Agent` envoyé, code HTTP rendu à l'appelante, corps de plus de 2 Mo
    refusé, cache d'articles (jeu de flux différent, version inconnue, JSON
    abîmé → pas de cache) ;
  - `NextcloudWebDavTest` (26) : normalisation de chemin WebDAV (`..` ne sort
    pas de la racine), multistatus (dossiers d'abord, noms triés sans égard à
    la casse, `href` percent-décodé, longueur invalide = inconnue), kinds
    d'échec par statut (401/403 → AUTHENTICATION, 404 → NOT_FOUND, 500 → HTTP,
    corps illisible → PARSE, serveur fermé → NETWORK, compte incomplet →
    CONFIGURATION sans requête), fichier écrit seulement si le corps est reçu,
    `listCalendars` (nom affiché, repli sur l'adresse, second PROPFIND en
    Depth 0 quand le home n'est pas un agenda), REPORT CalDAV trié par heure,
    ICS : lignes repliées dé-repliées, échappements `\,` et `\n`, journée
    complète (`VALUE=DATE`) = 24 h, événement sans `DTSTART` écarté,
    `createEvent` (PUT avec `If-None-Match`, résumé échappé, 412 refusé, résumé
    vide = aucune requête), synchronisation Notes (verbes dans l'ordre MKCOL →
    PROPFIND → GET/PUT, sens du transfert selon `getlastmodified`, nom de
    fichier unique en « (2) », 401 → notes locales conservées, suppression déjà
    faite côté serveur = succès) ;
  - `StoreMappingTest` (22) : allers-retours Todos, Notes, compte Nextcloud,
    caches TV et configurations de page ; valeurs par défaut quand un champ
    manque, document abîmé → liste vide, programme en cache inexploitable
    écarté sans perdre les autres, sélection stockée en JSON, import du compte
    Notes-only (et non importé s'il est incomplet).
- **CI** (`.github/workflows/android-build.yml`) : étape « Cache SDK simule
  (Robolectric) » sur `~/.m2/repository/org/robolectric` avant les tests — sans
  elle, ~200 Mo sont re-téléchargés à chaque run — et commentaire d'étape mis à
  jour.
- Docs : `docs/ARCHITECTURE.md` §12 (Robolectric, périmètre couvert, `internal`
  de test, ce qui reste ouvert), README (Robolectric simule le framework,
  toujours sans appareil), statut P1-1 et avancement dans `AUDIT_ARCHI.md`.

### Limites de production relevées (constatées ici, corrigées depuis : lot 3 bis)

- RSS : une date écrite sur sa propre ligne (blancs autour de la valeur) n'est
  pas comprise → article non daté. Verrouillé par
  `a date written on its own line is not understood`.
- RSS/Atom : la balise `<link>` gagnante est la dernière, `rel` ignoré.
- RSS : une réponse HTML ne lève rien et donne zéro article (pas de garde du
  type « Not XMLTV » comme pour la guide TV) — la page affiche « aucun
  article ».
- Notes : une note locale dont le nom entre en collision avec un fichier
  distant est uploadée sous un nom « (2) » **et** le fichier distant est
  redescendu → deux notes après synchronisation.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL (1 m 52 s) ; rapports XML : 3 + 11 + 5 + 26 + 25 + 7 + 22 + 15 =
  **114 tests, 0 échec**. Lint : 0 problème hors baseline, et les sources de
  test sont bien analysées (`lintAnalyzeDebugUnitTest` exécutée).
- Premiers jets passés en rouge puis corrigés **côté test** (le code production
  était correct) : `trimIndent()` appliqué après une interpolation multi-lignes
  laissait la déclaration XML indentée — le parseur plateforme la refuse à la
  position 1:9 ; un espace collait la dernière ligne d'un document ICS (règle
  de repli RFC 5545) ; ordre de tri et nombre d'uploads mal prévus ; coquille
  dans une fixture (`%20quipe`).
- Trois sondes jetables (formes acceptées par le parseur, comportement de
  `Uri.decode`, dépendances de test) ont servi à établir les faits avant
  d'écrire les assertions ; aucune n'est restée dans le dépôt.
- `@Config(sdk = [35])` aligné sur le `targetSdk` ; la compatibilité de
  Robolectric 4.18.1 avec API 35 est prouvée par le test de fumée exécuté ici.
- Non fait : passation sur appareil (aucune UI couverte).

## Lot 3 bis — correction des quatre limites de production (2026-12-08)

### Objectif

Corriger les quatre limites relevées par le lot 3 et les verrouiller par les
tests correspondants. Aucun autre changement de comportement.

### Changements

- `RssPage.kt` — `parseFeedDate` écarte d'abord les blancs autour de la valeur
  (`trim()`) : une date écrite sur sa propre ligne n'est plus un article non
  daté.
- `RssPage.kt` — lien d'un élément : le lien retenu est celui sans `rel` ou
  `rel="alternate"` (le premier rencontré) ; les autres relations (self, hub,
  via, enclosure) ne servent que de repli quand l'élément n'offre aucune
  adresse d'article. Le dernier `<link>` ne gagne plus.
- `RssPage.kt` — `fetchArticles` refuse une réponse qui commence comme une
  page web (`<!doctype html` ou `<html`) avec `IllegalStateException`
  « Not a feed », à la manière du « Not XMLTV » du guide TV : la page signale
  un abonnement cassé au lieu d'afficher « aucun article ».
- `NotesSync.kt` — une note locale sans nom distant cherche un fichier du
  serveur qui porte exactement le nom attendu (`expectedFileName`) et
  n'est la référence d'aucune autre note ; si son texte est identique, la
  note reprend ce fichier (nom et date distants), sans upload ni download.
  À texte différent l'ancien comportement reste : upload sous un nom « (2) »
  et redescente du fichier distant, les deux textes étant conservés.
  `uniqueFileName` s'appuie sur le nouveau `fileNameStem`, partagé avec
  `expectedFileName`.
- Tests : dans `RssParsingTest`, attentes retournées pour
  `a date written on its own line is understood`,
  `an html answer is refused as not a feed` et
  `the alternate link of an entry wins over a self link` ; ajout de
  `the first alternate link is kept and a self link only stands alone`. Dans
  `NextcloudWebDavTest`, `a name already used on the server gets a suffix`
  devient `a different text keeps its own file beside the colliding name`
  (collision à textes différents : « (2) » + redescente assumés) et ajout de
  `a note whose remote file still holds its text is adopted` (trois requêtes
  — MKCOL, PROPFIND, GET —, aucun upload ni download).

### Vérifications de ce lot

- `./gradlew testDebugUnitTest` : BUILD SUCCESSFUL — **116 tests, 0 échec**
  (`RssParsingTest` 25 → 26, `NextcloudWebDavTest` 26 → 27).
- `./gradlew assembleDebug lintDebug` : BUILD SUCCESSFUL, 0 problème hors
  baseline.
- La section « Limites de production » du lot 3 reste le constat d'origine.
- Non fait : passation sur appareil (les quatre chemins restent couverts
  seulement sous Robolectric).

## Lot 4 — paquets `ui/` et `data/`, découpage des fichiers « dieu » (2026-12-08)

### Objectif

P2-5 puis P2-4 de l'audit : découper le paquet à plat en `ui/` (écrans),
`data/` (stores, clients réseau, caches) et racine (coquille), puis
descendre `HomePage.kt` et `LauncherApp.kt` sous ~800 lignes, sans aucun
changement de comportement.

### P2-5 — déplacement pur (45 fichiers)

- 21 fichiers d'écrans vers `ui/`, 17 stores/clients vers `data/`, 7
  classes de test suivent les symboles testés ; 5 fichiers restent à la
  racine : `MainActivity.kt`, `LauncherApp.kt`, `LauncherViewModel.kt`,
  `NotificationListener.kt`, `DefaultLauncher.kt`. Les deux seuls nommés
  par le manifeste (`.MainActivity`, `.LauncherNotificationListener`) ne
  bougent pas ; aucune chaîne du dépôt ne cite de FQCN (vérifié), pas de
  réflexion (`Class.forName`) non plus.
- Le script de déplacement réécrit la ligne `package`, insère les imports
  explicites déduits des déclarations de niveau supérieur (aucun import
  joker dans le dépôt), et repointe les 6 entrées du baseline lint qui
  nomment un fichier déplacé. `git mv` partout : l'historique garde la
  trace des renoms.

### P2-4 — découpage des deux « dieu » (découpes à blanc)

- `LauncherApp.kt` : 1 778 → 616 lignes (coquille, `PageContent`, barre
  de pages, `launchApp`/`openAppInfo`). Extraits : `ui/NotesPage.kt` (461,
  avec `NoteCard` et `syncErrorMessage`), `ui/NotesSettings.kt` (255),
  `ui/NoteEditor.kt` (247), `ui/AppDrawer.kt` (164, avec `AppTile`),
  `ui/ManagePages.kt` (223, avec `pageTypeLabel`/`pageIconRes`).
- `HomePage.kt` : 2 233 → 644 lignes (composition, `HomeContent`,
  `HomeAppTile`, `SectionTitle`). Extraits : `ui/HomeSearch.kt` (198,
  avec `openWebSearch`), `ui/HomeClockWeather.kt` (331, avec les aides
  météo), `ui/HomeWidgets.kt` (489, avec `dial`/`message` et le cache de
  photos de contact), `ui/HomeSettingsScreen.kt` (738, avec les lignes de
  réglage et `FavoriteAppsDialog` ; `BACKGROUND_COLORS` n'est utilisé que
  par l'écran de réglages et suit).
- Aucun logique modifiée : blocs de déclarations déplacés tels quels,
  imports triés par ébarbage. 22 `private` de niveau supérieur deviennent
  `internal` parce qu'un autre fichier du lot les atteint (`NotesPage`,
  `syncErrorMessage` ×2, `NotesSyncSettingsDialog`, `NoteEditorScreen`,
  `AppDrawer`, `ManagePagesDialog`, `SectionTitle`, `HomeSearchResults`,
  `openWebSearch`, `ClockWidget`, `WeatherCard`, `WidgetSection`,
  `WidgetEntry`, `EventWidgetEntry`, `NotificationWidgetEntry`,
  `EmptyWidgetText`, `InlinePermission`, `PermissionRow`,
  `ContactFlipTile`, `ContactAvatar`, `dial`, `message`) — même précédent
  que les helpers `internal` des lots de tests. Vérification
  d'exhaustivité : 16 déclarations de niveau supérieur avant / 16 après
  pour `LauncherApp.kt`, 37 / 37 pour `HomePage.kt`.

### Incidents d'outillage rencontrés (corrigés dans le lot)

- Le script d'imports produisait `launchermodular..Symbole` pour les
  symboles restés à la racine (double point) ; regex de déclarations qui
  ignorait `const val` ; l'ébarbage retirait `getValue`/`setValue` que
  les délégués `by` n'écrivent jamais en clair, et `R` (absent des
  en-têtes du paquet racine, jamais importé jusque-là). Chaque fois, la
  compilation a montré la panne ; le dépôt ne contient que le résultat
  corrigé.

### Vérifications de ce lot

- `./gradlew testDebugUnitTest assembleDebug lintDebug` après P2-5, puis
  après P2-4 : BUILD SUCCESSFUL ; **116 tests, 0 échec** ; lint « 0
  errors, 0 warnings » hors baseline (2 erreurs et 59 avertissements
  filtrés par le baseline, dont les 6 entrées repointées).
- Aucun fichier des deux « dieu » au-dessus de 800 lignes ; restent plus
  gros des pages mono-fonction dont la coupe naturelle appartient à P1-2
  (voir statut P2-4 dans `AUDIT_ARCHI.md`).
- Docs : `docs/ARCHITECTURE.md` §2 (carte des modules avec chemins
  `ui/`/`data/`), statuts P2-4 et P2-5 et ligne d'avancement de
  `AUDIT_ARCHI.md`.
- Non fait : les captures d'écran de vérif de P2-4 (aucun appareil — le
  lot est tenu par compilateur, tests JVM et lint) ; découpage des pages
  mono-fonction > 800 lignes (livré à P1-2).

## Lot 5 — baseline lint réduite et verrou i18n (2026-12-08)

### Objectif

Ordre 4 de la feuille de route : P2-7 (baseline lint ramenée aux seuls
trade-offs commentés) et P1-3 étapes 4–5 (le verrou CI de parité des clés
existe déjà depuis le lot Weblate, il restait à le vérifier après
suppression de chaînes et à compléter la règle de release).

### P2-7 — corrections livrées (63 entrées → 32)

- 16 chaînes inutilisées supprimées de `values/strings.xml` et 15 de
  `values-fr/strings.xml` (`m0_notice` n'existait qu'en anglais) ;
  vérifié avant suppression : 0 référence dans `app/src`, `fastlane`,
  `fdroid`.
- `drawable/ic_launcher_foreground.xml` supprimé (l'icône adaptative
  utilise `ic_launcher_logo`) et le doublon
  `drawable-xxxhdpi/ic_page_nextcloud_calendar.png` supprimé — le code
  ne référence que `ic_page_nextcloudcalendar`.
- 10 `AutoboxingStateCreation` convertis en `mutableIntStateOf` /
  `mutableLongStateOf` / `mutableFloatStateOf` (KodiPage, NotesPage —
  l'état avait suivi le découpage du lot 4 —, MediaPages,
  NextcloudCalendarPage, Onboarding, RssPage, TvGuidePage). Attention
  relevée : `rememberSaveable { mutableIntStateOf(0) }` reste saveable
  (MapSerializer couvre Int), pas de changement de comportement.
- `NewApi` de `android:windowLightNavigationBar` : `tools:ignore`
  documenté sur l'attribut dans `values/themes.xml` plutôt que la
  duplication du thème en `values-v27` proposée par l'audit — l'attribut
  est un no-op prouvé sous API 27 et un thème unique limite la dérive.
- Baseline régénérée (AGP régénère avec `-Dlint.baselines.continue=true`
  quand le fichier est absent ; `-DupdateLintBaseline` ne fait rien ici,
  vérifié) puis chaque catégorie commentée dans le XML : 21
  `GradleDependency` + 3 `AndroidGradlePluginVersion` (montée de stack =
  lot P3-11), 5 `IconLauncherShape` (bitmaps hérités, l'adaptative v26
  donne la forme moderne), `PermissionImpliesUnsupportedChromeOsHardware`
  (scan musique/photos sur terminaux anciens), `InsecureBaseConfiguration`
  (HTTP local Nextcloud/Kodi/Tvheadend), `ObsoleteSdkInt` (voir ci-dessous).

### Incident documenté : le renommage `mipmap-anydpi-v26` → `anydpi`

Supprimer le qualificateur `-v26` (que `ObsoleteSdkInt` juge redondant
avec minSdk 26) fait apparaître `IconXmlAndPng` : la coexistence icône
adaptative + bitmaps de densité n'est licite aux yeux de lint qu'avec le
qualificateur. Le renommage a donc été annulé et l'entrée
`ObsoleteSdkInt` reste au baseline, commentée. C'est aussi pour cela que
la baseline « après » compte 32 entrées et non 31.

### P1-3 — étapes 4 et 5

- Étape 4 (déjà posée au lot Weblate, revérifiée ici) : l'étape CI
  « Cohérence des clés de traduction » compare chaque `values-<lang>` à
  la source hors `translatable="false"`. Rejouée localement après la
  suppression des 16 chaînes : parité OK, 495 clés source.
- Étape 5 : règle ajoutée à `docs/ARCHITECTURE.md` §12 — les retours
  Weblate et les suppressions de chaînes obsoètes appartiennent au lot de
  publication, la parité CI garantissant l'absence de dérive entre-temps.
- La chaîne `translator_credits` de l'étape 1 est remise avec la création
  du projet hosted.weblate.org (étape 2, côté mainteneur) : la page About
  pointe déjà vers Weblate (`contributors_weblate`), il n'y a encore
  personne à créditer.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; 116 tests, 0 échec ; lint « 0 errors, 0 warnings (1 error,
  31 warnings filtered by baseline) » — le solde filtré est exactement la
  baseline commentée.
- Contrôle de parité des clés rejoué localement avec le script de l'étape
  CI : OK.
- Docs : statuts P2-7 et P1-3 et ligne d'avancement dans
  `AUDIT_ARCHI.md`, règle de release dans `docs/ARCHITECTURE.md` §12.
- Non fait : rien de plus sur ce périmètre ; P3-11 (montée de stack)
  assumée comme lot séparé par les commentaires du baseline.

## Lot 6 — container manuel, pages Todo et RSS migrées (2026-12-08)

### Objectif

Ordre 5 de la feuille de route, P1-2 (option 1 validée : convergence par
écran, container manuel, aucun Hilt). Effort L étalé : ce lot pose les
fondations et migre deux pages modèles — une locale, une réseau — que les
pages restantes suivront lot après lot.

### Fondations

- `LauncherApplication` (déclaré par `android:name` dans le manifeste) crée
  un `AppContainer` (`data/AppContainer.kt`) ; helper `appContainer(context)`
  pour les écrans. Toutes les dépendances du container sont `lazy` : le
  démarrage du HOME ne paie qu'un petit objet (même argument que le refus de
  Hilt). Le service d'écoutes et les pages non migrées ignorent le
  container.
- Entrées de ce lot : `todoStore`, `rssStore`, `rssClient` (le builder est
  celui que le Composable construisait, timeouts déplacés tels quel) et
  `rssRepository`. On n'ajoute une entrée que quand une page la consomme
  (YAGNI) ; les stores des pages non migrées restent construits localement.

### Pages migrées

- **Todo (modèle local)** — `ui/TodoViewModel.kt` : la liste est l'état
  d'interface (`StateFlow<List<Todo>>`), `add` dérive du code de la page (trim,
  troncature à `MAX_TITLE_LENGTH`, en tête, persistance ; renvoie si ajouté
  pour que la page ne vide le champ que si ça a pris), `toggle`/`remove`
  idem. `draft` et la limite de saisie restent côté UI ; la constante
  unique vit dans le ViewModel (source unique). Gain visible : la liste ne
  se relit plus à chaque remontage de page dans le pager.
- **RSS (modèle réseau)** — découpage en trois : `data/RssStore.kt`
  (`RssFeed`, `RssArticle`, `RssStore`, déplacés tels quels de
  `RssPage.kt`), `data/RssParsing.kt` (`fetchArticles`, `parseFeed`,
  `resolveLink`, `parseFeedDate`, `domainOf`, garde « Not a feed »,
  déplacés tels quels ; `RssParsingTest` suit dans le paquet `data`),
  `data/RssRepository.kt` (fusion concurrente des flux, tri par date,
  persistance conditionnelle, comptage des échecs) et
  `ui/RssViewModel.kt` (`UiState` feeds/articles/loading/error/message,
  messages résolus par `AndroidViewModel` comme `HomeViewModel`, job de
  fetch qui remplace le compteur anti-course, `saveFeeds` reproduit les
  deux branches du dialogue : liste vidée ⇒ annulation + purge, sinon
  rechargement même si rien n'a changé). La page garde `showSettings`
  (état purement visuel) et le lancement d'intention ; l'échec
  d'ouverture remonte par `reportOpenLinkFailed`. `RssPage.kt` :
  749 → 390 lignes.

### Déviations assumées (signalées, pas cachées)

- Pas d'interface par dépôt contrairement au texte de l'audit : un seul
  implémenté chacun, l'injection par constructeur donne la même
  testabilité sans cérémonie. Acté dans le statut P1-2.
- La garde anti-course par compteur devenait annulation de job : un fetch
  annulé à l'instant de l'écriture peut laisser le fichier de cache (le
  compteur sautait la sauvegarde après coup). Aucune donnée fausse
  affichable — `loadArticles` rejette un cache écrit pour un autre jeu de
  flux —, plafond commenté dans `RssRepository.fetch`.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **124 tests, 0 échec** (116 + 5 `TodoViewModelTest` +
  3 `RssRepositoryTest` : fusion la plus récente d'abord + cache, échec
  partiel, échec total sans cache — dispatcher MockWebServer par chemin
  parce que le dépôt fetch ses flux en parallèle) ; lint « 0 errors,
  0 warnings » hors baseline (solde identique au lot 5).
- Sites `remember { Store(context) }` : 18 → 16 (l'audit demande qu'ils
  décroissent à chaque lot).
- Docs : patron d'état et table de migration dans `docs/ARCHITECTURE.md`
  §3, lignes §2 (todo/rss, `data/RssStore.kt`, rôle réel de `PageCache`
  corrigé au passage — le RSS ne l'utilise pas), couverture §12 ; statut
  P1-2 et ligne d'avancement dans `AUDIT_ARCHI.md`.
- Non fait : la suite de la convergence (Notes, Nextcloud, Kodi,
  Tvheadend, XMLTV, stores locaux restants, `PageCache`/`NotificationFeed`)
  ; tests des ViewModel réseau (le scope `viewModelScope` demanderait
  `kotlinx-coroutines-test`, nouvelle dépendance non prise — les règles
  sont verrouillées au niveau du dépôt) ; vérification appareil (aucun
  appareil).

## Lot 7 — migration de la page Notes (2026-12-08)

### Objectif

Continuer P1-2 (ordre 5) : migrer la page Notes — le cas le plus exposé —
selon les modèles posés au lot 6 : store et orchestration dans `data/`,
`ViewModel` + `StateFlow` pour l'écran, container pour le câblage.

### Changements

- `data/NotesRepository.kt` (68 l.) : liste des notes, amorce de la note de
  démonstration au premier lancement (règle du `LaunchedEffect` d'origine :
  titre déjà présent ⇒ liste conservée, drapeau posé), réglages de synchro
  (adosés au compte Nextcloud partagé — sauvegarder remet le dernier synchro
  à zéro, effacer efface tout), drapeau du tutoriel Markdown, appels WebDAV
  (`NextcloudNotesClient(settings).sync/delete` sous `Dispatchers.IO`, le
  client reste construit par appel comme avant : lié aux réglages du compte,
  YAGNI).
- `ui/NotesViewModel.kt` (210 l.) : `UiState` (notes, réglages, syncing,
  message, syncFailed, dernier synchro, dialogue de réglages et aide
  Markdown ouverts). Règles d'origine reproduites : compte non configuré ⇒
  ouverture du dialogue au lieu de synchroniser (le drapeau passe dans
  l'état, l'appel « Enregistrer et synchroniser » de l'éditeur ouvre donc
  le dialogue comme avant), synchro en cours ⇒ refus d'une nouvelle synchro
  et d'une suppression distante, synchro réussie ⇒ empreinte du dernier
  synchro, effacement local direct si le compte n'est pas configuré ou que
  la note n'est pas sur le serveur. `editingNote` et la suppression en
  attente restent dans la page (purement visuels).
- `MarkdownTutorialStore` descendu de `ui/Markdown.kt` dans `data/` (tel
  quel) pour que le dépôt n'importe pas depuis `ui`.
- `NotesPage.kt` : 462 → 340 lignes ; plus aucun store construit dans la
  composition (3 sites supprimés), plus de `rememberCoroutineScope`.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **135 tests, 0 échec** (5 `NotesRepositoryTest` : amorce
  unique, titre déjà présent non dupliqué, réglages + remise à zéro du
  dernier synchro, effacement, drapeau tutoriel ; 6 `NotesViewModelTest` :
  amorce initiale, upsert/remplacement par id + persistance, suppression,
  transitions d'état des réglages, fermeture persistante de l'aide — moitié
  synchrone seulement, les chemins `viewModelScope` restent couverts côté
  client par `NextcloudWebDavTest`, pas de dépendance `coroutines-test`
  ajoutée) ; lint « 0 errors, 0 warnings » hors baseline.
- Sites `remember { Store(context) }` : 16 → 13 (18 au départ de P1-2).
- Docs : §2 (ligne notes), §3 (Done : Notes) et §12 de
  `docs/ARCHITECTURE.md`, statut P1-2 dans `AUDIT_ARCHI.md`.
- Non fait : la suite de la convergence (Nextcloud, Kodi, Tvheadend, XMLTV,
  stores locaux restants, `PageCache`/`NotificationFeed`) ; vérification
  appareil (aucun appareil).

## Lot 8 — migration de la page Kodi (2026-12-08)

### Objectif

Continuer P1-2 (ordre 5) : migrer la page Kodi — deuxième pattern réseau —
selon les modèles des lots 6 et 7. Cas particulier : la page tient une
boucle de sondes trois fois par seconde, dont le cycle de vie suit la
composition, pas le ViewModel.

### Changements

- `data/KodiRepository.kt` (55 l.) : allers-retours des serveurs et de la
  sélection via `KodiStore`, cache du client JSON-RPC par réglages —
  c'est le `remember(settings)` d'avant, déplacé : le client tient un pool
  OkHttp, le recréer à chaque sonde serait une régression. Accès limité à
  la boucle et aux commandes (fil principal), un champ simple suffit,
  commenté. Une `Snapshot` (lecteur, en lecture, playback, volume, muet)
  condense l'ordre exact des quatre appels de la boucle d'origine.
- `ui/KodiViewModel.kt` (201 l.) : `UiState` (serveurs, sélection, statut,
  en lecture, playback, id lecteur, message, signal de reprise) avec
  accès dérivés `activeConfig`/`settings` (repli sur le premier serveur).
  Règles d'origine reproduites : nom de serveur vierge replié sur l'hôte
  puis « Kodi », nouveau serveur (ou sélection absente) devient la
  sélection, suppression du serveur sélectionné replié sur le premier
  restant, succès d'une commande efface le message et redémarre la boucle
  via le signal, échec carte l'erreur d'authentification à part des autres
  erreurs de transport sans redémarrer, commande lecteur ignorée tant
  qu'aucun id de lecteur n'est connu. L'énumération `KodiStatus` passe du
  fichier de la page dans celui du ViewModel.
- La boucle de sondes **reste dans le composable** (`LaunchedEffect` sur
  `settings`, signal, et choix liste/télécommande) : le ViewModel survit
  quand la page quitte le pager, la boucle doit s'arrêter là. Elle appelle
  `poll()` (lit l'état, applique le lecteur, renvoie le volume lu) et
  `fail()` ; l'écho du volume et le drapeau de glisser restent des `var`
  de la page pour qu'une sonde n'écrase pas un doigt en cours de glisse.
- Le bouton de test du dialogue de réglages reste dans le dialogue : il
  sonde la saisie en cours, pas l'état sauvegardé.
- `KodiPage.kt` : 1047 → 956 lignes (le reste est de l'affichage :
  transport, pavé directionnel, dialogue, sélecteur d'instances).

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **145 tests, 0 échec** (3 `KodiRepositoryTest` : round-trip
  des serveurs avec identifiants, aucun client sans serveur adressable,
  égalité de réglages ⇒ même client ; 7 `KodiViewModelTest` : nommage et
  sélection à la création (repli hôte puis « Kodi »), mise à jour
  conservant l'id, suppression avec repli, sélection périmée repliée,
  carte d'échec authentification/transport, sonde non configurée ⇒ IDLE,
  commande lecteur sans lecteur ⇒ sans effet — moitié synchrone
  uniquement, les commandes réseau appellent un vrai Kodi) ; lint
  « 0 errors, 0 warnings » hors baseline.
- Sites `remember { Store(context) }` : 13 → 12 (18 au départ de P1-2).
- Docs : §2 (ligne kodi), §3 (Done : Kodi, boucle à la page) et §12 de
  `docs/ARCHITECTURE.md`, statut P1-2 dans `AUDIT_ARCHI.md`.
- Non fait : la suite de la convergence (Nextcloud, Tvheadend, XMLTV,
  stores locaux restants, `PageCache`/`NotificationFeed`) ; tests des
  chemins `viewModelScope` (dépendance `coroutines-test` toujours non
  prise) ; vérification appareil (aucun appareil).

## Lot 9 — migration de la page Nextcloud dossiers (2026-12-08)

### Objectif

Continuer P1-2 (ordre 5) : migrer `NextcloudFoldersPage` — première page à
tenir un cache global (`object` dans le fichier de page, pattern C de
l'audit) et un compte Nextcloud partagé avec Notes et le calendrier.

### Changements

- `data/NextcloudFoldersCache.kt` (158 l.) : le cache de listing (mémoire +
  disque, clé = compte + dossier de départ) descend du fichier de page
  tel quel, `object` global → classe tenue par le container : une instance
  par processus, un test JVM peut la construire, la carte mémoire ne survit
  plus à un graphe quelconque. Premier pas du pattern C ; `PageCache` et
  `NotificationFeed` suivront avec leurs pages.
- `data/NextcloudFoldersRepository.kt` (129 l.) : compte partagé
  (`NextcloudAccountStore`), dossier de départ par page (`PageConfigStore`,
  normalisé à la lecture), cache, et téléchargements WebDAV sous
  `Dispatchers.IO` — archive d'un dossier (fichier partiel supprimé en cas
  d'échec) et fichiers sélectionnés (purge du dossier avant, client
  construit par opération comme avant). Le garde-fou de nommage
  `uniqueDownloadFile` (séparateurs, évasion du répertoire, suffixe
  « (2) ») descend avec eux, `internal` pour le test (règle §12).
- `ui/NextcloudFoldersViewModel.kt` (258 l.) : `UiState` (compte, dossier
  de départ, chemin courant, historique, entrées, sélection, chargement,
  erreur, message et drapeau de téléchargement) ; règles d'origine
  reproduites — compte non configuré ⇒ aucune requête, cache servi sans
  réseau sauf rafraîchissement forcé, échec ⇒ entrées conservées et message
  seul, navigation ⇒ listing/sélection vidés et historique empilé/pilé,
  sauvegarde des réglages ⇒ écriture du compte partagé et du réglage de
  page, cache effacé seulement si le compte ou le dossier de départ a
  réellement changé, navigation réinitialisée. L'effet de démarrage
  (`LaunchedEffect` sur compte/dossiers) reste observateur de l'état dans
  la page : ordre des déclenchements inchangé (quirk compris : sauvegarde
  sans changement laisse la liste vide jusqu'au prochain déclenchement,
  comme avant — reproduit, pas corrigé).
- Partage : `shareFiles` reste dans la page (`internal`) — intention et
  `FileProvider` sont de l'UI, et la chooser porte déjà son
  `FLAG_ACTIVITY_NEW_TASK`, donc l'appel depuis l'application ne change
  rien. Les appels d'intention des téléchargements partent du ViewModel.
- `NextcloudFoldersPage.kt` : 963 → 613 lignes ; plus de stores construits
  dans la composition (2 sites), plus de cache global.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **159 tests, 0 échec** (6 `NextcloudFoldersRepositoryTest` :
  va-et-vient disque du cache entre instances, clé différente jamais servie,
  effacement mémoire+disque, normalisation du dossier de départ,
  nommage sûr des téléchargements dont le repli « file » sur le cas « . »
  et le suffixe numéroté ; 8 `NextcloudFoldersViewModelTest` : lecture
  initiale des magasins et du cache amorce, `load` sans effet compte
  incomplet, ouverture/retour avec historique, ouverture d'un fichier sans
  effet, bascule de sélection, sauvegarde persistée (compte + réglage) et
  réinitialisation, cache effacé seulement au vrai changement, rafraîchissement
  qui vide sélection et message) ; lint « 0 errors, 0 warnings » hors
  baseline.
- Sites `remember { Store(context) }` : 12 → 10 (18 au départ de P1-2).
- Docs : §2 (ligne nextcloud_folders), §3 (Done + premier pas pattern C) et
  §12 de `docs/ARCHITECTURE.md`, statut P1-2 dans `AUDIT_ARCHI.md`.
- Non fait : la suite de la convergence (calendrier Nextcloud, Tvheadend,
  XMLTV, stores locaux restants, `PageCache`/`NotificationFeed`) ; tests
  des chemins `viewModelScope` (réseau, `coroutines-test` toujours non
  prise) ; vérification appareil (aucun appareil).

## Lot 10 — migration de la page Tvheadend (2026-12-08)

### Objectif

Continuer P1-2 : migrer `TvheadendPage` (serveur enregistré + API HTTP),
second cache global descendu dans le container (pattern C).

### Changements

- `data/TvheadendCache.kt` (52 l.) : le cache mémoire du guide et des
  enregistrements, `object` global du fichier de page, devient une classe
  tenue par le container (clé = base + utilisateur + plafond de chaînes ;
  un changement de serveur vide les valeurs) — deuxième pas du pattern C.
- `data/TvheadendRepository.kt` (65 l.) : réglages du serveur via
  `TvheadendStore`, cache, et client HTTP mis en cache par réglages (le
  `remember(settings)` d'avant déplacé — il tient un pool OkHttp) ; chaque
  appel renvoie un `Result`, le `runCatching` que la page appliquait.
- `ui/TvheadendViewModel.kt` (281 l.) : `UiState` (réglages, guide,
  enregistrements, onglet, chargement, action en cours, message + drapeau
  d'erreur, programme sélectionné, cibles d'annulation et de suppression) ;
  règles reproduites — guide/enregistrements amorcés depuis le cache
  seulement s'il correspond aux réglages, serveur absent ⇒ aucune requête,
  enregistrement refusé sans id d'événement utilisable, succès d'un
  enregistrement ⇒ relecture du guide après 800 ms et purge du cache des
  enregistrements, succès d'annulation ⇒ relecture selon l'onglet ouvert,
  sauvegarde des réglages ⇒ guide/enregistrements/message réinitialisés.
  Le dialogue du programme et les deux confirmations passent dans l'état
  (une action réussie les ferme) ; l'onglet aussi (le succès d'annulation
  en dépend) ; `selectedDate` et le dialogue de réglages restent visuels.
  La plage du guide est calculée à l'appel (le « aujourd'hui » de la page
  se recalculait à chaque composition).
- L'effet de démarrage (`LaunchedEffect(settings, tab)`) reste dans la page,
  observateur de l'état, comme pour les dossiers.
- `TvheadendPage.kt` : 1006 → 804 lignes.
- Incident tracé : `TodoViewModelTest.add trims, prepends and persists` a
  échoué pendant ce lot — flaky depuis le lot 6, sans lien avec Tvheadend :
  `TodoStore.load` re-trie par `createdAt` décroissant avec l'id (UUID
  aléatoire) pour départage, donc deux ajouts dans la même milliseconde
  peuvent revenir dans l'autre ordre ; l'assertion comparait la relecture à
  l'ordre mémoire. Corrigée : ordre mémoire (déterministe) + contenu
  persisté ensembliste. Aucune production modifiée pour ce correctif.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **169 tests, 0 échec** (4 `TvheadendRepositoryTest` : le
  cache ne répond que sous ses propres réglages, un changement de serveur
  efface tout, aucun client sans serveur, égalité de réglages ⇒ même
  client ; 6 `TvheadendViewModelTest` : amorçage avec cache concordant ou
  discordant, gardes sans serveur, erreur « événement manquant », allers-
  retours des cibles de dialogue, onglet, sauvegarde persistée et
  réinitialisée) ; `TodoViewModelTest` rejoué trois fois vert après
  correctif ; lint « 0 errors, 0 warnings » hors baseline.
- Sites `remember { Store(context) }` : 10 → 9 (18 au départ de P1-2).
- Docs : §2 (ligne tvheadend), §3 (Done + Tvheadend) et §12 (tests +
  incident du test faux corrigé) de `docs/ARCHITECTURE.md`, statut P1-2
  dans `AUDIT_ARCHI.md`.
- Non fait : tests des chemins réseau (`viewModelScope`), vérification
  appareil (aucun appareil).

## Lot 11 — migration de la page calendrier Nextcloud (2026-12-08)

### Objectif

Continuer P1-2 : migrer `NextcloudCalendarPage` (compte Nextcloud partagé,
CalDAV, cache d'événements mémoire + disque), troisième cache global
descendu dans le container (pattern C).

### Changements

- `data/NextcloudCalendarClient.kt` : le client CalDAV (PROPFIND des
  calendriers, REPORT des événements, PUT d'un événement, lecture ICS)
  descend du fichier de page tel quel, avec `NcCalendar` et `NcEvent` ;
  les 27 tests `NextcloudWebDavTest` le suivent sans changement
  d'assertions.
- `data/NextcloudCalendarCache.kt` (133 l.) : le cache d'événements
  (mémoire + disque sous `filesDir/nextcloud_calendar_cache`, clé =
  page + endpoint + sélection) devient une classe tenue par le container ;
  format et clé d'invalidation inchangés ; l'effacement au suppression de
  page (`LauncherApp`) passe par le container au lieu du `object` global.
- `data/NextcloudCalendarRepository.kt` (163 l.) : config de page
  (endpoint CalDAV avec repli sur le compte partagé, sélection, noms
  affichés), cache, REPORT par calendrier sélectionné menés **en
  concurrent** comme avant, PUT d'un événement — client construit par
  opération, comme avant ; chaque appel renvoie un `Result`.
- `ui/NextcloudCalendarViewModel.kt` (215 l.) : `UiState` (endpoint,
  sélection, noms, calendriers, événements, chargement, erreur, slot du
  nouvel événement, drapeau et message de création) ; règles reproduites —
  lecture initiale de la config et du cache, garde compte incomplet ou
  sélection vide ⇒ aucune requête, fenêtre de 60 jours passés à 180 jours
  futurs, compteur anti-réponse-tardive (l'ancien `loadRequest`), écriture
  du cache après succès, échec ⇒ message seul et événements conservés,
  création réussie ⇒ événement ajouté localement puis relecture,
  sauvegarde des réglages ⇒ cache d'état vidé seulement si l'endpoint ou la
  sélection a réellement changé. `viewMode`, `currentDayEpoch` (tous deux
  `rememberSaveable`), le dialogue de réglages et le détail de l'événement
  restent visuels ; l'effet de démarrage (`LaunchedEffect` sur endpoint et
  sélection, cache d'abord) reste dans la page.
- Le dialogue de réglages garde sa prospection PROPFIND propre (client
  importé de `data`, `scope` local) : elle n'appartient pas à l'état de la
  page et son cycle de vie est celui du dialogue.
- `NextcloudCalendarPage.kt` : 1520 → 831 lignes ; plus de magasin construit
  dans la composition.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **183 tests, 0 échec** (7 `NextcloudCalendarRepositoryTest` :
  repli du compte partagé avec URL de calendrier direct et nom
  d'utilisateur encodé, va-et-vient de la config sans le compte, cache servi
  entre instances par le disque et jamais sous un autre endpoint, une autre
  sélection ou une autre page, effacement mémoire + disque ; 7
  `NextcloudCalendarViewModelTest` : lecture initiale config + cache +
  noms, garde compte incomplet, service du cache trouvé par l'observateur,
  sauvegarde persistée avec effacement des événements seulement au vrai
  changement, ouverture et fermeture du slot d'événement) ; lint « 0
  errors, 0 warnings » hors baseline.
- Sites `remember { Store(context) }` : 9 → 8 (18 au départ de P1-2).
- Docs : §2 (ligne nextcloud_calendar), §3 (Done + troisième pas pattern C)
  et §12 de `docs/ARCHITECTURE.md`, statut P1-2 dans `AUDIT_ARCHI.md`.
- Non fait : tests des chemins réseau (`viewModelScope`, `coroutines-test`
  toujours non prise) ; vérification appareil (aucun appareil).

## Lot 12 — migration de la page guide XMLTV (2026-12-08)

### Objectif

Continuer P1-2 : migrer `TvGuidePage` (source XMLTV enregistrée + guide
analysé depuis le disque). Le dépôt et le magasin descendaient déjà en
`data/TvGuide.kt` ; il restait à les sortir de la composition.

### Changements

- `data/TvGuide.kt` : le `store` de `TvGuideRepository` devient accessible
  (la page lisait canaux et horodatage par-dessus) ; un seul dépôt, tenu
  par le container, plus de magasin construit dans la page.
- `ui/TvGuideViewModel.kt` (205 l.) : `UiState` (réglages, canaux,
  programmes, horodatage, chargement, message + drapeau d'erreur) ; règles
  reproduites — amorçage depuis le magasin, canaux servis seulement s'ils
  ont été mis en cache pour la source enregistrée, synchronisation de
  démarrage (programmes analysés pour une autre sélection ⇒ oubliés en
  mémoire et en magasin ; vide + source brute présente ⇒ ré-analyse),
  source ou sélection vide ⇒ aucun téléchargement, sauvegarde ⇒ réglages
  écrits, canaux conservés si fournis, programmes analysés effacés, message
  si la sélection est vide sinon rechargement. Le jour sélectionné, le
  dialogue de réglages (avec sa prospection de canaux propre, qui garde le
  dépôt du container) et le détail d'émission restent visuels.
- `TvGuidePage.kt` : 1076 → 974 lignes ; plus de magasins construits dans
  la composition (2 sites).

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **191 tests, 0 échec** (7 `TvGuideViewModelTest` : amorçage
  complet, canaux d'une autre source écartés, synchronisation de démarrage
  avec oubli des programmes périmés et conservation des concordants,
  préparation du dialogue par la source enregistrée, relecture à la
  fermeture, sauvegarde à sélection vide persistée sans téléchargement) ;
  lint « 0 errors, 0 warnings » hors baseline.
- Sites `remember { Store(context) }` : 8 → 7 (18 au départ de P1-2).
- Docs : §2 (ligne tv_guide), §3 (Done) et §12 de `docs/ARCHITECTURE.md`,
  statut P1-2 dans `AUDIT_ARCHI.md`.
- Non fait : tests des chemins réseau (`viewModelScope`), vérification
  appareil (aucun appareil).

## Lot 13 — magasins locaux restants dans le container (2026-12-08)

### Objectif

Terminer la remontée des petits magasins de page (`pattern` « stores
locaux » de P1-2) : `FoldersStore`, `ClockSettingsStore`,
`CalendarSettingsStore` n'étaient plus que des réglages de préférences
construits dans la composition, pour deux ou trois appels chacun.

### Changements

- `data/FoldersStore.kt` (18 l.) : descendu de `FoldersPage.kt` tel quel
  (URI de l'arbre SAF, sauvegarde et effacement).
- `data/CalendarSettings.kt` (31 l.) : `CalendarSettings` et son magasin
  descendent de `CalendarPage.kt` tels quels (horizon borné à la lecture,
  identifiants de calendriers en chaînes).
- `data/ClockSettings.kt` (121 l.) : tout le fichier `ui/ClockSettings.kt`
  descend (polices DSEG7, style par défaut de la police, héritage de
  l'ancienne clé `font_family`, taille bornée à la lecture).
- Entrées `foldersStore`, `clockSettingsStore` et
  `calendarSettingsStore` du container ; les trois pages lisent
  `appContainer(context).…` au lieu de construire leur magasin.
- Pas de ViewModel pour ces trois pages : l'état y est purement visuel et
  les magasins, accessibles au test JVM, n'ont qu'un aller-retour à
  garantir. L'étape est celle que l'audit prescrivait pour eux
  (« remontés dans le container »).

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **195 tests, 0 échec** (4 nouveaux dans `StoreMappingTest` :
  aller-retour et effacement de l'URI des dossiers, aller-retour des réglages
  d'horloge avec style hérité de la police, bornage de la taille et héritage
  de l'ancienne clé `font_family`, aller-retour des identifiants du calendrier
  avec horizon borné) ; lint « 0 errors, 0 warnings » hors baseline.
- Sites `remember { Store(context) }` : 7 → 4 (18 au départ de P1-2) — les
  quatre restants sont dans `LauncherApp`.
- Docs : §2 (lignes clock, calendar, folders) et §3 de
  `docs/ARCHITECTURE.md`, statut P1-2 dans `AUDIT_ARCHI.md`.
- Non fait : le dernier morceau de P1-2 (`LauncherApp` : magasins
  ReleaseNotes/Onboarding/Wallpaper/compte + `PageCache`/`NotificationFeed`).

## Lot 14 — les magasins de LauncherApp dans le container (2026-12-08)

### Objectif

Dernier étage de P1-2 pour les magasins : `LauncherApp` construisait
encore cinq magasins dans sa composition (liste des pages, notes de
version, onboarding, compte Nextcloud partagé, fond d'écran).

### Changements

- `data/ReleaseNotesStore.kt` (16 l.) et `data/OnboardingStore.kt`
  (15 l.) : descendus tels quels de `ui/InfoPages.kt` et
  `ui/Onboarding.kt`.
- Entrées `pageRepository`, `releaseNotesStore`, `onboardingStore` et
  `wallpaperStore` du container (`PageRepository` et `WallpaperStore`
  étaient déjà en `data/`).
- `LauncherApp.kt` : un seul `appContainer(context)` en tête de page ;
  liste des pages, notes de version, onboarding, fond d'écran, écriture
  du compte partagé à la fin de l'onboarding et suppression des réglages
  à la suppression d'une page passent tous par le container.
- Sites `remember { Store(context) }` : **4 → 0** — plus aucun magasin
  construit dans une composition dans toute l'application (18 au départ
  de P1-2). Le texte d'en-tête de `AppContainer.kt` est réécrit en
  conséquence.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **197 tests, 0 échec** (2 nouveaux dans `StoreMappingTest` :
  version vue des notes de version, drapeau d'onboarding) ; lint « 0 errors,
  0 warnings » hors baseline.
- Docs : §2 (lignes onboarding et pages d'information) et §3 de
  `docs/ARCHITECTURE.md`, statut P1-2 dans `AUDIT_ARCHI.md`.
- Non fait : `PageCache` et `NotificationFeed`, derniers objets globaux
  muables (pattern C), dernier morceau de P1-2.

## Lot 15 — PageCache et NotificationFeed dans le container (2026-12-08)

### Objectif

Dernier morceau de P1-2 (pattern C) : les deux derniers objets globaux
muables de l'application, `PageCache` (cache d'affichage mémoire des pages
calendrier, dossiers et médias) et `NotificationFeed` (notifications
persistées vues par l'accueil), deviennent des instances tenues par le
container.

### Changements

- `data/PageCache.kt` (36 l.) : la classe (carte mémoire sous verrou)
  descend de `ui/PageCache.kt` ; la lecture typée `cached<T>(key)` devient
  une extension de la classe ; `ui/PageCache.kt` devient
  `ui/Refreshable.kt` et ne garde que le `RefreshableBox`.
- `NotificationListener.kt` : `object NotificationFeed` devient
  `class NotificationFeed(context)` — l'application sert de contexte, les
  méthodes ne prennent plus de contexte (`ensureLoaded()`, `record()`,
  `remove()`, `clear()`) ; la vérification de l'accès notifications et
  l'ouverture des réglages systèmes passent dans le `companion object`
  (sans état, appelées telles quelles par l'accueil et ses réglages) ;
  le service d'écoute atteint l'instance par
  `(application as LauncherApplication).container.notificationFeed`.
- Entrées `pageCache` et `notificationFeed` du container ; cinq sites
  d'appel changent (`FoldersPage`, `CalendarPage`, `MediaPages` ×2,
  `HomePage`) ; le texte d'en-tête de `AppContainer.kt` est réécrit :
  plus aucun objet global muable.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **199 tests, 0 échec** (2 nouveaux dans `StoreMappingTest` :
  aller-retour de la carte avec lecture typée qui écarte un autre type
  sous la même clé, chargement du flux depuis les préférences persistées) ;
  lint « 0 errors, 0 warnings » hors baseline.
- Docs : §2 (lignes `data/PageCache.kt` et `ui/Refreshable.kt`), §3 (fin
  de la migration) et §12 de `docs/ARCHITECTURE.md`, statut P1-2 marqué
  **terminé** dans `AUDIT_ARCHI.md`.
- Non fait : rien de prévu après ce lot pour P1-2 ; les suites de l'audit
  (P3) restent à décider.

## Décisions P3 consignées (2026-12-09)

- Thème : pas de mode clair/sombre pour l'instant, l'app reste sombre ;
  écart assumé et consigné dans `docs/ARCHITECTURE.md` §14 et le statut
  P3-8 de `AUDIT_ARCHI.md`.
- Musique : `MediaPlayer` sans `MediaSession`, donc pas de contrôles de
  lecture hors de l'app ; Media3 seulement si la demande revient (§14,
  P3-11).

## Analyse P3-9 (R8) et décision (2026-12-09)

### Objectif

Analyser la faisabilité d'activer R8 (`minify + shrinkResources`) sans
rien activer dans la branche, puis trancher.

### Ce qui a été mesuré

- Inventaire des points sensibles : aucune réflexion, aucun
  `getIdentifier`, JSON manuel `org.json`, quatre composants au manifeste
  (gardés par les règles AGP), règles consommatrices embarquées par
  Compose et OkHttp, `proguard-rules.pro` vide. Faisabilité mécanique :
  rien à garder à la main.
- APK release non signé : 8 213 948 o → 2 099 968 o avec R8 + shrink
  (−74 %), build vert sans avertissement, `mapping.txt` généré.
- Protocole §12 rejoué config activée (temporairement, hors commit) :
  trois builds propres au même sha256 `fecc281c…` → R8 déterministe,
  reproductibilité conservée.
- Non vérifié : runtime de l'APK minifié (aucun appareil) ; les tests JVM
  tournent sur le code non minifié et ne prouvent rien sur le DEX final.

### Décision

Ne pas activer pour l'instant : l'application n'est pas prête pour une
release officielle et l'obfuscation complique le debug (traces de crash
illisibles sans le `mapping.txt` du build). Gain consigné comme réel
(−5,8 Mo) ; réactiver à la préparation de la release, avec la
vérification appareil. `app/build.gradle.kts` est resté à
`isMinifyEnabled = false` ; analyse consignée en P3-9 de l'audit et §12
d'ARCHITECTURE.

## Lot 16 — balayage P3-11 mécanique (2026-12-09)

### Changements

- `docs/ARCHITECTURE.md` §1 : « Material 2 » → « Material 3 » — la
  dépendance est `androidx.compose.material3` (29 fichiers) ; seul
  `material-icons-core` vient de l'ancien paquet, sans conséquence.
- `.editorconfig` à la racine : UTF-8, LF, 4 espaces, fin de fichier,
  rognage des fins de ligne ; yml à 2 espaces (workflows et recette
  F-Droid en place), md sans rognage (deux espaces = retour forcé).

### Vérifications

- Largeur de l'`.editorconfig` contrôlée ; aucun autre endroit des docs
  ne proclamait « Material 2 » (grep). Doc seule, aucun build nécessaire.

## Lot 17 — journalisation des erreurs avalées (P3-10, 2026-12-09)

### Objectif

Que chaque erreur que l'app avale exprès laisse une trace en debug, sans
dépendance nouvelle et sans jamais journaliser en release.

### Changements

- `AppLog.kt` (racine, 21 l.) : objet unique, `warn(tag, error)` sous
  garde `BuildConfig.DEBUG` (génération activée dans `buildFeatures`, AGP 8
  la désactive par défaut). Jamais en release : un message d'exception
  réseau peut embarquer l'URL, donc le nom d'utilisateur Nextcloud.
- 23 sites de `catch (Exception)` instrumentés : météo du ViewModel
  d'accueil, six conversions en échec typé de `NextcloudFolders`, quatre
  de `NotesSync` dont l'erreur XML ré-emballée sans cause, six lectures
  de cache du guide TV, quatre magasins (`TodoStore`, `NotesStore`,
  `RssStore`, compte Nextcloud partagé) dont un document abîmé vidait
  l'écran sans trace, deux partages/ouvertures en échec.
- Volontairement non instrumentés : dix replis
  `ActivityNotFoundException` (destination optionnelle absente = état
  normal sur certains appareils), la validation de saisie de la
  calculatrice, trois lancements d'intents rendant un booléen déjà
  consommé par l'écran (alarmes, calendrier, launcher par défaut).

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **200 tests, 0 échec** (1 nouveau dans
  `AndroidEnvironmentSmokeTest` : le tunnel journalise sans jamais
  transformer une erreur avalée en plantage) ; lint « 0 errors,
  0 warnings » hors baseline.
- Docs : ligne `AppLog.kt` en §2 et convention de journalisation en §13
  de `docs/ARCHITECTURE.md` (la puce « remember { Store } », devenue
  fausse depuis la fin de P1-2, réécrite à l'état réel), statut P3-10
  dans `AUDIT_ARCHI.md`.

## Lot 18 — montée de versions (P3-11, 2026-12-09)

### Objectif

Rattraper les ~2 ans de retard de stack pointés par l'audit, avec les
mêmes vérifications de reproductibilité que d'habitude.

### Choix de versions

- AGP 8.7.3 → 9.5.3 et Gradle 8.10.2 → 9.9.3. Le saut 9.x s'est imposé de
  lui-même : les androidx exigés par le BOM 2026 réclament `compileSdk`
  37.1, que seul AGP 9 sait cibler (versions mineures de SDK).
- AGP 9 embarque Kotlin : plugin `kotlin-android` retiré des deux fichiers
  de build (plugin du compilateur Compose conservé, toujours requis) ;
  Kotlin 2.5 interdit `android.kotlinOptions` → DSL `compilerOptions` avec
  `JvmTarget.JVM_17` dans le bloc `kotlin`.
- Kotlin 2.0.21 → 2.5.0 ; Compose BOM 2024.10.01 → 2026.12.00
  (material3 1.5) ; core-ktx 1.13.1 → 1.19.1 ; lifecycle 2.8.7 → 2.11.1 ;
  activity-compose 1.9.3 → 1.13.0 ; OkHttp 4.12.0 → 5.5.1 (MockWebServer
  suit la même référence).
- `compileSdk` 35 → 37 (+ `compileSdkMinor = 1`) ; `targetSdk` reste 35 :
  la cible 36 impose l'edge-to-edge et demande une vérification appareil,
  renvoyée au lot de release. JDK 17 inchangé (minimum d'AGP 9).
- Baseline lint régénérée (`updateLintBaseline`) : les 24 entrées de retard
  de stack disparaissent, les vérifications neuves ajoutent 29 erreurs de
  lectures `LocalContext`/locale dans des composables, consignées comme
  dette à corriger dans `AUDIT_ARCHI.md`.

### Vérifications de ce lot

- `./gradlew clean testDebugUnitTest assembleDebug lintDebug` : BUILD
  SUCCESSFUL ; **200 tests, 0 échec** ; lint « No errors or warnings »
  hors baseline (29 erreurs et 57 warnings filtrés).
- Protocole de reproductibilité : trois `clean assembleRelease` propres,
  trois sha256 identiques (`5c6b8295…`). APK 11 248 648 o contre
  8 213 948 o avant (+37 %) — R8 le reprendra.
- Wrapper régénéré en 9.9.3 (`gradlew wrapper`) puis repasse complète
  verte par-dessus. Docs alignées : §1 de `docs/ARCHITECTURE.md` et la
  liste des prérequis du README (`platforms;android-37.1`,
  `build-tools;36.0.0`).

### Limites assumées

- Aucun appareil : la compilation et les tests JVM ne prouvent pas le
  comportement runtime de Compose 1.13 ni d'OkHttp 5 (réseaux Nextcloud,
  Kodi, Tvheadend, RSS) — à valider avant la prochaine release.
- La recette F-Droid ne pingle rien (wrapper + JDK 17 toujours exacts)
  mais le serveur de build devra disposer du platform 37.1 ; à confirmer
  au moment de la prochaine publication.

## Signature de release en CI (2026-12-09)

### Objectif

L'artefact `launchermodular-android-release-unsigned` n'était pas
installable : Android refuse un APK non signé, et aucun `signingConfig`
n'existait. On garde le build par défaut non signé (reproductibilité
F-Droid) et on signe seulement quand un keystore est fourni.

### Changements

- `app/build.gradle.kts` : `signingConfigs { create("release") }` créé
  uniquement si les quatre variables `RELEASE_KEYSTORE_PATH`,
  `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`
  sont non vides ; `release.signingConfig` vaut `null` sinon, donc pas de
  tâche `validateSigningRelease` et sortie `app-release-unsigned.apk`. La
  variable vide est traitée comme absente (cas des secrets manquants sur
  les PR de forks).
- `.github/workflows/android-build.yml` : décodage de
  `secrets.RELEASE_KEYSTORE_BASE64` vers `$RUNNER_TEMP/release.jks`,
  validation des secrets, `apksigner verify` après le build, et artefact
  `launchermodular-android-release` (non signé seulement si le keystore
  est absent).
- `docs/ARCHITECTURE.md` §12 : procédure de signature et limite de
  signature vis-à-vis de F-Droid.

### Vérifications

- Avec un keystore jetable : `assembleRelease` → `app-release.apk`,
  `BUILD SUCCESSFUL`, `apksigner verify --print-certs` renvoie bien le
  certificat de test.
- Avec les quatre variables vides : `assembleRelease` → `BUILD SUCCESSFUL`
  et `app-release-unsigned.apk`, sans tâche de signature.
- Non vérifié : exécution réelle du workflow GitHub (secrets à créer).

### Reste à faire (accord requis pour les secrets)

Générer le keystore, puis `gh secret set` pour
`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`,
`RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.

## Validation émulateur post-audit (2026-12-09)

### Vérifications `lm30` (API 30, image google_apis x86_64)

- Onboarding complet (trois écrans), puis 15 pages parcourues et rendues :
  Home et ses widgets, Clock, Notes, Nextcloud folders, Todo, Calendar,
  Videos, Pictures, Music, RSS, Folders, Nextcloud calendar, TV guide,
  Kodi, Tvheadend. Aucun `FATAL EXCEPTION`, aucun `ANR in`.
- Interactions : todo ajoutée et conservée après arrêt forcé, note Markdown
  créée puis relue, recherche d'apps, calculatrice (`12*3+4 = 40`), flux RSS
  réel (BBC) chargé via OkHttp 5 et article ouvert dans Chrome, lecture
  musicale (MediaPlayer), fil de notifications (listener + `NotificationFeed`),
  HOME par défaut, gestion des pages (retrait puis ré-ajout), rotation
  paysage sans perte d'état.
- Non testé volontairement : météo réelle (clé OpenWeatherMap), serveurs
  Nextcloud, Kodi et Tvheadend réels (seuls les dialogues de configuration
  sont rendus).
- Bruit trouvé : `AppLog` journalisait un stack `ENOENT` complet pour chaque
  lecture d'un cache TV guide absent, état normal d'une installation neuve.
  Corrigé par `TvGuideStore.cacheText()` (null si le fichier n'existe pas,
  log seulement si le fichier existe mais est illisible) et couvert par un
  test dans `StoreMappingTest` (absence silencieuse, document tronqué
  journalisé sous le tag `TvGuide`, via `ShadowLog`).

### Vérifications `lm26` (API 26, smoke)

- Onboarding, 15 pages présentes dans la barre ; Calendar et Videos après
  octroi des permissions runtime ; Tv guide, Kodi, Tvheadend, RSS, Folders,
  Nextcloud calendar, Pictures et Music rendent leur état vide/configuration.
  Aucun `FATAL EXCEPTION`, aucun `ANR in`, aucune ligne `TvGuide` pour un
  cache absent.
- `./gradlew testDebugUnitTest assembleDebug lintDebug` : 201 tests, 0 échec,
  lint sans erreur ni avertissement hors baseline.

### Incident du premier run : alias absent du keystore

Échec de `packageRelease` : `No key with alias ... found in keystore`.
Le secret `RELEASE_KEY_ALIAS` ne correspondait à aucun alias du keystore
(valeur différente de celle saisie à la création, ou polluée par un
retour ligne). Corrigé côté outillage :

- étape `keytool -list -alias` avant le build : échec immédiat et liste
  des alias du keystore, au lieu d'une stacktrace Gradle en fin de build ;
- `environmentValue` retire les espaces autour de la valeur, donc un
  alias collé avec un retour ligne ne casse plus la signature (vérifié :
  `assembleRelease` signe avec un alias suffixé `\n`).

## Lot 19 : dette lint `LocalContext` / locale (2026-12-09)

### Demande

Les vérifications de la toolchain 2026 (lot 18) avaient ajouté 29 erreurs au
baseline lint : 23 `LocalContextGetResourceValueCall`, 1
`LocalContextResourcesRead` et 5 `NonObservableLocale`, tous dans des
composables. Un vrai bug de recomposition : une ressource ou une locale lue
hors du circuit observable ne se met pas à jour au changement de
configuration.

### Corrections

- 11 fichiers touchés : CalendarPage, FoldersPage, HomeWidgets, KodiPage,
  MediaPages, NextcloudCalendarPage, NotesPage, TvGuidePage, TvheadendPage.
- Chaînes hissées avec `stringResource` / `pluralStringResource` avant la
  fonction locale ou l'effet qui les utilise ; `LocalResources.current`
  quand la valeur dépend d'un état (pluriel avec compte dynamique, code
  HTTP).
- Nouveau `ui/ComposeLocale.kt` : `currentLocale` lit la locale via
  `LocalResources.current.configuration.locales[0]`. Le remplacement annoncé
  par lint (`androidx.compose.ui.platform.LocalLocale`) n'existe pas dans
  Compose 1.13.1 (seul `Locale.current`, déprécié, y renvoie) ; le helper
  centralise l'expression et documente ce choix.
- Deux captures `remember { Locale.getDefault() }` de
  `NextcloudCalendarViews.kt` (vue semaine et vue mois) remplacées par
  `currentLocale` : la locale y était figée à la première recomposition, et
  lint ne voit pas l'appel quand il est dans un `remember`. Même dette,
  invisible à l'outil.
- Entrées retirées du baseline : 87 → 58, `lintDebug` sans erreur ni
  avertissement hors baseline. `compileDebugKotlin`, 201 tests JVM verts.

### Vérifications émulateur `lm30` (API 30)

- Dialogues Kodi et Tvheadend : saisie invalide puis « Test connection » →
  message rendu (`Enter a valid host and port.`, `Enter a valid URL, for
  example https://tv.example.com.`), soit les valeurs hissées par
  `stringResource`. Aucun `FATAL EXCEPTION`.
- Non revérifié sur appareil : les autres messages retouchés (Notes, guide
  TV, calendrier Nextcloud, dossiers, médias, accueil). Même chemin
  `stringResource` : le compilateur garantit l'appel depuis la composition,
  et lint ne remonte plus aucune lecture `LocalContext`.
- Le chemin `LocalResources.getQuantityString` (pluriel « N chaînes trouvées
  » du dialogue du guide) n'a pas été déclenché : il fallait une source
  XMLTV, la maquette locale n'a pas été servie jusqu'au bout.

### Limites consenties

- Les `context.getString` des ViewModel (`HomeViewModel`,
  `TvheadendViewModel`) et des fonctions hors composition (`formatEventDate`,
  `formatDateTime`, `formatTvheadendDate`, `shareFiles`) restent tels quels :
  lint ne les signale pas, ils sont relus à chaque recomposition ou hors
  d'elle, et `MainActivity` ne déclare aucun `configChanges` — un changement
  de locale recrée l'activité. La convention §13 ne vaut donc que pour
  l'intérieur d'un composable.

## Lot 20 — lectures synchrones dans la composition (P2-6, 2026-12-10)

### Mesure avant écriture

- Protocole : `am force-stop` puis `am start -W` sur `lm30` (API 30), temps
  `Displayed` du journal système ; `cmd package bg-dexopt-job` rejoué après
  chaque installation, sinon le profil ART périmé fait passer le démarrage
  de ~700 ms à ~1300 ms (artefact constaté en cours de mesure).
- Avant : médiane 698 ms sur 7 essais (684–727).
- Sonde temporaire (journal `nanoTime` autour des cinq lectures de la
  coquille, jamais commitée) : `loadPages` 5 ms, `onboarding`,
  `releaseNotes`, `currentPage` et `wallpaper` 0 ms chacun. Les fichiers de
  préférences sont petits et déjà relus par le cache fichier.

### Corrections

- `ui/ClockViewModel.kt` et `ui/CalendarViewModel.kt` (nouveaux) : réglages
  lus une fois au création du ViewModel, exposés en `StateFlow`, persistés
  par `update` ; mêmes patrons que les lots 6 à 15. `ClockPage` et
  `CalendarPage` n'appellent plus `store.load()` dans un `remember` : à
  chaque retour par swipe, la page ne relit plus le disque.
- Fond d'écran de `LauncherApp` : `background` passe dans
  `LauncherViewModel` (`StateFlow`, `updateBackground`, `resetBackground`) ;
  l'écran observe et appelle, plus de `remember { mutableStateOf(
  backgroundStore.load()) }` ni de `backgroundStore` dans la composition.
- Choix assumé de ne pas préchauffer les magasins sur un thread au
  démarrage de l'application : la sonde dit ≤ 5 ms, le fil compliquerait le
  démarrage pour du bruit. Les quatre lectures de la coquille (pages,
  onboarding, notes de version, page courante) restent dans la composition,
  sous le seuil du « synchro assumée au démarrage » de l'option 1 de
  l'audit ; réécrire l'état du pager pour 5 ms est un risque sans gain.

### Vérifications

- `testDebugUnitTest lintDebug` verts : 207 tests JVM (+6 : réglages initiaux
  lus du magasin, défauts sans magasin, `update` persisté, pour chacun des
  deux ViewModels), baseline lint inchangée (87 → 58 au lot 19, toujours
  58), « No errors or warnings » hors baseline.
- Après correctif : médiane 708 ms sur 5 essais — dans le bruit du point de
  départ (698 ms), comme annoncé par la sonde ; le lot se justifie par les
  relectures évitées à chaque entrée de page, pas par le cold start.

## Lot 21 — préparation du lot de release (targetSdk 36 + R8, 2026-12-10)

### Cible 36

- `targetSdk` 35 → 36. Inventaire des comportements Android 16 (doc
  officielle) : edge-to-edge déjà en place (`enableEdgeToEdge` + padding
  `safeDrawing`/`navigationBars`, jamais d'exemption
  `windowOptOutEdgeToEdgeEnforcement`) ; retour arrière uniquement par
  `BackHandler` androidx, l'API supportée par le retour prédictif — le
  manifeste déclare `android:enableOnBackInvokedCallback="true"` (déjà le
  défaut en cible 36, explicite pour Android 13+) ; aucune orientation,
  redimensionnalité ou proportion fixée n'est déclarée, la règle grands
  écrans ne concerne pas le launcher ; pas de `scheduleAtFixedRate`, de
  `MediaStore.getVersion`, de `onBackPressed` ni de `KEYCODE_BACK`.
- `tools:ignore="UnusedAttribute"` sur l'attribut (aucun effet avant
  API 33), même motif que `windowLightNavigationBar` dans `themes.xml`.

### R8 activé

- `isMinifyEnabled` + `isShrinkResources` sur `release`. Premier échec de
  build révélateur : `proguard-rules.pro`, référencé depuis toujours,
  n'existait pas — inerte tant que R8 était éteint. Créé : vide de règle
  propre, et le commentaire explique pourquoi (inventaire P3-9 : aucune
  réflexion par nom, composants gardés par les règles aapt, règles
  consommateur OkHttp/Compose).
- Taille de l'APK release non signé : 8 213 948 o → 2 348 171 o (−71 %).

### Vérifications

- `clean testDebugUnitTest assembleDebug assembleRelease lintDebug` :
  207 tests JVM verts, lint « No errors or warnings » hors baseline
  (l'entrée `OldTargetApi` devient obsolète, retirée au lot 22).
- Reproductibilité rejouée config activée : `clean assembleRelease` × 3,
  trois sha256 identiques `7a8247ea…`.
- Runtime de l'APK minifié (signé d'une clé temporaire hors dépôt) : sur
  `lm36` (API 36, Android 16) parcours complet onboarding → sélection des
  14 pages → accueil rendu, 0 `FATAL EXCEPTION` ; sur `lm26` (API 26)
  démarrage resumed sans `FATAL`. `mapping.txt` copié pour archivage.
- Non vérifié : rôle HOME réel sur Android 16 (`cmd package
  set-home-packageName` supprimé de l'émulateur, l'activité est lancée
  directement) ; le message `lintVitalRelease` « 57 entrées du baseline
  introuvables » est un artefact d'information : la passe « vital » ne
  exécute pas les règles non bloquantes du baseline, elle ne bloque pas.


## Lot 22 — nettoyage du baseline lint (2026-12-10)

### Corrections mécaniques (58 → 2 entrées)

- 46 `UseKtx` convertis par script puis vérifiés à la compilation : 34
  chaînes `SharedPreferences.edit()` → `edit {}` de `core-ktx` (forme
  mono-ligne ou bloc selon le nombre d'opérations), 10 `Uri.parse` →
  `toUri()`, 2 `Bitmap.createScaledBitmap(..., true)` → `scale`. Deux
  corrections manuelles : la concat `("tel:" + Uri.encode(number))` a
  demandé des parenthèses avant `toUri()` (`HomeWidgets`), et les
  imports KTX insérés triés à la main.
- `EmptySuperCall` : appel `super.onCleared()` retiré (`Music`),
  l'implémentation de base est vide.
- `ConfigurationScreenWidthHeight` : le cap du cadran analogique de
  l'accueil se lit désormais dans `LocalWindowInfo` converti par la
  densité (observable, se recompose au redimensionnement) ; l'orientation
  se déduit du rapport largeur/hauteur, plus de `Configuration`.
- `PermissionImpliesUnsupportedChromeOsHardware` : téléphonie déclarée
  optionnelle dans le manifeste. Le motif du lot 5 (« ChromeOS non
  ciblé ») pénalisait en réalité les tablettes et objets sans radio.
- `ObsoleteSdkInt` et 5 `IconLauncherShape` : suppression des PNG denses
  de l'icône, fusion de `mipmap-anydpi-v26` dans `mipmap-anydpi`, retrait
  de `android:roundIcon` qui pointait sur le même mipmap non rond. Le
  blocage `IconXmlAndPng` du lot 5 venait des PNG : les supprimer
  libérait la fusion.

### Baseline régénérée

- Ancien fichier supprimé, AGP le régénère à la passe suivante : 2 entrées
  seulement, trade-offs assumés et commentés — `OldTargetApi` (cible 36,
  compileSdk 37.1 est pré-release) et `InsecureBaseConfiguration` (HTTP
  local, variante debug uniquement).
- `clean testDebugUnitTest assembleDebug assembleRelease lintDebug` :
  207 tests verts, lint « No errors or warnings » (2 filtrées baseline).
- Reproductibilité rejouée après ces changements : trois builds propres
  au même sha256 (`bc11cced…`, 2 322 855 o).

### Appareils — erratum et vérifications

- Erratum : la seconde borne « API 26 » du lot 21 était en réalité
  `lm30` (API 30), étiquette d'AVD mal relue. Depuis, le niveau d'API est
  lu via `ro.build.version.sdk` sur chaque appareil avant conclusion.
- L'APK release minifié (clé temporaire) est vérifié sur le vrai `lm26`
  (API 26) : démarrage resumed, 0 `FATAL`.
- Rôle HOME, restant du lot 21, vérifié par le moyen supporté :
  `cmd package set-home-activity` existe aux trois bornes 26, 30 et 36
  (l'ancienne `set-home-packageName` a disparu) ; HOME fait reprendre
  `MainActivity` et le défaut persiste sur les trois appareils.
- Rendu de l'icône adaptative seule (sans PNG) vérifié sur API 26 :
  l'écran système « Select a Home app » affiche l'icône circulaire
  complète.

## Recette fonctionnelle complète des lots 19-22 (2026-12-10)

### lm30 (API 30, debug) — parcours exhaustif

- Onboarding rejoué à zéro (`pm clear` implicite après désinstallation) :
  les trois écrans puis sélection des 14 pages proposées, Finish. Accueil
  rendu, 15 pages dans la barre dans l'ordre de l'enum.
- Traversée des 15 pages par balayage : accueil, horloge, notes, dossiers
  Nextcloud, todo, agenda, vidéos, images, musique, RSS, dossiers, agenda
  Nextcloud, guide TV, Kodi, Tvheadend. Rendu conforme sur les 15, 0
  `FATAL EXCEPTION`, 0 `ANR`.
- Gestion des pages : déplacer Todo (monter/descendre, ordre vérifié),
  la retirer (dialogue de confirmation vu), la retrouver dans « Available
  pages », la réajouter, la replacer — ordre final identique au départ,
  vérifié par un second parcours complet.
- Rotation paysage/portrait sur l'accueil : activité recréée, cadran
  analogique borné à la hauteur de fenêtre en paysage (c'est la cible de
  la correction `LocalWindowInfo` du lot 22 — le bug « cadran plus grand
  que l'écran » ne se reproduit pas), les 15 icônes tiennent dans la
  barre en paysage.
- Fond d'écran : réglages de l'accueil → « Choose an image » → sélecteur
  système → image de test appliquée (pixels vérifiés), puis `am
  force-stop` et reprise par HOME : fond rechargé (wiring lot 20 +
  `toUri()` du lot 22 sur le chemin image). Retiré après test.
- Incident d'automatisation, pas de l'app : le sélecteur de fichiers
  système (DocumentsUI, API 30) ignorait tous les `input tap` sur les
  lignes de sa liste (hamburger et recherche fonctionnaient) ; le fichier
  a été sélectionné via Tab + `DPAD_CENTER`. Limitation du pilote, à
  connaître pour les prochaines recettes.

### lm36 (API 36, release minifiée R8)

- Parcours des 15 pages : rendu conforme, 0 `FATAL`, 0 `ANR`.
- Persistance sur build minifié : todo ajouté, survit au `am force-stop`
  et à la reprise par HOME — le `edit {}` de `core-ktx` et le magasin de
  pages survivent à R8. Todo de test supprimé après vérification.

### lm26 (API 26, release minifiée R8)

- Démarrage par HOME, icône adaptative seule rendue par l'écran système
  de choix d'accueil, défaut HOME posé par `cmd package
  set-home-activity` persistant, 0 `FATAL`. La traversée des pages n'est
  pas rejouée là : les deux bornes 30 et 36 couvrent le runtime complet.
