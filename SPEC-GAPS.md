# Spec gaps

Where `spec/` in the main repository leaves something open that this
client needs, what this client does, and where the Linux client
(`dingen-app-linux`, Rust core in `dingen-app-tui`) differs. The numbers in
brackets point to the list of gaps in `dingen-app-linux/PARITY.md`.

Nothing here is a guess dressed up as the spec: each entry says where the
behaviour comes from (the web app as the reference, or a choice made here),
so the spec can settle it and both clients can follow.

## Known differences between the two cores

1. ~~**Moving an open instance of a repeating task.**~~ Settled by
   `spec/entities.md` §9 and conformance versions 6 and 7 ("move a repeating
   task: …" in `actions.json`): moving an open instance to a project, area
   or heading moves its template along, moving it to the Inbox or out of
   every place takes the template out too, and a completed or canceled
   instance never touches the template. To the Inbox, Anytime or Someday
   the instance loses its daypart and reminder, the template keeps them
   (version 7). This core does so now, as the web
   and Linux cores; changing an instance's place in any other way mirrors
   it to the template as well.

## Settled by conformance version 2

Entries 2 (the daypart grouping), 6 ("Next week"), 7 (duration input), 10
(search) and the tag part of 8 are now pinned by `today.json`,
`duration.json`, `search.json` and `tag-tree.json`; this client runs those
suites and uses the same code in its screens. What remains open of them
is said below each entry.

- **Search and repeat templates.** `search.json` counts a repeat template
  (a task with a `repeat` rule) as an open task, so a template can be a
  search hit, while no list shows templates. This client follows the set;
  is that intended?
- **Tag names and spaces.** `nameIssue` needs the space of each tag. The
  Android replica keeps a space per record but the screens do not read it
  yet, so a rename here counts a name as taken when any tag has it (the
  set's rule for an unknown space).

## Behaviour this client had to choose

2. **Today's layout** [entities.md 6.1 and 6.2, settled by conformance
   version 5]. Today shows the calendar events of the day together, then
   the projects planned for today, then the tasks of the day, then one
   section "This Evening", each in Today's own order (`todayOrder`, else
   `order`). Only a stored `evening` is a daypart; `morning`, `afternoon`
   and any value this client does not know read as none and are never
   written. This Evening shows only with a task in it (or while dragging),
   with the estimated time of its open tasks; the page title shows the
   total for the day.

3. **Creating entities** [9]. A task made from a list goes to the Inbox,
   after the last open task there; made on a project or area page it is
   Anytime, after the last open task without a heading in that place. A new
   project goes after the last open project of its area (or of no area), a
   new area after the last area, a new heading at the end of its project, a
   new checklist item at the end of its checklist, a new tag after the last
   tag (deleted ones counted). Fields not given take the defaults of
   `entities.md`. The web app also gives a new task the tag of an active tag
   filter; this client has no tag filter yet. From the web app
   (`taskActions.ts`, `Sidebar.tsx`, `ProjectPage.tsx`, `tags.ts`).
4. **Moving several tasks at once** [10]. Each task that gets an `order`
   lands after the one before it, so the moved tasks keep their order
   among themselves (`batchFields`). A drag in Today changes `todayOrder`;
   a drag anywhere else changes `order`. A drag between the tasks of the
   day and This Evening also gives the task today's date and `evening` or
   no daypart; a drag onto
   another heading of a project moves it under that heading.
5. **When several tasks get a When** with only a later date chosen, each
   keeps its own evening; Today, This Evening and the Evening switch set it
   for all (web `Toolbar.tsx`).
6. **"Next week"** [15]: the Monday of next week; on a Monday the one a
   week later, on a Sunday tomorrow.
7. **Duration input** [16]: plain numbers are minutes; `45m`, `1h30`,
   `1u30`, `2u`, `1:30` and `1,5u` are read; 1 to 1440 minutes.
8. **Deleting a heading** keeps its tasks in the project without a
   heading. **Deleting a tag** [13] takes it off every task and project and
   moves its child tags to the top level.
9. **Repeat rule as written**: every key of the rule object is sent
   (`weekdays` empty when not weekly, `until` and `deadlineDays` null when
   not set), because the server checks the rule as a closed object.
