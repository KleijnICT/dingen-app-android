# Asking for inclusion in IzzyOnDroid

> **No request has been made, on purpose** (decided by the maintainer on
> 30 November 2026). IzzyOnDroid's inclusion policy rejects apps that are
> fully or in part made with generative AI tools, and this app was written
> with an AI coding assistant. Obtainium is the recommended way to install
> and update the app (README, "With Obtainium"). The rest of this file is
> kept as a record, in case their policy changes.

[IzzyOnDroid](https://apt.izzysoft.de/fdroid/) is an F-Droid repository that
takes the APKs developers publish themselves (here: the GitHub releases) and
offers them through F-Droid clients. Nothing is uploaded: after inclusion
their updater fetches every new release from GitHub.

This file is for the maintainer. It says how the repository meets their
requirements, what stands in the way, and gives the text of the request.
The request is made by a person, under their own name; nothing here has been
sent.

Sources (read on 30 November 2026):
<https://izzyondroid.org/docs/general/AppInclusionPolicy/>,
<https://izzyondroid.org/contributing/NewAppInclusions/>,
<https://izzyondroid.org/docs/general/Fastlane/>,
<https://izzyondroid.org/docs/reproducibleBuilds/RBDevHints/> and
<https://apt.izzysoft.de/fdroid/index/info>.

## Read this first: their AI policy

The inclusion policy has a section "AI policy". It says they are strongly
opposed to apps that are fully or in part created by generative AI tools,
that such apps will be rejected, and that LLM output in the code is not
allowed (documentation may contain it).

This app was written with an AI coding assistant; the commits say so
(`Co-Authored-By`). **As the policy stands, a request will most likely be
refused, and it must not hide this.** The choices were these; the first was
taken:

1. Do not ask, and point people to Obtainium (README, "With Obtainium"),
   which needs nobody's approval. This is what the README does now.
2. Ask anyway and say plainly how the app was made (the request text below
   does), accepting a refusal.
3. Ask them first, without a formal request, whether an app made this way,
   with a human maintainer who reviews and answers for it, can be included
   at all.

Read the current text of the policy before deciding; it may have changed.

## How the repository meets the other requirements

| Requirement                                                                 | Here                                                                                                                                                                                                 |
| --------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Free and open source, a licence approved by OSI/FSF                         | GPL-3.0 (`LICENSE`). The source is this public repository.                                                                                                                                           |
| No proprietary components, no trackers, no ads                              | None. The dependencies are AndroidX, Jetpack Compose, Material 3, kotlinx (coroutines, serialization), SQLDelight with the Android SQLite driver. No Google Play services, no Firebase, no analytics. |
| Not a web view around a site                                                | Native (Kotlin, Jetpack Compose), with a local replica; works offline.                                                                                                                               |
| APK at most 30 MB                                                           | 14.4 MB (1.0.0-beta.3).                                                                                                                                                                              |
| APK attached to tagged releases                                             | GitHub releases; the tag is `v<versionName>` (`v1.0.0-beta.5`); one APK per release, `dingen-android-<versionName>.apk`, with its `.sha256`.                                                         |
| Signed by the developer with a release key, the same for every release      | Yes; SHA-256 of the certificate `06ccb3865344d8f28971940e8cf9dc83002e9d911e472d2de2497da7d700e690`. Not debuggable, not `testOnly`. The release run checks the certificate.                           |
| versionCode rises                                                           | By one with every release; the release run refuses anything else (README, "Releases").                                                                                                               |
| No self-updater, no downloading of code                                     | None. No `REQUEST_INSTALL_PACKAGES`.                                                                                                                                                                 |
| Cleartext traffic avoided where possible                                    | `usesCleartextTraffic` is on, because the server is the user's own and many run it at home on `http://`. The sign-in screen warns for an `http://` address. Say this in the request.                  |
| Sensitive permissions explained                                             | Notifications, exact alarms and start at boot for reminders planned on the device; leaving the app out of battery optimisation is asked and optional. Explained in the full description.             |
| Fastlane metadata in the source repository, `en-US` as the fallback         | `fastlane/metadata/android/{en-US,nl-NL}`: `title.txt` (max 30), `short_description.txt` (max 80), `full_description.txt` (max 4000), `changelogs/<versionCode>.txt` (max 500 bytes, plain ASCII).   |
| Icon and screenshots                                                        | `en-US/images/icon.png` (512×512) and `en-US/images/phoneScreenshots/` (PNG, light and dark, made with demo data on a local test server).                                                            |
| The changelog exists before the tag is made                                 | The release run fails when `changelogs/<versionCode>.txt` is missing.                                                                                                                                |
| Unique package name and name; the repository has a description              | `io.github.kleijnict.dingen`, "Dingen"; description, homepage and topics are set.                                                                                                                    |
| Needs a server: say so                                                      | The descriptions and the README say first that a self-hosted Dingen server is needed. In F-Droid terms the server is free software too (`KleijnICT/dingen-app`, GPL-3.0), so no "NonFreeNet".        |

Reproducible builds are not required. What helps is in place: the release
is built in CI from the tagged commit with Temurin 21 and the Gradle
wrapper, signing is optional (without the key the build leaves an unsigned
APK), the version does not come from a date, there is no native code, no
minification, and no API keys. The encrypted dependency block is left out
(`dependenciesInfo`). Whether the APK is reproducible byte for byte has not
been tried.

## Before asking

- Release 1.0.0-beta.5 (or later) must be out: the metadata is read from the
  tag of the APK, and `v1.0.0-beta.3` has none.
- Check the release with their own checklist on
  <https://izzyondroid.org/contributing/NewAppInclusions/>.
- Decide on the AI policy (above).

## Where and how

Requests go to their issue tracker:
<https://codeberg.org/IzzyOnDroid/repodata/issues> → New issue → the
template for a new app (it needs a Codeberg account). Fill in what the
template asks; the text below has everything to copy from. The fields of
the template could not be read when this was written, so look at them
first.

## The request

Title: `Dingen (io.github.kleijnict.dingen)`

```
App name: Dingen
Package: io.github.kleijnict.dingen
Source: https://github.com/KleijnICT/dingen-app-android
Releases (APK): https://github.com/KleijnICT/dingen-app-android/releases
License: GPL-3.0-only
Category: Writing / Time (task management)

What it is: a native Android client (Kotlin, Jetpack Compose) for Dingen, a
self-hosted GTD task manager. It keeps a local replica, works offline and
syncs with the user's own Dingen server. The server is free software as
well: https://github.com/KleijnICT/dingen-app (GPL-3.0), documentation at
https://dingen.app/docs/. There is no public hosted service; the user needs
a server (Docker or Home Assistant).

Releases: tagged v<versionName>, one APK per release named
dingen-android-<versionName>.apk, about 14 MB, signed with our own release
key (SHA-256 06ccb3865344d8f28971940e8cf9dc83002e9d911e472d2de2497da7d700e690).
versionCode goes up by one per release. All releases so far are
pre-releases (1.0.0-beta.N).

Metadata: fastlane/metadata/android (en-US, nl-NL) with descriptions,
changelogs per versionCode, icon and phone screenshots.

Libraries: AndroidX, Jetpack Compose, Material 3, kotlinx, SQLDelight. No
proprietary libraries, no trackers, no ads, no Google Play services, no
self-updater.

Things you will want to know:
- Cleartext traffic is allowed, because the server is the user's own and is
  often reached over http on a home network. The sign-in screen warns for an
  http address.
- Permissions: INTERNET, POST_NOTIFICATIONS, SCHEDULE_EXACT_ALARM,
  RECEIVE_BOOT_COMPLETED and REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, all for
  reminders that are planned on the device (there is no push service).
- AI: the app was written with an AI coding assistant (the commits say so),
  under a human maintainer who reviews, tests and answers for it. I know
  your AI policy; if that rules the app out, please say so and close this.
```
