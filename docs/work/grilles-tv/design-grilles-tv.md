# Design — grilles TV : icônes de chaînes et place

## Modèle

`TvChannel` gagne un champ `icon: String = ""` (URL absolue du logo, vide
quand la source n'en fournit pas). Valeur par défaut : tous les
constructeurs existants restent valides.

- XMLTV (`data/TvGuide.kt`) : `readChannel` lit le premier `<icon src>` ;
  `downloadChannels` résout les src relatifs contre l'URL de la source ;
  le cache des chaînes (`tvguide_channels.json`) enregistre `icon` ;
  `pruneTo` réécrit l'élément `icon` pour les chaînes gardées, sinon la
  réduction du cache perdrait les logos.
- Tvheadend (`data/Tvheadend.kt`) : les entrées de `api/epg/events/grid`
  portent `channelIcon` (chemin relatif `/imagecache/<id>`) ; il est résolu
  contre `settings.baseUrl`. `/imagecache/` est servi en `ACCESS_ANONYMOUS`
  par Tvheadend : un GET simple suffit, pas d'authentification à propager.

## Chargement des images

`data/ChannelIcons.kt` — pas de nouvelle dépendance (OkHttp est déjà là) :

- `resolveChannelIcon(base, path)` : fonction pure, URL absolue gardée
  telle quelle, chemin relatif collé à la base, vide rendu vide.
- `suspend fun loadChannelIcon(url)` : GET OkHttp, lecture bornée à 512 Ko
  (les réponses sans `Content-Length` sont refusées si elles grossissent
  au-delà), contrôle des dimensions avant décodage (2048 px de côté au
  plus, pour écarter les images qui décompressent en géant), décodage
  `BitmapFactory`, `LruCache` mémoire plafonné en octets (8 Mo) verrouillé ;
  une erreur réseau ou un décodage raté rendent `null` sans log.

Le plafond de 8 Mo tient des dizaines de logos de quelques kilooctets ;
les 40 chaînes maximales de Tvheadend tiennent largement. Pas de cache
disque : un logo pèse quelques Ko et se retélécharge à la session suivante
(choix assumé, YAGNI).

## Rendu (`ui/TvGuidePage.kt`, partagé avec Tvheadend)

- `TvChannelWidth` : 104 dp → 72 dp (l'en-tête des heures, qui réserve la
  même largeur, suit la constante).
- Cellule : `Column` centrée ; logo à 26 dp de haut (`ContentScale.Fit`)
  si disponible, puis le nom — une ligne en 10 sp avec le logo, deux lignes
  en 11 sp sinon (comportement actuel en repli).
- Accessibilité : `clearAndSetSemantics { contentDescription = nom }` sur
  la cellule ; TalkBack annonce le nom complet une fois et ignore le logo
  décoratif. Le texte réel reste visible pour les malvoyants non users de
  TalkBack.
- `rememberChannelIcon(url)` : `produceState` par chaîne ; l'appel suspendu
  retombe sur le cache mémoire au recyclage des lignes.

## Tests

- `ChannelIconsTest` : résolution d'URL pure, téléchargement et cache avec
  un PNG servi par MockWebServer, erreur réseau et URL vide sans requête.
- `XmltvParsingTest` : le logo est lu et stocké, les src relatifs résolus,
  l'élément `icon` survit à la réduction du cache.
- `TvheadendClientTest` : `channelIcon` relatif résolu contre la base du
  serveur, URL absolue gardée telle quelle.
