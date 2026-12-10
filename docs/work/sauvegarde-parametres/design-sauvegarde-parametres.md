# Design — sauvegarde des paramètres

## Format

```json
{
  "format": "launchermodular.settings",
  "version": 1,
  "files": {
    "launcher_home": {
      "show_clock": { "type": "boolean", "value": true }
    }
  }
}
```

- Types acceptés : boolean, int, long, float, string, string_set.
- Seuls les fichiers `launcher_*` du répertoire `shared_prefs` sont lus.
- Un nom de fichier hors de ce motif est ignoré à la lecture et refusé à
  l'import.

## Data

- `SettingsBackup` centralise l'export, l'inspection et la restauration.
- L'import construit d'abord toutes les valeurs en mémoire, puis applique
  un `clear` + écriture par fichier : pas de restauration partielle.

## UI

- `HomeSettingsScreen` utilise `CreateDocument` et `OpenDocument`.
- L'import lit le fichier hors du thread principal, valide, demande
  confirmation, restaure puis recrée l'activité.
