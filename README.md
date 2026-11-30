# Dingen for Android

A native Android client for [Dingen](https://github.com/KleijnICT/dingen-app), a
self-hosted GTD task manager. It works with any Dingen server through the
sync protocol and keeps a local replica, so it works offline.

Status: version **1.0.0-beta.4**, at parity with the web app 1.0.0-beta.4
for everything that applies to a phone (the Android column of `PARITY.md`
in `dingen-app-linux`). The core passes the conformance test set,
**version 4** (sync protocol 4). Where the spec is silent, `SPEC-GAPS.md`
says what this client does.

## Installing

Download `dingen-android-<version>.apk` from the
[releases](https://github.com/KleijnICT/dingen-app-android/releases) on your
phone and open it; Android asks once to allow installing apps from your
browser or file manager. It needs Android 8.0 or newer. The app is not in a
store, so an update is the same: download the newer APK and open it. Your
data stays, since every release is signed with the same key.

To check a download, compare it with the `.sha256` file beside it
(`sha256sum -c dingen-android-<version>.apk.sha256`). The SHA-256 of the
signing certificate is
`06:CC:B3:86:53:44:D8:F2:89:71:94:0E:8C:F9:DC:83:00:2E:9D:91:1E:47:2D:2D:E2:49:7D:A7:D7:00:E6:90`
(`apksigner verify --print-certs`).

Then sign in at `https://doe.dingen.app` or choose "Self-hosted" and give
the address of your own Dingen server.

## Technology

Kotlin with Jetpack Compose.

## Rules

- **Data goes only through the sync protocol. Everything else** (signing
  in, account, settings, calendars, agents, members, activity,
  administration, export and import) **goes through the endpoints
  documented in `spec/`** (protocol.md §10–11 and api.md), **and no
  others.**
- Behaviour is defined by the spec and the conformance test set in the main
  repository (`spec/protocol.md`, `spec/entities.md`,
  `spec/conformance/*.json`). Do not translate the TypeScript code by hand:
  build against the spec and make the test set pass. This repository records
  which version of the test set it passes.
- The design follows `DESIGN.md` in the main repository, within what is
  normal on the platform. Native conventions come first.
- Commit messages in English.

## Scope

Everything of the web app that applies to a phone:

- Sign-in at `https://doe.dingen.app` by default, or a self-hosted server;
  two-step verification; registering (with an invitation), "Forgot
  password?" and demo accounts.
- Offline use with a local replica and sync; English and Dutch; light and
  dark.
- Inbox, Today (in dayparts, with estimated times, "New in Today", My order
  or By project), Upcoming, Anytime, Someday and the Logbook (activity of
  you and your agents, or the completed items); filters by tag, duration
  and area.
- Areas, projects and headings; creating and editing tasks with When,
  daypart, deadline, duration, reminder, repeat, checklist, tags, list and
  assignee; reordering by drag (also projects and areas in the menu);
  selecting several tasks.
- Review, calendar events from ICS feeds, search, reminders scheduled on
  the device, share to Dingen from other apps, links to tasks.
- Settings: language and reminders, account (password, two-step),
  agents, tags, calendars, data (export, import), administration, about.

Not in this app: web push (reminders are planned on the device instead),
being told that an agent assigned you a task (the server does not say who
made a change; SPEC-GAPS.md 27), installing as a web app, Home Assistant
ingress, location reminders, and the importers for other apps (the
command-line tool `dingen-import`).

## Steps

1. Skeleton: project, CI, an empty app that starts (done)
2. Core: storage, sync and logic; the conformance test set passes (done)
3. Reading: sign-in, all lists, areas and projects (done)
4. Writing: create, edit, complete and reorder tasks (done)
5. Finishing: search, local reminders, light and dark, first test build (done)
6. Parity with the web app 1.0.0-beta.2: conformance version 2, review and
   calendars, account and settings, agents, members and activity,
   registration, administration and data (done)

Every edit goes into the replica and the queue in one transaction and is
pushed 300 ms after the last one. Reminders are alarms on the device that
show with the app closed and are planned again after every edit, sync and
reboot.

## Testing on a device

`dev/` holds the scripts for a local test server, the emulator and Gradle
with little memory (see `dev/README.md`). Tests sign in only at a local
server: the app's default is the hosted service, so the sign-in script
opens "Self-hosted" first and refuses any other address.

## Layout

| Module     | What it is                                                                                                                                                                                            |
| ---------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `core`     | Pure Kotlin for the JVM, no Android: timestamps, order keys, dates, repeat rules, views, actions, entity validation, the HTTP client and the sync engine. The conformance test set runs here.           |
| `storage`  | The local replica in SQLite through SQLDelight, also pure JVM: records with their per-field timestamps, the queue of unsent changes, the cursor and the client id. Tested with the SQLite JDBC driver. |
| `app`      | The Android app (Jetpack Compose, Material 3) with the colours, spacing and type scale of `DESIGN.md` in the main repository. One replica per user per server.                                        |

Entity data is kept as open JSON objects from the server to the database
and back, so fields and entity types from a newer server survive.

## Conformance

`spec/conformance/` is a copy of the test set in the main repository. This
client passes **version 4** of it: every case of every suite in
`manifest.json` (647 cases in 17 suites), run by
`core/src/test/kotlin/app/dingen/core/ConformanceTest.kt`.

To take over a newer test set:

```sh
scripts/update-conformance.sh ../dingen-app   # copies spec/conformance
./gradlew :core:test                          # must pass in full
```

Then update the version here and `SUPPORTED_VERSION` in the test.

## Building

You need JDK 21 (`mise install` reads `mise.toml`) and the Android SDK with
platform 37.2; point `local.properties` (`sdk.dir=...`) or `ANDROID_HOME` at
it.

```sh
./gradlew test               # unit tests of every module, with the conformance set
./gradlew :app:assembleDebug # the debug APK: app/build/outputs/apk/debug/app-debug.apk
dev/gw test :app:lintDebug   # the same with 2 workers and a 1.5 GB heap
```

### Releases

Every push to `main` is a release (`.github/workflows/release.yml`): it
tests, builds the release APK signed with the release key, tags
`v<version>` and makes a GitHub release with the APK and its SHA-256. The
version is `versionName` in `app/build.gradle.kts`. Before merging `develop`
into `main`, raise `versionName` and `versionCode` and add the version to
`CHANGELOG.md`; the run fails when the tag exists or the entry is missing.

The key is in the repository's secrets (`ANDROID_KEYSTORE_BASE64`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`);
the build reads it from `DINGEN_KEYSTORE_FILE`, `DINGEN_KEYSTORE_PASSWORD`,
`DINGEN_KEY_ALIAS` and `DINGEN_KEY_PASSWORD`. Without those,
`./gradlew :app:assembleRelease` leaves an unsigned APK.

### Integration test against a server

`storage` has a test that signs in on a real Dingen server and syncs two
replicas through it. It is skipped unless these are set, and it writes
data, so only use a server made for testing:

```sh
DINGEN_TEST_SERVER=http://127.0.0.1:8181 \
DINGEN_TEST_EMAIL=test@example.com \
DINGEN_TEST_PASSWORD='...' \
./gradlew :storage:test
```

## License

GPL-3.0, see [LICENSE](LICENSE).
