# Design — paramètres de l'accueil

## Permissions

- `PermissionSetting` garde `granted` dans un état Compose et le relit à
  chaque `ON_RESUME`, comme `CalendarPage`.
- `asked` mémorise qu'une demande a déjà été lancée. Si la permission n'est
  toujours pas accordée et que `shouldShowRequestPermissionRationale`
  renvoie faux, l'appui ouvre les réglages de l'application.

## Météo

- Les champs ville et clé mettent à jour `HomeSettings` via
  `homeViewModel.updateSettings`.
- Un `LaunchedEffect` avec `delay(500)` déclenche le rafraîchissement après
  la dernière frappe.
- Le lien ouvre `https://home.openweathermap.org/api_keys` avec
  `ACTION_VIEW` et n'apparaît que si la clé est vide.

## Lanceur par défaut

- `SettingsSwitch` remplace `SettingsActionRow`.
- `DefaultLauncher.kt` expose `openHomeSettings` pour le désistement ;
  `requestDefaultLauncher` s'appuie dessus en repli.

## Chaînes

- Nouvelles clés EN/FR : lien météo, ouverture des réglages, libellé de
  l'interrupteur si nécessaire. Suppression de `save_weather`.
