"""Stress the visible UI with 500 real choices. Run only on the empty CI emulator."""
from pathlib import Path
import re
import time
from device import adb, shell, screen, find, tap, capture, png, seed, launch

assert shell("getprop","ro.kernel.qemu")=="1"
base="/sdcard/Pictures"
shell("mkdir","-p",base,"/sdcard/Movies")
movie="/sdcard/Movies/2018-05.mp4"
adb("push","tests/2018-05.mp4",movie)
shell("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file://"+movie)
seed(3,"beach")
time.sleep(2)
launch()
tap("Previous month, May 2018")
tap("Mark")
find("Review all 1")
shell("am","force-stop","app.swipeup")
# Populate the next month after the initial scan. The earlier video is outside
# the New filter but must still consume one slot in the global delete batch.
folder=Path("build/limit-media")
folder.mkdir(exist_ok=True)
for i in range(505):
    (folder/f"item{i}.png").write_bytes(png(31+i%100))
adb("push",str(folder),base+"/")
path=base+"/limit-media"
shell("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file://"+path)
def indexed():
    return shell("content","query","--uri","content://media/external/images/media","--projection","_display_name").count("=item")
time.sleep(4)
if indexed()<505:
    # Some system images only process individual file notifications.
    shell(f'for f in {path}/*.png; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$f >/dev/null; done')
for _ in range(50):
    if indexed()==505:break
    time.sleep(1)
assert indexed()==505,indexed()
launch()
tap("505 new")
find("505 left")
def bounds(name,nodes):
    return list(map(int,re.findall(r"\d+",next(b for text,b in nodes if text==name))))
# Send taps in groups, accounting for frames dropped while the cards reload.
# Stop at 498 photos + one video so that the last swipe can be inspected.
for _ in range(24):
    nodes=screen()
    count=int(next(text.split()[0] for text,_ in nodes if re.fullmatch(r"\d+ left",text)))
    print("Unreviewed in New filter",count,flush=True)
    if count==7:break
    assert count>7,nodes
    x,y,r,b=bounds("Mark",nodes)
    taps=min(75,count-7)
    shell(f"for i in $(seq 1 {taps}); do input tap {(x+r)//2} {(y+b)//2}; sleep 0.09; done")
    time.sleep(.5)
find("7 left")
find("498 of ")
shell("settings","put","global","animator_duration_scale","1")
time.sleep(.4)
shell("input","swipe","540","1050","95","1050","350")
time.sleep(.95)
capture("limit")
find("500 of 500 items marked")
find("500/500")
find("6 left")
# Neither Mark nor left swipe may change the pending set at capacity.
tap("Mark")
shell("input","swipe","540","1050","95","1050","350")
find("6 left")
find("Limit reached")
tap("Review all 500")
find("500 items selected")
find("All months · All filters")
capture("full-review")
tap("Cancel")
tap("Keep")
find("5 left")
tap("Undo")
find("6 left")
tap("Undo")
find("7 left")
find("498 of ")
tap("Mark")
find("500 of 500 items marked")
shell("am","force-stop","app.swipeup")
launch()
find("Review all 500")
tap("Mark")
find("Review all 500")
find("Review deletion   ·   499")
print("500 cap across videos, photos, months, filters, undo, relaunch and canceled review verified",flush=True)
