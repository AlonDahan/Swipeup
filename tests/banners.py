"""Capture the installed signed build with the same fixture and goal in each style."""
from device import capture, find, launch, seed, shell, tap
import time

assert shell("getprop","ro.kernel.qemu")=="1"
shell("mkdir","-p","/sdcard/Pictures")
seed(3,"beach")
time.sleep(1.5)
for n in range(9,15):
    seed(n,"goal"+str(n))
time.sleep(2)
launch()
find("7 left")
for _ in range(6):
    tap("Mark")
find("6 of 21 photos marked")
find("1 left")
shell("settings","put","global","animator_duration_scale","1")
for style in ("Lagoon","Midnight","Pearl"):
    tap("Settings")
    tap("Goal banner")
    tap(style)
    time.sleep(.84)
    capture(style.lower())
    time.sleep(.7)
    capture(style.lower()+"-settled")
    find("Next goal 21")
    find("6 of 21 photos marked")
