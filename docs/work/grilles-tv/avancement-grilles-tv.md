# Avancement — grilles TV : icônes de chaînes et place

- 2026-12-10 : demande utilisateur — réduire la colonne des chaînes des
  deux grilles et afficher l'icône quand la source la fournit, en faisant
  attention à l'accessibilité.
- Constat : aucune des deux sources n'expose l'icône aujourd'hui (le
  parseur XMLTV ignore `<icon>` et la réduction du cache le jette ; le
  client Tvheadend ignore `channelIcon`), et l'application n'a aucune
  bibliothèque de chargement d'images.
- Décision utilisateur : chargeur maison sur OkHttp (pas de Coil), pas de
  nouvelle dépendance.
- Décision utilisateur : colonne à 72 dp avec icône + nom sur une ligne
  (plutôt qu'icône seule) — le nom reste visible pour les malvoyants.
- Vérification externe : le webui Tvheadend lit bien `channelIcon` dans
  les événements EPG (`epg.js`) et `/imagecache/` est enregistré en
  `ACCESS_ANONYMOUS` (`webui.c`) : aucun transport d'authentification.
- Décision : le nom complet est annoncé par `clearAndSetSemantics` sur la
  cellule ; le logo est décoratif une fois le nom annoncé.
- Choix assumé : pas de cache disque des logos (re-téléchargement à la
  session suivante), plafond mémoire 64 entrées.
- 2026-12-10 : implémentation — `icon` ajouté à `TvChannel` (défaut vide),
  lu et résolu en XMLTV comme en Tvheadend, conservé par la réduction du
  cache ; chargeur `data/ChannelIcons.kt` sur OkHttp avec `LruCache`
  mémoire plafonné en octets ; colonne ramenée de 104 à 72 dp avec logo
  26 dp au-dessus du nom, nom seul en repli ; nom complet annoncé par
  `clearAndSetSemantics`.
- 2026-12-10 : vérification — 220 tests JVM, 0 échec (`ChannelIconsTest`,
  `TvheadendClientTest`, deux cas XMLTV de plus) ; `lintDebug` sans
  nouveau signal (2 trade-offs en baseline) ; `assembleDebug` produit.
- 2026-12-10 : revue de la PR #10 — la lecture d'une réponse sans
  `Content-Length` n'était pas bornée et le plafond en octets de la
  réponse ne protégeait pas du décodage d'une image géante ; le cache
  était plafonné en nombre d'entrées et non en mémoire. Corrigé : lecture
  bornée à 512 Ko y compris en transfert par morceaux, contrôle des
  dimensions avant décodage (2048 px de côté), cache plafonné à 8 Mo ;
  deux tests de plus.
