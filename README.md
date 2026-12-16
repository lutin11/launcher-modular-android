# Launcher Modular — Android

A modular launcher for Android, based on the design of Launcher Modular for
Ubuntu Touch.

<p>
  <!--suppress CheckImageSize --><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1-home.png" width="100" alt="Home page"/>
  <!--suppress CheckImageSize --><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2-todo.png" width="100" alt="Todo page"/>
  <!--suppress CheckImageSize --><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3-clock.png" width="100" alt="Clock page"/>
  <!--suppress CheckImageSize --><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4-manage-pages.png" width="100" alt="Page management"/>
  <!--suppress CheckImageSize --><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5-clock-fonts.png" width="100" alt="Clock font settings"/>
  <!--suppress CheckImageSize --><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6-tvheadend.png" width="100" alt="Tvheadend guide"/>
  <!--suppress CheckImageSize --><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7-notes.png" width="100" alt="Notes page"/>
</p>

Native Android launcher (Kotlin + Jetpack Compose), split with full history
from the `android` branch of
[Launcher Modular](https://github.com/lutin11/launcher-modular) for Ubuntu
Touch. The QML original is not affected. License: GPL-3.0-or-later (see
[LICENSE](LICENSE)).

## Quickly view

The launcher currently provides fifteen pages, which you add, move and
remove as you like:

- **Home** — search (applications, contacts, web), clock and weather,
  widgets for your next alarm, last calls, last messages, upcoming events
  and notifications, favourite contacts and applications, and the grid of
  all installed applications;
- **Clock** — a large clock with the original DSEG7 fonts, alarms through
  the system clock app, and an immersive full-screen mode;
- **Notes** — Markdown notes with autosave, a preview and an optional
  synchronisation with your Nextcloud server;
- **Todo** — a simple task list;
- **Calendar** — the read-only agenda of your system calendars;
- **Nextcloud calendar** — a full-screen CalDAV calendar in day, week and
  month views, with event creation;
- **Nextcloud folders** — browse, download and share the files stored on
  your Nextcloud server;
- **Music** — plays the folders you choose (the `Music` folder of the
  internal storage and of every mounted SD card by default): queue,
  shuffle, repeat and named playlists;
- **Videos** — the videos of the folders you choose, opened in the player
  of your choice;
- **Pictures** — a photo grid of the folders you choose, with a
  full-screen viewer and pinch zoom;
- **RSS** — your news feeds with an in-app article reader;
- **Folders** — browse the folders you grant through the Android storage
  picker, several at once;
- **TV guide** — an XMLTV programme guide (country presets or custom URL)
  with channel selection over two days;
- **Tvheadend** — the live EPG grid of your Tvheadend server, with
  scheduling and management of recordings;
- **Kodi** — a remote control for your Kodi media centers (playback,
  volume, navigation).

The application is available in **French and English**.

## Pages and widgets

Each icon at the bottom of the screen is a page; you choose the ones you
want and can add, move and remove them, by swiping and from the management
dialog. The **Home** page gathers a search bar (applications, contacts and
the web, with inline arithmetic — `12*3+4` shows its result), a clock and
the weather, the widgets above, favourite contacts and applications, and
the grid of all installed applications.

The background of all screens is a photo of your choice, a plain colour or
the default theme, with a dimming overlay and an adjustable blur. The clock
page offers the six DSEG7 fonts of the original design, a size and colour
choice (Lomiri orange by default) and an immersive full-screen mode. The
settings pages include Help (replay the welcome), What's new, About and the
contributors of the original project, and an action to become the default
home application.

## Build

Requirements: Android 8.0 (API 26) or newer on the device, JDK 17, Android
SDK `platform-tools`, `platforms;android-37.1` and `build-tools;36.0.0`. From
this directory:

```
./gradlew assembleDebug
```

The APK is written to
`app/build/outputs/apk/debug/launchermodular-android-<version>-debug.apk`,
where `<version>` is `VERSION_NAME` from `gradle.properties`: the publication
date and a hotfix counter, `AA.MM.JJ.H` (`26.12.16.0`). `./gradlew
exportApks` also copies the debug and release builds to `out/`. Install and
set as home:

```
./gradlew exportDebugApk
adb install -r out/launchermodular-android-<version>-debug.apk
```

Replace `<version>` with the `VERSION_NAME` from `gradle.properties`.

Then choose **Launcher Modular** when Android asks for the home application,
or in Settings → Applications → Default applications → Home app.

Checks run on every pull request, locally with
`./gradlew testDebugUnitTest lintDebug` (JVM tests: Robolectric simulates the
Android framework, so no device or emulator is needed).

The release build is prepared for reproducible builds (F-Droid); the recipe
and the release procedure are described in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) §12.

## Contribute

Issues and merge requests:
[github.com/lutin11/launcher-modular-android](https://github.com/lutin11/launcher-modular-android).
Translations: the interface is translated on
[Weblate](https://hosted.weblate.org/projects/launcher-modular-android/) —
the project, its components and the pull-request workflow are described in
[docs/WEBLATE.md](docs/WEBLATE.md). The user interface strings live in
`app/src/main/res/values/strings.xml` (English source), with translations in
`values-<lang>/`; store metadata in `fastlane/metadata/android/`. The Ubuntu
Touch original is translated on
[Weblate](https://hosted.weblate.org/projects/ubports/launcher-modular/).

## Provenance

Split from the `android` branch of
[github.com/lutin11/launcher-modular](https://github.com/lutin11/launcher-modular)
(git subtree, December 2026); the history of the `android/` subdirectory is
preserved. `tools/svg_to_vectordrawable.py` regenerates the weather and
web-search drawables from the QML sources of the parent repository
(`qml/widgets/weather/assets`, `qml/pages/home/assets`); the generated files
are committed here, so only a regeneration needs those assets. The design,
the page icons and the DSEG7 fonts come from the original project. License:
GPL-3.0-or-later, as the parent project.
