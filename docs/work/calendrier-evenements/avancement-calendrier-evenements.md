# Avancement — création d'événements du calendrier Nextcloud

- 2026-12-10 : demande utilisateur de généraliser la création, ajouter
  « Toute la journée », le mode personnalisé et les champs obligatoires.
- Décision : l'heure par défaut est l'heure courante arrondie à la
  demi-heure pour aujourd'hui, 9 h pour une autre date.
- Décision : la fin d'un événement journée entière est le lendemain à
  minuit, conformément à iCalendar (DTEND exclusif).
- 2026-12-10 : le bouton « + » est disponible dans toutes les vues ; la
  grille semaine conserve la création sur un créneau.
- 2026-12-10 : le dialogue propose durée, « Toute la journée » et
  « Personnalisé » avec dates et heures Material 3 ; les puces passent à la
  ligne (`FlowRow`) et la fin doit suivre le début.
- 2026-12-10 : le client CalDAV écrit des valeurs DATE pour un événement
  journalier, en UTC comme le lecteur ICS ; test ajouté.
- 2026-12-10 : revue — le créneau par défaut a son test JVM ; le sélecteur
  d'heure s'ouvre dans une zone qui défile pour les petits écrans.
- 2026-12-10 : demande utilisateur — un clic hors de la fenêtre de création
  ne doit plus fermer celle-ci ; `dismissOnClickOutside = false`, le
  bouton Retour et « Annuler » ferment toujours.
