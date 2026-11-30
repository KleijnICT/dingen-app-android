# Security

## Reporting a problem

Please report a security problem privately, not in a public issue: open a
[security advisory](https://github.com/KleijnICT/dingen-app-android/security/advisories/new)
on this repository (GitHub → Security → Report a vulnerability). Say what
the problem is, how to see it, and which version (the foot of the menu, or
Settings → About) it affects. You get an answer as soon as possible; a fix
goes into a new release and the advisory is published with it, with your
name if you like.

A problem in the Dingen server or the web app belongs in the
[dingen-app](https://github.com/KleijnICT/dingen-app/security/advisories/new)
repository, in the same way.

## Supported versions

Only the latest release gets fixes.

## What the app does with your data

- Your session token is encrypted with a key that lives in the Android
  Keystore and never leaves it; only the ciphertext is kept, in the app's
  private storage.
- Your tasks are kept in a local copy in the app's private storage and sent
  only to the Dingen server you sign in to, over the address you give (use
  `https://`; the sign-in screen warns for an `http://` address). The app
  is left out of Android's backups.
- The app talks to no other service: no analytics, no crash reports, no
  push service. Reminders are alarms on the device.

## Checking a release

Every release is signed with the same key. The SHA-256 of its certificate
is in the README under "Installing"; `apksigner verify --print-certs` shows
it for a downloaded APK.
