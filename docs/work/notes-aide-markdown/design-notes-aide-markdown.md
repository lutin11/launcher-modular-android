# Design — aide Markdown des Notes

- Le ViewModel ne décide plus de l'ouverture dans `init`.
- `NotesPage` reçoit `autoShowHelp` ; `LauncherApp` le calcule à partir de la
  page courante, de la modale de gestion et de l'identifiant de la page qui
  vient d'être ajoutée.
- `showMarkdownHelpOnFirstVisit` ne fait rien si l'aide a déjà été vue.
- Le bouton « ? » appelle toujours `requestMarkdownHelp`.
