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

## Behaviour this client had to choose

2. **Today's layout** [11]. Today shows the projects planned for today,
   then the tasks without a daypart, then Morning, Afternoon and Evening,
   each group in Today's own order (`todayOrder`, else `order`). A daypart
   heading shows only when its group has tasks, with the estimated time of
   its open tasks; the page title shows the total for the day. A daypart
   value this client does not know counts as none. Taken from the web app
   (`dayparts.ts`, `TodayBody.tsx`).
