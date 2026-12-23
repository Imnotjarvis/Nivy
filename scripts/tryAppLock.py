#!/usr/bin/env python3
"""Tries the app lock on the connected emulator, the way a person meets it, with the app as it was
and as a change makes it, and compares the two. Temporary: it comes with the pull request that
moves the lock to Biometric's own request, and leaves with it.

Usage: tryAppLock.py --before old.apk --after new.apk [--unguarded other.apk] [--out dir]
"""
import argparse
import base64
import io
import os
import re
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ElementTree

PACKAGE = "com.ivy.wallet.offline.debug"
ACTIVITY = f"{PACKAGE}/com.ivy.wallet.RootActivity"
PIN = "1234"
PROMPT = "Authentication required"
USE_PIN = r"use (pin|password|pattern|screen lock|device|backup).*"
STARTED = time.time()

shots = []  # (label, PNG bytes), for the sheets printed at the end
pages = {}  # variant -> {page: PNG bytes}


def log(*words):
    print(f"[{time.time() - STARTED:6.1f}]", *words, flush=True)


def run(args, timeout=60, binary=False):
    try:
        done = subprocess.run(args, capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        log("timed out:", " ".join(args)[:200])
        return b"" if binary else ""
    if binary:
        return done.stdout
    return (done.stdout + done.stderr).decode(errors="replace").replace("\r", "").strip()


def adb(*args, **options):
    return run(["adb", *args], **options)


def sh(command, **options):
    return adb("shell", command, **options)


API = 0


class Node:
    def __init__(self, element):
        get = element.get
        self.text, self.desc = get("text") or "", get("content-desc") or ""
        self.package, self.id = get("package") or "", get("resource-id") or ""
        self.password = get("password") == "true"
        self.enabled = get("enabled") == "true"
        self.checkable, self.checked = get("checkable") == "true", get("checked") == "true"
        self.kind = (get("class") or "").rsplit(".", 1)[-1]
        self.box = [int(n) for n in re.findall(r"-?\d+", get("bounds") or "[0,0][0,0]")]

    @property
    def center(self):
        return (self.box[0] + self.box[2]) // 2, (self.box[1] + self.box[3]) // 2


def look():
    """The focused window's elements, or nothing when it can't be read."""
    for _ in range(3):
        xml = sh("rm -f /sdcard/look.xml; uiautomator dump /sdcard/look.xml >/dev/null 2>&1;"
                 " cat /sdcard/look.xml 2>/dev/null")
        start = xml.find("<?xml")
        if start >= 0:
            try:
                root = ElementTree.fromstring(xml[start:].encode())
                nodes = [Node(element) for element in root.iter("node")]
                # Android 10 and 11 also list what's scrolled off the screen, without a place.
                return [n for n in nodes if n.box[0] < n.box[2] and n.box[1] < n.box[3]]
            except ElementTree.ParseError:
                pass
        time.sleep(0.5)
    return []


def words(nodes):
    return [word for node in nodes for word in (node.text, node.desc) if word]


def find(pattern, nodes):
    for node in nodes:
        if any(re.fullmatch(pattern, word, re.I) for word in (node.text, node.desc) if word):
            return node
    return None


def tap(node):
    x, y = node.center
    sh(f"input tap {x} {y}")


def focus():
    return sh("dumpsys window | grep -m1 mCurrentFocus")


def keyguard():
    return "KeyguardShowing=true" in sh("dumpsys activity activities | grep -E 'KeyguardShowing='")


def state(nodes=None):
    """What a person would see: the prompt (asking for a finger or a PIN), the locked page, the
    app open, the phone's own lock screen, or something else."""
    nodes = look() if nodes is None else nodes
    seen = words(nodes)
    if PROMPT in seen or (not nodes and "iometric" in focus()):
        return "prompt: PIN" if any(n.password for n in nodes) else "prompt: finger"
    if any(node.package == PACKAGE for node in nodes):
        if "App locked" in seen:
            return "locked page"
        return "open" if len(seen) >= 3 else "starting"
    if keyguard():
        return "phone locked"
    if not nodes:
        return "unreadable: " + focus()[-90:]
    return "elsewhere: " + max({n.package for n in nodes}, key=lambda p: sum(n.package == p for n in nodes))


def settle(timeout=25):
    """What's on screen once it has stayed the same for a while."""
    end, last, same = time.time() + timeout, None, 0
    while time.time() < end:
        now = state()
        same = same + 1 if now == last else 1
        last = now
        # The locked page is on screen for a moment before its prompt; a start passes quickly.
        if same >= (3 if now == "locked page" else 2) and now != "starting" \
                and not now.startswith(("elsewhere", "unreadable")):
            return now
        time.sleep(0.6)
    return last or "nothing"


def shot(label):
    png = adb("exec-out", "screencap", "-p", binary=True)
    if png.startswith(b"\x89PNG"):
        shots.append((label, png))
    return png


def start():
    sh(f"am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {ACTIVITY}")


def cold_start():
    sh(f"am force-stop {PACKAGE}")
    time.sleep(0.5)
    start()


def type_pin(pin=PIN):
    sh(f"input text {pin}")
    time.sleep(0.4)
    sh("input keyevent 66")
    time.sleep(1.0)


def finger(number):
    adb("emu", "finger", "touch", str(number))
    time.sleep(0.5)
    adb("emu", "finger", "remove")
    time.sleep(0.8)


def press_back_from_prompt():
    """Back closes the keyboard first where one shows, then the prompt."""
    for _ in range(3):
        sh("input keyevent 4")
        time.sleep(1.0)
        if not state().startswith("prompt"):
            return


def wake_and_unlock_phone():
    sh("input keyevent 224")
    time.sleep(1)
    for _ in range(4):
        if not keyguard():
            return True
        sh("wm dismiss-keyguard")
        time.sleep(1.5)
        type_pin()
        time.sleep(1.5)
    return not keyguard()


def get_in(trace, how):
    """Answers whatever stands between a person and the app, and notes each step."""
    for _ in range(8):
        now = settle()
        trace.append(now)
        if now == "open":
            return True
        if now == "prompt: PIN":
            type_pin()
            trace.append("(PIN)")
        elif now == "prompt: finger" and how == "finger":
            finger(1)
            trace.append("(finger)")
        elif now == "prompt: finger":
            button = find(USE_PIN, look())
            if not button:
                trace.append("no button for the PIN")
                return False
            trace.append(f"(tap {button.text or button.desc})")
            tap(button)
            time.sleep(1)
        elif now == "locked page":
            button = find("Unlock", look())
            trace.append("(tap Unlock)")
            if button:
                tap(button)
                time.sleep(1)
        elif now == "phone locked":
            trace.append("(unlock the phone)")
            wake_and_unlock_phone()
        else:
            trace.append("(open Nivy again)")
            start()
    return False


# The scenarios: each notes what the screen shows and, in brackets, what the person does.

def cold(trace, how):
    cold_start()
    get_in(trace, how)


def cancelled(trace, how):
    cold_start()
    trace.append(settle())
    press_back_from_prompt()
    trace.append("(Back)")
    if settle() == "locked page":
        shot(f"{now_trying} {how}: the locked page")
    get_in(trace, how)


def wrong_pin(trace, how):
    cold_start()
    trace.append(settle())
    type_pin("9999")
    trace.append("(wrong PIN)")
    get_in(trace, how)


def wrong_finger(trace, how):
    cold_start()
    trace.append(settle())
    finger(2)
    trace.append("(wrong finger)")
    get_in(trace, how)


def five_wrong_fingers(trace, how):
    cold_start()
    trace.append(settle())
    for _ in range(5):
        finger(2)
        time.sleep(0.7)
    trace.append("(five wrong fingers)")
    get_in(trace, "pin")
    # Android refuses fingers for half a minute after that.
    time.sleep(32)


def use_pin(trace, how):
    cold_start()
    get_in(trace, "pin")


def away_and_back(trace, how):
    """With "Lock after leaving" at "Immediately": locks, and opens on the page it was left on."""
    cold_start()
    if not get_in(trace, how):
        return
    tab = find("Accounts", look())
    if tab:
        tap(tab)
        time.sleep(1.5)
    left = sorted(set(words(look())))
    sh("input keyevent 3")
    time.sleep(2)
    start()
    trace.append("(left from Accounts, came back)")
    get_in(trace, how)
    back = sorted(set(words(look())))
    trace.append("on the same page" if back == left else f"on another page: {back[:6]}")


def home_under_prompt(trace, how):
    cold_start()
    trace.append(settle())
    sh("input keyevent 3")
    time.sleep(2)
    start()
    trace.append("(Home button, came back)")
    get_in(trace, how)


def screen_off_under_prompt(trace, how):
    cold_start()
    trace.append(settle())
    sh("input keyevent 26")
    time.sleep(2)
    wake_and_unlock_phone()
    trace.append("(screen off and on, phone unlocked)")
    get_in(trace, how)


def redrawn_under_prompt(trace, how):
    """A larger font, as a theme change or a rotation does, makes Android recreate the window."""
    cold_start()
    trace.append(settle())
    sh("logcat -b events -c")
    sh("settings put system font_scale 1.15")
    time.sleep(3)
    trace.append("(the phone's font size changed)")
    get_in(trace, how)
    log("   recreated:", sh(f"logcat -b events -d | grep -c 'relaunch.*{PACKAGE}'"), "times")
    sh("settings put system font_scale 1.0")
    time.sleep(3)
    trace.append(settle())


def killed_in_background(trace, how):
    cold_start()
    if not get_in(trace, how):
        return
    sh("input keyevent 3")
    time.sleep(2)
    sh(f"am kill {PACKAGE}")
    time.sleep(1)
    start()
    trace.append("(closed by Android while away, came back)")
    get_in(trace, how)


def killed_under_prompt(trace, how):
    cold_start()
    trace.append(settle())
    sh("input keyevent 3")
    time.sleep(2)
    sh(f"am kill {PACKAGE}")
    time.sleep(1)
    start()
    trace.append("(Home button, closed by Android, came back)")
    get_in(trace, how)


def redrawn_after_cancel(trace, how):
    """The locked page asks again when Android recreates it, as no prompt is open."""
    cold_start()
    trace.append(settle())
    press_back_from_prompt()
    trace.append("(Back)")
    trace.append(settle())
    sh("settings put system font_scale 1.15")
    time.sleep(3)
    trace.append("(the phone's font size changed)")
    get_in(trace, how)
    sh("settings put system font_scale 1.0")
    time.sleep(3)
    trace.append(settle())


WITH_PIN = [cold, cancelled, wrong_pin, away_and_back, home_under_prompt, screen_off_under_prompt,
            redrawn_under_prompt, redrawn_after_cancel, killed_in_background, killed_under_prompt]
WITH_FINGER = [cold, wrong_finger, use_pin, cancelled, away_and_back, home_under_prompt,
               screen_off_under_prompt, redrawn_under_prompt, redrawn_after_cancel,
               killed_under_prompt, five_wrong_fingers]

results = {}  # (scenario, how) -> {variant: trace}
now_trying = ""


def try_scenarios(variant, scenarios, how):
    global now_trying
    now_trying = variant
    for scenario in scenarios:
        name = scenario.__name__.replace("_", " ")
        trace = []
        sh("logcat -b crash -c")
        try:
            scenario(trace, how)
        except Exception as error:  # a scenario that breaks is a result too
            traceback.print_exc()
            trace.append(f"script error: {error}")
        crash = sh("logcat -b crash -d | grep -m3 -E 'FATAL|Exception'")
        if crash:
            trace.append(f"CRASH: {crash}")
        results.setdefault((name, how), {})[variant] = trace
        log(f"[{variant}, {how}] {name}: {' > '.join(trace)}")
        shot(f"{variant} {how}: {name}")
        if not (trace and trace[-1] in ("open", "on the same page")):
            log("   on screen:", words(look())[:20], focus())


# Setting up.

def wait_for(pattern, seconds=40):
    end = time.time() + seconds
    while time.time() < end:
        nodes = look()
        node = find(pattern, nodes)
        if node:
            return node
        stall = find("Wait", nodes)
        if stall and any("isn't responding" in word for word in words(nodes)):
            tap(stall)
        time.sleep(0.7)
    log("not on screen:", pattern, "| shows:", words(look())[:25], focus())
    shot(f"no {pattern}")
    raise RuntimeError(f"no {pattern} on screen")


def tap_on(pattern, seconds=40):
    tap(wait_for(pattern, seconds))
    time.sleep(1)


def back_to(pattern):
    """Back, until what's asked for is there: a dialog, the page and the menu under it close."""
    for _ in range(5):
        node = find(pattern, look())
        if node:
            return node
        sh("input keyevent 4")
        time.sleep(1.2)
    return wait_for(pattern, 5)


def width_and_height():
    return [int(n) for n in re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]]


