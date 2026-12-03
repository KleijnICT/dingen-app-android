# Changelog

The first two numbers of a version are the feature set and are the same
for the server and every app; the third counts the bugfix releases of this
app alone (README, "Versioning"). The betas were numbered together with the
main app.

## Unreleased

For 1.0.0-rc.1.

- **A new app ID: remove the old Dingen app first; your data comes back
  from the server.** The app is now `app.dingen.client` (it was
  `io.github.kleijnict.dingen`), under the dingen.app domain. Android treats
  it as a different app, so it does not update the old one: open the old app
  once while online so it sends everything, remove it, install this one and
  sign in. Settings kept on the phone (reminders on or off, the sound,
  filters) start at their defaults. The signing key is the same.

- A soft sound when you check off a task or a project: once for a
  selection, never for changes that come in by sync. Settings → General has
  the switch "Sound when you check something off" (on by default, for this
  device only) and a button to hear it. It is a system sound: silent when
  the phone is on silent or vibrate, in Do Not Disturb, or with system
  sounds muted, and it never pauses or lowers music.
- The sign-in screen offers "Forgot password?" and "Register" only when the
  chosen server does: no reset link on a server without outgoing mail, no
  registering where registration is closed.
- Tasks completed together through the selection bar stay in place for a
  moment, like a single checked task.
- The account at the bottom of the menu fits narrow phones and large text:
  the sync state and the version each on their own line, "Sync now" and
  "Sign out" as icons beside them, so nothing wraps and the menu keeps
  more room for its lists.
- Dragging a task onto the group of another project or area (Today "By
  project", Anytime, Someday) asks first: "Move “task” to project?", with
  Move and Cancel. Cancel leaves it where it was; within its own group a
  drag only reorders.
- Changing the password offers "Also sign out on your other devices", on
  by default. The message after saving says on how many devices you were
  signed out (an older server ignores the choice and signs out nowhere).
- While the app is open it syncs every 15 seconds, and at once when the
  phone is back online. Before, it synced only when opened or after an
  edit, so changes made elsewhere did not show while it stayed open, and
  "Offline" stayed until it was opened again.

## 1.0.0-beta.5

For everyone, and Today as in Things: the app no longer assumes you have an
account on Dingen's own server, and Today shows your day the way Things
does. A pre-release. It works with any Dingen server from 1.0.0-beta.1
(sync protocol 4).

- Today shows the calendar events of the day together at the top (all-day
  first), then the projects and the tasks of the day, then one section
  "This Evening". Morning and afternoon are gone everywhere: a task that
  had one stands among the tasks of the day, at the place its order gives
  it. Nothing is changed in your data until you move such a task.
- The When sheet has Today and This Evening next to each other; under a
  later date a switch "Evening" plans the task for that evening. Drag a
  task between the tasks of the day and This Evening to change it.
- Upcoming shows per day first the events, then the tasks; an evening task
  carries a small moon.
- Reminders stay at their exact time. Only the suggested time for a new
  reminder changed: 19:00 for an evening task, 09:00 otherwise.
- The core passes conformance set version 5.

- Signing in starts on "Self-hosted": the server address comes first, with a
  line that Dingen needs a server that you, or someone you know, run, and a
  link to how to run one. "Dingen's own server, by invitation" is the second
  choice. If you signed in before, your choice and address are kept.
- "Request an invitation" on the sign-in screen, when the chosen server
  takes requests (a server from 1.0.0-beta.5): your email address, a name
  and a few words go to its administrator by mail. In Administration, with
  the invitations, the administrator sets the address the requests go to.
- The README says first that the app is a client and how to get a server,
  and how to install with Obtainium, the recommended way to install and
  update. The app is in no app catalogue.
- Texts, an icon and screenshots of the app
  (`fastlane/metadata/android`), issue templates and a security policy.
- The APK no longer carries the encrypted list of dependencies.

## 1.0.0-beta.4

Undoing a check-off of a repeating task takes back the next one. A
pre-release. It works with any Dingen server from 1.0.0-beta.1 (sync
protocol 4).

- Repeating tasks: checking off an instance and undoing that (within the 4
  seconds, or later from the Logbook) now also removes the next instance
  that the check-off made, as long as nothing was changed on it. Check off,
  undo, check off again leaves one next instance, not two. A next instance
  you already changed (title, date, a tick in its checklist, anything)
  stays, and the reopened one stands beside it.
- Completing or deleting every open instance of one repeating task at once
  (a selection) now makes the next instance, so the series goes on. It made
  none, since the others counted as still open.
- An account that already has two open instances of one repeating task (from
  before this version) is not repaired by itself: check off or delete one of
  them; no new one appears while the other is open.
- The core passes conformance set version 4 (`spec/entities.md` 9.1 to 9.3).

## 1.0.0-beta.3

The first release: a signed APK on GitHub. A pre-release. It works with any
Dingen server from 1.0.0-beta.1 (sync protocol 4).

- Everything of the web app that applies to a phone: the lists, areas and
  projects, creating and editing tasks, review, calendars, search, reminders
  on the device, share to Dingen, and the settings (see the README).
- A task you check off stays in its list for 4 seconds (it was 1.2), in
  Inbox, Today, Upcoming, Anytime, Someday, projects and areas. Tap its
  checkbox again within that time and it is open again, in the same place.
  Every task gets its own 4 seconds.
- In the Logbook (filter Completed) a completed or canceled task reopens
  with its checkbox and goes back to its list or project. It stays where it
  stood for those 4 seconds.
- Repeating tasks: checking off an instance, undoing that and checking it
  off again no longer makes a second next instance. While another instance
  of the same repeating task is open, completing or deleting one creates
  nothing.
- Review in the menu shows how many areas and projects are due for review.
- The core passes conformance set version 3.
