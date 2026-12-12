"""Check an in-place update using only the public UI of two signed APKs."""

import os
import re
import subprocess
import sys
import time
from pathlib import Path
from xml.etree import ElementTree

PACKAGE = "ru.ant16300.moeavto"
ACTIVITY = f"{PACKAGE}/.MainActivity"
DUMP_FILE = "/sdcard/moe-avto-upgrade.xml"
VEHICLE = "ReleaseUpgradeCar"
NOTE = "ReleaseUpgradeService"


def run(*args, timeout=30):
    return subprocess.check_output(args, text=True, timeout=timeout)


def adb(*args, timeout=30):
    return run("adb", *args, timeout=timeout)


def aapt_tool():
    tools = Path(os.environ["ANDROID_HOME"]).glob("build-tools/*/aapt")
    return str(max(tools, key=lambda tool: tuple(map(int, re.findall(r"\d+", tool.parent.name)))))


def apk_version(aapt, path):
    badging = run(aapt, "dump", "badging", path)
    match = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging, re.M)
    if not match or match[1] != PACKAGE:
        raise RuntimeError(f"Unexpected APK package in {path}")
    return int(match[2]), match[3]


def screen():
    adb("shell", "uiautomator", "dump", DUMP_FILE, timeout=20)
    return adb("exec-out", "cat", DUMP_FILE)


def find(label, *, partial=False, widget=None):
    label_key = label.casefold()
    for _ in range(5):
        try:
            root = ElementTree.fromstring(screen())
        except (ElementTree.ParseError, subprocess.SubprocessError):
            time.sleep(0.5)
            continue
        for node in root.iter("node"):
            if widget and node.get("class") != widget:
                continue
            descriptions = [node.get("text", "").casefold(), node.get("content-desc", "").casefold()]
            matched = any(label_key in value if partial else label_key == value for value in descriptions)
            if matched and node.get("bounds"):
                return node
        time.sleep(0.5)
    raise RuntimeError(f"Expected visible element was not found: {label}")


def find_with_scroll(label):
    for attempt in range(5):
        try:
            return find(label, widget="android.widget.Button")
        except RuntimeError:
            if attempt == 4:
                raise
            size = adb("shell", "wm", "size")
            width, height = map(int, re.findall(r"(\d+)x(\d+)", size)[-1])
            adb("shell", "input", "swipe", str(width // 2), str(height * 3 // 4),
                str(width // 2), str(height // 3), "350")


def tap(label, *, widget=None):
    node = find(label, widget=widget)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def fill(hint, value):
    widget = "android.widget.EditText"
    for _ in range(4):
        field = find(hint, widget=widget)
        if field.get("focused") == "true":
            adb("shell", "input", "text", value)
            find(value, widget=widget)
            return
        tap(hint, widget=widget)
    raise RuntimeError(f"Could not focus input: {hint}")


def install(path, *, update=False):
    flags = ["-r"] if update else []
    print(adb("install", "--no-incremental", *flags, path, timeout=90).strip(), flush=True)


def launch():
    adb("shell", "am", "start", "-W", "-n", ACTIVITY)


def test_update(previous, candidate):
    aapt = aapt_tool()
    previous_code, previous_version = apk_version(aapt, previous)
    candidate_code, candidate_version = apk_version(aapt, candidate)
    if candidate_code <= previous_code:
        raise RuntimeError("The new APK must have a higher version code")
    print(f"Testing {previous_version} ({previous_code}) → {candidate_version} ({candidate_code})", flush=True)

    # Keep the actual emulator display metrics. An override can recreate the
    # Activity and leave the first input event targeting a stale surface.
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "settings", "put", "secure", "show_ime_with_hard_keyboard", "0")

    install(previous)
    launch()
    for attempt in range(3):
        tap("Добавить автомобиль", widget="android.widget.Button")
        try:
            find("Марка и модель", widget="android.widget.EditText")
            break
        except RuntimeError:
            if attempt == 2:
                raise
            launch()
    fill("Марка и модель", VEHICLE)
    fill("Пробег, км", "12345")
    tap("Сохранить")
    find(VEHICLE)
    # The dashboard action is below the fold on small screens; the journal
    # has the same entry action immediately under its heading.
    tap("Журнал")
    tap("Добавить событие")
    fill("Описание", NOTE)
    fill("Общая стоимость, ₽", "4350")
    tap("Сохранить")
    find(NOTE, partial=True)

    install(candidate, update=True)
    launch()
    tap("Гараж")
    find(VEHICLE)
    # The updated dashboard may place shortcuts below the viewport.
    find_with_scroll("Заправка")
    find_with_scroll("Расход")
    tap("Журнал")
    entry = find(NOTE, partial=True)
    price = re.sub(r"\s+", "", entry.get("text", ""))
    if "4350₽" not in price:
        raise RuntimeError("The saved amount changed after update")
    print("Signed in-place update preserved the vehicle and its journal entry.", flush=True)


if __name__ == "__main__":
    try:
        test_update(*sys.argv[1:])
    except Exception:
        diagnostics = Path("signed-upgrade-diagnostics")
        diagnostics.mkdir(exist_ok=True)
        try:
            (diagnostics / "window.xml").write_text(screen(), encoding="utf-8")
        except subprocess.SubprocessError:
            pass
        raise
