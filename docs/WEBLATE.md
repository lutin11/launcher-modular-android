# Weblate integration — Launcher Modular (Android)

Setup and day-to-day workflow for translating this application on
[Hosted Weblate](https://hosted.weblate.org), in the
[launcher-modular-android](https://hosted.weblate.org/projects/launcher-modular-android/)
project, like the Ubuntu Touch original
([ubports/launcher-modular](https://hosted.weblate.org/projects/ubports/launcher-modular/)).

Status: project created on Hosted Weblate — see
[Configuration](#configuration) for the component setup. The repository
side (strings conventions, CI parity check) is already in place.

## Layout translated by Weblate

| Content | Files | Format |
| --- | --- | --- |
| UI strings | `app/src/main/res/values/strings.xml` (source, English) and `app/src/main/res/values-<lang>/strings.xml` | Android string resources |
| Store metadata | `fastlane/metadata/android/<lang>/` (`title.txt`, `short_description.txt`, `full_description.txt`, `changelogs/*.txt`) | App store metadata files |

Weblate's *Android string resources* format expects exactly this layout:
`values/strings.xml` is the monolingual base file and each language lives in
`values-<lang>/strings.xml`, so no conversion file is needed.

## Repository workflow (continuous localization)

Translations and code share one repository; Weblate never pushes to `master`
or `develop` — it opens **pull requests**:

1. A new or changed string in `values/strings.xml` reaches `master`, the
   branch Weblate tracks, and the repository webhook tells Weblate to pull;
   the new string appears as needing translation.
2. Translators work in the Weblate UI (Weblate adds new keys to each
   `values-<lang>/strings.xml` on commit — never hand-edit these files except
   as a maintainer fixing a sync issue).
3. Weblate pushes a translation branch and opens a pull request; the maintainer
   reviews and merges like any contribution.
4. Quality checks (same placeholders, punctuation, double spaces, untranslated)
   run in Weblate on every submission; the CI parity check below runs on every
   pull request as the last guard.

Repository access on Hosted Weblate uses the **Hosted Weblate GitHub app**
(repository access, incoming notifications, push branch and pull requests in
one setup), as described in the Weblate documentation (Version control
integration → Accessing repositories from Hosted Weblate, and Code-hosting
integrations).

## Configuration (maintainer, on hosted.weblate.org)

1. The project *Launcher Modular (Android)* lives at
   <https://hosted.weblate.org/projects/launcher-modular-android/>; register
   the repository `https://github.com/lutin11/launcher-modular-android.git`
   through the Hosted Weblate GitHub app; grant the incoming webhook.
2. Create the **UI strings** component:
   - File format: *Android string resources*;
   - File mask: `app/src/main/res/values-*/strings.xml`;
   - Base language file: `app/src/main/res/values/strings.xml`;
   - Source language: English; flag the component for pull requests
     (translation branch → PR on push).
3. Create the **Store metadata** component with the *App store metadata
   files* format on `fastlane/metadata/android/`, linked to the first
   component (`weblate://…`) so both share one checkout and one PR flow.
4. Optional add-ons: *Cleanup translation files* (removes stale keys on a
   schedule); component-wide quality checks left at their defaults.

## Strings conventions (developers)

- User-visible text goes through `stringResource` / `pluralStringResource` /
  `context.getString`; never hardcode text in Compose or build sentences by
  concatenating resources.
- Counts use `<plurals>` (see `playlist_track_count`, `tv_channels_found`,
  `sync_downloaded`); every locale needs at least the `other` quantity.
- Technical strings that must not be translated (app name, literal Markdown
  samples, URL placeholders) carry `translatable="false"`.
- A literal percent in a formatted string is written `%%`.
- Ambiguous strings carry a translator comment on the line above:
  `<!-- Translators: … -->` (Weblate shows it next to the string).
- New strings are added **only** in `values/strings.xml`; the French file is
  updated from Weblate like any other language.

## Verification (already in CI)

`.github/workflows/android-build.yml` runs a *Cohérence des clés de
traduction* step: for every `values-<lang>/strings.xml`, the set of
`<string>` and `<plurals>` names (minus `translatable="false"` keys) must
equal the source set. Run it locally with:

```bash
base=app/src/main/res/values/strings.xml
keys() {
  grep -oP '<(string|plurals) name="[^"]+"[^>]*' "$1" |
    grep -v 'translatable="false"' |
    grep -oP '(?<=name=")[^"]+' | sort
}
for f in app/src/main/res/values-*/strings.xml; do
  diff <(keys "$base") <(keys "$f") || echo "CLE DIFFERENTES: $f"
done
```
