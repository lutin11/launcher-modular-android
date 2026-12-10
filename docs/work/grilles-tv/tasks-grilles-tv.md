# Tâches — grilles TV : icônes de chaînes et place

- [x] Ajouter `icon` à `TvChannel` (défaut vide).
- [x] XMLTV : lire `<icon src>`, résoudre les src relatifs, stocker dans
      le cache des chaînes.
- [x] XMLTV : `pruneTo` réécrit l'élément `icon` des chaînes gardées.
- [x] Tvheadend : lire `channelIcon` et le résoudre contre la base.
- [x] Créer `data/ChannelIcons.kt` : résolution pure + chargement OkHttp
      + `LruCache` mémoire.
- [x] `ui/TvGuidePage.kt` : colonne 72 dp, logo 26 dp + nom, repli sans
      logo, sémantique du nom complet.
- [x] Ajouter `ChannelIconsTest` (résolution, chargement, cache, erreurs).
- [x] Étendre `XmltvParsingTest` (logo lu, résolu, conservé au prune).
- [x] Ajouter `TvheadendClientTest` (channelIcon relatif et absolu).
- [x] Vérifier par `testDebugUnitTest`, `lintDebug` et `assembleDebug`.
