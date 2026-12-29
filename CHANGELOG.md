# Changelog

The first two numbers of a version are the feature set and are the same
for the server and every app; the third counts the bugfix releases of this
app alone (README, "Versioning"). The betas were numbered together with the
main app.

## Unreleased

## 1.0.0-rc.5 - 2026-12-29

A release candidate for 1.0, with the web app, the Linux app and the Apple
apps 1.0.0-rc.5. A pre-release. It works with any Dingen server from
1.0.0-beta.1 (sync protocol 4, unchanged); using Dingen without a server
needs none, and linking to one later uses the server's import, which needs
no change. The core passes conformance set version 9. rc.5 updates rc.4 in
place, with your session and data.

### Added

- Dingen works without a server. "Use without a server" on the first
  screen makes a local profile on this device: everything that works with
  the replica works the same (lists, projects, tags, repeats, review,
  search, undo, reminders, capturing), and functions that need a server
  (calendars, agents, members, activity, administration) are hidden. The
  app says once that it makes no back-up of its own (`allowBackup` stays
  off); Settings > Data exports a file in the export format and imports
  one, checked first and merged field by field. As in
  `spec/standalone.md`.
- Link to a server moves a local profile to an account: sign in or create
  an account, choose Merge or Use the account only when the account has
  data, a safety copy in Download/Dingen, then one import. A link that is
  cut off picks up where it stopped at the next start, or leaves the
  device as it was. A copy linked to another account on the same server
  gets new ids, so nothing is skipped; it keeps them per account, so a
  link that reached the server without an answer is not doubled by the
  next one, and an account holding only this device's data is merged
  without asking.
- Text shared to Dingen before there is a profile is kept on the device
  and becomes an Inbox task once you use Dingen without a server or sign
  in.
- Signing out asks whether to remove the data or to continue without a
  server with a copy of the personal space and the shared spaces you own.
  Changes that were not sent yet stay in the copy, and the app says so.

### Changed

- The core passes conformance set version 9 (686 cases in 18 suites),
  with the new suite `backup`.
- Existing users notice nothing: an update keeps the session and the data.
- Quick entry no longer shows the line about holding + for a new task on
  its own page. The long press itself and what TalkBack reads stay.
- Every page title has the mark of its row in the menu before it, as large
  as the title at every text size: Review now has its icon too, and a
  project on Someday its dotted ring (`spec/entities.md` §10.2).
- No line above the account at the bottom of the menu: space and colour set
  the parts of the screen apart (`spec/entities.md` §10.3). The lines under
  This Evening and headings stay.

## 1.0.0-rc.4 - 2026-12-28

A release candidate for 1.0, with the web app and the Linux app
1.0.0-rc.4; this app had no rc.3, so this follows rc.2. A pre-release. It
works with any Dingen server from 1.0.0-beta.1 (sync protocol 4,
unchanged). The core passes conformance set version 8.
rc.4 updates rc.2 in place, with your session and data.

### Changed

- A project planned for a date works as in Things: its date is not copied
  to its tasks. While the date is in the future the project is one row in
  Upcoming and its tasks without a date are not in Anytime; from that date
  on the project is a row in Today and those tasks are in Anytime again. A
  task of the project with its own date or deadline stays on its own day.
  As in `spec/entities.md` §4.2; the core passes conformance set version 8.

- A long press on + opens a new task on its own page, as in the other
  apps: title ready to type, Notes, When and List open, the rest under
  Add. Back saves it; Enter in the title saves it and opens the next new
  task in the same place; a new task left empty is deleted. A tap on +
  stays quick entry, and "Open last" there opens the same page. As in
  `spec/entities.md` §6.3; the difference is in `SPEC-GAPS.md`.

- In Today "By project", Anytime and Someday the heading of a group shows
  what the menu shows: an area its icon in the area's colour, a project its
  progress ring in the colour of its area (dotted for a project on
  Someday, in the menu too). It showed only the name. As in
  `spec/entities.md` §10.1.

### Fixed

- Dismissing "New in Today" works offline: the banner goes at once, stays
  away after a restart, and the server gets the day as soon as it can be
  reached (a later dismissal from another device is never taken back). It
  waited for the server and did nothing without a connection.
- A long title of an area (and of the other pages with a big title) runs
  onto as many lines as it needs: it was cut off with "…" after three
  lines. A project's title already did.

## 1.0.0-rc.2 - 2026-12-13

The second release candidate for 1.0, with the web app and the Linux app
1.0.0-rc.2. A pre-release. It works with any Dingen server from
1.0.0-beta.1 (sync protocol 4, unchanged). The core passes conformance
set version 7. The app ID stays `app.dingen.client`: rc.2 updates rc.1
in place, with your session and data.

### Added

- Ticking off a checklist item plays the sound of checking something off,
  two semitones higher (and so a little shorter), so it sounds different
  from a whole task. Only for your own tap from open to done, only with
  the sound switched on, never for a change that comes in by sync; the
  same rules for silent mode and Do Not Disturb as for a task.
- Completing, deleting, moving or rescheduling two or more selected tasks
  can be undone: a notice at the bottom says what happened ("9 tasks
  completed · Undo") for 8 seconds (counted while the app is in front and
  your finger is not on it); swipe it away or close it. Undo puts back
  every field the action changed, also the repeating task and the
  neighbours whose order changed, deletes the next instance a completion
  made and brings deleted tasks back. Only the latest action can be
  undone. As in `spec/entities.md` §11.