def scroll_to(pattern):
    width, height = width_and_height()
    for _ in range(12):
        node = find(pattern, look())
        if node and node.box[3] < height * 0.92:
            return node
        sh(f"input swipe {width // 2} {height * 7 // 10} {width // 2} {height * 4 // 10} 400")
        time.sleep(1)
    log("not found by scrolling:", pattern, "| shows:", words(look())[:25], focus())
    shot(f"no {pattern}")
    raise RuntimeError(f"no {pattern} after scrolling")


def onboard():
    start()
    tap_on("Get started", 90)
    tap_on("Start fresh")
    wait_for("Set currency")
    tap_on("Next")
    wait_for("Add accounts")
    tap_on("Skip")
    wait_for("Add categories")
    tap_on("Skip")
    if API >= 33:
        tap_on("Allow")
    wait_for("Home")
    log("onboarded")


def open_privacy_settings():
    tap_on("Home")
    tap_on("Quick access")
    tap_on("Settings")
    return scroll_to("Lock app")


def lock_switch():
    """The "Lock app" row, once it's in the middle of the page and no longer moves."""
    width, height = width_and_height()
    last = None
    for _ in range(12):
        nodes = look()
        label = find("Lock app", nodes)
        if label and label.center[1] > height * 0.65:
            sh(f"input swipe {width // 2} {height * 6 // 10} {width // 2} {height * 4 // 10} 1500")
        elif label and last == label.box:
            row = next((n for n in nodes if n.checkable and n.box[1] <= label.center[1] <= n.box[3]), None)
            log("   Lock app:", label.box, "its switch:", row and (row.kind, row.box, row.checked))
            return label, row
        last = label and label.box
        time.sleep(1)
    raise RuntimeError("Lock app doesn't come to rest")


