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
- 2026-12-10 : retour utilisateur — la sauvegarde système (cloud et
  transfert vers un nouveau téléphone) ne stockait ni les applications
  favorites, ni « Afficher le prochain événement », ni la ville météo, ni
  la clé API, ni le style d'icône météo : `launcher_home.xml` était exclu
  en entier pour protéger la clé API. La clé devant être sauvegardée,
  `launcher_home.xml` n'est plus exclu de `backup_rules.xml` ni de
  `data_extraction_rules.xml` (nuage et transfert) ; les fichiers de
  mots de passe de compte et de notifications restent exclus. Test
  `BackupRulesTest` ajouté sur les deux fichiers de règles.
- 2026-12-10 : applications favorites absentes du nouveau téléphone —
  rien à changer : le widget filtre déjà la liste installée
  (`apps.filter { it.packageName in settings.favoriteApps }` dans
  `HomePage.kt`), les paquets inconnus sont donc ignorés à l'affichage.
  Pour le dossier local, `launcher_folders.xml` (`tree_uri`) est bien
  sauvegardé par les deux mécanismes, mais Android ne transfère jamais
  les autorisations SAF persistées : sur le nouvel appareil, l'utilisateur
  doit redonner l'accès via le sélecteur de dossier (limite système).
