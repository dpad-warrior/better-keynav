#!/usr/bin/env python3
"""End-to-end smoke test of BetterKeyNav on a rooted (userdebug) emulator.

    ./gradlew :app:assembleDebug :testbed:assembleDebug
    python3 scripts/smoke_test.py --shizuku-apk path/to/shizuku-13.6.0.apk

Keys are written to the emulator's input devices with `su 0 sendevent`, so they go through the
accessibility key filter like real presses. `adb shell input keyevent` skips it.

Results are read from the log: the :testbed app reports every key, focus change and click, and
BetterKeyNav reports Quick Jump, Input Mode, Touch Lock and dropped keys. Never add `uiautomator`
here: it suspends accessibility services while it runs.

Needs only adb and the Python standard library. Replaces the app's settings on the target device,
so it refuses to run on anything but an emulator.
"""

import argparse
import contextlib
import os
import re
import subprocess
import sys
import tempfile
import time

APP = "com.dpadwarrior.betterkeynav"
SERVICE = f"{APP}/{APP}.accessibility.BetterKeyNavAccessibilityService"
TESTBED = "com.dpadwarrior.betterkeynav.testbed"
SHIZUKU = "moe.shizuku.privileged.api"
SHIZUKU_PERMISSION = "moe.shizuku.manager.permission.API_V23"

# Linux input event codes, for sendevent.
LINUX = {
    "KEY_1": 2, "KEY_2": 3, "KEY_3": 4, "KEY_4": 5, "KEY_0": 11, "KEY_ENTER": 28,
    "KEY_I": 23, "KEY_J": 36, "KEY_K": 37, "KEY_L": 38, "KEY_N": 49, "KEY_M": 50,
    "KEY_T": 20, "KEY_W": 17, "KEY_S": 31,
    "KEY_LEFTALT": 56, "KEY_BACK": 158,
}

# Android key codes, for the app's settings: IJKL as the d-pad, M for Quick Jump, N for Touch Lock.
SETTINGS = {
    "dpad_up_key_code": 37,
    "dpad_down_key_code": 39,
    "dpad_left_key_code": 38,
    "dpad_right_key_code": 40,
    "quick_jump_key_code": 41,
    "touch_lock_key_code": 42,
    "click_modifier_key_code": 57,
}

# The gesture cases bind T as the tap key, and W and S as swipe up and down.
GESTURE_SETTINGS = {
    "tap_key_code": 48,
    "swipe_up_key_code": 51,
    "swipe_down_key_code": 47,
    "swipe_mode": "QUICK",
    "swipe_trigger": "DEDICATED",
}

# The app has no log line for "settings loaded"; a key sent sooner than this passes through unmapped.
SETTINGS_LOAD_SECONDS = 5
SHIZUKU_CONNECT_SECONDS = 5

keyboards = {}
failures = []


class Failure(Exception):
    pass


def adb(*args, check=True, timeout=120):
    result = subprocess.run(["adb", *args], capture_output=True, text=True, errors="replace",
                            timeout=timeout)
    if check and result.returncode != 0:
        raise Failure(f"adb {' '.join(args)} exited {result.returncode}: "
                      f"{(result.stderr or result.stdout).strip()}")
    return result.stdout


def shell(command, check=True):
    return adb("shell", command, check=check)


def wait_until(condition, what, timeout=30):
    deadline = time.monotonic() + timeout
    while True:
        value = condition()
        if value:
            return value
        if time.monotonic() > deadline:
            raise Failure(f"timed out waiting for {what}")
        time.sleep(0.5)


# --- Log ------------------------------------------------------------------------------------------

def log_lines(tag):
    output = adb("logcat", "-d", "-v", "brief", "-s", f"{tag}:V")
    pattern = re.compile(rf"^[VDIWEF]/{tag}\s*\(\s*\d+\): (.*)$")
    return [m.group(1).rstrip() for line in output.splitlines() if (m := pattern.match(line))]


def clear_log():
    adb("logcat", "-c")


def expect(tag, pattern, timeout=10):
    """Waits for a log line matching the regex and returns the match."""
    def find():
        return next((m for line in log_lines(tag) if (m := re.search(pattern, line))), None)
    return wait_until(find, f"{tag} /{pattern}/", timeout)


