# Spécifications — dossiers racines des pages

## Objet

Les pages **Dossiers**, **Musique**, **Photos** et **Vidéos** limitent leur
contenu à une liste de dossiers racines choisis par l'utilisateur. Un
dossier appartient à un **volume de stockage** : le stockage interne ou une
carte SD. Deux dossiers de même nom sur deux volumes restent distincts.

## Pages

| Page | Contenu | Fichier |
|------|---------|---------|
| Dossiers | fichiers de tout type via SAF | `FoldersPage.kt` |
| Musique | fichiers audio locaux | `MusicPage.kt` |
| Photos | images locales | `PicturesPage.kt` |
| Vidéos | vidéos locales | `VideosPage.kt` |

Chaque page garde son comportement actuel : navigation SAF et partage pour
les dossiers, lecteur et listes de lecture pour la musique, grille et
visionneuse pour les photos, liste et lecteur externe pour les vidéos.

## Configuration

- Un engrenage dans l'en-tête de chaque page ouvre sa boîte de dialogue.
- La boîte de dialogue partagée liste les racines actives, avec leur volume
  (« Stockage interne », nom système de la carte comme « SD card ») ou le
  dossier du fournisseur documentaire choisi.
- Une corbeille en fin de ligne retire la racine correspondante.
- Le bouton **Ajouter un dossier** ouvre le sélecteur de dossier du système
  (`ActivityResultContracts.OpenDocumentTree`, `launch(null)`). Aucune liste
  de dossiers disponibles n'est affichée.
- Le bouton Enregistrer persiste la liste ; Annuler ignore les changements.
- Les dossiers par défaut, supprimables, sont configurés sur le stockage
  interne **et sur chaque volume amovible monté** :
  - Photos : `DCIM`, `Pictures` ;
  - Vidéos : `DCIM`, `Movies` ;
  - Musique : `Music` ;
  - Dossiers : aucun défaut, Android ne peut pas accorder l'accès SAF à une
    arborescence que l'utilisateur n'a jamais choisie.
- Sans aucun dossier racine, la page est vide et propose d'ouvrir la
  configuration. Elle ne revient pas silencieusement aux valeurs par défaut.

## Volumes et fournisseurs

- Stockage interne : identifiant `external_primary`.
- Carte SD et autres volumes amovibles : identifiant exposé par MediaStore
  (UUID, par exemple `1234-5678`), qui est aussi le dernier segment du point
  de montage `/storage/1234-5678` avant Android 10.
- Un volume retiré puis remis en place avec le même UUID retrouve ses
  racines ; un volume absent est ignoré jusqu'à son retour.
- L'UUID est enregistré en minuscules, forme utilisée par MediaStore depuis
  Android 10 ; une racine choisie sous Android 8 ou 9 reste donc valide.
- Le sélecteur expose aussi d'autres fournisseurs documentaires. Une telle
  arborescence n'a ni volume ni chemin MediaStore : elle n'est proposée
  qu'à la page Dossiers, qui la parcourt directement via SAF.

## Recherche et parcours

- Le champ de recherche des vidéos ne cherche que dans les dossiers
  configurés.
- La recherche de musique parcourt toutes les racines configurées.
- Un dossier racine inclut ses sous-dossiers.
- Android 10+ : filtrage par `VOLUME_NAME` + `RELATIVE_PATH`.
- Android 8 et 9 : filtrage par chemin absolu `DATA`, reconstruit à partir du
  point de montage du volume sélectionné.
- La page Dossiers affiche d'abord la liste des racines, puis le contenu de
  celle qui est ouverte ; le retour remonte d'abord dans l'arborescence,
  puis revient à la liste des racines.

## Sauvegarde

- Chaque page enregistre ses racines (volume, chemin, arborescence SAF
  éventuelle) dans la préférence `launcher_media_roots`.
- Elle fait donc partie de l'export/restauration JSON des réglages de
  `HomeSettingsScreen`.
- Elle est incluse dans la sauvegarde cloud et le transfert d'appareil
  Android, comme les autres réglages non sensibles.
- Les autorisations SAF elle-mêmes ne sont pas sauvegardées par Android :
  après une restauration sur un autre appareil, la page Dossiers demande de
  choisir à nouveau le dossier dont l'accès est perdu.

## Permissions et accessibilité

- Les permissions restent celles d'aujourd'hui : `READ_MEDIA_IMAGES`,
  `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO` (ou le stockage avant API 33).
- Sans permission, la page affiche le bouton d'autorisation existant.
- Les commandes ont une cible tactile d'au moins 48 dp, une description
  TalkBack (« Réglages », « Supprimer <dossier> », « Retour ») et les textes
  passent par les ressources EN/FR.

## Hors périmètre

- Sélection d'un dossier distant ou d'un fournisseur sans arborescence SAF.
- Configuration distincte pour deux instances d'une même page.
- Étiquette du volume autre que celle fournie par Android.
