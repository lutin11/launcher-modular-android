# Spécifications — dossiers racines des pages médias

## Objet

Les pages **Photos** et **Vidéos** doivent pouvoir limiter leur contenu à
une liste de dossiers choisis par l'utilisateur, au lieu de parcourir toute
la bibliothèque MediaStore. Un dossier appartient à un **volume de
stockage** : le stockage interne ou une carte SD. Deux dossiers de même nom
sur deux volumes restent distincts.

## Pages

| Page | Contenu | Fichier |
|------|---------|---------|
| Photos | images locales | `PicturesPage.kt` |
| Vidéos | vidéos locales | `VideosPage.kt` |

Chaque page garde son comportement actuel : grille de vignettes et
visionneuse plein écran pour les photos, liste et ouverture par une
application externe pour les vidéos.

## Configuration

- Un engrenage dans l'en-tête de chaque page ouvre sa boîte de dialogue.
- La boîte de dialogue liste les racines actives, avec leur volume
  (« Stockage interne », nom système de la carte comme « SD card »).
- L'utilisateur ajoute un dossier parmi ceux connus de MediaStore, sur
  n'importe quel volume monté.
- L'utilisateur retire n'importe quel dossier, y compris ceux ajoutés par
  défaut.
- Les dossiers par défaut sont, sur le stockage interne :
  - Photos : `DCIM`, `Pictures` ;
  - Vidéos : `DCIM`, `Movies`.
- Sans aucun dossier racine, la page est vide et propose d'ouvrir la
  configuration. Elle ne revient pas silencieusement aux valeurs par défaut.

## Volumes

- Stockage interne : identifiant `external_primary`.
- Carte SD et autres volumes amovibles : identifiant exposé par MediaStore
  (UUID, par exemple `1234-5678`), qui est aussi le dernier segment du point
  de montage `/storage/1234-5678` avant Android 10.
- Un volume retiré puis remis en place avec le même UUID retrouve ses
  racines ; un volume absent est ignoré jusqu'à son retour.
- L'UUID est enregistré en minuscules, forme utilisée par MediaStore
  depuis Android 10 ; une racine choisie sous Android 8 ou 9 (point de
  montage `/storage/<UUID>` éventuellement en majuscules) reste donc
  valide après la mise à jour.

## Recherche

- Le champ de recherche des vidéos ne cherche que dans les dossiers
  configurés.
- Un dossier racine inclut ses sous-dossiers.
- Le contenu direct d'un dossier racine est inclus.
- Android 10+ : filtrage par `VOLUME_NAME` + `RELATIVE_PATH`.
- Android 8 et 9 : filtrage par chemin absolu `DATA`, reconstruit à partir
  du point de montage du volume sélectionné.

## Sauvegarde

- La liste des dossiers (volume + chemin) est enregistrée dans une
  préférence `launcher_*`.
- Elle fait donc partie de l'export/restauration JSON des réglages.
- Elle est incluse dans la sauvegarde cloud et le transfert d'appareil
  Android, comme les autres réglages non sensibles.
- Une racine enregistrée sur l'Android 9 est relue sur Android 10+ via le
  même identifiant de volume.

## Permissions

- Les permissions restent celles d'aujourd'hui : `READ_MEDIA_IMAGES` /
  `READ_MEDIA_VIDEO` (ou le stockage avant API 33), qui couvrent tous les
  volumes.
- Sans permission, la page affiche le bouton d'autorisation existant ; la
  configuration permet seulement de consulter ou retirer les racines.

## Hors périmètre

- Sélecteur de dossier système (SAF) pour un dossier inconnu de MediaStore.
- Configuration distincte pour deux instances d'une même page.
- Sources distantes (Nextcloud, Kodi, etc.).
- Étiquette du volume autre que celle fournie par Android.
