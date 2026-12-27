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


def bounds(node):
    return tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))


def find_in_scroll(label, *, partial=False, widget=None):
    # The journal entry may be below the fold on a 320x640 emulator.
    # Scroll only within an actual visible vertical ScrollView.
    for attempt in range(7):
        root = ElementTree.fromstring(screen())
        for node in root.iter("node"):
            if widget and node.get("class") != widget:
                continue
            values = [node.get("text", "").casefold(), node.get("content-desc", "").casefold()]
            key = label.casefold()
            if any(key in value if partial else key == value for value in values):
                area = bounds(node)
                if len(area) == 4 and area[2] > area[0] and area[3] > area[1]:
                    return node
        if attempt == 6:
            break
        scrolls = [node for node in root.iter("node")
                   if node.get("scrollable") == "true"
                   and node.get("class") == "android.widget.ScrollView"
                   and len(bounds(node)) == 4]
        if not scrolls:
            break
        x1, y1, x2, y2 = max(map(bounds, scrolls), key=lambda b: (b[2]-b[0])*(b[3]-b[1]))
        x = (x1 + x2) // 2
        height = y2 - y1
        adb("shell", "input", "swipe", str(x), str(y1 + height * 4 // 5),
            str(x), str(y1 + height // 5), "400")
        time.sleep(0.5)
    raise RuntimeError(f"Expected element was not found after scrolling: {label}")


def tap(label, *, widget=None):
    node = find(label, widget=widget)
    x1, y1, x2, y2 = bounds(node)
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


def dismiss_keyboard():
    ime = adb("shell", "dumpsys", "input_method")
    if re.search(r"\b(?:mInputShown|mIsInputViewShown)=true\b", ime):
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(0.5)


def save_editor_and_wait_for_journal():
    # A tap while the keyboard is resizing the old Activity may not reach
    # the save button. Verify the dialog actually closed before proceeding.
    dismiss_keyboard()
    for attempt in range(3):
        tap("Сохранить", widget="android.widget.Button")
        try:
            find("Журнал", widget="android.widget.Button")
            return
        except RuntimeError:
            if attempt == 2:
                raise
            # Retry only while the same editor remains open. Never tap a
            # different control on a new screen or create a second record.
            find("Сохранить", widget="android.widget.Button")
            dismiss_keyboard()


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
    save_editor_and_wait_for_journal()
    find(VEHICLE, widget="android.widget.TextView")
    # The journal tab provides the same event editor without depending on
    # the garage dashboard height or the vehicle artwork.
    tap("Журнал")
    tap("Добавить событие")
    fill("Описание", NOTE)
    fill("Общая стоимость, ₽", "4350")
    save_editor_and_wait_for_journal()
    tap("Журнал")
    verify_saved_entry()

    install(candidate, update=True)
    launch()
    tap("Гараж")
    find(VEHICLE)
    find_in_scroll("Иллюстрация автомобиля")
    tap("Гараж")
    find_in_scroll("Добавить фото авто", widget="android.widget.Button")
    tap("Гараж")
    find_in_scroll("Заправка", widget="android.widget.Button")
    tap("Гараж")
    find_in_scroll("Расход", widget="android.widget.Button")
    tap("Гараж")
    find_in_scroll("Обновить пробег", widget="android.widget.Button")
    tap("Журнал")
    find_in_scroll("Предстоящие работы", widget="android.widget.Button")
    tap("Журнал")
    verify_saved_entry()
    tap("Ещё")
    node=find_in_scroll("Резервная копия", widget="android.widget.Button")
    x1,y1,x2,y2=bounds(node)
    adb("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2))
    find_in_scroll("Создать копию без пароля", widget="android.widget.Button")
    find_in_scroll("Восстановить из файла", widget="android.widget.Button")
    print("Signed in-place update preserved the vehicle and its journal entry; garage and backup controls are accessible.", flush=True)


def verify_saved_entry():
    entry = find_in_scroll(NOTE, partial=True, widget="android.widget.Button")
    value = re.sub(r"\s+", "", entry.get("text", ""))
    if "4350₽" not in value or "12345км" not in value:
        raise RuntimeError("The journal entry has an unexpected amount or mileage")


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
