"""Signs the app on the emulator in to the local test server.

It chooses "Self-hosted" when needed, types http://10.0.2.2:8181 and refuses to press
Sign in unless the server field shows that local address: a test never
signs in at the hosted service. Usage: python3 -I dev/signin.py [email] [password]
"""
import os
import re
import subprocess
import sys
import time

ADB = os.path.expanduser("~/Android/Sdk/platform-tools/adb")
# The host as the emulator sees it; only the port may change (a demo server on another port).
LOCAL = "http://10.0.2.2:" + os.environ.get("DINGEN_TEST_PORT", "8181")
EMAIL = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("DINGEN_TEST_EMAIL", "test@example.com")
PASSWORD = sys.argv[2] if len(sys.argv) > 2 else os.environ.get("DINGEN_TEST_PASSWORD", "testpass123")


def adb(*args):
    return subprocess.run([ADB, *args], capture_output=True, text=True).stdout


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    out = []
    for m in re.finditer(r"<node [^>]*>", xml):
        n = m.group(0)
        g = lambda k: (re.search(k + r'="([^"]*)"', n) or [None, ""])[1]
        b = [int(v) for v in re.findall(r"\d+", g("bounds"))]
        if len(b) == 4:
            out.append((g("text"), g("content-desc"), (b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    return out


def find(label):
    for text, desc, x, y in nodes():
        if text == label or desc == label:
            return x, y
    return None


def tap(point):
    adb("shell", "input", "tap", str(point[0]), str(point[1]))
    time.sleep(0.8)


def type_into(label, value):
    point = find(label)
    if point is None:
        sys.exit(f"no field {label!r} on screen")
    tap(point)
    adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
    for _ in range(60):
        adb("shell", "input", "keyevent", "KEYCODE_DEL")
    adb("shell", "input", "text", value.replace(" ", "%s"))
    time.sleep(0.5)
    # The keyboard may cover the next field: put it away.
    if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(0.5)


DEMO = os.environ.get("DINGEN_TEST_DEMO")  # a demo account's name: tap its button instead of a password

if find("Server address") is None:
    toggle = find("Self-hosted") or find("Zelf gehost")
    if toggle is None:
        sys.exit("refusing: no Self-hosted button and no server field on screen")
    tap(toggle)
type_into("Server address" if find("Server address") else "Serveradres", LOCAL)
if not any(t == LOCAL for t, _, _, _ in nodes()):
    sys.exit("refusing: the server field does not show " + LOCAL)
if DEMO:
    time.sleep(2)
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    adb("shell", "input", "swipe", "540", "1800", "540", "900", "300")
    time.sleep(1)
    button = next(((x, y) for t, _, x, y in nodes() if DEMO in t), None)
    if button is None or not any(t == LOCAL for t, _, _, _ in nodes()):
        sys.exit("refusing: no demo button or not the local server")
    tap(button)
    time.sleep(5)
    print("signed in" if find("Open menu") or find("Zijbalk openen") else "not signed in yet")
    sys.exit(0)
type_into("Email" if find("Email") else "E-mailadres", EMAIL)
type_into("Password" if find("Password") else "Wachtwoord", PASSWORD)
if not any(t == LOCAL for t, _, _, _ in nodes()):
    sys.exit("refusing: the server field changed")
button = find("Sign in") or find("Inloggen")
tap(button)
time.sleep(4)
print("signed in" if find("Open menu") or find("Zijbalk openen") else "not signed in yet")
