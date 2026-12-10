# Avancement — sauvegarde des paramètres

- 2026-12-10 : demande utilisateur d'un import/export de tous les réglages.
- Décision : sauvegarder toutes les préférences `launcher_*`, y compris les
  comptes, plutôt qu'une liste blanche qui oublierait les futures pages.
- Décision : le format est du JSON lisible, versionné, sans dépendance.
- Décision : l'import remplace les fichiers présents et ne touche pas aux
  fichiers absents de la sauvegarde.
- 2026-12-10 : `SettingsBackup` exporte et restaure tous les fichiers
  `launcher_*` en conservant les types ; un document étranger est refusé
  avant toute écriture.
- 2026-12-10 : export via `CreateDocument`, import via `OpenDocument`, avec
  confirmation, avertissement sur les secrets et recréation de l'activité.
- 2026-12-10 : tests de round-trip et de refus ajoutés.
- 2026-12-10 : revue — l'export emporte les uri `content://` du fond
  d'écran ; restaurées sans l'autorisation d'origine (autre installation),
  elles sont inutilisables et la lecture retombe sur le fond par défaut
  (`runCatching` dans `Wallpaper.kt`).
