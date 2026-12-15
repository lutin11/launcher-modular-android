# Documentation — Launcher Modular (Android)

Index of the project documentation. If a document disagrees with the code,
trust the code and fix the document.

| Document | Content | Status |
| --- | --- | --- |
| [../PROJECT-CONTEXT.md](../PROJECT-CONTEXT.md) | Project map for a new task: what the app is, tree, packages, conventions, build, state. Points to this documentation. | Maintained — keep in sync with architecture changes |
| [../README.md](../README.md) | Presentation, features, screenshots, build and store publication. | Maintained |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Module map, page contract, persistence, Nextcloud/media/TV integration, security, build and release procedure, conventions. | Maintained — keep in sync with code changes |
| [WEBLATE.md](WEBLATE.md) | Translation project on hosted.weblate.org: components, pull-request workflow, strings conventions, CI parity check. | Procedure defined — Weblate project to create |
| [../PROGRESS.md](../PROGRESS.md) | Working state, milestone history, validation records, remaining work. Interruption-recovery file. | Maintained during work |
| [../LICENSE](../LICENSE) | GPL-3.0. | — |

External references (parent Ubuntu Touch project):

- [launcher-modular](https://github.com/lutin11/launcher-modular) — the QML
  original and functional reference;
- its `docs/ARCHITECTURE.md` describes the QML architecture, not this app.

`fdroid/io.github.lutin11.launchermodular.yml` is the fdroiddata recipe (the
release and publication procedure is `ARCHITECTURE.md` §12);
`fastlane/metadata/android/` holds the store metadata (en-US, fr-FR) and the
seven screenshots also shown in the README.
