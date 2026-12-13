# Design — dossiers racines des pages médias

## Découpage des fichiers

| Fichier | Rôle |
|---------|------|
| `ui/PicturesPage.kt` | `PicturePage`, visionneuse, vignettes |
| `ui/VideosPage.kt` | `VideosPage`, liste des vidéos |
| `ui/MediaCommon.kt` | `MediaItem`, permissions, requêtes MediaStore, dialogue de configuration, états |
| `data/MediaRoots.kt` | `MediaRoot`, `MediaRootsStore`, sélections par API, découverte des dossiers, points de montage |

`ui/MediaPages.kt` a disparu. Les helpers partagés sont `internal`.

## Modèle

```kotlin
data class MediaRoot(val volume: String, val path: String)
```

- `volume` : `external_primary` (constante locale, valeur de
  `MediaStore.VOLUME_EXTERNAL_PRIMARY`) ou l'identifiant MediaStore d'un
  volume amovible (`1234-5678`).
- `path` : chemin relatif au volume, sans slash (`DCIM/Camera`).
- `key` = `volume/path` : clé de cache et d'égalité.

L'identifiant d'une carte SD est le même avant et après Android 10 : le
nom de volume MediaStore est l'UUID, et le point de montage est
`/storage/<UUID>`. Depuis Android 10 MediaStore emploie l'UUID en
minuscules (`getNormalizedUuid`), alors qu'avant le point de montage garde
la casse du système de fichiers : `normalizeVolume` met l'identifiant en
minuscules à l'écriture, à la lecture, dans les sélections et pour les
étiquettes.

## Stockage des racines

- Fichier de préférences : `launcher_media_roots`.
- Une clé par type de page (`picture`, `videos`), valeur = tableau JSON
  d'objets `{"volume": "...", "path": "..."}`.
- Clé absente : les défauts (stockage interne) sont écrits puis renvoyés.
- Tableau vide : l'utilisateur a tout retiré, la page reste vide.
- Tableau d'anciennes chaînes brutes (`"DCIM"`) : relu comme racine du
  stockage interne, format de la première version du magasin.
- JSON illisible, ou tableau non vide sans racine exploitable :
  journalisé, les défauts sont renvoyés sans écraser la valeur stockée.

`MediaRootsStore` vit dans `data/` et reçoit le `PageType` ; aucune
nouvelle dépendance.

## Sélection MediaStore

### Android 10+ (`RELATIVE_PATH`)

`mediaRelativeSelection(roots)` produit, par racine :

```
(VOLUME_NAME = ? AND RELATIVE_PATH LIKE ? ESCAPE '\')
```

Les groupes sont joints par `OR`. L'argument de chemin est
`"<dossier>/%"`, avec `%`, `_` et `\` échappés ; un dossier racine inclut
donc ses sous-dossiers. `VOLUME_NAME` empêche un `DCIM` de la carte SD de
ramener le `DCIM` interne.

### Android 8 et 9 (`DATA`)

`legacyVolumeRoots(context)` mappe chaque volume à son point de montage :

- stockage interne : `Environment.getExternalStorageDirectory()` ;
- volumes amovibles : `context.getExternalFilesDirs(null)`, tronqué avant
  `/Android/` ; l'identifiant est le dernier segment
  (`/storage/1234-5678` → `1234-5678`).

`mediaAbsoluteSelection(roots, mounts)` reconstruit `<montage>/<dossier>/%`
pour chaque racine ; une racine dont le volume n'est pas monté est ignorée.
Sans racine exploitable, aucune requête n'est lancée et la page est vide.

## Découverte des dossiers

- Android 10+ : lecture de `VOLUME_NAME` + `RELATIVE_PATH`, parents inclus
  par `foldersWithParents`, dédoublonnage par couple (volume, dossier),
  tri volume puis chemin sans tenir compte de la casse, stockage interne en
  premier.
- Android 8 et 9 : lecture de `DATA`, découpage par `mediaRootOf` en
  (volume, dossier), parents inclus, même tri.

Limites assumées : un dossier vide ou non encore indexé n'apparaît pas ;
le volume racine lui-même n'est jamais proposé.

## Étiquettes

- Stockage interne : chaîne `media_volume_internal` (EN « Internal
  storage », FR « Stockage interne »).
- Carte SD : description fournie par `StorageManager` (« SD card »),
  repli sur l'UUID si le volume n'est pas décrit.
- Affichage : « Étiquette · chemin » dans les racines actives et les
  dossiers disponibles. Le filtre du dialogue porte sur ce libellé.

## Cache et rechargement

- Clé de cache : `media_pictures:<volume>/<chemin>|…` et
  `media_videos:…`, dans l'ordre enregistré.
- Enregistrer la configuration supprime l'ancienne clé et relance la
  requête ; les racines vides court-circuitent la requête et affichent
  l'état vide.

## Interface

- En-tête : titre, actualiser, engrenage (mêmes tailles que les autres
  pages).
- Dialogue : racines actives avec bouton de suppression, champ de filtre,
  liste des dossiers disponibles, boutons Annuler/Enregistrer.
- Sans permission, la liste des dossiers est remplacée par un texte et le
  bouton Autoriser ; les racines restent supprimables.

## Sauvegarde

`SettingsBackup` énumère les fichiers `launcher_*` du répertoire
`shared_prefs` : `launcher_media_roots` est donc exporté et restauré sans
liste à maintenir. Les règles de sauvegarde Android n'excluent pas ce
fichier, il part dans la sauvegarde cloud et le transfert.

## Chaînes

Chaînes EN et FR pour les titres, l'état vide, le filtre, le message sans
permission, le bouton de configuration et le nom du stockage interne.
Réutiliser `save`, `cancel`, `remove`, `grant`, `close`.

## Tests

- `MediaRootsTest` : défauts internes par page, racine SD conservée,
  retrait total persistant, migration des anciennes chaînes, normalisation
  des UUID, JSON corrompu, sélections relative et absolue (volume,
  échappement, regroupement, volume absent, casse), découpage `DATA` et
  parents.
- `SettingsBackupTest` : les racines (volume inclus) font l'aller-retour.

## Limites

- Pas de dossier vide ni de volume absent de MediaStore.
- Pas de sélection du volume racine lui-même.
- Deux pages d'un même type partagent la même configuration.