10. **Search** [8]: areas, open projects and open tasks (not templates)
    whose title, or for a task title and notes together, holds every word
    of the query, ignoring case and accents (Unicode NFD without marks).
    Areas and projects first, then tasks matching on the title, then tasks
    matching only with their notes; at most 30 (web `search.ts`).
11. **Reminders on the device** [23]: every open task (not a template)
    whose reminder moment (`conformance/reminders.json`) is still to come
    gets an exact alarm; the 200 soonest, because Android limits alarms per
    app. A reminder of a task assigned to someone else is shown too, as the
    server's push planner (`push/planner.ts`) does; the spec does not say.
12. **Lists by container** [A2.9]: Anytime and Someday (and Today "By
    project") group tasks by project or area in the order of the menu: the
    tasks without a container first, then the projects without an area,
    then each area followed by its projects. A task whose project is not in
    the menu stays visible with the tasks without a container (the web app
    leaves it out). The Logbook groups by the local day of completion,
    newest first.
13. **Filters** [A2.6–A2.8]: the tag filter offers the tags of the page's
    open tasks; a task made under it gets the tag. The duration filter of
    Today and Anytime and the area filter and view of Today are kept per
    device. The area filter keeps the tasks whose own area, or whose
    project's area, is the chosen one, and the projects in that area.
14. **Just completed** tasks stay in their place for 4 s and the checkbox
    puts them back within that time; in the Logbook a reopened task stays
    as long. Settled by entities.md §11 (web `useLinger`). Completing
    several selected tasks from the toolbar lingers the same way.
15. **Links in notes** [18]: http, https and bare `www.` addresses, without
    trailing punctuation or an unbalanced closing bracket, with a host that
    has a dot or is localhost (web `linkify.ts`). On Android they are listed
    under the notes and open in the browser; the notes stay plain text to
    edit.
16. **Calendar days in another time zone** [4]. Event days and clock times
    come in the server's zone (api.md 2.2). This client shows them as they
    come and asks for the range by the device's date; on a device in
    another zone than the server an event can show on the neighbouring
    day. The answer's `timezone` is kept but not used yet.
17. **Review on a phone**: the list of due items; one opens on its own page
    with "Mark reviewed", which then opens the next due item (`selectAfter`)
    or goes back to the list (web `ReviewPage.tsx`, narrow layout). "Every
    week" is written as `reviewEvery: null`, as the web app does.
18. **Two-step set-up on a phone**: the web app shows a QR code of the
    `otpauth://` address; on a phone the scanner would be on the same
    screen, so this client offers the address as a link that an
    authenticator app opens, and the key to type in. Turning it off sends
    six digits as `code` and anything else as `password`, as the web app
    does (so a recovery code is tried as a password).
19. **Language and appearance**: the language is Android's per-app setting
    (English or Dutch); light and dark follow the system, as in the web
    app, which has no setting for it.
20. **Who can be assignee** (api.md 4.2 says: the agents `GET /api/access`
    lists for the task's project or area). `/api/access` takes only an area
    or a project, so it says nothing for a task in the Inbox. This client
    works out the reach from the agents' grants (protocol.md 10.6: `all`
    everywhere, `inbox` the tasks without a place, an area grant its area
    and its projects, a project grant that project), as the web app does,
    and keeps a current agent assignee in the list.
21. **Activity filters**: the web app's chips (All, Added, Completed,
    Changed, Deleted; who; period) map to `kinds`, `actor` and `since`;
    Changed asks for `updated,reopened,moved`, and a period starts at local
    midnight of its first day. "Completed" shows the completed items from
    the replica instead of the log. Not in the spec.
22. **Invitation links on a phone**: the link is `<server>/?invite=<secret>`
    and opens the web app; this client has a field on its Register form
    where the link or the secret can be pasted (api.md 5.1), and does not
    claim the server's web address as an app link.
23. **Reset links** from "Forgot password?" open the web app (api.md 5.2);
    choosing the new password happens there, not in this client.
24. **Restoring a back-up**: after the 202 this client polls
    `/api/health` every 2 s for up to two minutes, then syncs
    (protocol.md 9.5 says what the restore does to the replica).
25. **Demo accounts** are looked up only for a self-hosted address: the
    hosted service is no demo server, and the sign-in screen should not ask
    it anything before the user signs in.