def turn_on_the_lock():
    open_privacy_settings()
    for _ in range(4):
        label, row = lock_switch()
        if row and row.checked:
            break
        tap(label)
        time.sleep(2)
        shot("tapped Lock app")
    tap(scroll_to("Lock after leaving"))
    time.sleep(1.5)
    tap_on("Immediately")
    time.sleep(1)
    log("lock on; settings show", [w for w in words(look()) if w in (
        "Lock app", "Lock after leaving", "Immediately")])
    shot("the lock's settings")
    sh("input keyevent 4")
    time.sleep(1)


def set_pin():
    log("set a PIN:", sh(f"locksettings set-pin {PIN}"))


def clear_pin():
    log("remove the PIN:", sh(f"locksettings clear --old {PIN}"))


def enrolled():
    return any(int(count) > 0 for count in re.findall(
        r'"?(?:count|enrollments?)"?\s*[:=]\s*(\d+)', sh("dumpsys fingerprint")))


def enroll_finger():
    if "android.hardware.fingerprint" not in sh("pm list features"):
        log("no fingerprint reader on this emulator")
        return False
    sh("am start -W -a android.settings.FINGERPRINT_ENROLL")
    done = False
    for attempt in range(70):
        nodes = look()
        seen = words(nodes)
        button = None
        for label in ("I agree", "Agree", "More", "Continue", "Start", "Got it", "OK", "Next", "Done"):
            button = find(label, nodes)
            if button and button.enabled:
                break
            button = None
        field = next((n for n in nodes if n.password), None)
        log("   enrolling:", seen[:8], "button:", button and (button.text or button.desc))
        if field:
            type_pin()
        elif button and re.fullmatch("done", button.text or button.desc, re.I):
            tap(button)
            done = True
        elif button:
            tap(button)
        elif done or (attempt > 3 and enrolled()):
            break
        else:
            finger(1)
        time.sleep(0.8)
    log("enrolled:", enrolled(), sh("dumpsys fingerprint | head -c 500").replace("\n", " "))
    sh("input keyevent 3")
    time.sleep(1)
    return enrolled()


