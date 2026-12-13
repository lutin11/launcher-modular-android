# Spécifications — sauvegarde des paramètres

## Export

- Un fichier JSON unique contient les préférences de l'application.
- L'utilisateur choisit l'emplacement via le sélecteur de documents.
- Le nom proposé contient la date du jour.

## Import

- L'utilisateur choisit un fichier JSON précédemment exporté.
- Le contenu est validé avant toute écriture.
- Une confirmation explique que les réglages actuels seront remplacés.
- Après restauration, l'application recharge ses écrans.

## Sécurité

- Le fichier contient les mots de passe Nextcloud et les clés API : cet
  avertissement est visible dans l'écran de sauvegarde.
- Un fichier étranger ou d'une version inconnue est refusé.

## Sauvegarde système (Android)

- La sauvegarde cloud et le transfert vers un nouvel appareil conservent
  les réglages de `launcher_home.xml` : applications favorites, widgets,
  ville et clé API météo, style d'icône.
- Les fichiers de comptes (Nextcloud, Notes, Kodi, Tvheadend) et le
  contenu des notifications restent exclus des deux mécanismes.
