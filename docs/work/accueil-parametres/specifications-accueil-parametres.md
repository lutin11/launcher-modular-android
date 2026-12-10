# Spécifications — paramètres de l'accueil

## Permissions

- Chaque ligne de permission affiche l'état réel, y compris après un retour
  depuis la boîte de dialogue Android.
- Si l'utilisateur a refusé définitivement, un nouvel appui ouvre les
  réglages de l'application au lieu de ne rien faire.
- L'autorisation reste demandée par le lanceur d'activité existant.

## Météo

- La ville et la clé API sont enregistrées à la saisie, sans bouton
  « Enregistrer la météo ».
- L'aperçu météo est rafraîchi après une courte pause de saisie, pas à
  chaque caractère.
- Tant qu'aucune clé n'est saisie, un lien mène à la page de gestion des
  clés OpenWeatherMap.

## Lanceur par défaut

- Le réglage est un interrupteur, pas une ligne d'action.
- Activer l'interrupteur demande le rôle d'écran d'accueil.
- Le désactiver ouvre les réglages d'accueil Android, seul moyen de choisir
  un autre lanceur.
