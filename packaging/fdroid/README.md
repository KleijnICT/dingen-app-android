# F-Droid: research and preparation

> **Nothing has been submitted.** No merge request, issue or account was
> made at F-Droid or GitLab. This file is for the maintainer: what was
> checked on 1 December 2026, the choices to make, and the exact steps to
> take with your own GitLab account.

`app.dingen.client.yml` in this folder is the metadata file as it
would go into `metadata/` of
[fdroiddata](https://gitlab.com/fdroid/fdroiddata), for 1.0.0-rc.2.

## In short

1. **AI.** F-Droid has no written rule about apps written with generative
   AI. Apps that say openly they were written with it are being merged. A
   "VibeCoded" anti-feature (a warning label, not a refusal) is under open
   discussion and not adopted.
2. **The real obstacle is the age of the app.** The inclusion policy asks
   for three months of active development. The first commit here is of
   23 November 2026, so a request before about **23 February 2027** will
   most likely be closed on that rule. That is what happens to young apps
   today, with or without AI.
3. **The build is ready.** `fdroid lint`, `rewritemeta`, `scanner` and
   `checkupdates` are clean, `fdroid build` succeeds, and the build is
   bit for bit the same as the APK on GitHub. So F-Droid can publish the
   APK with our own signature (a "reproducible build").

## Policy, with sources

Read on 1 December 2026 unless it says "not verified".

### Generative AI

- **Nothing written found.** No mention of AI, LLM or generated code in the
  [Inclusion Policy](https://f-droid.org/docs/Inclusion_Policy/), the
  [Quick Start Guide](https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/),
  [Anti-Features](https://f-droid.org/docs/Anti-Features/), the
  [Build Metadata Reference](https://f-droid.org/docs/Build_Metadata_Reference/),
  fdroiddata's `CONTRIBUTING.md`, its merge request template, the RFP
  template, or the news posts of 2025 and 2026.
- **Contributors say so themselves.** "F-Droid has no AI policy, not even
  for labeling, so this is allowed on F-Droid" (a contributor, 4 August
  2026, <https://forum.f-droid.org/t/vayun-mathur-might-be-using-ai-for-his-games/34649/9>).
- **Open proposals, none adopted:**
  - <https://gitlab.com/fdroid/admin/-/work_items/710> "new Anti-Feature:
    VibeCoded" (opened 5 October 2026): "Substantial parts of this app
    appear to be coded by an AI/LLM", found by looking for files such as
    `AGENTS.md` and for AI disclosures in commit messages. Our
    `Co-Authored-By: Claude` lines are exactly what it would look for. The
    main reviewer of fdroiddata objects ("I don't think this is doable").
  - <https://gitlab.com/fdroid/admin/-/work_items/641> "Tag apps that use
    AI or LLMs with an anti-feature" (open, 98 comments). Opinions differ:
    the main reviewer wrote "F-Droid is a FOSS app store, not a no-ai app
    store"; others lean to an anti-feature, and one core contributor wrote
    that the copyright question of generated code is unresolved.
  - These two long discussions were searched by keyword, not read from
    start to end. No decision was seen in them.
- **Practice.** Merge requests that state AI use and were merged, without
  a reviewer remarking on it:
  [!51191](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/51191)
  ("mostly vibe coded"),
  [!52107](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/52107)
  ("most of the code is AI-generated"),
  [!58155](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/58155)
  (November 2026). Ones that were closed
  ([!53285](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/53285),
  written with Claude and saying so;
  [!56368](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/56368))
  were closed with "This app doesn't meet the policy that it needs to be
  maintained for more than 3 months", never with AI as the stated reason.
- **Reviewers do notice merge requests driven by an LLM** that cannot
  answer questions (<https://gitlab.com/fdroid/admin/-/work_items/575>).
  The merge request and the answers in it should be the maintainer's own.
- For contrast, IzzyOnDroid has a written rule and refuses
  (`docs/izzyondroid.md`).

### The three months

Inclusion Policy, Quality Control, point 6: "The application should have
been actively developed for at least 3 months, unless: The application has
been proven to have some users. The author has been maintaining other apps
on F-Droid. The application is developed only for an event." The merge
request template says: "Pay special attention to Quality point 6." A closed
request may be reopened once it meets the rule. Whether "proven to have
some users" has ever been accepted, and with what proof: not verified.

### How to submit

A merge request on fdroiddata. The RFP template itself says: "If you are
looking to submit an app to F-Droid, please open an merge request instead",
and the Quick Start Guide calls it "the best way". (`CONTRIBUTING.md` still
suggests an RFP issue for first-time contributors; RFP issues give no
guarantee of being picked up.) After a merge it takes "around 24 to 48
hours" before the app shows.

### Only beta versions

- No rule against it found. Apps with only a beta or release candidate
  were merged with that version as `CurrentVersion` (for example
  [!49106](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/49106),
  `0.1.0-beta9`). In the three such requests whose comments were searched,
  nobody asked to wait for a stable release. That is a small sample.
- With `UpdateCheckMode: Tags` (as in our file) every tagged beta becomes
  the recommended version for everybody. The reference says Tags
  "shouldn't be used if the developers like to tag unstable versions"; a
  pattern can filter them (`UpdateCheckMode: Tags ^v[0-9.]+$` would wait
  for 1.0.0). As long as there are only betas, the plain form is the only
  one that gives updates.
- The client has "Allow beta updates" per app. How client 2.0 decides what
  a beta is: not verified.

### Anti-features

The list today: Ads, DisabledAlgorithm, KnownVuln, NonFreeAdd,
NonFreeAssets, NonFreeDep, NonFreeNet, NoSourceSince, TetheredNet,
Tracking. None should apply:

- **TetheredNet** ("depends entirely on a certain instance of a network
  service") "would not be applied if there is a simple configuration option
  that allows pointing the app to a running instance of an alternative,
  publicly available, self-hostable server solution". Our sign-in screen
  starts on "Self-hosted" with an address field, and the server is free
  software. The second choice (Dingen's own server, by invitation) is one
  instance of the same software.
- **NonFreeNet**: the server is free software.
- **Tracking**: the app contacts only the server the user chose; no crash
  reports, no update check, no Google Play services. Reminders are local alarms.

This is our reading of the definitions, not a ruling by a reviewer. A
reviewer may ask about the second sign-in choice.

### Signing

- **F-Droid's key (the default).** F-Droid builds and signs with a key it
  makes for the app. An install from F-Droid and one from GitHub or
  Obtainium then have different signatures: to switch, the user must
  uninstall first, which removes the local data (the tasks come back from
  the server after signing in). And "you can't enable it later": once
  F-Droid has published with its key, moving to our signature means the
  same reinstall for every F-Droid user.
- **Reproducible build with our signature** (`Binaries` and
  `AllowedAPKSigningKeys`, as in our file). F-Droid builds from source,
  compares with the APK of the GitHub release and, when they match,
  publishes **our** APK. F-Droid, GitHub and Obtainium then give the same
  file, and users move between them freely. The cost: a release that does
  not reproduce is not published on F-Droid at all until it is fixed.
- Not required ("we do consider them best practice"), but the template asks
  for it or for the reasons why not, and 85 of the 119 most recent new
  Gradle apps have it.

### Build server

- Debian trixie; "jdk 21 is installed by default"
  (<https://gitlab.com/fdroid/fdroidserver/-/work_items/1368>, 20 November
  2026). So the recipe needs no `sudo` line for the JDK.
- Gradle is not taken from our wrapper: the scanner removes `gradlew` and
  `gradle-wrapper.jar` (no error), and F-Droid's
  [gradlew-fdroid](https://gitlab.com/fdroid/gradlew-fdroid) downloads the
  version named in `gradle-wrapper.properties` and checks it against their
  transparency log. Gradle 9.9.2 is in that log (checked).
- AGP 9.5 and Kotlin 2.4.21: no known problem found; an app with AGP 9.5.1
  and Kotlin 2.4.21 was merged in November 2026
  (`com.sosauce.cinnamon`). SQLDelight: no problem found, not searched for
  specifically.
- Not verified: whether the build server has, or fetches by itself, the
  platform `android-37.2` we compile against. If the pipeline fails on it,
  add to the build entry:
  `prebuild: sdkmanager 'platforms;android-37.2'`.

### Scanner

It rejects prebuilt binaries in the source (`.jar`, `.aar`, `.so`, `.dex`,
`.zip` and others), Maven repositories outside its list (Maven Central,
Google, the Gradle plugin portal, JitPack and a few more), about a hundred
non-free libraries (Play Services, Firebase, billing, the foojay toolchain
resolver, ...) and, in the APK, the "Dependency metadata" signing block.
This repository:

- uses only `google()`, `mavenCentral()` and `gradlePluginPortal()`;
- has no binary but `gradle-wrapper.jar`, which is removed without error;
- has no non-free library and no foojay plugin;
- has `dependenciesInfo { includeInApk = false }`.

## What was tried here

With fdroidserver 2.4.6 from PyPI in a Python venv, in a directory laid out
as fdroiddata (its `config/categories.yml` copied), on tag `v1.0.0-beta.5`:

| Command                    | Result                                                    |
| -------------------------- | --------------------------------------------------------- |
| `fdroid readmeta`          | no errors                                                 |
| `fdroid rewritemeta`       | no change to the file                                     |
| `fdroid lint`              | no warnings                                               |
| `fdroid scanner`           | "0 problems found"; removed `gradlew`, `gradlew.bat`, `gradle-wrapper.jar`, and the signing config from `app/build.gradle.kts` (the file still builds) |
| `fdroid checkupdates`      | with the file set back to beta.4 it finds 1.0.0-beta.5 (5) from the tags and writes the build entry |
| `fdroid build -v -l`       | "1 build succeeded"; "compared built binary to supplied reference binary successfully"; "supplied reference binary has allowed signer 06ccb386…" |

The build ran through F-Droid's own `gradlew.py` (Gradle 9.9.2 downloaded
and checked by it), with two workers because of this machine's memory.

**What it was not:** F-Droid's build server. Docker is installed here but
this user may not use it, and nothing was installed. So the build ran on
Arch Linux with Temurin 21, not on Debian trixie with Debian's OpenJDK 21,
and with the Android SDK already on this machine. The fdroiddata pipeline
of the merge request is the first real test of that.

### Reproducibility

- Two builds of the tag in fresh clones, in different directories:
  identical (`sha256 fca8bc7d…15a1f`, unsigned).
- Against the release: the signature of the released APK copied onto the
  local build with `apksigcopier` gives a file **identical** to
  `dingen-android-1.0.0-beta.5.apk` (`sha256 b4f3c64b…3d22`).
- So three machines and paths agree: GitHub's runner (Ubuntu, Temurin 21),
  and two paths here (Arch, Temurin 21, 8 cores). There were no
  differences to list, and nothing had to be changed in the build.

Why it holds, and what would break it:

- No R8 (`isMinifyEnabled = false`). Turning minify on is the most likely
  way to lose this; test again before releasing with it.
- The release is built from the tagged commit in a clean tree, which
  matters because the APK holds the commit hash
  (`META-INF/version-control-info.textproto`). The release workflow does
  this already.
- The same major JDK (21) on both sides. Changing the JDK in the release
  workflow means changing the recipe too.
- `assets/dexopt/baseline.prof` is named by F-Droid as sometimes not
  deterministic; it was identical in all builds here.
- The native libraries (`libandroidx.graphics.path.so`, from a Google
  library) are packaged as they come; no NDK is involved here or, as far
  as the result shows, on GitHub's runner.

To repeat the check for a later release:

```sh
python3 -m venv venv && venv/bin/pip install apksigcopier
git clone --branch v<version> https://github.com/KleijnICT/dingen-app-android.git clean
(cd clean && ./gradlew :app:assembleRelease)      # no key set: unsigned
PATH=$PATH:$ANDROID_HOME/build-tools/36.0.0 venv/bin/apksigcopier compare \
  dingen-android-<version>.apk --unsigned clean/app/build/outputs/apk/release/app-release-unsigned.apk
```

No output and exit code 0 means identical.

## The choices

1. **Own signature or F-Droid's key.** Advice: our own signature
   (reproducible), as the file has it. It works today without any change,
   it keeps F-Droid, GitHub and Obtainium interchangeable, and it cannot be
   chosen later. The price is that every release must reproduce; the check
   above takes a few minutes.
2. **Now or later.** Advice: not before 23 February 2027, because of the
   three months. By then it is worth deciding whether to go in with a beta
   (every beta then goes to all F-Droid users) or to wait for 1.0.0. If
   1.0.0 is near at that time, waiting for it gives the cleanest listing;
   nothing in F-Droid's rules requires it.
3. **What to say about AI.** Advice: say it plainly in the merge request,
   in one or two sentences, as the merged examples did. The commits show it
   anyway, and there is no rule against it. The text below does so. Know
   that a "VibeCoded" label may come later; it would be shown on the app's
   page as an anti-feature and would not remove the app.

## Steps for the maintainer

The app's ID became `app.dingen.client` on 3 December 2026 (it was
`io.github.kleijnict.dingen` up to 1.0.0-beta.5). The first release with
the new ID is 1.0.0-rc.1. Since 13 December 2026 the build entry
describes 1.0.0-rc.2 (tag `v1.0.0-rc.2`, commit `7746aec0`). It was not
built the F-Droid way: run `fdroid build` again before submitting to see
that it reproduces.

Before starting, bring the file up to date: `versionName`, `versionCode`,
`commit` (the full hash of the tag), `CurrentVersion` and
`CurrentVersionCode` must be those of the newest release, and only that one
build entry stays.

1. Sign in at <https://gitlab.com> with your own account.
2. Open <https://gitlab.com/fdroid/fdroiddata> and choose **Fork**. Keep
   the fork **public**.
3. In the fork, make a new branch, for example `app.dingen.client`
   (**Code → Branches → New branch**). Do not work on `master`: it is
   protected, and a request from a protected branch is refused.
4. On that branch, in the folder `metadata`, choose **+ → New file**, name
   it `app.dingen.client.yml`, paste the content of the file in
   this folder, and commit with the message `New app: Dingen`.
   Or from a terminal:

   ```sh
   git clone --depth 1 https://gitlab.com/<you>/fdroiddata.git && cd fdroiddata
   git switch -c app.dingen.client
   cp <this repo>/packaging/fdroid/app.dingen.client.yml metadata/
   git add metadata/app.dingen.client.yml
   git commit -m "New app: Dingen" && git push -u origin app.dingen.client
   ```

5. Wait for the pipeline of the branch in your fork (**Build → Pipelines**)
   and see that it passes. If GitLab asks for a phone number or credit card
   for CI, do not give one: say so in the merge request and a maintainer
   starts the pipeline.
6. Choose **Create merge request** to `fdroid/fdroiddata`, branch `master`.
   Title: `New app: Dingen`. The description is filled with their template;
   put the text below in the two abstract sections, attach two screenshots
   (`fastlane/metadata/android/en-US/images/phoneScreenshots/1.png` and
   `5.png`), and tick the boxes that hold. Leave "Closes rfp#" out: there
   is no RFP issue.
7. Answer the reviewers' questions yourself. A change they ask for in the
   recipe goes into the same branch as a new commit (do not rebase unless
   there is a conflict).

### Text for the merge request

Under "Please introduce the functions and usage of your app in summary":

> Dingen is a native Android client (Kotlin, Jetpack Compose) for Dingen, a
> self-hosted GTD task manager: Inbox, Today, Upcoming, Anytime, Someday,
> projects, areas, tags, repeating tasks, reminders and a weekly review. It
> keeps a local copy of your tasks, works offline and syncs with your
> server when it can.
>
> The app needs a Dingen server, which is free software (run it with Docker
> or as a Home Assistant app, see https://dingen.app/docs/). The sign-in
> screen starts on "Self-hosted" with a field for the server address. A
> second choice points at the maker's own instance, which is by invitation.
> Reminders are local alarms; there is no push service, no tracking and no
> Google Play services.
>
> (screenshots)

Under "Please elaborate why you wrote this app":

> I wanted a calm task manager in the style of Things that I host myself
> and that also works well on Android and Linux, with one documented sync
> protocol and a conformance test set that every client has to pass. The
> F-Droid apps I know in this field are clients for other servers
> (Tasks.org with CalDAV, Vikunja, Nextcloud) or work only on the device;
> none is a client for Dingen.
>
> The app was written largely with an AI coding assistant (Claude); the
> commits say so. I direct and review the work, it is tested against the
> conformance set of the main repository (655 cases), and I maintain it.
>
> The build is reproducible: built from the tag it is identical to the APK
> of the GitHub release, so the recipe uses `Binaries` and
> `AllowedAPKSigningKeys`.

Adjust the second paragraph of the first part if you compare with other
apps differently, and state the age of the app honestly if someone asks:
first commit 23 November 2026.

### Checklist of the template: where we stand

- Inclusion policy: holds, **except Quality point 6 until 23 February
  2027**.
- Author notified: you are the author.
- Fastlane with `en-US`: present (title, short and full description, icon,
  six screenshots, changelogs), also `nl-NL`.
- Title, public fork, unprotected branch, one app: the steps above.
- Metadata: valid YAML with LF, in `metadata/<applicationId>.yml`; releases
  are tagged and auto update is on; issue tracker and `AuthorName` are
  there; no submodules or srclibs; reproducible builds on; one build
  entry, none disabled; `commit` is the full hash.
- ABI split: not set up. The APK is 14 MB and holds one small native
  library for four architectures (about 35 kB together), so a split gains
  nothing.
- Pipeline: to be seen in the merge request.