def expect_app(pattern):
    return expect("BetterKeyNav", pattern)


def expect_testbed(pattern, timeout=10):
    return expect("Testbed", pattern, timeout)


def expect_in_order(tag, patterns, timeout=10):
    """Waits for log lines matching the regexes, each after the one before it."""
    def find():
        lines = log_lines(tag)
        start = 0
        for pattern in patterns:
            index = next((i for i in range(start, len(lines)) if re.search(pattern, lines[i])), None)
            if index is None:
                return None
            start = index + 1
        return True
    wait_until(find, f"{tag} /{'/ then /'.join(patterns)}/", timeout)


def absent(tag, pattern):
    # Give a late line time to arrive before calling it absent.
    time.sleep(1)
    found = [line for line in log_lines(tag) if re.search(pattern, line)]
    if found:
        raise Failure(f"unexpected {tag} line: {found[0]}")


# --- Keys -----------------------------------------------------------------------------------------

def find_keyboards():
    """Maps each key name to the input devices that can send it."""
    device = None
    for line in shell("getevent -pl").splitlines():
        added = re.match(r"add device \d+: (\S+)", line)
        if added:
            device = added.group(1)
        elif device:
            for key in re.findall(r"\bKEY_\w+", line):
                if key in LINUX:
                    keyboards.setdefault(key, []).append(device)
    print("input devices per key: " + "; ".join(f"{k}={','.join(v)}" for k, v in sorted(keyboards.items())))
    missing = sorted(set(LINUX) - set(keyboards))
    if missing:
        print(f"WARNING: no input device has {', '.join(missing)}; cases using them will fail")


def send(events):
    # One shell, so a tap isn't held long enough to count as a long press.
    shell(f"su 0 sh -c '{'; '.join(events)}'")


def key_events(key, value):
    if key not in keyboards:
        raise Failure(f"no input device has {key}")
    device = keyboards[key][0]
    return [f"sendevent {device} 1 {LINUX[key]} {value}", f"sendevent {device} 0 0 0"]


def press(key, modifier=None, hold=0):
    events = []
    if modifier:
        events += key_events(modifier, 1)
    events += key_events(key, 1)
    if hold:
        events.append(f"sleep {hold}")
    events += key_events(key, 0)
    if modifier:
        events += key_events(modifier, 0)
    send(events)
    time.sleep(0.5)


# --- Device and app state -------------------------------------------------------------------------

def varint(number):
    out = bytearray()
    while True:
        byte, number = number & 0x7F, number >> 7
        out.append(byte | (0x80 if number else 0))
        if not number:
            return bytes(out)


def field(tag, payload):
    return bytes([tag]) + varint(len(payload)) + payload


def encode_preferences(values):
    """The Preferences DataStore file format, for booleans, non-negative ints and strings."""
    out = b""
    for key, value in values.items():
        if isinstance(value, bool):
            encoded = b"\x08" + varint(int(value))
        elif isinstance(value, str):
            encoded = field(0x2A, value.encode())  # Value.string, field 5, length-delimited.
        else:
            encoded = b"\x18" + varint(value)
        out += field(0x0A, field(0x0A, key.encode()) + field(0x12, encoded))
    return out


def service_bound():
    return any("Bound services" in line and "Service[" in line
               for line in shell("dumpsys accessibility").splitlines())


def restart_app(settings):
    """Stops the app, replaces its settings and turns the accessibility service back on."""
    shell(f"am force-stop {APP}")
    with tempfile.NamedTemporaryFile(suffix=".preferences_pb") as file:
        file.write(encode_preferences(settings))
        file.flush()
        adb("push", file.name, "/data/local/tmp/smoke.preferences_pb")
    shell("chmod 644 /data/local/tmp/smoke.preferences_pb")
    shell(f"run-as {APP} mkdir -p files/datastore")
    shell(f"run-as {APP} cp /data/local/tmp/smoke.preferences_pb "
          "files/datastore/app_prefs.preferences_pb")
    shell("settings delete secure enabled_accessibility_services")
    time.sleep(1)
    shell(f"settings put secure enabled_accessibility_services {SERVICE}")
    shell("settings put secure accessibility_enabled 1")
    wait_until(service_bound, "the accessibility service to bind")
    time.sleep(SETTINGS_LOAD_SECONDS)


