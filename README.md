# Dingen for Android

A native Android client for [Dingen](https://github.com/KleijnICT/dingen-app), a
self-hosted GTD task manager. It works with any Dingen server through the
sync protocol and keeps a local replica, so it works offline.

Status: version 1.0.0-beta.2-dev, a first test build. Steps 1 to 5 below
are done: the core passes the conformance test set, **version 2** (sync
protocol 4), and the app signs in, syncs, reads and writes, searches and
shows reminders. The app follows the version of the main app and becomes
1.0.0-beta.2 when it reaches parity with the web app (see `PARITY.md` in
`dingen-app-linux`). Where the spec is silent, `SPEC-GAPS.md` says what
this client does.

## Technology

Kotlin with Jetpack Compose.

## Rules

- Data goes only through the sync protocol. Signing in, account, settings,
  calendars, agents, activity, administration, export and import use the
  endpoints documented in spec/ (protocol.md §10-11 and api.md), and no
  others.
- Behaviour is defined by the spec and the conformance test set in the main
  repository (`spec/protocol.md`, `spec/entities.md`,
  `spec/conformance/*.json`). Do not translate the TypeScript code by hand:
  build against the spec and make the test set pass. This repository records
  which version of the test set it passes.
- The design follows `DESIGN.md` in the main repository, within what is
  normal on the platform. Native conventions come first.
- Commit messages in English.

## Scope of version 1: daily use

In:

- Server URL and sign-in, including two-factor authentication
- Offline use with a local replica and sync
- Inbox, Today, Upcoming, Someday and Logbook
- Areas, projects and headings
- Creating and editing tasks: date, deadline, daypart, duration, repeat,
  checklist and tags
- Search, light and dark
- Reminders scheduled locally on the device

Not yet: review, calendar events, administration, push through a relay,
quick capture from other apps, location reminders.

## Steps

1. Skeleton: project, CI, an empty app that starts (done)
2. Core: storage, sync and logic; the conformance test set passes (done)
3. Reading: sign-in, all lists, areas and projects (done)
4. Writing: create, edit, complete and reorder tasks (done)
5. Finishing: search, local reminders, light and dark, first test build (done)

What step 3 covers: server address and sign-in with two-step verification
(authenticator code or recovery code); the session token encrypted with a
key in the Android Keystore; Inbox, Today, Upcoming, Anytime, Someday and
Logbook; areas, projects and headings; a read-only task page; sync at
start, when the app comes to the foreground and on pull-to-refresh; offline
use from the replica; light and dark.

What steps 4 and 5 cover: sign-in at `https://doe.dingen.app` by
default, with a "Self-hosted" button for another server; English and
Dutch; Today in dayparts with estimated times; a new-task button with quick
capture; completing and reopening; a task page that edits every field
(title, notes, When with a date picker and daypart, deadline, duration,
reminder, repeat, list, tags, checklist), duplicate, convert to project
and delete; reordering by long press and drag, in Today across dayparts;
selecting several tasks to complete, plan, move, tag or delete them;
projects, areas, headings and tags created, renamed, completed and
deleted, with an area's icon and colour; search; and reminders scheduled
on the device as alarms, which show with the app closed and are planned
again after every edit, sync and reboot. Every edit goes into the replica
and the queue in one transaction and is pushed 300 ms after the last one.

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
client passes **version 2** of it: every case of every suite in
`manifest.json` (616 cases in 17 suites), run by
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
```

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
