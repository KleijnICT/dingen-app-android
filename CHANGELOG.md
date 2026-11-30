# Changelog

The version follows the main app: Dingen for Android 1.0.0-beta.4 is at
parity with Dingen 1.0.0-beta.4.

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
