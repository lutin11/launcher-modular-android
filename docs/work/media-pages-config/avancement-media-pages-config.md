# Avancement — dossiers racines des pages médias

## 2026-12-13 — décisions utilisateur

- Découpage : `PicturesPage.kt` pour les images, `VideosPage.kt` pour les
  vidéos (le nom `ImagesPage.kt` était une erreur de saisie).
- Chaque page a sa propre boîte de dialogue de configuration, ouverte par
  un engrenage dans l'en-tête.
- Les dossiers sont choisis parmi ceux connus de MediaStore, pas via le
  sélecteur SAF.
- Défauts supprimables : `DCIM` + `Pictures` (photos), `DCIM` + `Movies`
  (vidéos).
- Les réglages doivent être inclus dans la sauvegarde des paramètres.

## 2026-12-13 — conséquences

- Le filtre s'appuie sur `RELATIVE_PATH` (API 29+) et `DATA` (API 26-28).
- Un dossier inconnu de MediaStore ne peut pas être ajouté ; limite
  documentée.
- `SettingsBackup` découvre automatiquement `launcher_media_roots`, aucune
  liste à maintenir.

## 2026-12-13 — implémentation

- `data/MediaRoots.kt` : `MediaRootsStore` (`launcher_media_roots`),
  `mediaRootSelection`, `knownMediaFolders`, `mediaFolderOf`,
  `foldersWithParents`.
- `ui/MediaCommon.kt` : `MediaItem`, permissions, `queryMedia`,
  `PermissionState`, `MediaEmptyState`, `MediaRootsDialog`.
- `ui/PicturesPage.kt` et `ui/VideosPage.kt` remplacent
  `ui/MediaPages.kt` (supprimé). La modification d'imports non commitée de
  `MediaPages.kt` (dont `Formatter`) a été reportée dans les nouveaux
  fichiers.
- Clés de cache `media_pictures:<racines>` / `media_videos:<racines>` :
  l'enregistrement de la configuration retire l'ancienne clé, le
  `LaunchedEffect` relance la requête.
- Chaînes EN/FR : `media_roots_*` et `settings`.

## 2026-12-13 — support des volumes (carte SD, Android 9)

- Demande utilisateur : la fonctionnalité doit marcher sur un Android 9,
  avec une carte SD.
- `MediaRoot` porte désormais `(volume, path)` ; le stockage interne est
  `external_primary`, un volume amovible garde l'UUID MediaStore
  (`1234-5678`), identique au dernier segment de `/storage/…` avant
  Android 10.
- API 29+ : filtre `VOLUME_NAME = ? AND RELATIVE_PATH LIKE ?` par racine.
- API 26-28 : `legacyVolumeRoots` mappe chaque volume à son point de
  montage via `getExternalFilesDirs`, puis `mediaAbsoluteSelection`
  reconstruit `<montage>/<dossier>/%`. La carte SD est donc couverte.
- Dialogue : étiquettes « Stockage interne » / description système de la
  carte (repli UUID) ; filtre sur le libellé complet.
- Migration : les racines en chaîne brute de la première version sont
  relues comme stockage interne.
- UUID normalisés en minuscules à l'écriture, à la lecture et dans les
  sélections : MediaStore utilise la forme minuscule depuis Android 10,
  tandis que le point de montage garde sa casse avant ; une racine
  configurée sous Android 9 reste donc valide après mise à jour.
- Tests : `MediaRootsTest` passe à 26 cas (SD simulée
  `/storage/1234-5678`, sélection relative et absolue, volume démonté,
  échappement, casse des UUID).
- `SettingsBackupTest` exporte/restaure un couple (volume, chemin).
- Non testé en recette : carte SD réelle (l'émulateur n'en simule pas
  facilement) ; branche API 26-28 couverte par les tests unitaires.

## 2026-12-13 — vérifications

- 249 tests JVM, 0 échec (26 dans `MediaRootsTest`, un cas de
  sauvegarde/restauration des racines dans `SettingsBackupTest`).
- `lintDebug` : aucun nouveau signal.
- `assembleDebug` : APK produit.
- Recette UI sur `lm36` (API 36) avec cinq fichiers de test (images et
  vidéos dans `DCIM`, `Pictures`, `Download`, `Movies`) :
  - Photos : défauts `DCIM`+`Pictures` → seules ces deux images, la
    troisième (`Download`) est exclue ; dialogue avec racines, filtre,
    dossiers disponibles.
  - Retrait de `DCIM` puis enregistrement → seule `Pictures` reste ;
    retrait total → état « aucun dossier racine » persistant, bouton
    « Choisir les dossiers » ; ajout de `Download` → seule son image.
  - Vidéos : défauts indépendants (`DCIM`+`Movies`), retrait de `DCIM` →
    seule la vidéo de `Movies` ; recherche « dcim » → aucun résultat.
  - `am force-stop` puis reprise : les deux configurations sont
    conservées ; rotation non testée (page inchangée par ailleurs).
  - Permission révoquée : bouton Autoriser sur la page, dialogue sans
    liste de dossiers mais racines supprimables, « Autoriser » ouvre bien
    la fenêtre système.
  - Appareil nettoyé après recette (médias, préférences injectées).
