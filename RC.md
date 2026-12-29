# Ready for 1.0.0-rc.5?

What has not been seen working, what is known to be wrong and where this
app differs from the spec, each with one line on how to check it by hand on
a phone. Written on 2 December 2026 for rc.1, brought up to date on 29
December 2026 for `develop` at version 1.0.0-rc.5 (versionCode 9).

"Seen" means: done on the headless emulator against a local test server,
and the screen or the server's data looked at. Nothing here was ever tried
on a real phone, with real data, or by ear. Unit tests and the conformance
set (686 cases) cover the logic of most items below; that is not the same
as having seen them.

To check: install the APK, sign in at a server of your own (Settings →
About shows the version). A second device or the web app next to the phone
helps for everything about sync.

## 0. The new app ID

From 1.0.0-rc.1 the app is `app.dingen.client`; up to 1.0.0-beta.5 it was
`io.github.kleijnict.dingen`. That is a new app for Android: it does not
update the old one and there is no migration; signing in brings the data
back from the server. Section 1 below is about the update between two
betas with the old ID and no longer applies to rc.1.

Seen on the emulator on 3 December 2026: 1.0.0-beta.5 (old ID, release
build) and a build with the new ID installed side by side. Each has its own
data: the new app started at the sign-in screen and knew neither the old
app's server address nor its session; after signing in it showed the tasks
from the server, but not a task the old app had completed offline and not
yet sent. Once the old app was opened online it sent that change and the
new app showed it within 18 seconds. While both are installed, a
`dingen://task/...` link and "Share to" offer both apps; after the old one
was removed only the new one is left, still signed in.

Check by hand: open the old app once while online, remove it, install rc.1,
sign in: your lists are there. Then switch reminders and the sound to how
you want them again.

## 1. The update from 1.0.0-beta.4 to 1.0.0-beta.5 (release builds)

Tried on 2 December 2026 with the release APKs from GitHub, on the
emulator against a local server: 1.0.0-beta.4 installed and signed in, one
task completed online and one offline (not yet sent), then
`dingen-android-1.0.0-beta.5.apk` installed over it, still offline.

