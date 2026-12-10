# Design — création d'événements du calendrier Nextcloud

## Modèle

- `NextcloudCalendarClient.createEvent` reçoit `allDay`.
- Un événement journalier écrit `DTSTART;VALUE=DATE` et `DTEND;VALUE=DATE`
  (fin exclusive), les autres gardent les horodatages UTC.
- `NextcloudCalendarViewModel.createEvent` reçoit directement les bornes
  epoch et le drapeau `allDay`.

## Dialogue

- Un état `Timing` vaut DURATION, CUSTOM ou ALL_DAY.
- Les choix utilisent un `FlowRow` : les puces passent à la ligne au lieu
  d'être comprimées.
- `DatePicker` et `TimePicker` Material 3 alimentent les dates et heures
  personnalisées.
- La fenêtre valide les bornes et désactive la création si nécessaire.
- `DialogProperties(dismissOnClickOutside = false)` : un geste hors de la
  fenêtre ne jette pas le brouillon ; le bouton Retour et « Annuler »
  ferment toujours la fenêtre.

## Point d'entrée

- Un bouton `+` dans l'en-tête appelle `requestNewEvent` dans toutes les
  vues ; la grille semaine garde son appui sur créneau.
