# Tâches — dossiers racines des pages médias

- [x] Créer `data/MediaRoots.kt` : store, défauts, filtre SQL.
- [x] Créer `ui/MediaCommon.kt` : helpers partagés et dialogue.
- [x] Créer `ui/PicturesPage.kt` à partir de `PicturePage`.
- [x] Créer `ui/VideosPage.kt` à partir de `VideosPage`.
- [x] Supprimer `ui/MediaPages.kt`.
- [x] Brancher l'engrenage, l'état vide et le cache par racines.
- [x] Ajouter les chaînes EN et FR.
- [x] Vérifier l'inclusion du fichier de racines dans `SettingsBackup`.
- [x] Écrire les tests du store, du filtre, des dossiers et du backup.
- [x] Compiler, lancer les tests et le lint.
- [x] Recette UI sur émulateur : défauts, retrait, ajout, état vide.
- [x] Porter le volume dans `MediaRoot` : sélection `VOLUME_NAME`
      (API 29+) et `DATA` multi-volumes (API 26-28), étiquettes du
      dialogue, migration des racines en chaîne brute.
- [x] Adapter et étendre `MediaRootsTest` (volumes, SD simulée, deux
      branches d'API).
- [x] Mettre à jour `docs/ARCHITECTURE.md`.
- [x] Cocher ce fichier et renseigner `avancement`.
- [x] Étendre la sélection des racines aux pages Dossiers et Musique.
- [x] Remplacer la liste des dossiers MediaStore par le sélecteur SAF
      (`OpenDocumentTree.launch(null)`) dans un dialogue partagé.
- [x] Configurer les défauts sur le stockage interne et chaque carte SD
      montée ; aucun défaut SAF pour la page Dossiers.
- [x] Porter `treeUri` dans `MediaRoot` et migrer l'ancienne racine SAF
      unique.
- [x] Afficher la liste des racines sur la page Dossiers, avec navigation
      et retour vers la liste.
- [x] Adapter la page Musique : racines multiples, liste supérieure,
      navigation, recherche sur toutes les racines.
- [x] Ajouter `MusicRootsTest`, étendre `MediaRootsTest` et
      `SettingsBackupTest`.
- [x] Passer les stores par `AppContainer` et retirer `FoldersStore` du
      conteneur (conservé pour la migration).
- [x] Mettre à jour `README.md`, `docs/ARCHITECTURE.md`, `PROGRESS.md` et
      créer `PROJECT-CONTEXT.md`.
- [x] Compiler, lancer les tests, le lint et `assembleDebug`.
- [ ] Recette UI locale sur émulateur (non versionnée) : ajout, retrait et
      persistance sur les quatre pages, carte SD simulée et restore.