def quiet_status_bar():
    sh("settings put global sysui_demo_allowed 1")
    for command in ("enter", "clock -e hhmm 1200", "notifications -e visible false",
                    "battery -e level 100 -e plugged false", "network -e mobile hide -e wifi hide"):
        sh(f"am broadcast -a com.android.systemui.demo -e command {command}")


def usual_status_bar():
    sh("am broadcast -a com.android.systemui.demo -e command exit")


def picture(variant, page):
    time.sleep(1.2)
    pages.setdefault(variant, {})[page] = shot(f"{variant}: {page}")


def visit_pages(variant):
    """A few pages, a dialog, the keypad, the date picker and the keyboard, for pictures."""
    quiet_status_bar()
    cold_start()
    trace = []
    if not get_in(trace, "pin"):
        log("couldn't get in for the pictures:", trace)
        return
    tap_on("Home")
    picture(variant, "home")
    tap_on("Quick access")
    picture(variant, "menu")
    tap_on("Settings")
    picture(variant, "settings")
    tap(scroll_to("Lock after leaving"))
    picture(variant, "delay dialog")
    tap(back_to("Accounts"))
    time.sleep(1)
    picture(variant, "accounts")
    tap_on("Reorder")
    picture(variant, "reorder list")
    sh("input keyevent 4")
    time.sleep(1)
    sh(f"am start -W -n {ACTIVITY} -a ivy.wallet.intent.action.add_transaction"
       " --es add_transaction_type_extra EXPENSE")
    get_in([], "pin")
    picture(variant, "keypad")
    sh("input keyevent 4")
    time.sleep(1)
    picture(variant, "new expense")
    log("   a new expense shows:", words(look())[:30])
    date = next((n for n in look() if re.match(r"(Today|[A-Z][a-z]{2} \d{1,2})\b", n.text)), None)
    if date:
        tap(date)
        picture(variant, "date picker")
        sh("input keyevent 4")
        time.sleep(1)
    title = find("Expense title", look())
    if title:
        tap(title)
        time.sleep(1)
        sh("input text Lunch")
        picture(variant, "title and keyboard")
    sh("input keyevent 3")
    time.sleep(1)
    sh("input keyevent 187")
    time.sleep(1)
    picture(variant, "recent apps")
    sh("input keyevent 3")
    time.sleep(1)
    usual_status_bar()


