# dev

Scripts for building and testing on a small machine.

- `gw <tasks>`: Gradle with 2 workers, no parallel projects and a 1.5 GB heap.
- `server start|stop <data-dir>`: a local Dingen server on 127.0.0.1:8181
  (from `../dingen-app/apps/server`, built) and `test-calendar.ics` with
  today's dates on 127.0.0.1:8282. Keep the data directory outside the repo.
- `api.py register|seed|tasks|entities <type>|remind <title> <HH:MM>`: the
  test account on that server (`env.sh` holds its address and login).
- `ui`, `shot <png>`: the emulator's visible UI as text, a scaled screenshot.

Every script refuses a server that is not local. The app signs in at
`https://doe.dingen.app` by default: in a test, open "Self-hosted" first and
use `http://10.0.2.2:8181` (the host as the emulator sees it).
