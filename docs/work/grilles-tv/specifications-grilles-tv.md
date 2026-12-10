# Spécifications — grilles TV : icônes de chaînes et place

## Contexte

Les deux grilles de programmes (guide XMLTV et Tvheadend) réservent une
colonne de 104 dp au nom des chaînes, sur deux lignes. Sur un téléphone,
cette colonne ampute la journée visible : l'utilisateur doit faire défiler
davantage pour lire les programmes.

Or les deux sources connaissent le logo de chaque chaîne : le guide XMLTV
porte un élément `icon` par chaîne, Tvheadend expose une image par chaîne
dans ses événements et sert ces images sans authentification.

## Objectif

Donner le plus de place possible à la grille, sans rien faire perdre à
l'utilisateur :

- la colonne des chaînes est réduite ;
- quand la source fournit un logo, il est affiché ;
- le nom de la chaîne reste toujours lisible, même brièvement ;
- si le logo est absent, inaccessible ou en cours de chargement, la colonne
  se comporte comme aujourd'hui (nom seul).

## Règles

1. Le logo est un complément : il ne remplace jamais totalement le nom à
   l'écran.
2. Aucun nouveau compte, aucune nouvelle connexion : les logos viennent de
   la source déjà configurée (fichier XMLTV ou serveur Tvheadend).
3. Un logo indisponible (404, serveur hors ligne, XMLTV muet) n'affiche
   aucune erreur et n'alourdit pas le défilement.
4. Les logos déjà téléchargés pendant la session ne sont pas redemandés.

## Accessibilité

- Le nom complet de la chaîne est annoncé d'une seule voix par le lecteur
  d'écran, même quand le texte affiché est tronqué ; le logo est décoratif
  une fois le nom annoncé.
- Le nom reste du texte réel (agrandissable, contrasté), pas une image.
- La fermeture du clavier et des gestes existants de la page n'est pas
  modifiée.

## Hors périmètre

- Mise en cache des logos sur disque (re-téléchargement après redémarrage).
- Gestion d'un répertoire de logos tiers (type picon).
- Page de réglage des logos.