def install(apk, name):
    log(f"install {name}:", adb("install", "-r", "-d", apk, timeout=180)[-200:],
        "|", sh(f"dumpsys package {PACKAGE} | grep -m1 versionCode"))


def sheet(pictures, columns=8, width=200):
    from PIL import Image, ImageDraw
    height = None
    cells = []
    for label, png in pictures:
        image = Image.open(io.BytesIO(png)).convert("RGB")
        image = image.resize((width, image.height * width // image.width))
        height = height or image.height
        cells.append((label, image))
    rows = (len(cells) + columns - 1) // columns
    whole = Image.new("RGB", (columns * (width + 8), rows * (height + 34)), "white")
    draw = ImageDraw.Draw(whole)
    for index, (label, image) in enumerate(cells):
        x, y = index % columns * (width + 8), index // columns * (height + 34)
        draw.text((x + 2, y + 2), label[:34], fill="black")
        draw.text((x + 2, y + 15), label[34:68], fill="black")
        whole.paste(image, (x, y + 30))
    out = io.BytesIO()
    whole.save(out, "JPEG", quality=55)
    return out.getvalue()


def compare_pages():
    from PIL import Image, ImageChops
    for page, png in pages.get("before", {}).items():
        other = pages.get("after", {}).get(page)
        if not other:
            log(f"picture [{page}]: only before")
            continue
        old, new = (Image.open(io.BytesIO(p)).convert("RGB") for p in (png, other))
        if old.size != new.size:
            log(f"picture [{page}]: {old.size} then {new.size}")
            continue
        difference = ImageChops.difference(old, new).convert("L")
        changed = sum(difference.point(lambda v: 255 if v > 8 else 0).histogram()[255:])
        log(f"picture [{page}]:", "the same" if not changed else
            f"{changed} of {old.width * old.height} pixels differ, within {difference.getbbox()}")


def print_sheet(name, data, out):
    with open(os.path.join(out, f"{name}.jpg"), "wb") as file:
        file.write(data)
    text = base64.b64encode(data).decode()
    print(f"SHEET {name} {len(data)}", flush=True)
    for index in range(0, len(text), 3000):
        print("SHEETDATA " + text[index:index + 3000])
    print(f"SHEETEND {name}", flush=True)


def part(work, *args):
    """One part of the trial. What breaks in it is printed, and the rest goes on."""
    try:
        return work(*args)
    except Exception:
        traceback.print_exc()
        shot(f"broke in {work.__name__}")
        return None


def with_a_pin(options):
    """Before any finger is enrolled, as removing the PIN doesn't remove them on every version."""
    install(options.before, "before")
    onboard()
    turn_on_the_lock()
    try_scenarios("before", [cold], "no screen lock")
    set_pin()
    try_scenarios("before", WITH_PIN, "PIN")
    part(visit_pages, "before")
    clear_pin()
    install(options.after, "after, over it")
    try_scenarios("after", [cold], "no screen lock")
    set_pin()
    try_scenarios("after", WITH_PIN, "PIN")
    part(visit_pages, "after")
    if options.unguarded:
        install(options.unguarded, "without the guard")
        try_scenarios("unguarded", [redrawn_under_prompt], "PIN")
    clear_pin()
    log("uninstall:", adb("uninstall", PACKAGE))


def with_a_finger(options):
    set_pin()
    if not enroll_finger():
        return
    install(options.before, "before")
    onboard()
    turn_on_the_lock()
    try_scenarios("before", WITH_FINGER, "finger")
    install(options.after, "after, over it")
    try_scenarios("after", WITH_FINGER, "finger")
    if options.unguarded:
        install(options.unguarded, "without the guard")
        try_scenarios("unguarded", [redrawn_under_prompt], "finger")


def main():
    global API
    parser = argparse.ArgumentParser()
    parser.add_argument("--before", required=True)
    parser.add_argument("--after", required=True)
    parser.add_argument("--unguarded")
    parser.add_argument("--parts", default="PIN,finger")
    parser.add_argument("--out", default="build/app-lock")
    options = parser.parse_args()
    os.makedirs(options.out, exist_ok=True)

    API = int(sh("getprop ro.build.version.sdk"))
    log("Android", sh("getprop ro.build.version.release"), "API", API,
        sh("getprop ro.build.fingerprint"))
    sh("settings put global hide_error_dialogs 1")
    sh("settings put system screen_off_timeout 1800000")
    sh("svc power stayon true")
    sh("settings put global heads_up_notifications_enabled 0")

    try:
        if "PIN" in options.parts:
            with_a_pin(options)
        if "finger" in options.parts:
            with_a_finger(options)
    except Exception:
        traceback.print_exc()

    print("\n==== RESULTS, API", API)
    worse = 0
    for (name, how), traces in results.items():
        before, after = traces.get("before"), traces.get("after")
        same = before == after
        good = bool(after) and after[-1] in ("open", "on the same page")
        worse += not (same and good)
        print(f"\n{'same     ' if same else 'DIFFERENT'} {'' if good else 'NOT IN '}[{how}] {name}")
        for variant, trace in traces.items():
            print(f"    {variant:9} {' > '.join(trace)}")
    print("\n==== PICTURES, API", API)
    compare_pages()
    for start_at in range(0, len(shots), 32):
        print_sheet(f"api{API}-{start_at // 32 + 1}", sheet(shots[start_at:start_at + 32]), options.out)
    print(f"\n{worse} scenarios differ or don't get in; {len(results)} tried")
    return 1 if worse or not results else 0


if __name__ == "__main__":
    sys.exit(main())