- **The session stays**: beta.5 opened signed in, without asking anything.
- **The data stays**: Today showed the same tasks, now in the new layout
  (old morning and afternoon tasks among the day's tasks, This Evening).
- **Unsent changes stay**: the task completed offline under beta.4 reached
  the server after the update.
- Found on the way: back online, beta.5 kept saying "Offline" until the app
  was opened again, and changes made elsewhere did not show while it was
  open. Both are fixed now (see section 2).
- Not tried: reminders across the update (the test account had none), an
  update through Obtainium, and a real phone.

Not for rc.1: with the new ID it does not update beta.5 (section 0). Check
by hand at the next release (rc.2 or 1.0.0, same ID): let the phone update
over rc.1 and see that you are still signed in and your lists are the same.

## 2. New since 1.0.0-beta.5

Seen on the emulator on 2 December 2026, against a local server. The
emulator cannot be heard; the sound is checked by what Android was asked to
play (`dumpsys audio`: a `SoundPool` player of the app with usage
"assistance sonification", and one `started` event per sound).

| What | State | Check by hand |
| ---- | ----- | ------------- |
| The sound when you check something off | Seen: one `started` per check, from the list and from the project menu; none after reopening; the app is never in the audio-focus stack. Not heard | Check off a task with the ringer on: one soft bowl tone. Then: on vibrate, in Do Not Disturb and with music playing (the music must not dip). |
| One sound for a selection | Seen: two tasks completed from the bar, one `started` | Select three tasks, tap the check in the bar: one tone, not three. |
| No sound for sync | Seen: a task completed on the server disappeared from the list, no `started` | Complete a task in the web app while the phone shows the list: it disappears without a tone. |
| The switch and "Hear it" | Seen: on by default, off keeps a check silent, "Hear it" plays while off, the choice survives a restart, English and Dutch; silent on vibrate, on silent and in Do Not Disturb. System volume 0 could not be set on the emulator (it follows the ring volume there) | Settings → General → Sound: switch off, check a task (silent), tap "Hear it" (plays). |
| "Forgot password?" only where the server mails | Seen: absent on a server without mail, present with SMTP and a public address | Sign out; with the address of a server without SMTP the link is absent, with one that has SMTP and a public address it is there. |
| "Register" only where it is possible | Seen: absent with registration closed, present by invitation | Sign out; on a server with registration closed there is no "No account yet? Register". |
| Syncing every 15 s while open, and at once when back online (protocol.md 8.8; missing until now) | Seen: a change on the server showed within 10 s; back online, within 4 s (twice) | Keep the app open on Today, rename a task in the web app: the phone follows within 15 s. Airplane mode on and off: "Offline" goes at once. |
| A selection completed from the bar stays 4 s | Seen: both showed as Done, then went | Select two tasks in Today, tap the check: both show as done for about four seconds, then go. |
| The account at the bottom of the menu on a narrow phone (hand round A1) | Seen on 3 December 2026 at 1080x1200 (320 dpi) and 480x854 (240 dpi), English and Dutch, text size 1.0, 1.3 and 2.0: nothing wraps; at 2.0 the lines end in "…" without overlapping | On the Titan and the Jelly Star, open the menu in Dutch with large text: four short lines and two icons, the list above scrolls. |
| Text sizes follow the system setting (hand round W1) | Seen at 1080x1200 (320 dpi), text size 1.0 and 1.3: Today, a task page and the When sheet grow and nothing is cut off | Set the phone's font size to large and look at Today, a task and When. |
| Asking before a drag moves a task to another project or area (hand round D1) | Seen in Today "By project", English and Dutch: the question for another area and for "out of its project or area"; Cancel and BACK leave the task, Move moves it; inside its own group only reordering, no question. Not seen in Anytime and Someday, and not with a selection | In Anytime, drag a task under another project: the question comes; Cancel puts it back. |
| The selection bar on a 320 dp wide phone (Jelly Star) | Tested on 11 December 2026 by a Compose test on the emulator at 480x854, 240 dpi: one task gives "1", close, four buttons and ⋮ (Delete in its menu), one row high; two tasks give "2", close and all five buttons. The real app at that size was not looked at (memory too short for a second emulator run) | On the Jelly Star, select one task, then two: one row, the X at the left, ⋮ for the rest. |
| The new app icon (launcher, themed icon, notification, beside "Dingen" in the menu and on sign-in) | Checked by rendering the drawables (safe zone, white-on-transparent notification glyph, light and dark backgrounds); not seen on the emulator (memory too short) | Install rc.2: the inbox on the home screen; turn on themed icons (Android 13+); a reminder shows the glyph; the menu and the sign-in screen show the icon beside "Dingen". |
| Long checklist items wrap | Unit-tested (Enter versus a pasted line break); not seen on the emulator | Add a checklist item of three lines' worth: it wraps; Enter ends it; paste two lines: they become one with a space. |
| A higher tone for a checklist item | Unit-tested (rate 1.122 asked of SoundPool, the same gap and device rules); not seen or heard on the emulator | Tick off a checklist item with the ringer on: the same bowl, a little higher; a whole task sounds lower. |
| "New in Today" as a box like the web app's (hand round A2) | Seen on 9 December 2026, light and dark: a pale yellow box with a yellow border and dot; the dot of a new task is yellow | Let a task with a When of yesterday or earlier come into Today: the box appears above the list. |
| A long press selects while the finger is still down (hand round A3) | Seen on 9 December 2026: 1.4 s into a held press the bar showed "1 selected" and the row; one haptic tick (`dumpsys vibrator_manager`); moving on dragged the task without selecting it; a long press on a selected task unselects it | Press and hold a task: the bar appears before you lift; then drag a task: it moves and nothing stays selected. |
| "Also sign out on your other devices" when changing the password (hand round D2) | Seen in Dutch against a server without it: on by default, "Password saved." only. The count of devices signed out needs the server of dingen-app PR #26 | On a server with D2, change the password with the box on: the other phone or browser asks for the new password; the message says how many devices. |

Still to see, and only possible once rc.1 is released or with a newer
server than the test server of 3 December:

- "Signed out on n other devices" after a password change, against a server
  with dingen-app ee3145d or rc.1.
- rc.1 on a real phone (the Titan and the Jelly Star): everything in
  section 3, by hand.

## 2a. New in 1.0.0-rc.5

Seen on the emulator on 28 and 29 December 2026 with the CI build, against
a local test server (the S items of `spec/standalone.md` §12.5).

| What | State | Check by hand |
| ---- | ----- | ------------- |
| Use without a server (S1, S1b, S5, S6) | Seen: the button and hint, the no-back-up notice once with OK, then an empty Inbox; server functions hidden, Settings show No server | Fresh install, Use without a server: one notice, then the Inbox. |
| Everything works without a server (S3) | Seen: a reminder went off with no server, search, review, a daily repeat, undo for two tasks | Without a server, set a reminder two minutes ahead and close the app. |
| Export and import (S7, S8) | Seen: the file checked (version 3, one personal space); 11 new, then 11 unchanged; a non-JSON file and a format 2 file refused with the spec's texts | Settings → Data: export, import the same file again: all unchanged. |
| Linking (S10, S12 to S16, S19) | Seen: to an empty account; Merge, Use the account only, Cancel; the safety copy named right; a link stopped in each phase picks up or goes back; server gone halfway leaves the data; a copy linked to another account gets new ids, also after a lost answer, with no doubles | Link to a test account of your own; then sign out with a copy and link it to a second account. |
| Signing out with a copy (S17, S18) | Seen: three options; the copy keeps owned spaces; a deletion in the copy reached the server when linked again | Sign out → Continue without a server, with a copy. |
| Shared text (S19b) | Seen: on a fresh install kept until a profile existed, also after the app closed; in a local profile an Inbox task | Share a line of text to Dingen before choosing how to use it. |
| The update from rc.4 | Seen: a develop build signed in with unsent changes, the new build installed over it: still signed in, data and unsent changes kept, then sent | Install rc.5 over rc.4 on a phone that is signed in. |
| Page title marks, no lines (§10.2, §10.3) | Seen in light and dark, 1080x2400 and 1600x2560, text size 1.0 and 1.3 | Look at Review and a project on Someday; open the menu: no line above the account. |

## 3. Never seen working

Built and unit-tested where that is possible, but never done on the
emulator or a device.

### Installing and updating

| What | Check by hand |
| ---- | ------------- |
| Obtainium (the recommended channel) | Add `https://github.com/KleijnICT/dingen-app-android` with "Include prereleases" on; it must offer the newest release and later the update. |
| The release build in daily use (only the update test of section 1 ran it) | Use the installed release for a day: lists, editing, reminders. |
| A real phone at all: other screen sizes, gestures, a vendor's battery saving | Reminders must still arrive after a night with the app closed. |
| F-Droid's build server (`packaging/fdroid/`) | Not before February 2027; the pipeline of the merge request is the test. |

### Signing in

| What | Check by hand |
| ---- | ------------- |
| "Dingen's own server, by invitation" (never touched: it would contact doe.dingen.app) | Choose it and sign in with your account there. |
| Signing in with a two-step code (setting it up and switching it off were seen) | Turn two-step on, sign out, sign in: the app must ask for the code; try a recovery code too. |
| The link "How to run a server" | Tap it on the sign-in screen: the browser opens dingen.app/docs. |
| "Request an invitation" in Dutch, its messages for a refused request (400, 429, 502) in Dutch, and the form in dark | Set the app to Dutch and send a request to a server that takes them. |
| The label "Email address" on that form (changed after it was seen) | Open the form: the first field is called "Email address". |
| A server older than 1.0.0-beta.5 (no invitation requests) | Sign in at such a server: no "Request an invitation", everything else works. |

### Today, When and lists

| What | Check by hand |
| ---- | ------------- |
| The empty "This Evening" heading that shows while dragging | With no evening task, long-press a task in Today and drag down: the heading appears and takes the task. |
| Dragging a task of an earlier date into This Evening | Leave a task from yesterday in Today, drag it under This Evening: it gets today and the evening. |
| Switching "Evening" off under a later date | Plan a task for tomorrow evening, open When, switch Evening off: the moon in Upcoming goes. |
| The suggested reminder time (19:00 for an evening task, else 09:00) | Add a reminder to an evening task and to another: look at the time offered. |
| Today "By project" with the new layout | Switch Today to "By project": events on top, This Evening last. |
| The When sheet for several selected tasks | Select two tasks, When → This Evening: both move there. |
| The next instance or a copy of a task that still has "morning" stored | Complete a repeating task that was made as a morning task before beta.5: the next one stands among the day's tasks. |
| Quick capture taking over the tag of an active tag filter | Filter a list on a tag, add a task: it carries the tag. |

### Selections and repeating tasks

| What | Check by hand |
| ---- | ------------- |
| Completing or deleting all open instances of one repeating task together (the fix of beta.4) | Make two open instances (complete, undo), select both, complete: exactly one new instance comes. |
| Reopening a completed instance whose next one was edited | Complete a repeating task, rename the new instance, reopen the old one from the Logbook: the renamed one stays. |
| Selection actions on the screen in general (move, tags, delete, reminder for several) | Select three tasks and use each button of the bar once. |
| Two devices editing at the same time | Change the same task on the phone (offline) and in the web app, go online: the later change of each field wins, nothing is lost. |

### Settings and administration

| What | Check by hand |
| ---- | ------------- |
| Revoking an agent | Settings → Agents: remove an agent; its token stops working. |
| Editing and removing a calendar | Settings → Calendars: rename one, remove one; its events go from Today. |
| Withdrawing an invitation | Administration: make an invitation and withdraw it; the link is refused. |
| Downloading a back-up (the save dialog) | Administration → back-up: download one and find the file. |
| Members → "Add agent" | On a project: Members → add an agent; it appears with its level. |
| Administration in Dutch, and the line that mail is not set up | Dutch, a server without SMTP, Administration → invitation requests. |
| The mail of an invitation request in Dutch | Send a request from the app in Dutch; the administrator's mail is in Dutch. |

## 4. Known faults and limits

| What | Check by hand |
| ---- | ------------- |
| No way to cancel a task (the core can; there is no button). Decided on 2 December 2026: no button in rc.1 or 1.0, as in the web app; no new functions before 1.0 | Nothing to check: a task's menu has Complete and Delete, no Cancel. |
| "Done" on a reminder notification makes no sound | Tap Done on a reminder: the task is completed silently (SPEC-GAPS 30). |
| The sound uses the system volume and is silent on vibrate; many phones live on vibrate | Expected by the spec; check that it does not surprise you. |
| Calendar events can show a day off when the phone and the server are in different time zones. Kept for 1.0 (hand round D3, 3 December 2026) | Only when travelling: compare an event near midnight with the web app (SPEC-GAPS 16). |
| A reset link and an invitation link open the web app, not this app | Tap such a link from a mail on the phone: the browser opens (SPEC-GAPS 22, 23). |
| The store screenshots show a Wi-Fi icon with an exclamation mark | Look at `fastlane/.../phoneScreenshots/1.png`. |
| No notification when an agent assigns you a task | The server does not say who made a change (SPEC-GAPS 27). |

## 5. Deviations from the spec

`SPEC-GAPS.md` has the full text; the number is its entry there.

| No. | What this app does | Check by hand |
| --- | ------------------ | ------------- |
| 1 | Settled by conformance version 6: moving an open instance moves the whole series (entities.md 9) | Move an open instance of a repeating task to another project, complete it: the next one comes in the new project. |
| 3 | A new task from a list goes to the Inbox; on a project or area page it is Anytime | Add a task from Today, and one on a project page. |
| 4, 5 | Several tasks moved or planned at once each keep their own order and daypart rules | Select two tasks, move them to a project: they arrive in their old order. |
| 6 | "Next week" is the Monday of next week | When → Next week on any day. |
| 7 | Duration: plain numbers are minutes; `45m`, `1h30` | Type `1h30` as a duration: 1:30. |
| 8 | Deleting a heading keeps its tasks in the project | Delete a heading with tasks under it. |
| 10 | Search finds areas, open projects and open tasks | Search for a word of a completed task: not found. |
| 11 | Reminders are alarms on this device, planned again after every edit, sync and reboot | Set a reminder two minutes ahead, close the app, wait. |
| 12, 13 | Anytime and Someday grouped by project and area; filters by tag, duration and area per device | Open Anytime; set a filter, restart the app: it is remembered. |
| 14 | A checked task stays 4 s; so does a selection completed from the bar | Check a task and uncheck it within four seconds. |
| 15 | Links in notes are listed under the notes | Put a web address in a task's notes. |
| 16 | Event days come in the server's time zone | See section 4. |
| 17 | Review: a list, each item on its own page with "Mark reviewed" | Open Review with something due. |
| 18 | Two-step set-up shows a link and a key instead of a QR code | Settings → Account → two-step. |
| 19 | Language is Android's per-app setting; light and dark follow the system | Change the app's language in Android's settings. |
| 20 | Who can be assignee is worked out from the agents' grants | Assign an Inbox task: only agents that reach the Inbox are offered. |
| 21 | Logbook filters; "Completed" comes from the local copy, not the log | Logbook → Completed. |
| 22, 23 | Invitation and reset links open the web app; the Register form takes a pasted link | Paste an invitation link in the Register form. |
| 24 | After a restore the app waits for the server (up to two minutes), then syncs | Restore a back-up from the app. |
| 25 | Demo accounts are looked up for a self-hosted address only | On a demo server the sign-in screen offers its accounts. |
| 26 | Task links: `dingen://task/<id>`; a web link reaches the app when shared to it | Task menu → Copy link; share a web link to Dingen. |
| 28 | A selection is handled in the order the tasks were selected, not the order of the list | Only visible with instances of one repeating task (section 3). |
| 29 | No control to cancel a task | See section 4. |
| 30 | The sound: what "follows the device" means on Android | See section 2. |
| 31 | The sign-in screen offers nothing until the server answered | Type a server address slowly: the links appear after it is complete. |

Entries 2 and 9 are settled by the conformance set and are no deviation.

## 6. Not in this app, on purpose

Web push (reminders are local), location reminders, the importers for other
apps, installing as a web app, Home Assistant ingress. Not before 1.0:
sharing with other people, push through a relay, Google Play.
