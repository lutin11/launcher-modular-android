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