26. **Task links**: the web app's `?task=<id>` (on any path) and this
    app's `dingen://task/<id>` open the task. A web link reaches the app
    when it is shared to it (the app cannot claim a server's web address).
    "Copy link" gives the web link, which opens in the web app elsewhere.
27. **Being told an agent assigned a task** (PARITY B4.6) needs the server
    to say who made a change; pull answers carry no author (gap 3), so this
    client cannot notify it.
28. **Several tasks in one go** [entities.md 9.3, settled by conformance
    version 4]: taken one after another, each against the replica as the
    ones before left it. The spec asks for the order of the list on screen;
    this client passes a selection in the order the tasks were selected,
    since the selection outlives the page it was made on. The outcome
    differs only in which instance makes the next one, and when a completed
    instance and its untouched next one are selected together (the one
    taken first decides).
29. **Canceling a task** [entities.md 9.1]: the core has `cancelTask` and
    `cancelTasks` (pinned by the conformance set); the app has no control
    to cancel a task yet, as before.
30. **The completion sound on Android** [entities.md 11]. The file is
    `res/raw/complete.wav`, a copy of the main repository's (a test holds
    its SHA-256; `scripts/update-sound.sh` refreshes it). It plays through
    `SoundPool` as a system sound effect (usage "assistance sonification"),
    at volume 1 and rate 1, without asking for the audio focus. "Follows
    the device" is read as: nothing is played when the ringer is on silent
    or vibrate, when Do Not Disturb is on in any form, or when the volume
    of system sounds is zero. Android's own switch "Touch sounds" is not
    consulted: it is off on most phones and would silence a sound the user
    switched on in this app. "Done" on a reminder notification completes
    the task without a sound: the app is usually not on screen then and the
    spec names the lists, the task's page, menus and shortcuts. Asked
    before the file is read (the very first sound after a cold start with
    the setting just switched on), it plays as soon as it is.
    Ticking off a checklist item (open to done, by the user's own tap)
    plays the same file at rate 1.122, two semitones higher, as the lead
    asked on 11 December 2026 for every client; `spec/entities.md` §11
    still says no sound for a checklist item. A SoundPool rate raises the
    tone by playing faster, so this sound is about 11% shorter (the
    sample is not stretched).
31. **What the sign-in screen offers** [api.md 5.1, 5.2, 5.5]. "Forgot
    password?", "Register" and "Request an invitation" show only after the
    chosen server's `GET /api/auth/status` said so; until it answered, or
    when it cannot be reached, none of them shows. "Register" shows for
    `registrationOpen: true` or `registration: "invite"`.
32. **A new task on Android** [entities.md 6.3]. Unlike the other
    platforms, a tap on + (the New task button) opens quick entry, a sheet
    for typing one task after another; quick entry is outside §6.3. A
    **long press** on + makes an empty task where a tap would put one and
    opens it on its own page as §6.3 says: title focused, Notes, When and
    List open (even while empty), the other fields under Add. "Open last"
    in quick entry opens the last task the same way. Leaving the page
    (back, or the arrow in the bar; Android has no OK or Escape there)
    saves it; Enter in the title saves it and opens the next empty task in
    the same place; Enter in an empty title closes; a new task closed
    without a title, notes or checklist is deleted. Martien decided this on
    28 December 2026. TalkBack reads both actions of + ("add tasks
    quickly", "open a new task on its own page"); quick entry shows no
    hint about the long press (Martien, 28 December 2026).
33. **Stand-alone on Android** [standalone.md]. Where the spec leaves the
    platform to choose:
    - **Export** in a stand-alone app writes `dingen-export-<date>.json`
      through the system's save dialog. A **linked** app downloads the
      server's export, as before; the spec allows a local export there
      too, and this client does not make one.
    - **The safety copy** of a link (5.3, step 3) goes to
      `Download/Dingen/` through MediaStore on Android 10 and later, under
      the name Android gives it (`dingen-export-<date> (1).json` for the
      second one on a day); the message names that file. On Android 8 and 9
      it goes to the app's own folder on shared storage
      (`Android/data/app.dingen.client/files/Dingen/`), which Android
      removes with the app, so there it does not stay "until the user
      removes it"; the spec settles that (5.3, step 3).
    - **The first page** of a new local profile is the Inbox, after the
      notice of 12.1.
    - **Text shared from another app** becomes an Inbox task in a local
      profile as in a synced one. Texts shared before there is a profile
      wait on the device, oldest first, each its own task once a profile
      exists; Android shows no `capture.savedForLater` (that text is for
      Apple's share extension).
