# Android — état d'avancement

Fichier de reprise en cas d'interruption. Mis à jour à chaque étape.

### En cours (non commité)

- Dossiers racines multiples pour Dossiers, Musique, Photos et Vidéos :
  code, tests et documentation faits ; `testDebugUnitTest`, `lintDebug` et
  `assembleDebug` verts. Reste la recette UI sur émulateur (quatre pages,
  carte SD simulée, restauration). Détail :
  `docs/work/media-pages-config/`.

### Reste à faire (actions sur le dépôt distant / GitLab — accord requis)

- [x] Merger la PR #1 (`feature/review_archi` → `develop`) — fait le
      2026-12-10 (merge `0c54643..` sur develop, CI verte).
- [ ] Publication du 0.16.0 (protocole ARCHITECTURE §12) : re-exécution du
      protocole de reproductibilité sur le nouveau binaire, tag `v0.16.0`,
      archivage du mapping.txt du build publié (artefact CI en place).
- [x] Pousser les commits et créer le tag `v0.15.2` — fait le 2026-12-07 sur
      `github.com/lutin11/launcher-modular-android` (CI verte sur `fea5650`,
      tag `v0.15.2` pointant sur la recette fdroiddata).
- [ ] Ouvrir un RFP sur gitlab.com/fdroid/rfp, forker fdroiddata, copier le yml
      dans `metadata/` sur une branche `io.github.lutin11.launchermodular`,
      pousser, vérifier le pipeline, ouvrir la MR. Les relecteurs demanderont
      probablement une entrée `AllowedPermissions:` pour READ_SMS/READ_CALL_LOG.
- [ ] (Facultatif, plus tard pour Google Play) flavor sans SMS/appels, AAB,
      politique de confidentialité, formulaire sécurité des données
      (la migration targetSdk 36 est faite au lot 21).