### Changed

- The bar for selected tasks has one order, as in every Dingen app: When,
  Move, Tags, Assign, Delete, then after a gap Complete, so a slip of the
  finger next to When no longer completes the selection. On a narrow phone
  Assign, Tags, Move and Delete go under ⋮ in that order; When and
  Complete always stay. Complete is called "Afvinken" in Dutch.

- A new app icon, "the inbox": a card with a check dropping into a tray,
  on pine green. On the home screen (with a one-colour version for
  themed icons on Android 13 and later), in notifications, in the store
  listing, and in the app itself next to the name "Dingen": at the top of
  the menu and on the sign-in screen, as in the web app.
- Moving an open task of a repeating series to another project, area or
  heading moves the whole series: the next one comes in the new place too.
  Moving it to the Inbox, or out of every project and area, takes the
  series out as well. A completed or canceled one never changes the
  series. As decided in `spec/entities.md` §9 (conformance version 6).

### Fixed

- The date picker fits a phone 320 dp wide: it ran off both sides, so the
  Mondays and the OK button were cut off. It now shrinks to fit the screen.

- Long checklist items run onto more lines on the task page instead of
  scrolling out of sight at the right edge, also while you edit one and in
  the field for a new item. Enter still ends the edit (or adds the item);
  a line break pasted into an item or a title becomes a space.
- Moving an open task of a repeating series to the Inbox, Anytime or
  Someday no longer takes the evening and the reminder away from the whole
  series: the task itself loses them (it has no date), the next one with a
  date has them again (conformance version 7).
- On a narrow phone (such as a 3-inch one, 320 dp wide) the bar for
  selected tasks put its title and every button in one row: with one task
  selected the title and the close button got no room, the title broke
  letter by letter and the bar grew to half the screen. Now the close
  button always shows, the title stays on one line (only the number when
  space is short) and the buttons that do not fit are under ⋮.

## 1.0.0-rc.1

The release candidate for 1.0: the feature set 1.0, the same as the web
app and the Linux app 1.0.0-rc.1. A pre-release. It works with any Dingen
server from 1.0.0-beta.1 (sync protocol 4, unchanged); "Also sign out on
your other devices" needs a server from 1.0.0-rc.1. The core passes
conformance set version 5, feature set 1.0.

### Upgrading

**Remove the old Dingen app first; your data comes back from the server.**
The app is now `app.dingen.client` (it was `io.github.kleijnict.dingen`),
under the dingen.app domain. Android treats it as a different app, so it
does not update the old one:

1. Open the old app once while online, so it sends everything it still
   holds.
2. Remove it.
3. Install this one and sign in.

Settings kept on the phone (reminders on or off, the sound, filters) start
at their defaults. The signing key is the same. In Obtainium, remove the
old entry and add the repository again.

### Added

- A soft sound when you check off a task or a project: once for a
  selection, never for changes that come in by sync, and not for "Done" on
  a reminder. Settings → General has the switch "Sound when you check
  something off" (on by default, for this device only) and a button to
  hear it. It is a system sound: silent when the phone is on silent or
  vibrate, in Do Not Disturb, or with system sounds muted, and it never
  pauses or lowers music.
- Changing the password offers "Also sign out on your other devices", on
  by default: other browsers and apps ask for the new password, this phone
  stays signed in, and agents and Claude connections keep working. The
  message after saving says on how many devices you were signed out. An
  older server ignores the choice and signs out nowhere.
- Dragging a task onto the group of another project or area (Today "By
  project", Anytime, Someday) asks first: "Move "task" to Project?", with
  Move and Cancel. Cancel leaves it where it was; within its own group a
  drag only reorders.

### Changed

- The new app ID, see Upgrading.
- The account at the bottom of the menu: the sync state and the version
  each on their own line, "Sync now" and "Sign out" as icons beside them.

### Fixed

- "New in Today" stood in Today as plain text. It is now a box as in the
  web app: a pale yellow background, a yellow border and a yellow dot, in
  light and dark; the dot of a new task is yellow too.
- A long press showed the selection only when the finger was lifted. Now
  the task is selected, the selection bar shows and the phone ticks the
  moment the press registers. When the finger moves on, it becomes a drag
  as before and that task is not selected.
- While the app is open it syncs every 15 seconds, and at once when the
  phone is back online. Before, it synced only when opened or after an
  edit, so changes made elsewhere did not show while it stayed open, and
  "Offline" stayed until it was opened again.
- The sign-in screen offered "Forgot password?" and "Register" on every
  server. Now only when the chosen server does: no reset link on a server
  without outgoing mail, no registering where registration is closed.
- Tasks completed together through the selection bar vanished at once;
  they now stay in place for a moment, like a single checked task.
- On narrow phones and with large text the bottom of the menu wrapped
  "Sign out", cut off the sync state and covered the list above it.

### Known limits

- Calendar appointments show in the server's time zone (`DINGEN_TIMEZONE`)
  for 1.0, as in the web app; on a trip an event near midnight can show on
  the wrong day.
- There is no way to cancel a task in 1.0, as in the web app.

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
