# OpenCode Guidelines — UBports / Lomiri Application

## General priorities

- Follow the instructions in this file, those of the repository, and the actual
  configuration of the project. In case of contradiction, point it out before
  acting and do not implicitly change versions or architecture.
- Favor targeted, readable changes that are compatible with the project and
  limited to the necessary files.
- Do not claim that a build, test, or check succeeded if it was not run.
- At the end, summarize the changes, the checks actually performed, their
  results, and the points that remain to be validated.

## Shell safety and scope

- Stay inside the repository. Do not use `..`, `../`, `../../`, `cd ..`, or any
  other path to reach a parent folder or files outside the project.
  If a task requires such access, stop and ask for permission.
- Do not run destructive or hard-to-reverse commands without explicit
  authorization. This notably includes `rm`, `sudo`, `dd`, `mkfs`, `fdisk`,
  `parted`, `chmod -R`, and `chown -R`.
- Do not bypass permissions through compound commands, scripts, redirections,
  or any other form of indirection.
- Before any command that modifies files, installs packages, accesses the
  network, changes Git state, or acts on a device, briefly explain its effect
  and ask for confirmation if the tool allows it.
- Do not run commands with elevated privileges to work around an error, an
  AppArmor denial, or a restriction of the environment.

## Git and contributions

- Check the state of the repository and any existing changes before modifying
  files. Preserve work that is already present.
- Do not commit, push, rewrite history, or perform any operation on a remote
  repository unless explicitly asked.
- Never push to `develop`, `master`, or `main`, directly or indirectly. Never
  push to the `weblate` remote.
- To prepare a contribution, use a dedicated branch if necessary and
  authorized. Prepare the changes for a Merge Request (MR). Do not create,
  push, or merge an MR without authorization.
- Before any Git operation that modifies a branch, the history, or a remote
  repository, present the operation and ask for confirmation.
- `develop` is the current development branch, `master` the stable version.
  The `*-xenial` branches are in maintenance (framework 16.04): do not port
  changes to them without an explicit request.

## Honesty and uncertainty

- Do not invent APIs, modules, properties, paths, command options, or
  behaviors. If you are not certain, check the code or the official
  documentation, or state explicitly that you do not know.
- Distinguish what is verified (code read, command run), what is inferred, and
  what is an assumption.
- If the request is ambiguous, incomplete, or rests on a doubtful assumption,
  ask a precise question before acting rather than choosing for me. Group your
  questions, and ask only if the answer really changes the outcome; for a minor
  detail, pick the safest option and state the assumption.
- If you disagree with my request or see a risk, say so clearly before
  executing, instead of approving by default.
- If a result is partial, a test fails, or a task is not feasible as requested,
  say so plainly, without dressing it up.
 
## Understanding the project

Before coding:

1. Read the repository's guidelines and documentation, including
   `docs/ARCHITECTURE.md`.
2. Identify its structure, Git state, build files, manifests, tests,
   resources, and CI workflows.
3. Identify the languages, versions, and tools actually in use
4. Briefly summarize the modules involved in the task, their role, and their
   interactions.

In particular, consult, if they exist: `README`, manifests and CI workflows.
Do not assume a project is empty or that it follows a standard architecture.
Do not replace its architecture or dependencies without established reason and
the user's agreement.

## Documentation and versions

- The documentation index is `docs/README.md`: it lists every `.md` file, its
  status and the single source of truth for each topic. When a duplicate or a
  contradiction shows up, report it and fix it at the source instead of
  copying the text into another file.
- Do not choose an API, dependency, or version solely because it is more
  recent. Check its compatibility with the project and the target.
- If the configuration and the documentation seem incompatible, report the
  problem before modifying the configuration.

## Application security

- Apply the principle of least privilege. Request only the AppArmor
  permissions required by an identified feature.
- Before adding a permission, explain which function needs it and why. Do not
  disable AppArmor and do not bypass confinement to solve a problem.
- Do not assume that access that works on desktop will be allowed or available
  on Ubuntu Touch. Check the behavior in the target context.
- Treat user input, imported files, network data, settings, RSS feeds, WebDAV
  responses, and content received from other applications, as well as custom
  pages, as untrusted.
- Validate inputs and paths. Avoid command injection, code evaluation,
  execution of downloaded content, and arbitrary file access.
- Do not add any secret, token, password, or private data to the code, tests,
  logs, or screenshots.
- Before adding a dependency, check its necessity, provenance, license,
  version, and compatibility with the target. Pin its version if the project
  allows it.
- Do not modify permissions, hooks, credentials, manifests, or publication
  metadata unless required by the task.

## Build, tests, and review

- Ask for confirmation before a command that installs dependencies, modifies
  the environment, accesses the network, or acts on a device.
- Do not delete a failing test or reduce its scope to make the suite pass
  without justification.
- After the changes, review the diff to spot accidental changes, generated or
  vendored files modified without reason, regressions, and sensitive data.
- Do not publish, install, or deploy any package without an explicit request.
- In the report, list the commands actually run and clearly distinguish
  checks that succeeded, failed, were not run, and are manual.

## Definition of "done"

A task is done when: the change is limited to what was needed, the diff has
been reviewed, visible strings go through `i18n.tr`, no permission or sensitive
file was modified without justification, versions and documentation
(`docs/ARCHITECTURE.md`) remain consistent with the code, and the report states
what remains to be validated on desktop or on a device.
