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

## 2026-12-14 — dossiers racines multiples sur les quatre pages

Demande utilisateur : étendre la sélection à Dossiers, Musique, Photos et
Vidéos ; défauts sur stockage interne et carte SD ; même dialogue partagé ;
backup/restore ; tests unitaires, pas de test UI versionné.

Décisions :

- `MediaRoot` porte `(volume, path, treeUri?)`. Le couple volume + chemin
  reste la référence MediaStore ; `treeUri` est l'arborescence SAF rendue
  par le sélecteur, obligatoire pour la page Dossiers.
- Le sélecteur système remplace la liste « Dossiers disponibles » et le
  filtre : `ActivityResultContracts.OpenDocumentTree` lancé avec
  `launch(null)`.
- Défauts recopiés sur chaque volume monté (`StorageManager`) : Photos
  `DCIM` + `Pictures`, Vidéos `DCIM` + `Movies`, Musique `Music`. Dossiers
  n'a aucun défaut : Android ne peut pas pré-autoriser un grant SAF.
- Une arborescence d'un autre fournisseur documentaire n'a ni volume ni
  chemin ; elle n'est acceptée que par la page Dossiers.

Implémentation :

- `data/MediaRoots.kt` : `treeUri`, `rootFromTreeUri`, `mountedVolumeIds`,
  défauts multi-volumes, migration de `launcher_folders/tree_uri`, stockage
  JSON du champ `tree`. `knownMediaFolders`, `mediaRootOf`,
  `mediaFolderOf` et `foldersWithParents` sont supprimés.
- `ui/MediaCommon.kt` : `RootFoldersDialog` unique (liste, corbeille avec
  description TalkBack, bouton « Ajouter un dossier », sélecteur SAF,
  erreur de sélection) et `mediaRootLabel`.
- `ui/FoldersPage.kt` : liste des racines, navigation dans une racine,
  retour à la liste, partage inchangé, réglages partagés. La page accepte
  tout fournisseur et persiste le grant.
- `data/Music.kt` : `musicRoots` résout chaque racine via
  `legacyVolumeRoots`, `MusicViewModel.setRoots` filtre les volumes
  démontés, liste les racines au niveau supérieur, remonte au bon niveau,
  cherche sur toutes les racines ; un jeton empêche une ancienne lecture
  d'écraser la nouvelle.
- `ui/MusicPage.kt` : engrenage, état « aucune racine », liste des racines
  et libellé « volume · dossier ».
- `ui/PicturesPage.kt` et `ui/VideosPage.kt` : dialogue partagé, plus de
  requête de dossiers connus.
- `data/AppContainer.kt` : `mediaRootsStore` ; `FoldersStore` n'est plus
  dans le conteneur mais reste lu pour la migration.
- Chaînes EN/FR : titres Musique/Dossiers, ajout, suppression,
  sélection refusée. Anciennes chaînes de liste et de filtre retirées.

Limites :

- Les défauts ne sont calculés qu'à la première ouverture : une carte SD
  insérée plus tard n'ajoute pas automatiquement ses racines à une
  configuration déjà enregistrée.
- Un grant SAF restauré depuis un autre appareil est perdu : la page
  Dossiers l'indique et le dossier peut être choisi à nouveau.
- La carte SD réelle et la branche API 26-28 ne sont couvertes que par les
  tests unitaires ; recette UI encore à faire.
