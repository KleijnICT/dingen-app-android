"""Talks to the local test server as the test user: seed data, read state.

Usage: python3 -I dev/api.py register | seed | tasks | entities <type> | set <type> <title> <json> | arrived <title> | id <type> <title> | remind <task title> <HH:MM>
Refuses any server that is not local (DINGEN_TEST_SERVER).
"""
import datetime
import http.cookiejar
import json
import os
import random
import sys
import time
import urllib.parse
import urllib.request

BASE = os.environ.get("DINGEN_TEST_SERVER", "http://127.0.0.1:8181")
if "dingen.app" in BASE or not (BASE.startswith("http://127.0.0.1") or BASE.startswith("http://localhost")):
    sys.exit(f"refusing: {BASE} is not a local test server")
EMAIL = os.environ.get("DINGEN_TEST_EMAIL", "test@example.com")
PASSWORD = os.environ.get("DINGEN_TEST_PASSWORD", "testpass123")
jar = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
CROCK = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
CLIENT = "DEVSEED" + "".join(random.choice(CROCK) for _ in range(3))
counter = [0]


def call(method, path, body=None):
    req = urllib.request.Request(BASE + path, method=method, data=json.dumps(body).encode() if body is not None else None,
                                 headers={"content-type": "application/json", "x-dingen-protocol": "4"})
    return json.loads(opener.open(req).read() or b"{}")


def login():
    call("POST", "/api/auth/login", {"email": EMAIL, "password": PASSWORD})


def ulid():
    t = int(time.time() * 1000)
    s = ""
    for _ in range(10):
        s = CROCK[t % 32] + s
        t //= 32
    return s + "".join(random.choice(CROCK) for _ in range(16))


def ts(days_ago=0):
    counter[0] += 1
    return f"{int((time.time() - days_ago * 86400) * 1000):015d}:{counter[0]:05d}:{CLIENT}"


def change(entity_type, entity_id, fields):
    return dict(id=ulid(), entityType=entity_type, entityId=entity_id, fields=fields, ts=ts(), clientId=CLIENT)


def entities():
    ans = call("GET", "/api/sync/pull?cursor=" + urllib.parse.quote("{}"))
    return [e for sp in ans["spaces"] for e in sp.get("entities", [])]


def seed():
    today = datetime.date.today().isoformat()
    now = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")
    changes = []
    area = ulid()
    changes.append(change("area", area, dict(createdAt=now, deleted=False, title="Home", order="a0", icon=None, color=None,
                                              reviewedAt=None, reviewEvery=None)))
    project = ulid()
    changes.append(change("project", project, dict(createdAt=now, deleted=False, title="Garden", notes="", areaId=area, status="open",
                                                    when={"kind": "anytime"}, deadline=None, tagIds=[], order="a0", completedAt=None,
                                                    reviewedAt=None, reviewEvery=None)))

    def task(title, order, **kw):
        f = dict(createdAt=now, deleted=False, title=title, notes="", status="open", projectId=None, headingId=None, areaId=None,
                 when={"kind": "date", "date": today}, daypart=None, duration=None, reminder=None, deadline=None, tagIds=[],
                 repeat=None, templateId=None, order=order, todayOrder=None, completedAt=None, assigneeId=None)
        f.update(kw)
        changes.append(change("task", ulid(), f))

    task("Plan the week", "a0", duration=30)
    task("Call the dentist", "a1", daypart="morning", duration=10)
    task("Write the report", "a2", daypart="morning", duration=90)
    task("Groceries", "a3", daypart="afternoon", areaId=area)
    task("Read a chapter", "a4", daypart="evening", duration=45)
    task("Inbox thing", "a5", when={"kind": "inbox"})
    task("Mow the lawn", "a6", projectId=project, when={"kind": "anytime"}, duration=60)
    task("Fix the fence", "a7", projectId=project, when={"kind": "anytime"}, duration=15)
    print(call("POST", "/api/sync/push", {"changes": changes}).get("applied"))


def main():
    cmd = sys.argv[1] if len(sys.argv) > 1 else "tasks"
    if cmd == "register":
        print(call("POST", "/api/auth/register", {"email": EMAIL, "password": PASSWORD}).get("user", {}).get("id"))
        return
    login()
    if cmd == "seed":
        seed()
    elif cmd == "tasks":
        for e in entities():
            if e["entityType"] != "task" or e["data"].get("deleted"):
                continue
            d = e["data"]
            w = d.get("when", {})
            print(f'{d["title"][:28]:28} {d["status"]:9} when={w.get("date") or w.get("kind")} dp={d.get("daypart")} '
                  f'dur={d.get("duration")} order={d.get("order")} today={d.get("todayOrder")} tags={len(d.get("tagIds", []))} '
                  f'rem={d.get("reminder")} tpl={d.get("templateId") is not None} assignee={d.get("assigneeId")}')
    elif cmd == "entities":
        for e in entities():
            if e["entityType"] == sys.argv[2] and not e["data"].get("deleted"):
                print(json.dumps(e["data"])[:300])
    elif cmd == "id":
        print(next(e["id"] for e in entities() if e["entityType"] == sys.argv[2] and e["data"].get("title") == sys.argv[3]))
    elif cmd == "arrived":
        # arrived <title>: a task for today whose When was set two days ago, so it is "new in Today".
        today = datetime.date.today().isoformat()
        now = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")
        fields = dict(createdAt=now, deleted=False, title=sys.argv[2], notes="", status="open", projectId=None, headingId=None, areaId=None,
                      when={"kind": "date", "date": today}, daypart=None, duration=None, reminder=None, deadline=None, tagIds=[],
                      repeat=None, templateId=None, order="b0", todayOrder=None, completedAt=None, assigneeId=None)
        c = dict(id=ulid(), entityType="task", entityId=ulid(), fields=fields, ts=ts(days_ago=2), clientId=CLIENT)
        print(call("POST", "/api/sync/push", {"changes": [c]}).get("applied"))
    elif cmd == "set":
        # set <entity type> <title> <json fields>: changes fields of the first live entity with that title.
        entity = next(e for e in entities() if e["entityType"] == sys.argv[2] and e["data"].get("title") == sys.argv[3])
        print(call("POST", "/api/sync/push", {"changes": [change(sys.argv[2], entity["id"], json.loads(sys.argv[4]))]}).get("applied"))
    elif cmd == "remind":
        task_id = next(e["id"] for e in entities() if e["entityType"] == "task" and e["data"]["title"] == sys.argv[2])
        print(call("POST", "/api/sync/push", {"changes": [change("task", task_id, {"reminder": {"daysBefore": 0, "time": sys.argv[3]}})]}).get("applied"))
    else:
        sys.exit("unknown command")


main()
