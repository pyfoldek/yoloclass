#!/usr/bin/env python3
"""Walks through the example on an emulator, without any account. Pictures go to walk/."""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "org.pyfold.yoloclass"
os.makedirs("walk", exist_ok=True)
failed = []

def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True, timeout=60).stdout

def shot(name):
    time.sleep(1)
    open(f"walk/{name}.png", "wb").write(adb("exec-out", "screencap", "-p"))

def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/u.xml")
    try:
        return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/u.xml")).iter("node"))
    except ET.ParseError:
        return []

def find(pattern, wait=15, last=False):
    end = time.time() + wait
    while time.time() < end:
        hits = [n for n in nodes() if re.search(pattern, n.get("text", "")) or re.search(pattern, n.get("content-desc", ""))]
        if hits:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", hits[-1 if last else 0].get("bounds")))
            return (x1 + x2) // 2, (y1 + y2) // 2
        time.sleep(0.5)

def check(name, ok):
    print(("ok    " if ok else "FAIL  ") + name, flush=True)
    if not ok:
        failed.append(name)

def tap(pattern, last=False):
    at = find(pattern, last=last)
    check(f"tap {pattern}", at)
    if at:
        adb("shell", "input", "tap", *map(str, at))
        time.sleep(1)

def swipe(up=True):
    a, b = ("1700", "700") if up else ("700", "1700")
    adb("shell", "input", "swipe", "540", a, "540", b, "400")
    time.sleep(1)

adb("root"); time.sleep(3); adb("wait-for-device")
adb("shell", "settings", "put", "global", "auto_time", "0")
adb("shell", "setprop", "persist.sys.timezone", "Asia/Almaty")
adb("shell", "date", "122409082026.00")
adb("shell", "cmd", "uimode", "night", "yes")
print(subprocess.run(["adb", "install", "YoloClass.apk"], capture_output=True, text=True).stdout)
adb("logcat", "-c")
adb("shell", "am", "start", "-n", f"{PKG}/.IconViolet")
check("welcome", find("Посмотреть на примере", 40)); shot("01-welcome")
tap("Посмотреть на примере")
check("lessons", find("До звонка|Перемена|До первого|кончились|без уроков")); shot("02-today")
tap("^Алгебра$"); check("lesson sheet", find("Сделано|Кабинет")); shot("03-lesson")
adb("shell", "input", "keyevent", "BACK"); time.sleep(1)
tap("^Дневник$"); check("diary", find("неделя с")); shot("04-diary")
tap("^Оценки$"); check("marks", find("Средний балл")); shot("05-marks")
tap("^Алгебра$"); check("subject", find("Сейчас выходит|Выставлено")); shot("06-subject")
swipe(); tap("^Добавить$"); shot("07-whatif")
swipe(); swipe(); shot("08-subject-end")
adb("shell", "input", "keyevent", "BACK"); time.sleep(1)
tap("^Год$"); shot("09-year")
tap("^Задания$"); check("tasks", find("Осталось")); shot("10-tasks")
tap("Отметить сделанным"); shot("11-done")
tap("^Поиск$"); shot("12-search")
adb("shell", "input", "keyevent", "BACK"); time.sleep(1)
tap("^Ещё$"); shot("13-more")
tap("^Оформление$"); shot("14-look")
adb("shell", "input", "keyevent", "BACK"); time.sleep(1)
tap("^Приватность$"); shot("15-privacy")
adb("shell", "input", "keyevent", "BACK"); time.sleep(1)
tap("^Оценки и уведомления$"); shot("16-rules")
adb("shell", "input", "keyevent", "BACK"); time.sleep(1)
tap("^Сегодня$"); tap("Спрятать оценки"); shot("17-hidden"); tap("Показать оценки")
adb("shell", "cmd", "uimode", "night", "no"); time.sleep(2); shot("18-light")
adb("shell", "am", "force-stop", PKG)
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.IconViolet")
check("comes back by itself", find("До звонка|Перемена|До первого|кончились|без уроков"))
start = adb("shell", "am", "start", "-S", "-W", "-n", f"{PKG}/.IconViolet").decode(); print(start)
tap("^Войти$"); time.sleep(12); check("login page", find("Это страница bilimclass.kz")); print([n.get("text") for n in nodes() if n.get("text")][:25])
log = adb("logcat", "-d", "-v", "brief").decode(errors="replace")
crash = [l for l in log.splitlines() if "FATAL EXCEPTION" in l or f"ANR in {PKG}" in l]
open("walk/log.txt", "w").write("\n".join(l for l in log.splitlines() if "AndroidRuntime" in l or "yoloclass" in l))
check("no crashes", not crash)
sys.exit(1 if failed else 0)