def open_screen(name):
    shell(f"am force-stop {TESTBED}")
    clear_log()
    shell(f"am start -W -n {TESTBED}/.MainActivity --es screen {name}")
    expect_testbed(f"^ready {name}$", timeout=30)
    time.sleep(1.5)
    # Keep the screen's own start-up lines out of the checks, except where a test needs them.
    clear_log()


def shizuku_running():
    return shell("pidof shizuku_server", check=False).strip()


def start_shizuku():
    apk = shell(f"pm path {SHIZUKU}").splitlines()[0].removeprefix("package:").strip()
    abi = shell("getprop ro.product.cpu.abi").strip()
    # The package's native library directory is named after the instruction set, not the ABI.
    isa = {"arm64-v8a": "arm64", "armeabi-v7a": "arm"}.get(abi, abi)
    shell(f"{os.path.dirname(apk)}/lib/{isa}/libshizuku.so")
    wait_until(shizuku_running, "the Shizuku server to start")
    time.sleep(SHIZUKU_CONNECT_SECONDS)


def stop_shizuku():
    pid = shizuku_running()
    if pid:
        shell(f"kill {pid}")
        wait_until(lambda: not shizuku_running(), "the Shizuku server to stop")
        time.sleep(1)


def install(path):
    adb("install", "-r", path, timeout=300)


def prepare(args):
    if shell("getprop ro.kernel.qemu").strip() != "1" and \
            shell("getprop ro.boot.qemu").strip() != "1":
        raise Failure("not an emulator; this script overwrites the app's settings")
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard")
    shell("svc power stayon true")
    # The first full-screen app otherwise shows a dialog over the testbed.
    shell("settings put secure immersive_mode_confirmations confirmed")
    stop_shizuku()
    for package in (APP, TESTBED, SHIZUKU):
        adb("uninstall", package, check=False)
    install(args.shizuku_apk)
    install(args.app_apk)
    install(args.testbed_apk)
    find_keyboards()


# --- Checks ---------------------------------------------------------------------------------------

@contextlib.contextmanager
def case(name, log_dir, recover, known_bug=None):
    """Runs one check. A case marked with a known bug must fail, and fails the run if it passes."""
    print(f"--- {name}", flush=True)
    started = time.monotonic()
    error = None
    try:
        adb("logcat", "-b", "crash", "-c", check=False)
        yield
        crashes = adb("logcat", "-b", "crash", "-d", check=False)
        if APP in crashes:
            raise Failure("crash:\n" + crashes[-3000:])
    except (Failure, subprocess.TimeoutExpired) as caught:
        error = caught
    if error is None and not known_bug:
        print(f"PASS {name} ({time.monotonic() - started:.0f}s)", flush=True)
        return
    if error is None:
        failures.append(name)
        print(f"FAIL {name}: passed, but is marked as a known bug ({known_bug}). "
              "Remove the marker if it is fixed.", flush=True)
        return
    if known_bug:
        print(f"XFAIL {name}: {error}\n    known bug: {known_bug}", flush=True)
    else:
        failures.append(name)
        print(f"FAIL {name}: {error}", flush=True)
    os.makedirs(log_dir, exist_ok=True)
    path = os.path.join(log_dir, re.sub(r"\W+", "-", name) + ".log")
    with open(path, "w") as file:
        file.write(adb("logcat", "-d", "-v", "time", check=False))
    for tag in ("BetterKeyNav", "Testbed"):
        for line in log_lines(tag)[-40:]:
            print(f"    {tag}: {line}")
    # So one failure (Quick Jump left open, Shizuku left stopped) doesn't fail the next case.
    if recover:
        try:
            recover()
        except (Failure, subprocess.TimeoutExpired) as recovery_error:
            print(f"    could not recover: {recovery_error}")


