# Design — dossiers racines des pages

## Découpage des fichiers

| Fichier | Rôle |
|---------|------|
| `ui/MediaCommon.kt` | `MediaItem`, permissions, requêtes MediaStore, dialogue partagé des racines, états |
| `ui/PicturesPage.kt` | `PicturePage`, visionneuse, vignettes |
| `ui/VideosPage.kt` | `VideosPage`, liste des vidéos |
| `ui/MusicPage.kt` | navigation multi-racines, lecteur, listes de lecture |
| `ui/FoldersPage.kt` | liste des racines SAF, navigation et partage |
| `data/MediaRoots.kt` | `MediaRoot`, `MediaRootsStore`, conversion SAF, sélections par API, volumes montés |
| `data/Music.kt` | `MusicRoot`, `MusicFolder`, résolution des racines, `MusicViewModel` |
| `data/FoldersStore.kt` | ancienne racine SAF unique, lue une fois pour la migration |

Les helpers partagés restent `internal`.

## Modèle

```kotlin
data class MediaRoot(
    val volume: String,
    val path: String,
    val treeUri: String? = null
)
```

- `volume` : `external_primary` ou l'UUID MediaStore d'un volume amovible.
- `path` : chemin relatif au volume, sans slash (`DCIM/Camera`).
- `treeUri` : arborescence SAF rendue par le sélecteur système. Obligatoire
  pour la page Dossiers, conservée pour les autres pages.
- Une arborescence d'un autre fournisseur a `volume` et `path` vides : sa
  clé est alors `treeUri`.
- Clé des racines de volume : `volume/path`, utilisée par l'égalité, les
  caches et la déduplication.

`rootFromTreeUri` décode l'identifiant de document du fournisseur de
stockage externe (`primary:DCIM/Camera`, `1234-5678:Music`). Elle refuse une
URI qui n'est pas une arborescence documentaire.

## Stockage des racines

- Fichier de préférences : `launcher_media_roots`.
- Une clé par page : `picture`, `videos`, `music`, `folders`.
- Valeur : tableau JSON d'objets `{"volume": "...", "path": "...",
  "tree": "..."}` ; `tree` est absent pour les défauts.
- Clé absente : les défauts sont écrits puis renvoyés. Les défauts sont
  dupliqués sur le stockage interne et sur chaque volume monté, dans
  l'ordre volume puis dossier.
- Tableau vide : l'utilisateur a tout retiré, la page reste vide.
- Tableau d'anciennes chaînes brutes (`"DCIM"`) : relu comme racine du
  stockage interne.
- JSON illisible : journalisé, les défauts sont renvoyés sans écraser la
  valeur stockée.
- Page Dossiers sans clé : l'ancienne `tree_uri` de `launcher_folders` est
  convertie en liste d'une racine, puis enregistrée.
- Les défauts de la page Dossiers sont vides : aucun grant SAF ne peut être
  créé sans action utilisateur.

`MediaRootsStore` reste dans `data/`, reçoit le `PageType` et le contexte
pour lire les volumes montés. Aucune nouvelle dépendance.

## Sélection MediaStore (Photos et Vidéos)

### Android 10+ (`RELATIVE_PATH`)

Inchangé : par racine,

```
(VOLUME_NAME = ? AND RELATIVE_PATH LIKE ? ESCAPE '\')
```

Groupes joints par `OR`, argument `<dossier>/%` avec `%`, `_` et `\`
échappés. Une racine couvre ses sous-dossiers.

### Android 8 et 9 (`DATA`)

Inchangé : `legacyVolumeRoots` mappe chaque volume à son point de montage,
puis `mediaAbsoluteSelection` reconstruit `<montage>/<dossier>/%`.

## Musique

- `musicRoots` résout chaque `MediaRoot` via `legacyVolumeRoots` vers un
  `MusicRoot(key, directory, label)`.
- Une racine dont le volume n'est pas monté est ignorée.
- `MusicViewModel` conserve `configuredRoots` (le modèle persisté) et
  `roots` (les dossiers réellement accessibles).
- Au niveau supérieur, `folders` contient une ligne par racine avec
  « volume · chemin ». Entrer dans une racine utilise son chemin absolu.
- La recherche parcourt toutes les racines et déduplique par URI.
- Supprimer toutes les racines vide la page ; ajouter ou retirer une racine
  repart de la liste supérieure.

## Dossiers (SAF)

- La page affiche la liste des racines quand aucune n'est ouverte.
- Chaque racine conserve son `treeUri` et son grant persistant.
- Un grant perdu (restauration sur un autre appareil) affiche le message
  d'accès perdu ; le dossier peut être choisi à nouveau dans les réglages.
- Le cache `saf_folders:<clé>:<uri>` reste indexé par racine et par dossier.
- Le bouton retour remonte l'historique de navigation, puis revient à la
  liste des racines.

## Interface partagée

`RootFoldersDialog` est la seule boîte de dialogue de configuration :

- titre de la page ;
- liste des racines avec libellé et corbeille (`contentDescription`
  « Supprimer <libellé> ») ;
- bouton pleine largeur « Ajouter un dossier » ;
- sélecteur `OpenDocumentTree.launch(null)` ;
- message d'erreur si la sélection n'est pas utilisable par la page ;
- boutons Annuler / Enregistrer.

La page Dossiers passe `persistPermission = true` et accepte tout
fournisseur. Photos, Vidéos et Musique exigent un chemin de volume non vide.
Le dialogue n'affiche ni champ de filtre ni liste « Dossiers disponibles ».

## Sauvegarde

`SettingsBackup` exporte tous les fichiers `launcher_*` : les quatre pages
sont couvertes sans liste à maintenir. Le test exporte aussi une racine
SAF sans volume.

## Tests

- `MediaRootsTest` : défauts sur plusieurs volumes, absence de défaut pour
  Dossiers, conversion des arborescences interne/SD/volume racine/autre
  fournisseur, refus d'une URI invalide, aller-retour du `treeUri`,
  migration de l'ancienne racine SAF, sélections relative et absolue.
- `MusicRootsTest` : résolution interne/SD, volume non monté, racine SAF
  seule non navigable par l'API fichier.
- `SettingsBackupTest` : racine SAF exportée et restaurée.
- `StoreMappingTest` : l'ancien `FoldersStore` reste couvert pour la
  migration.

## Limites

- La page Dossiers n'a pas de défaut SAF et un grant restauré peut être
  perdu.
- Une racine sans dossier existant ou non indexée reste vide.
- La page Dossiers parcourt tout type de fichier ; les trois autres pages
  gardent leurs formats.
- Deux pages d'un même type partagent la même configuration.
