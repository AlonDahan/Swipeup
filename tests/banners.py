"""Capture the installed signed build with the same fixture and goal in each style."""
from device import adb, capture, find, launch, screen, seed, shell, tap
import re
import subprocess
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
for _ in range(5):
    tap("Mark")
find("5 of 6 photos marked")
bounds=next(bounds for label,bounds in screen() if label=="Mark")
x,y,r,b=map(int,re.findall(r"\d+",bounds))
shell("settings","put","global","animator_duration_scale","1")
# Record the actual sixth mark on the synthetic library only.
# Keep the recording outside MediaStore so it never joins the review queue.
path="/data/local/tmp/flip.mp4"
recorder=subprocess.Popen(["adb","-e","shell","screenrecord","--size","540x1080",
                           "--bit-rate","6000000","--time-limit","9",path])
time.sleep(1.25)
shell("input","tap",str((x+r)//2),str((y+b)//2))
if recorder.wait(timeout=25)==0 and shell("test","-s",path,"&&","echo","ok","||","true")=="ok":
    adb("pull",path,"build/flip.mp4")
find("6 of 21 photos marked")
find("1 left")
for style in ("Lagoon","Midnight","Pearl"):
    tap("Settings")
    tap("Goal banner")
    tap(style)
    start=time.monotonic()
    time.sleep(.93)
    capture(style.lower())
    time.sleep(max(0,3.95-(time.monotonic()-start)))
    capture(style.lower()+"-target")
    find("6 of 21 photos marked")
