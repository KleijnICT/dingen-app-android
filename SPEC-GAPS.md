# Spec gaps

Where `spec/` in the main repository leaves something open that this
client needs, what this client does, and where the Linux client
(`dingen-app-linux`, Rust core in `dingen-app-tui`) differs. The numbers in
brackets point to the list of gaps in `dingen-app-linux/PARITY.md`.

Nothing here is a guess dressed up as the spec: each entry says where the
behaviour comes from (the web app as the reference, or a choice made here),
so the spec can settle it and both clients can follow.

## Known differences between the two cores

1. **Moving an open instance of a repeating task.** When an open instance
   is moved to another project or area, the Linux core also moves its
   template, so later instances appear in the new place. This core moves
   only the instance; the template stays, and the next instance comes back
   in the old place. `conformance/actions.json` has no case for it. Left as
   it is here until the spec decides.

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

2. **Today's layout** [11]. Today shows the projects planned for today,
   then the tasks without a daypart, then Morning, Afternoon and Evening,
   each group in Today's own order (`todayOrder`, else `order`). A daypart
   heading shows only when its group has tasks, with the estimated time of
   its open tasks; the page title shows the total for the day. A daypart
   value this client does not know counts as none. Taken from the web app
   (`dayparts.ts`, `TodayBody.tsx`).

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
   a drag anywhere else changes `order`. A drag into another daypart of
   Today also gives the task today's date and that daypart; a drag onto
   another heading of a project moves it under that heading.
5. **When several tasks get a When** with only a date chosen, each keeps
   its own daypart; choosing a daypart sets it for all (web `Toolbar.tsx`).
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
    several selected tasks from the toolbar does not linger.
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
28. **All open instances of a repeating task at once** [entities.md 9].
    The spec says nothing is created while another instance of the template
    is open, and that the series goes on from the instance completed or
    deleted last. For one edit that completes or deletes several tasks (a
    selection) it does not say what "another open instance" is. This client
    takes the tasks in the order given and does not count the ones already
    closed in the same edit, so the last one creates the next instance:
    - two open instances, both completed (or both deleted) in one edit:
      one next instance;
    - three open instances, two of them completed or deleted in one edit:
      no next instance (the third is still open);
    - one open instance completed, checked again, completed ...: one next
      instance, however often.
    Without this, selecting every open instance and deleting or completing
    them ends the series silently, with the template still there. The web
    app deletes a selection against one snapshot (`useTaskList.ts`), so it
    has that outcome.
