# Architecture — Launcher Modular (Android)

Reference document on the structure of the Android application: modules,
pages, persistence, security and release procedure. The user-facing
description is in the [README](../README.md); the working state and the
validation history are in [PROGRESS](../PROGRESS.md).

This application is the native Android (Kotlin + Jetpack Compose) version of
[Launcher Modular for Ubuntu Touch](https://github.com/lutin11/launcher-modular).
The QML original remains the functional reference; this repository builds
standalone and contains no QML code. Where the two diverge, the code here is
the source of truth for the Android app.

## 1. Stack

- Kotlin 2.5.0 (embedded in AGP), Jetpack Compose (Material 3), single Gradle
  module `:app`.
- `minSdk 26` (Android 8.0), `targetSdk` 36, `compileSdk` 37.1, AGP 9.5.3,
  Gradle 9.9.4, JDK 17.
- No NDK, no native code; R8 is enabled with resource shrinking (audit
  P3-9): the release APK is minified, so `mapping.txt` must be archived
  with every published build to read obfuscated crash traces.
- UI text is French and English only (§11).
- Network access with OkHttp (WebDAV needs `MKCOL`/`PROPFIND`, which Android's
  `HttpURLConnection` rejects).

## 2. Module map

All Kotlin code lives in `app/src/main/java/org/launchermodular/`.
The shell sits at the package root, screens and widgets under `ui/`, stores,
network clients and caches under `data/`.

**Shell and lifecycle** (package root unless prefixed)

| File | Role |
| --- | --- |
| `MainActivity.kt` | Entry point: theme, wallpaper, chooses Onboarding or the pager. |
| `LauncherApp.kt` | Horizontal pager, page bar, `launchApp`/`openAppInfo`. |
| `LauncherViewModel.kt` | Ordered page list, add/reorder/remove, persisted. |
| `DefaultLauncher.kt` | "Set as default launcher": `RoleManager` on API 29+, system Home settings below. |
| `NotificationListener.kt` | `NotificationListenerService` feeding the notifications widget. |
| `AppLog.kt` | Debug-only funnel for the errors the app swallows on purpose (§13). |
| `ui/LauncherTheme.kt` | Compose theme, Lomiri orange accent. |
| `ui/AppDrawer.kt` | All-applications drawer and application tile. |
| `ui/ManagePages.kt` | Page-management dialog, page labels and icons (`pageTypeLabel`, `pageIconRes`). |
| `ui/Onboarding.kt` | Three-step welcome (concepts, Home features, page selection + optional Nextcloud account); `data/OnboardingStore.kt` keeps the completed flag. |
| `ui/InfoPages.kt` | Help, What's new (`RELEASE_NOTES`, `data/ReleaseNotesStore.kt`), About, Contributors. |

**Home**

| File | Role |
| --- | --- |
| `ui/HomePage.kt` | Home composition: clock/weather column, two-column widgets, favourites, all-applications grid. |
| `ui/HomeSearch.kt` | Search results (apps, contacts, web, inline calculator). |
| `ui/HomeClockWeather.kt` | Clock widget (analog and digital) and weather card. |
| `ui/HomeWidgets.kt` | Calls, messages, events, notifications and contacts widget entries, permission rows. |
| `ui/HomeSettingsScreen.kt` | Home settings screen: background, search engine, widgets, clock style, item counts, weather, favourites, permission status, settings export/import. |
| `ui/HomeViewModel.kt` | Home data: apps, contacts, calls, messages, events, notifications, weather fetch. |
| `data/HomeSettings.kt` | Persisted Home settings (background, search engine, widgets, clock style, item counts, weather, favourites). |
| `data/SettingsBackup.kt` | JSON export and restore of every `launcher_*` preference file. |
| `data/Wallpaper.kt` | Background for every screen: photo (document picker, full-bleed with EXIF rotation), colour or default, dimming overlay and downscale/upscale blur (works below API 31, no RenderScript). |
| `data/Calculator.kt` | Single-line arithmetic for the search bar. |
| `data/Alarms.kt` | Shared system alarm intents (`SET_ALARM`, alarm list). |
| `data/CalendarIntents.kt` | Open an event in the system calendar application. |

**Persistence and stores** (all `SharedPreferences` unless stated)

| File | Store / key prefix |
| --- | --- |
| `data/PageCache.kt` | In-memory display cache shared by the calendar, folders and media pages; a container instance (audit pattern C). |
| `ui/Refreshable.kt` | The `RefreshableBox` that drives pull-to-refresh. |
| `data/RssStore.kt` | RSS feed list and article cache file. |
| `data/NotesStore.kt` / `data/NotesSync.kt` | Notes content; WebDAV sync of `.md` files. |
| `data/TodoStore.kt` | Todo list. |
| `data/NextcloudAccountStore.kt` | Shared Nextcloud account (URL, user, app password) used by Notes, Nextcloud folders and Nextcloud calendar. |
| `data/LauncherPage.kt` | `PageType` enum (the persisted page keys), `LauncherPage` and `PageRepository`. |
| `data/MediaRoots.kt` | Root folders of the folders, music, pictures and videos pages (`launcher_media_roots`), each one bound to a storage volume and optionally to a persisted SAF tree, defaults on the internal storage and every mounted SD card, MediaStore selection (relative on API 29+, absolute multi-volume before), SAF tree conversion and migration of the previous single folders tree. |

**Pages** (one screen per `PageType`)

| Page key | File(s) | Backend |
| --- | --- | --- |
| `home` | `ui/HomePage.kt`, `ui/HomeSearch.kt`, `ui/HomeClockWeather.kt`, `ui/HomeWidgets.kt` | system providers, OpenWeatherMap |
| `clock` | `ui/ClockPage.kt`, `data/ClockSettings.kt` | DSEG7 fonts (§10), system alarms |
| `notes` | `ui/NotesPage.kt`, `ui/NotesViewModel.kt`, `ui/NotesSettings.kt`, `ui/NoteEditor.kt`, `data/NotesRepository.kt` | local + Nextcloud WebDAV |
| `nextcloud_folders` | `ui/NextcloudFoldersPage.kt`, `ui/NextcloudFoldersViewModel.kt`, `data/NextcloudFolders.kt`, `data/NextcloudFoldersRepository.kt`, `data/NextcloudFoldersCache.kt` | WebDAV |
| `nextcloud_calendar` | `ui/NextcloudCalendarPage.kt`, `ui/NextcloudCalendarViews.kt`, `ui/NextcloudCalendarViewModel.kt`, `data/NextcloudCalendarClient.kt`, `data/NextcloudCalendarRepository.kt`, `data/NextcloudCalendarCache.kt` | CalDAV |
| `calendar` | `ui/CalendarPage.kt`, `data/CalendarSettings.kt` | `CalendarContract.Instances` |
| `todo` | `ui/TodoPage.kt`, `ui/TodoViewModel.kt` | local |
| `rss` | `ui/RssPage.kt`, `ui/RssViewModel.kt`, `data/RssStore.kt`, `data/RssRepository.kt`, `data/RssParsing.kt` | RSS/Atom fetch + disk cache |
| `music` | `ui/MusicPage.kt`, `data/Music.kt`, `data/MediaRoots.kt` | configured root folders on every volume, `MediaPlayer` |
| `videos` | `ui/VideosPage.kt`, `ui/MediaCommon.kt`, `data/MediaRoots.kt` | MediaStore (configured root folders), external player |
| `picture` | `ui/PicturesPage.kt`, `ui/MediaCommon.kt`, `data/MediaRoots.kt`, `data/Thumbnails.kt` | MediaStore (configured root folders), LRU thumbnail cache |
| `folders` | `ui/FoldersPage.kt`, `data/MediaRoots.kt` | Storage Access Framework (configured SAF roots) |
| `tv_guide` | `ui/TvGuidePage.kt`, `ui/TvGuideViewModel.kt`, `data/TvGuide.kt` | XMLTV (XML/GZIP/ZIP) |
| `kodi` | `ui/KodiPage.kt`, `ui/KodiViewModel.kt`, `data/Kodi.kt`, `data/KodiRepository.kt` | Kodi JSON-RPC |
| `tvheadend` | `ui/TvheadendPage.kt`, `ui/TvheadendViewModel.kt`, `data/Tvheadend.kt`, `data/TvheadendRepository.kt`, `data/TvheadendCache.kt` | Tvheadend HTTP API (Digest) |

**Shared utilities**

| File | Role |
| --- | --- |
| `ui/Markdown.kt` | Markdown subset renderer (headings, lists, task lists, bold, italic, strikethrough, inline/fenced code, tables, quotes, rules, links; no images or nested lists) and the syntax tutorial. |
| `data/NetworkGuard.kt` | `SameHostRedirectGuard` (§9). |
| `data/Thumbnails.kt` | Shared in-memory LRU thumbnail cache (1/8 of the heap, system thumbnail on API 29+, sampled decode below, at most four concurrent decodes). |

## 3. Shell and page contract

- The app declares the `HOME` + `DEFAULT` intent filter, so Android can use it
  as a launcher; `DefaultLauncher` asks the user through the role prompt
  (API 29+) or the Home settings screen.
- Pages are an ordered `List<PageId>` (type + per-instance id) kept by
  `LauncherViewModel` in `SharedPreferences`. The management dialog adds,
  reorders and removes pages; a second Home is refused. Removing a page also
  removes its page-keyed caches.
- The page bar is a 48 dp row with the original page icons
  (`ic_page_*` drawables), the current page in Lomiri orange, and the
  management action.
- Each page is a Composable receiving its page id; its own settings (for
  example the Nextcloud calendar endpoint, user, password and calendar
  selection) are stored per page id, so two pages of the same type can point
  at different servers.
- **State and the container** (audit P1-2, converging). `LauncherApplication`
  owns a lazy `AppContainer` (`data/AppContainer.kt`): stores, OkHttp clients
  and repositories, one instance each, no Hilt (a HOME must stay light at
  cold start, no KSP in the build). A migrated page resolves the container
  with `appContainer(context)`, obtains its ViewModel through the container
  factory, and renders `StateFlow<UiState>`; only purely visual state (scroll
  position, open dialogs, text drafts) stays in `remember`. A migrated page
  = ViewModel + `StateFlow` + a repository a JVM test can build. Done:
  Todo (local pattern, `ui/TodoViewModel.kt`); RSS (network pattern:
  `data/RssRepository.kt` + `ui/RssViewModel.kt`, store and parsing in
  `data/RssStore.kt` and `data/RssParsing.kt`); Notes (store + remote
  sync: `data/NotesRepository.kt` + `ui/NotesViewModel.kt`, with
  `MarkdownTutorialStore` moved to `data/`); Kodi (saved servers +
  polling: `data/KodiRepository.kt` + `ui/KodiViewModel.kt` — the
  three-second loop stays with the composable because the ViewModel
  outlives the page); Nextcloud folders (shared account + listing cache:
  `data/NextcloudFoldersRepository.kt` + `ui/NextcloudFoldersViewModel.kt`,
  the page's listing cache moved from a global `object` to the container
  instance `data/NextcloudFoldersCache.kt`, the first step of the audit's
  pattern C); Tvheadend (saved server + HTTP: `data/TvheadendRepository.kt`
  + `ui/TvheadendViewModel.kt`, the guide cache likewise moved from a
  global `object` to the container instance `data/TvheadendCache.kt`);
  Nextcloud calendar (shared account + events cache:
  `data/NextcloudCalendarRepository.kt` +
  `ui/NextcloudCalendarViewModel.kt`, the CalDAV client and the cache
  moved to `data/` and the cache became the container instance
  `data/NextcloudCalendarCache.kt`, third step of pattern C); XMLTV guide
  (saved source + guide parsed from disk: `ui/TvGuideViewModel.kt` over
  the pre-existing `data/TvGuide.kt`, whose repository is now held by the
  container and exposes its store to the page). The clock style and
  calendar filter stores moved to `data/` and to the container, and the
  folders page now takes `MediaRootsStore` from the container instead of a
  single-tree store. `LauncherApp` itself now takes its page list,
  release notes, onboarding, wallpaper and page configs from the
  container: no screen builds a store in the composition anymore
  (`remember { Store(context) }`: zero), and the last two global mutable
  objects became container instances too: `data/PageCache.kt` serves the
  calendar, folders and media pages, and `NotificationFeed` is shared by
  the listener service (through `LauncherApplication`) and Home
  (pattern C complete: no global mutable object is left).
  Deviation from the audit, assumed: repositories
  take their dependencies through the constructor instead of sitting behind
  interfaces — one implementation each, and injection, not an interface, is
  what makes them testable.

## 4. Home

Modelled on the Lomiri Home: search bar (applications, contacts with runtime
permission, web search with the original globe glyph, live arithmetic),
analog or digital clock with weather (OpenWeatherMap, emoji or original
monochrome glyphs), then a two-column widget area — alarms, last calls and
last messages on the left, events and (optionally) notifications on the right
— followed by favourite contacts (starred contacts with a flip action panel),
favourite applications and the full application grid. Calls, SMS, calendar
and notifications are read from the **system** providers; there is no Lomiri
service involved.

## 5. Nextcloud integration

One shared account (`NextcloudAccountStore`) is used by three features:

- **Notes**: manual WebDAV sync of `.md` files (list, upload, download,
  delete over WebDAV), connection test before saving, persistent sync status.
- **Nextcloud folders**: WebDAV browser with multi-selection, download into
  the cache, ZIP for folders, share sheet through a `FileProvider`; the last
  listing of each visited folder is cached on disk and only the refresh
  action re-queries the server.
- **Nextcloud calendar**: read-only CalDAV (day/week/month views), 60 days
  back / 180 forward, selected calendars fetched in parallel with a direct
  REPORT (no calendar-home PROPFIND on refresh), last result cached in memory
  and in `filesDir/nextcloud_calendar_cache`, keyed by page/endpoint/user/
  calendars; one-off events can be created with a CalDAV PUT from the week
  view. Editing, deletion, recurrence expansion and full time-zone handling
  are **not** implemented.

## 6. Media

- **Folders**, **Music**, **Pictures** and **Videos** restrict their content
  to the root folders chosen on the page: the gear opens one shared dialog
  that lists them, removes one with its trash action and adds one through the
  system folder picker (SAF). The default roots are set on the internal
  storage and on every mounted SD card (pictures `DCIM`/`Pictures`, videos
  `DCIM`/`Movies`, music `Music`); the folders page has none, because Android
  cannot grant access to a tree the user never picked. A root is
  `(volume, relative path)`, so `DCIM` on the internal storage and on the SD
  card stay distinct; a tree from another document provider is kept for the
  folders page only. The configuration travels in the settings backup.
- **Music** browses the configured roots like the QML page (no MediaStore
  dependency, so un-indexed files remain visible); audio files are recognised
  by extension, tags read with `MediaMetadataRetriever`, playback through an
  activity-scoped `MediaPlayer` (queue, shuffle, repeat, named playlists in
  `SharedPreferences`). At the top level it lists the roots, then the folders
  of the opened root; search covers every root. There is no media session or
  notification control yet.
- **Videos** and **Pictures** use MediaStore and filter it with the
  configured roots; pictures open in a full-screen viewer (tap for controls,
  pinch zoom 1–5×, pan while zoomed).
- **Folders** starts on the root list and browses the selected SAF tree;
  opening a file shares it. A grant lost after a restore is reported on the
  page and can be renewed by picking the folder again.

## 7. TV

- **TV guide** parses XMLTV sources (plain/GZIP/ZIP) with country presets
  (FR: XMLTV.fr, GB: Freeview, US: Kanya) or a custom URL; the download is
  cached and trimmed to the selected channels; the grid renders only the
  blocks around the visible time window.
- **Tvheadend** talks to the Tvheadend HTTP API (HTTP Digest with Basic
  fallback), two-day EPG through server-side filters, one-off recordings
  (cancel), recordings in three sections, red dot on a programme being
  recorded.

## 8. Kodi

Kodi JSON-RPC remote: named instances stored in `SharedPreferences`
(a former single configuration is migrated automatically); the page opens on
the instance list and connects only on tap; play/pause/seek/volume/direction
pad; connection test in settings.

## 9. Security

- All runtime permissions are **optional** and requested by the feature that
  needs them: `READ_CONTACTS`, `READ_CALL_LOG`, `READ_SMS`, `READ_CALENDAR`
  (plus `READ_EXTERNAL_STORAGE` on API ≤ 32, `READ_MEDIA_*` above) for the
  corresponding widgets/pages. The notifications widget needs
  `NotificationListenerService` access, granted in the system settings.
  The launcher reads the application list through `PackageManager` without
  `QUERY_ALL_PACKAGES`.
- **Credential leak guard**: every OkHttp client that attaches credentials
  (Nextcloud WebDAV ×2, CalDAV, Kodi, Tvheadend) installs
  `NetworkGuard.SameHostRedirectGuard`, which refuses redirects to another
  host — OkHttp would otherwise resend the `Authorization` header to the
  redirect target. Non-authenticated fetchers (RSS, XMLTV, weather, OpenStreet
  Nominatim) keep the default behaviour.
- **Backups**: `res/xml/backup_rules.xml` (and its data-extraction
  equivalent) exclude the preference files holding account passwords
  (Nextcloud, Kodi, Tvheadend) or private content (notification texts).
  `launcher_home.xml` is deliberately included so the favourites, the
  calendar tile, the weather city, icon style and API key survive a cloud
  backup or a device transfer (user decision, API key included).
- **Cleartext HTTP** is permitted by the base network security policy: Kodi,
  Tvheadend and some XMLTV sources are commonly served over plain HTTP on a
  LAN. Debug builds additionally trust only `10.0.2.2` (emulator mock
  servers). Prefer HTTPS in user configuration.
- Passwords (Nextcloud app password, Kodi, Tvheadend) are stored in
  `SharedPreferences` in clear text — a documented trade-off inherited from
  the desktop version; the backup exclusions above keep them on the device.
  No other secret is persisted, and no credential is logged.
- There is no WebView anywhere in the app; Markdown is rendered natively and
  links open in the browser.

## 10. Assets and fonts

- Launcher icon from the parent project's `assets/logo.svg`: adaptive icon
  only (`mipmap-anydpi/ic_launcher.xml` + `drawable/ic_launcher_logo.png`).
  The legacy density mipmaps shipped by the parent project were deleted in
  December 2026: under minSdk 26 an adaptive icon is the only form the
  platform uses, and their presence forced lint `IconXmlAndPng` errors
  (audit P2-7).
- Page icons `ic_page_*` and the web-search globe come from the QML sources;
  `tools/svg_to_vectordrawable.py` regenerates them from the parent
  repository's assets (the generated VectorDrawables are committed here).
- Clock fonts: the six DSEG7 Classic variants in `res/font/` plus "current
  font" (system). Nothing else is bundled.

## 11. Internationalisation

`res/values/strings.xml` is the English source, `res/values-fr/` the French
translation; new languages arrive through Weblate as `values-<lang>/` pull
requests without code changes (§ and setup: [WEBLATE.md](WEBLATE.md)).
`res/values-de/`, `res/values-es/`, `res/values-pt-rBR/`, `res/values-it/`,
`res/values-ar/`, `res/values-uk/` and `res/values-ru/` are untranslated
scaffolds (English values) waiting for their Weblate translation. All
user-visible strings go through `stringResource`, counts through `<plurals>`, technical strings are marked `translatable="false"` and
ambiguous strings carry a `<!-- Translators: … -->` comment; weather values
use per-locale format fragments (units). A CI step checks that every locale
keeps the same key set as the source. Fastlane metadata exists for `en-US` and
`fr-FR`; `de-DE`, `es-ES`, `pt-BR`, `it-IT`, `ar`, `uk` and `ru` have
translated store text but no localized screenshots yet.

## 12. Build and release

- `./gradlew assembleDebug` / `assembleRelease`; lint with `lintDebug`
  (baseline in `app/lint-baseline.xml`); JVM unit tests with
  `testDebugUnitTest`. Gradle writes the APK as
  `launchermodular-android-<VERSION_NAME>-<variant>.apk` in
  `app/build/outputs/apk/`; `exportApks` copies it to `out/`. CI
  (`.github/workflows/android-build.yml`) runs the tests, builds debug+release
  and runs lint on pushes to `main`.
- **JVM tests** (`app/src/test/java/…`, JUnit 4, no device): the search-bar
  `Calculator`, the note preview `markdownToPlainText` and the
  `SameHostRedirectGuard` interceptor; the parsers and the stores. Network
  code is driven against OkHttp `MockWebServer`; code that needs a `Context`,
  `android.util.Xml`, `Uri.decode` or `SharedPreferences` runs under
  Robolectric (`@RunWith(RobolectricTestRunner::class)` with
  `@Config(sdk = [35])`, plus `testOptions.unitTests.isIncludeAndroidResources
  = true`), still inside the JVM. Covered: the XMLTV guide
  (`XmltvParsingTest` — channel list, dates with their offset, gzip and zip
  sources, the five-day window, cache pruning and its read-back), RSS and
  Atom (`RssParsingTest` — links, dates, answer guards, article cache), the
  Nextcloud conversations (`NextcloudWebDavTest` — WebDAV multistatus,
  calendar home and REPORT, ICS reader, Notes verbs and failure kinds), the
  RSS fetch orchestration (`RssRepositoryTest` — concurrent merge, partial
  and total failure, the article cache), the Todo ViewModel
  (`TodoViewModelTest`), the Notes data layer (`NotesRepositoryTest`) and its
  ViewModel (`NotesViewModelTest`, synchronous half only), the Kodi data
  layer and its ViewModel (`KodiRepositoryTest`, `KodiViewModelTest`,
  synchronous half only), the Nextcloud folders data layer and its
  ViewModel (`NextcloudFoldersRepositoryTest`,
  `NextcloudFoldersViewModelTest`, synchronous half only), the Tvheadend
  data layer and its ViewModel (`TvheadendRepositoryTest`,
  `TvheadendViewModelTest`, synchronous half only), the Nextcloud calendar
  data layer and its ViewModel (`NextcloudCalendarRepositoryTest`,
  `NextcloudCalendarViewModelTest`, synchronous half only), the XMLTV
  guide ViewModel (`TvGuideViewModelTest`, synchronous half only),
  the media roots (`MediaRootsTest` — defaults on several volumes, SAF tree
  conversion, migration of the previous folders tree, relative and absolute
  MediaStore selections; `MusicRootsTest` — volume mount resolution and
  unmounted volumes; `SettingsBackupTest` — a tree-only root round trip)
  and the local
  stores (`StoreMappingTest`, the page cache and the notification feed
  included). One test invariant was corrected in lot 10:
  `TodoViewModelTest` compared the store's read-back list with the
  ViewModel's memory order, but `TodoStore.load` re-sorts by creation date
  with the id as tie-breaker, so two adds in the same millisecond made the
  assertion race; it now pins the memory order and the persisted content.
  `AndroidEnvironmentSmokeTest` checks the Robolectric setup itself: if it
  fails, the other Android tests mean nothing. Parsing and request helpers
  reached only from tests are `internal` rather than `private`; no
  production behaviour was changed to make them
  reachable. Each test class carries a KDoc block stating what is tested, how
  and why; test data stays inside the class and credentials are fictional.
  The first Robolectric run downloads the simulated SDK (cached on CI).
  Compose UI is not covered; migrated ViewModels are covered through their
  repositories, and the synchronous half of `TodoViewModel`,
  `NotesViewModel`, `KodiViewModel`, `NextcloudFoldersViewModel`,
  `TvheadendViewModel`, `NextcloudCalendarViewModel` and
  `TvGuideViewModel`
  directly — the `viewModelScope`
  paths would need `kotlinx-coroutines-test`, a dependency not taken.
- Debug builds add `READ_EXTERNAL_STORAGE` (debug manifest) and the
  `10.0.2.2` trust. `assembleRelease` is unsigned by default, which keeps
  the F-Droid build reproducible; a signing config is required for any
  store or OTA. Signing is driven by four environment variables:
  `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`,
  `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`. When all four are set,
  the `release` signing config produces
  `launchermodular-android-<VERSION_NAME>-release.apk`; otherwise the output
  stays `launchermodular-android-<VERSION_NAME>-release-unsigned.apk` and no
  signing task exists, so a missing key never breaks the build.
  `RELEASE_KEYSTORE_PATH` is resolved against `app/`: use an absolute path.
  `android-build.yml` decodes
  `secrets.RELEASE_KEYSTORE_BASE64` into `$RUNNER_TEMP/release.jks`, passes
  the three other secrets, checks the result with `apksigner` and uploads
  `launchermodular-android-release`; without the secrets (fork pull
  requests) it uploads the unsigned artefact instead. Before compiling, a
  `keytool -list -alias` step fails with the keystore alias list when
  `RELEASE_KEY_ALIAS` is wrong, instead of a `KeytoolException` at the end
  of `packageRelease`; surrounding whitespace in a secret value is trimmed
  by the Gradle script and by that check. A build signed with a
  personal key cannot be installed over a F-Droid-signed one (different
  certificate): uninstall first.
- **Reproducible builds** (F-Droid requirement): `archivesBaseName` fixed,
  `vcsInfo` off, baseline-profile tasks disabled; three builds from clean
  trees produce identical unsigned APKs (verified in December 2026). The
  same protocol re-run with `minify + shrinkResources` on (audit P3-9,
  release lot, December 2026) again produced three identical APKs
  (`7a8247ea…`, 2 348 171 bytes; re-checked after the baseline cleanup,
  three identical `bc11cced…`, 2 322 855 bytes). The minified APK booted
  on-device on API 36 (full onboarding) and API 26, and is set as the
  default home with `cmd package set-home-activity` on API 26, 30 and 36.
  Archive `mapping.txt` with every published build.
- **targetSdk 36** (release lot, December 2026): the app was already
  edge-to-edge (`enableEdgeToEdge` + `safeDrawing`/`navigationBars` inset
  padding, never opted out), back navigation only uses Compose
  `BackHandler` — the supported predictive-back API, enabled explicitly
  with `android:enableOnBackInvokedCallback="true"` — and no orientation,
  resizability or aspect-ratio restriction is declared, so the Android 16
  enforcement for large screens does not concern it. Local network
  protections are announced for a later release (opt-in only today):
  Kodi/Tvheadend/Nextcloud LAN access will need the new nearby-devices
  permission when enforcement lands — tracked in the audit.
- **Date-based versioning**: `gradle.properties` holds a single version line,
  `VERSION_NAME=AA.MM.JJ.H` — the publication date plus a hotfix counter (`0`
  for the first release of a day, then `1`, `2`…). `VERSION_CODE` is not
  stored: the Gradle script derives it by dropping the separators
  (`26.12.16.0` → `2612160`), which keeps one line to edit, a code that grows
  with the calendar, ten hotfix slots per day and a value well under 2^31.
  Releases published before the switch keep their historical numbers (0.15.2 /
  28 in the `fdroid/` recipe and the Fastlane changelogs): stores only require
  the code to increase, which a date jump does.
- A release bumps, together: `VERSION_NAME` (`gradle.properties`, the single
  source), the release-note strings (`ui/InfoPages.kt` and `strings.xml`, keys
  named `release_<AAMMJJ>_*` for the release date), the `fdroid/` recipe, and
  adds the Fastlane `changelogs/<versionCode>.txt`. `BuildConfig.VERSION_NAME`
  feeds the About screen and the release-notes label, so neither is edited by
  hand; CI fails when the version leaves the `AA.MM.JJ.H` scheme (a month or a
  day out of range would sort wrong in the stores), or when the Fastlane
  changelog or the recipe's `CurrentVersion`/`CurrentVersionCode` lags behind
  `gradle.properties`.
  Translations pulled back from Weblate and the removal of obsolete strings
  land in this same release batch; the CI key-parity step (§11) guarantees
  no locale drifts from `values/strings.xml` in between.

## 13. Conventions (inherited from the migration rules)

- Data state lives in a ViewModel as a `StateFlow<UiState>` over the
  repositories of the container (§3); screens keep in `remember` only what
  is purely visual. The errors the app degrades quietly from (damaged
  caches, typed network failures, vanished weather) are logged through
  `AppLog.warn` at their catch site: debug-only, because an exception
  message can embed a URL and with it the Nextcloud user name. Reads of a
  cache file treat a missing, outdated or mismatched file as a plain miss
  and stay silent; only writes, decodes and deletions are logged, so a
  normal first launch does not look like a failure.
- In a composable, read strings with `stringResource` /
  `pluralStringResource` (hoisted above the effect or callback that uses
  them) and the locale with `currentLocale` (`ui/ComposeLocale.kt`), never
  `LocalContext.current.getString` or `Locale.getDefault`: those bypass
  the observable Configuration and would not follow a locale change.
- 48 dp touch targets; `clip` before `clickable`; page icons tinted with
  `Icon(painterResource(...), tint = ...)`.
- Every network or provider page provides loading, empty, error and success
  states; caches are shown on reopen, the server is re-queried only through
  the explicit refresh action.
- Pages must stay readable over the wallpaper: transparent containers,
  existing scrim, cards on `surface`.
- Validation on the API 26 and API 30 emulators against local mocks
  (`10.0.2.2`); no test data, credential or debug endpoint in release.

## 14. Known gaps versus the QML original

Not implemented: Android home-screen widgets (`AppWidgetHost`), dock,
custom user pages/plugins, background services (RSS/TV auto refresh),
Nextcloud calendar edit/delete/recurrence/time zones, Folders search and
font settings, Markdown images and nested lists.

Decided gaps (product decisions, 2026-12-09): the app stays dark-only,
with no light/dark theme — the wallpaper-driven design wins over the
platform recommendation; and `Music` keeps a plain `MediaPlayer` with no
`MediaSession`, so playback controls live in the page and not outside the
app. Media3 is the target if out-of-app playback is ever asked for. See
[PROGRESS](../PROGRESS.md) for details.
