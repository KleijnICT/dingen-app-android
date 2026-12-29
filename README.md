# Dingen for Android

A native Android app for [Dingen](https://dingen.app), a calm GTD task
manager: Inbox, Today, Upcoming, projects, areas, tags and a weekly review.
It keeps a local copy of your tasks, so it works offline, and syncs when it
can.

> **You need a Dingen server.** This app is a client: your tasks live on a
> Dingen server (version 1.0.0-beta.1 or newer) that you, or someone you
> know, run. Run one with
> [Docker](https://dingen.app/docs/docker/) or as a
> [Home Assistant app](https://dingen.app/docs/home-assistant/), then sign
> in here with its address. There is no public hosted service yet; Dingen's
> own server is by invitation only.

Install it with [Obtainium](#with-obtainium-recommended), which also keeps
it up to date, or from the [releases page](#from-the-releases-page). It
needs Android 8.0 or newer.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" alt="Today">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" alt="A project">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="24%" alt="A task">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="24%" alt="Today, dark">
</p>

Status: version **1.0.0-rc.5** (`CHANGELOG.md`), a release candidate
for 1.0, at parity with the web app 1.0.0-rc.5 for everything that applies to a phone (the Android column
of `PARITY.md` in `dingen-app-linux`). The core passes the conformance test
set, **version 9** (sync protocol 4). Where the spec is silent,
`SPEC-GAPS.md` says what this client does.

## Installing

> **Had Dingen installed before 1.0.0-rc.1? Remove the old app first.**
> From 1.0.0-rc.1 the app's ID is `app.dingen.client` (it was
> `io.github.kleijnict.dingen`). For Android that is a different app: it
> does not update the old one, and both would stand side by side. Remove the
> old Dingen, install the new one and sign in: your tasks come back from the
> server. Anything the old app had not yet sent is lost, so open it once
> while online first. Settings on the phone (reminders, the sound, filters)
> start at their defaults. In Obtainium, remove the old entry and add the
> repository again.

### With Obtainium (recommended)

[Obtainium](https://github.com/ImranR98/Obtainium) installs the app from
the releases here and tells you when there is a new one. The app is not in
a store, so this is the way to get updates without looking for them:

1. In Obtainium choose **Add app**.
2. As the app source URL give
   `https://github.com/KleijnICT/dingen-app-android`.
3. Turn on **Include prereleases**: while Dingen is a beta, every release
   is a pre-release, and without this Obtainium finds none.
4. Choose **Add**, then **Install**.

Every release has exactly one APK, named `dingen-android-<version>.apk`, so
no APK filter is needed.

### From the releases page

Download `dingen-android-<version>.apk` from the
[releases](https://github.com/KleijnICT/dingen-app-android/releases) on your
phone and open it; Android asks once to allow installing apps from your
browser or file manager. The app is not in a store, so an update is the
same: download the newer APK and open it. Your data stays, since every
release is signed with the same key.

To check a download, compare it with the `.sha256` file beside it
(`sha256sum -c dingen-android-<version>.apk.sha256`). The SHA-256 of the
signing certificate is
`06:CC:B3:86:53:44:D8:F2:89:71:94:0E:8C:F9:DC:83:00:2E:9D:91:1E:47:2D:2D:E2:49:7D:A7:D7:00:E6:90`
(`apksigner verify --print-certs`).

### Signing in

The sign-in screen starts on "Self-hosted": give the address of the Dingen
server you use (the screen links to [how to run one](https://dingen.app/docs/)),
then your email address and password. The second choice, "Dingen's own
server, by invitation", is `https://doe.dingen.app`. The app remembers the
choice and the address.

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

- Sign-in at your own (self-hosted) server, or at Dingen's own server by
  invitation;
  two-step verification; registering (with an invitation), "Forgot
  password?" and "Request an invitation" where the server offers them, and
  demo accounts.
- Offline use with a local replica and sync; English and Dutch; light and
  dark.
- Inbox, Today (the calendar events of the day on top, then the tasks, then
  This Evening; with estimated times, "New in Today", My order or By
  project), Upcoming, Anytime, Someday and the Logbook (activity of
  you and your agents, or the completed items); filters by tag, duration
  and area.
- Areas, projects and headings; creating and editing tasks with When,
  This Evening, deadline, duration, reminder, repeat, checklist, tags, list and
  assignee; reordering by drag (also projects and areas in the menu);
  selecting several tasks.
- Review, calendar events from ICS feeds, search, reminders scheduled on
  the device, share to Dingen from other apps, links to tasks.
- A soft sound when you check something off (a setting per device).
- Settings: language, sound and reminders, account (password, two-step),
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
server: the sign-in script types the local address in the server field and
refuses any other address.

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
client passes **version 9** of it: every case of every suite in
`manifest.json` (686 cases in 18 suites), run by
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

### Versioning

From 1.0.0 a version is `<major>.<minor>.<bugfix>`, by the rules in
`CONTRIBUTING.md` of the main repository ("Versioning"):

- `major.minor` is the feature set and is the same number for the server
  and every app: this app carries 1.1 only when it has everything of 1.1.
  New functions and changed behaviour go into a new minor.
- The bugfix number belongs to this app alone and may differ from the
  server's and the other apps': Android 1.0.1 next to server 1.0.3 is
  normal. A bugfix release holds fixes only: no new function, no changed
  behaviour, no change to the spec or the conformance set other than
  corrections.
- Pre-releases are `<version>-rc.N` (and `-beta.N`). The version of the
  conformance set and of the sync protocol are separate numbers.

Until 1.0.0 the apps are released together with the main app (1.0.0-rc.5 is
too; this app had no rc.3). A bugfix release of this app needs nothing from the other products:
raise `versionName` (say 1.0.1) and `versionCode`, add the changelogs, merge
into `main`. One limit: releases come from `main` only and `versionCode`
only goes up, so a fix can be released for the newest minor only, not for
an older one once a newer minor is out (Android would take 1.0.2 with a
higher `versionCode` for newer than 1.1.0).

`versionCode` is the number of the release: it goes up by exactly one with
every release (1.0.0-beta.3 is 3, 1.0.0-beta.4 is 4, 1.0.0-beta.5 is 5,
1.0.0-rc.1 is 6, 1.0.0-rc.2 is 7, 1.0.0-rc.4 is 8, 1.0.0-rc.5 is 9, and
so on, also after 1.0.0), and never follows a date. Android and Obtainium
update only to a higher number, and the changelogs for app catalogues are
named after it (`fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`,
at most 500 bytes, plain text). The release run fails when `versionCode` is
not higher than that of the last release, or when the English changelog for
it is missing.

`fastlane/metadata/android/` holds the texts and screenshots for app
catalogues (`en-US` and `nl-NL`). The app is in no catalogue: no request
was made to IzzyOnDroid, on purpose (`docs/izzyondroid.md` says why).
`packaging/fdroid/` holds the metadata file for F-Droid and what was checked
for it; nothing has been submitted there either. The release build is
reproducible: built from the tag it is identical to the released APK.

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
