# Spécifications — création d'événements du calendrier Nextcloud

## Accès

- La création est disponible depuis les vues jour, semaine et mois.
- Dans la semaine, un appui sur un créneau propose toujours l'heure du
  créneau.
- Ailleurs, un bouton d'ajout propose la date affichée et une heure par
  défaut.

## Formulaire

- Le titre est obligatoire et signalé par un astérisque.
- Un événement peut durer 30, 60, 90 ou 120 minutes.
- « Toute la journée » crée un événement sans heure.
- « Personnalisé » permet de saisir la date et l'heure de début et de fin.
- Une fin antérieure ou égale au début bloque la création.
- Les choix de durée ne sont jamais écrasés sur un écran étroit.
- Un clic hors de la fenêtre de création ne la ferme pas : le brouillon
  déjà saisi reste à l'écran.