def expect_dpad(key, direction, focus):
    """A mapped key reaches the testbed as a d-pad press and moves focus; its letter never does."""
    clear_log()
    press(key)
    expect_testbed(f"^key DOWN KEYCODE_DPAD_{direction}$")
    expect_testbed(f"^key UP KEYCODE_DPAD_{direction}$")
    expect_testbed(f"^focus {focus}$")
    absent("Testbed", f"^key \\w+ KEYCODE_{key.removeprefix('KEY_')}$")
    absent("BetterKeyNav", "injectInputEvent rejected|Failed to inject key event")


def expect_gesture_ran():
    """A gesture the app dispatched wasn't cancelled, refused or dropped on the way."""
    absent("BetterKeyNav", r"(cancelled|not dispatched|not injected)$")


def scroll_ys():
    return [int(m.group(1)) for line in log_lines("Testbed") if (m := re.match(r"scroll y=(\d+)$", line))]


def expect_dropped(state):
    open_screen("easy")
    press("KEY_L")
    expect_app(f"Remapped key dropped: Shizuku {state}")
    absent("Testbed", r"^key \w+ KEYCODE_(L|DPAD_RIGHT)$")


def open_quick_jump(targets=None, pages=None, minimum=None):
    press("KEY_M")
    found = expect_app(r"Quick Jump entered with (\d+) targets over (\d+) page")
    count, page_count = int(found.group(1)), int(found.group(2))
    print(f"    Quick Jump: {count} targets, {page_count} page(s)")
    if targets is not None and count != targets:
        raise Failure(f"expected {targets} Quick Jump targets, got {count}")
    if pages is not None and page_count != pages:
        raise Failure(f"expected {pages} Quick Jump pages, got {page_count}")
    if minimum is not None and count < minimum:
        raise Failure(f"expected at least {minimum} Quick Jump targets, got {count}")


def run(args):
    def checking(name, recover=None, known_bug=None):
        return case(name, args.log_dir, recover, known_bug)

    def reset():
        if not shizuku_running():
            start_shizuku()
        restart_app(SETTINGS)

    prepare(args)

    # Shizuku comes first in the order that needs no restart tricks: stopped, then running without
    # permission, then permission granted *before* the server starts. A grant made while the server
    # is running has no effect until the server restarts.
    restart_app(SETTINGS)

    with checking("Shizuku stopped: mapped key is dropped"):
        expect_dropped("UNAVAILABLE")

    with checking("Shizuku not allowed: mapped key is dropped"):
        start_shizuku()
        expect_dropped("NEEDS_PERMISSION")

    stop_shizuku()
    shell(f"pm grant {APP} {SHIZUKU_PERMISSION}")
    start_shizuku()
    restart_app(SETTINGS)

    with checking("D-pad remap: four directions", reset):
        open_screen("easy")
        expect_dpad("KEY_L", "RIGHT", "B")
        expect_dpad("KEY_K", "DOWN", "D")
        expect_dpad("KEY_J", "LEFT", "C")
        expect_dpad("KEY_I", "UP", "A")

    with checking("Shizuku restart: the next key works again", reset):
        open_screen("easy")
        stop_shizuku()
        press("KEY_L")
        expect_app("Remapped key dropped: Shizuku UNAVAILABLE")
        start_shizuku()
        expect_dpad("KEY_L", "RIGHT", "B")

    with checking("Quick Jump: a hint focuses its target", reset):
        open_screen("easy")
        open_quick_jump(targets=4, pages=1)
        press("KEY_3")  # Hints count from 0, so this is the fourth target.
        expect_testbed("^focus D$")
        absent("Testbed", "^key ")

    with checking("Quick Jump: click modifier clicks", reset):
        open_screen("easy")
        open_quick_jump(targets=4)
        press("KEY_1", modifier="KEY_LEFTALT")
        expect_testbed("^click B$")

    with checking("Quick Jump: Back cancels and the app sees no key", reset):
        open_screen("easy")
        open_quick_jump(targets=4)
        press("KEY_BACK")
        expect_app("Quick Jump cancelled via back")
        absent("Testbed", "^key ")

    with checking("Quick Jump: forty buttons page", reset):
        open_screen("many")
        open_quick_jump(targets=40, pages=4)
        press("KEY_L")
        press("KEY_0")
        expect_testbed("^focus b11$")

    # The Enter that starts Input Mode is consumed, but its UP reaches the app. A single-line field
    # reacts to that UP by moving focus to the next field, so the typing lands in the wrong place.
    with checking("Input Mode: entering swallows the whole Enter press", reset,
                  known_bug="Enter UP reaches the app (ignored test InputModeTest)"):
        open_screen("medium")
        press("KEY_ENTER")
        expect_app("Input mode entered")
        absent("Testbed", "^key UP KEYCODE_ENTER$")
        absent("Testbed", "^focus notes$")

    with checking("Input Mode: mapped keys type, Back leaves", reset):
        open_screen("field")
        press("KEY_ENTER")
        expect_app("Input mode entered")
        clear_log()
        press("KEY_I")
        expect_testbed("^text notes=i$")
        absent("Testbed", "KEYCODE_DPAD_UP")
        press("KEY_BACK")
        # Back is also passed on to the app after it exits Input Mode, so the app may see it.
        expect_app("Input mode exited")
        # Left, with the cursor after the "i", so the press can't be read as leaving the field.
        clear_log()
        press("KEY_J")
        expect_testbed("^key DOWN KEYCODE_DPAD_LEFT$")
        absent("Testbed", "^text ")

    # The counts below are lower bounds until a first run shows what Android reports.
    with checking("Medium: Quick Jump finds unfocusable Compose buttons", reset):
        open_screen("medium")
        open_quick_jump(targets=4)
        press("KEY_BACK")

    with checking("Tall element: d-pad scrolls it", reset):
        open_screen("tall")
        press("KEY_K")
        expect_testbed(r"^scroll y=[1-9]\d*$")
        absent("Testbed", r"KEYCODE_(K|DPAD_DOWN)$")

    with checking("WebView: Quick Jump finds the links", reset):
        shell(f"am force-stop {TESTBED}")
        clear_log()
        shell(f"am start -W -n {TESTBED}/.MainActivity --es screen web")
        expect_testbed("^loaded web$", timeout=60)
        time.sleep(5)  # The WebView builds its accessibility tree lazily.
        open_quick_jump(minimum=3)
        press("KEY_BACK")

    with checking("Carousel: Quick Jump escapes the focus trap", reset):
        open_screen("carousel")
        expect_dpad("KEY_L", "RIGHT", "item2")
        expect_dpad("KEY_L", "RIGHT", "item3")
        expect_dpad("KEY_L", "RIGHT", "item1")
        clear_log()
        open_quick_jump(targets=4)
        press("KEY_3")
        expect_testbed("^focus outside$")

    with checking("Canvas: only the real button is a target", reset):
        open_screen("canvas")
        open_quick_jump(targets=1)
        press("KEY_BACK")

    with checking("Key-eating view: Quick Jump gets past it", reset):
        open_screen("eater")
        press("KEY_L")
        expect_testbed("^key DOWN KEYCODE_DPAD_RIGHT$")
        absent("Testbed", "^focus out$")
        open_quick_jump(targets=2)
        press("KEY_1")
        expect_testbed("^focus out$")

    # Only the toggle: whether injected taps are blocked can't be shown with `input tap`.
    with checking("Touch Lock: holding the key turns it on", reset):
        open_screen("easy")
        press("KEY_N", hold=1.5)
        expect_app("Touch lock enabled")

    # Turning the lock on re-registers the input filter while the key is still down, so the key's UP
    # skips the service and reaches the app. The service waits for that UP, so it ignores the next
    # hold. Only every other hold works (reproduced on the Android 16 emulator, not on a device).
    with checking("Touch Lock: a second hold turns it off", reset,
                  known_bug="the UP after a Touch Lock toggle never reaches the service "
                            "(ignored test TouchLockTest)"):
        restart_app(SETTINGS)
        open_screen("easy")
        press("KEY_N", hold=1.5)
        expect_app("Touch lock enabled")
        clear_log()
        press("KEY_N", hold=1.5)
        expect_app("Touch lock disabled")

    # The app's own gesture lines are debug-build logs, which is the build this script installs.
    with checking("Tap key: a press clicks and a hold long-clicks", reset):
        restart_app({**SETTINGS, **GESTURE_SETTINGS})
        open_screen("easy")
        press("KEY_T")
        expect_app(r"^Press: bounds=")
        expect_testbed("^click A$")
        expect_gesture_ran()
        absent("Testbed", r"^key \w+ KEYCODE_T$")
        clear_log()
        press("KEY_T", hold=1.5)
        expect_testbed("^longclick A$")
        expect_gesture_ran()
        absent("Testbed", "^click A$")
        absent("Testbed", r"^key \w+ KEYCODE_T$")

    # Never asserts an exact distance: only that the screen scrolled the way the swipe went.
    with checking("Quick swipe: up scrolls down, down scrolls back", reset):
        restart_app({**SETTINGS, **GESTURE_SETTINGS})
        open_screen("tall")
        press("KEY_W")
        expect_app(r"^Swipe UP \(QUICK\):")
        wait_until(lambda: any(y > 0 for y in scroll_ys()), "the tall element to scroll down")
        time.sleep(1)
        after_up = scroll_ys()[-1]
        expect_gesture_ran()
        clear_log()
        press("KEY_S")
        expect_app(r"^Swipe DOWN \(QUICK\):")
        wait_until(lambda: any(y < after_up for y in scroll_ys()), "the tall element to scroll up")
        expect_gesture_ran()
        absent("Testbed", r"^key \w+ KEYCODE_(W|S)$")

    def lock_and_tap(route):
        restart_app({**SETTINGS, **GESTURE_SETTINGS, "locked_gesture_route": route})
        open_screen("easy")
        press("KEY_N", hold=1.5)
        expect_app("Touch lock enabled")
        clear_log()
        press("KEY_T")
        expect_testbed("^click A$")

    with checking("Touch Lock: Pause lock lets a tap through", reset):
        lock_and_tap("PAUSE_LOCK")
        expect_in_order("BetterKeyNav", ["^Touch blocking paused for a gesture$",
                                         "^Touch blocking resumed after a gesture$"])
        absent("BetterKeyNav", "^Keep lock needs Shizuku")

    with checking("Touch Lock: Keep lock lets a tap through without pausing", reset):
        if not shizuku_running():
            start_shizuku()
        lock_and_tap("SHIZUKU")
        expect_gesture_ran()
        absent("BetterKeyNav", "^Touch blocking paused for a gesture$")
        absent("BetterKeyNav", "^Keep lock needs Shizuku")

    with checking("Touch Lock: Keep lock without Shizuku pauses the lock", reset):
        stop_shizuku()
        lock_and_tap("SHIZUKU")
        expect_in_order("BetterKeyNav", ["^Keep lock needs Shizuku. Gestures pause the lock for now$",
                                         "^Touch blocking paused for a gesture$",
                                         "^Touch blocking resumed after a gesture$"])
        start_shizuku()

    with checking("App disabled: keys pass through", reset):
        restart_app({**SETTINGS, "app_enabled": False})
        open_screen("easy")
        press("KEY_I")
        expect_testbed("^key DOWN KEYCODE_I$")
        expect_testbed("^key UP KEYCODE_I$")
        press("KEY_M")
        expect_testbed("^key UP KEYCODE_M$")
        absent("Testbed", "KEYCODE_DPAD_UP")
        absent("BetterKeyNav", "Quick Jump entered")


def main():
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--shizuku-apk", required=True)
    parser.add_argument("--app-apk", default="app/build/outputs/apk/debug/app-debug.apk")
    parser.add_argument("--testbed-apk",
                        default="testbed/build/outputs/apk/debug/testbed-debug.apk")
    parser.add_argument("--log-dir", default="smoke-logs", help="full logcat of each failed case")
    args = parser.parse_args()

    # Tells the workflow that the emulator booted, so it only retries boot failures.
    marker = os.environ.get("SMOKE_STARTED")
    if marker:
        open(marker, "w").close()

    try:
        run(args)
    except (Failure, subprocess.TimeoutExpired) as error:
        print(f"FAIL setup: {error}")
        return 1
    if failures:
        print(f"\n{len(failures)} failed: {'; '.join(failures)}")
        return 1
    print("\nAll cases passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
