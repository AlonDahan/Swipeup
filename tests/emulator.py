"""Run only against the disposable CI emulator with synthetic images."""
import hashlib
import re
import struct
import subprocess
import time
import xml.etree.ElementTree as ET
import zlib
from pathlib import Path

def adb(*args):
    return subprocess.check_output(["adb", "-e", *args], text=True).strip()

def shell(*args):
    return adb("shell", *args)

def screen():
    result=shell("uiautomator", "dump", "/sdcard/ui.xml")
    if "error:" in result.lower():
        raise ET.ParseError("No fresh accessibility tree")
    root = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml"))
    return [(label, n.get("bounds")) for n in root.iter("node")
            for label in (n.get("text"),n.get("content-desc")) if label]

def find(phrase, tap=False):
    nodes=[]
    for _ in range(5):
        time.sleep(.45)
        try:
            nodes = screen()
        except ET.ParseError:
            continue
        for text, bounds in sorted(nodes,key=lambda pair:pair[0].casefold()!=phrase.casefold()):
            if phrase.casefold() in text.casefold():
                print("Found", text,flush=True)
                if tap:
                    x,y,r,b = map(int, re.findall(r"\d+",bounds))
                    shell("input","tap",str((x+r)//2),str((y+b)//2))
                return
    print(shell("logcat", "-b", "crash", "-d")[-1500:])
    capture("failure")
    raise AssertionError((phrase, nodes))

def tap(label):
    find(label,True)

def capture_mode(mode, path):
    # Confirm the highlighted mode is also exposed to accessibility services.
    root = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml"))
    selected = [n.get("text") for n in root.iter("node")
                if n.get("text") in ("Backup", "Organize") and n.get("selected") == "true"]
    assert selected == [mode], selected
    Path(path).write_bytes(subprocess.check_output(["adb","-e","exec-out","screencap","-p"]))

def capture(name):
    Path("build/"+name+".png").write_bytes(subprocess.check_output(["adb","-e","exec-out","screencap","-p"]))

def layout_check():
    nodes = screen()
    print("Review layout:", nodes, flush=True)
    boxes = {text: list(map(int, re.findall(r"\d+", bounds))) for text, bounds in nodes}
    names = ["Swipeup", "Settings", "Backup", "Organize", "Skip", "Undo", "Approve", "Back up 1"]
    for name in names:
        x,y,r,b = boxes[name]
        assert 0 <= x < r <= 1080 and 0 <= y < b <= 2160, (name, boxes[name])
    assert boxes["Skip"][2] <= boxes["Undo"][0] and boxes["Undo"][2] <= boxes["Approve"][0]
    assert boxes["Undo"][3] <= boxes["Back up 1"][1]
    assert boxes["Backup"][3] < boxes["Undo"][1]
    capture_mode("Backup", "build/review.png")

def png(num):
    def chunk(tag, data):
        return struct.pack(">I",len(data))+tag+data+struct.pack(">I",zlib.crc32(tag+data))
    if num==4:
        # One-pixel lines on a 12 MP chart disappear if a thumbnail is stretched.
        width,height=4096,3072
        band=(b"\0"+b"\0\0\0\xff\xff\xff"*(width//2))*800
        edge=(b"\0"+b"\x48\xac\xa1"*width)*1136
        pixels=edge+band+edge
    else:
        width,height=500,600
        pixels=(b"\0"+bytes([(num*30)%256,160,110])*width)*height
    head = struct.pack(">IIBBBBB",width,height,8,2,0,0,0)
    return (b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",head)+chunk(b"IDAT",zlib.compress(pixels))+chunk(b"IEND",b""))

def seed(num, name):
    path="/sdcard/Pictures/"+name+".png"
    Path("build/temp.png").write_bytes(Path("tests/cove.png").read_bytes() if num==3 else png(num))
    adb("push","build/temp.png",path)
    shell("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file://"+path)

def seed_history():
    # Tiny silent test clips carry capture dates in the MP4 metadata.
    for name in ("2018-04.mp4", "2018-05.mp4"):
        path="/sdcard/Movies/"+name
        adb("push","tests/"+name,path)
        shell("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file://"+path)

def launch():
    shell("am","start","-W","-n","app.swipeup/.Main")
    time.sleep(2)

assert shell("getprop","ro.kernel.qemu")=="1"
shell("mkdir","-p","/sdcard/Pictures/Swipeup","/sdcard/Movies")
seed_history()
for i in range(1,3):
    seed(i,"sample"+str(i))
seed(1,"duplicate")
seed(2,"Swipeup/already-present")
# Keep the sample photograph visible in the screenshot after the first swipe.
time.sleep(1.2)
seed(3,"sample3")
time.sleep(1.2)
seed(4,"sample4")
time.sleep(2)
launch()
find("5 left")
find("Keep")
if Path("build/previous/build/Swipeup.apk").exists():
    tap("Mark")
    find("4 left")
    find("1 of 6 photos marked")
    adb("install","-r","-g","build/Swipeup.apk")
    launch()
    find("4 left")
    find("1 of 6 photos marked")
    tap("Review deletion")
    find("Preview sample4")
    find("Select sample4")
    tap("Cancel")
    shell("am","force-stop","app.swipeup")
    launch()
    find("1 of 6 photos marked")
    tap("Undo")
    find("5 left")
    find("0 of 6 photos marked")
    print("1.9.4 pending mark preserved on upgrade, Undo reversed it",flush=True)
shell("input","tap","540","1050")
find("Pinch or double-tap")
tap("1:1")
for attempt in range(5):
    time.sleep(.8)
    raw=subprocess.check_output(["adb","-e","exec-out","screencap"])
    w,h=struct.unpack_from("<II",raw)
    offset=len(raw)-w*h*4
    assert offset in (12,16), (w,h,offset)
    start=offset+(h//2*w+100)*4
    row=raw[start:start+800*4:4]
    count=sum(abs(a-b)>150 for a,b in zip(row,row[1:]))
    if count>750:break
assert count>750, count
print("Native detail verified:",count,"of 799 pixel transitions",flush=True)
tap("Back to review")
tap("Compare")
find("Pinch to zoom both")
capture("compare")
tap("Keep this")
find("4 left")
tap("Keep")
find("3 left")
tap("Undo")
find("4 left")
tap("Undo")
find("5 left")
tap("Previous month, May 2018")
find("May 2018")
tap("Previous month, April 2018")
find("April 2018")
tap("Next month, May 2018")
find("1 left")
tap("Keep")
time.sleep(.7)
capture("transition")
find("5 left")
tap("kept for backup")
find("Approve")
tap("All months")
tap("Organize")
find("5 left")
tap("Previous month, May 2018")
find("Month complete")
tap("Previous month, April 2018")
tap("Next month, May 2018")
find("Month complete")
tap("Undo")
find("1 left")
tap("May 2018")
find("Year")
capture("calendar")
buttons={label: list(map(int,re.findall(r"\d+",bounds))) for label,bounds in screen()}
assert buttons["Newest"][2]<=buttons["Oldest"][0], buttons
tap("Oldest")
find("Next month, May 2018")
tap("April 2018")
tap("Newest")
find("5 left")
tap("Previous month, May 2018")
tap("May 2018")
tap("April 2018")
find("Next month, May 2018")
tap("Mark")
find("Previous month, April 2018")
find("1 left")
tap("Mark")
find("5 left")
find("0 of 6 photos marked")  # two videos
tap("Review all 2")
find("2 videos selected")
find("Preview 2018-04")
find("Preview 2018-05")
find("This permanently deletes")
tap("Cancel")
tap("Undo")
tap("Undo")
find("Next month, May 2018")
tap("Next month, May 2018")
tap("Next month")
find("5 left")
tap("Backup")
# Backup remembers May independently after the Keep handoff.
find("May 2018")
tap("Skip")
find("3 left")
tap("Undo")
find("1 left")
tap("Next month")
find("3 left")
shell("input","swipe","540","1050","745","1050","600")
find("3 left")
shell("input","swipe","540","1050","980","1050","600")
find("2 left")
layout_check()
shell("am","force-stop","app.swipeup")
launch()
find("Keep")
find("5 left")
tap("Mark")
find("Conflicting choices")
tap("Cancel")
tap("Backup")
find("2 left")
tap("Back up 1")
tap("Cancel")
tap("Back up 1")
tap("Copy")
find("2 left")
original=png(4)
digest=hashlib.sha256(original).hexdigest()
assert subprocess.check_output(["adb","-e","exec-out","cat","/sdcard/Pictures/Swipeup/"+digest+".png"])==original
print("Full resolution copy matches source byte for byte",flush=True)
assert len(shell("ls","/sdcard/Pictures/Swipeup").splitlines())==2
tap("Organize")
shell("input","swipe","540","1050","405","1050","600")
find("0 of 6 photos marked")
shell("input","swipe","540","1050","95","1050","600")
find("1 of 6 photos marked")
find("Review deletion   ·   1")
capture_mode("Organize", "build/organize.png")
tap("Review deletion")
find("1 photo selected")
tap("Select sample4")
find("Keep all")
tap("Select sample4")
find("1 photo selected")
capture("selection")
tap("Preview sample4")
find("Pinch or double-tap")
tap("Back to review")
# A single Delete tap should go straight to Android with no filename prompt.
tap("Delete")
time.sleep(1)
prompt=screen()
assert any("delete" in label.lower() for label,_ in prompt),prompt
tree=ET.fromstring(adb("exec-out","cat","/sdcard/ui.xml"))
assert any("providers.media" in n.get("package","") for n in tree.iter("node")),prompt
capture("android-delete")
negative=next((label for label,_ in prompt if label.lower() in ("cancel","deny","don't allow")),None)
if negative:tap(negative)
else:shell("input","keyevent","4")
time.sleep(1.5)
find("1 of 6 photos marked")
tap("Undo")
find("0 of 6 photos marked")
find("5 left")
tap("Backup")
find("2 left")
seed(5,"new")
time.sleep(3)
find("3 left")
tap("1 new")
find("1 left")
tap("All months")
find("3 left")
tap("Approve")
tap("Back up 1")
tap("Move")
find("Allow")
# Stop while Android is waiting for consent. No file should have moved.
shell("am","force-stop","app.swipeup")
time.sleep(1)
# The system MediaProvider prompt can outlive the killed activity. Dismiss it
# without granting any access, then start the new review session.
if any(label.lower()=="deny" for label,_ in screen()):
    tap("Deny")
    time.sleep(2)
# Wait for Android to finish closing the MediaProvider task before launching.
shell("input","keyevent","3")
time.sleep(1)
print(shell("am","start","-W","-S","-n","app.swipeup/.Main"),flush=True)
time.sleep(3)
if any(label=="Home" for label,_ in screen()):
    launch()
find("Interrupted")
assert len(shell("ls","/sdcard/Pictures/Swipeup").splitlines())==2
tap("Review 1")
find("Retry")
tap("Move")
tap("Allow")
time.sleep(2)
find("2 left")
assert len(shell("ls","/sdcard/Pictures/Swipeup").splitlines())==3
# The test emulator contains synthetic fixtures only. Simulate a user's one-time grant.
shell("appops","set","app.swipeup","MANAGE_MEDIA","allow")
tap("Settings")
find("Media management · On")
shell("input","keyevent","4")
tap("Organize")
find("5 left")
find("0 of 6 photos marked")
for remaining in [4,3]:
    tap("Mark")
    find("1 of 6 photos marked")
    tap("Review deletion")
    find("1 photo selected")
    if remaining==3:capture("permanent")
    tap("Delete")
    time.sleep(2)
    names=shell("ls","-a","/sdcard/Pictures")
    assert ("sample"+str(remaining)+".png") not in names,names
    assert "sample1.png" in names and "sample2.png" in names,names
    assert len(shell("ls","/sdcard/Pictures/Swipeup").splitlines())==3
    find(str(remaining)+" left")
    find("0 of 6 photos marked")
    find("Review deletion   ·   0")
# With cleanup enabled, only a freshly verified photo may prompt for removal.
tap("Settings")
tap("Delete originals after Copy · Off")
tap("Turn on")
tap("Backup")
for num, answer in [(6, "Keep originals"),(7, "Delete originals")]:
    seed(num, "after-copy"+str(num))
    time.sleep(3)
    shell("am","force-stop","app.swipeup")
    launch()
    tap("Backup")
    tap("Approve")
    tap("Back up 1")
    tap("Copy")
    find("Delete 1 original photo?")
    tap(answer)
    time.sleep(2)
    names=shell("ls","/sdcard/Pictures").splitlines()
    assert (("after-copy"+str(num)+".png") in names)==(num==6), names
    assert len(shell("ls","/sdcard/Pictures/Swipeup").splitlines())==num-2
# Simulate a lost local copy of the kept original on the disposable emulator.
digest=hashlib.sha256(png(6)).hexdigest()
path="/sdcard/Pictures/Swipeup/"+digest+".png"
assert shell("ls",path)==path
shell("mv",path,"/sdcard/Download/removed-copy.png")
shell("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file://"+path)
time.sleep(2)
tap("Settings")
tap("Local copies & Google Photos")
find("1 previously exported")
tap("Review missing")
find("after-copy6")
shell("input","keyevent","4")
# Reach the first milestone with new synthetic files. The earlier deletions
# and backup cleanup must not increment the Organize total.
shell("am","force-stop","app.swipeup")
seed(3,"beach")
time.sleep(1.4)
for n in range(8,14):
    seed(n,"goal"+str(n))
time.sleep(2)
launch()
find("0 of 6 photos marked")
for i in range(5):
    tap("Mark")
find("5 of 6 photos marked")
before=int(next(label.split()[0] for label,_ in screen() if re.fullmatch(r"\d+ left",label)))
shell("input","swipe","540","1050","95","1050","600")
time.sleep(.55)
capture("success")
# Swipe over the banner while it is visible. The next card must be kept.
shell("input","swipe","355","1475","950","1475","380")
find("6 of 21 photos marked")
find(f"{before-2} left")  # Mark followed by Keep
assert not any(label=="Continue" or "Well done!" in label for label,_ in screen())
assert all("goal"+str(n)+".png" in shell("ls","/sdcard/Pictures").splitlines() for n in range(8,14))
print("Swipe through the non-blocking milestone verified before deletion",flush=True)
tap("Undo")
find(f"{before-1} left")
tap("Undo")
find("5 of 21 photos marked")
tap("Mark")
find("6 of 21 photos marked")
tap("Review deletion")
find("6 photos selected")
capture("selection-grid")
tap("Cancel")
time.sleep(2)
find("6 of 21 photos marked")
shell("am","force-stop","app.swipeup")
launch()
tap("6 of 21 photos marked")
find("Keep")
assert not any(label=="Continue" or label=="Photo goals" for label,_ in screen())
print("Goal, cancellation, no double count and persistence verified",flush=True)
# From 6, only 15 more photos are required. The next target must survive restart.
shell("am","force-stop","app.swipeup")
# Exercise the next banner at 320dp width, preserving the physical pixel size.
shell("wm","density","540")
for n in range(14,29):
    seed(n,"goal"+str(n))
time.sleep(2)
launch()
find("6 of 21 photos marked")
for i in range(15):
    tap("Mark")
time.sleep(.55)
capture("second-goal")
nodes=screen()
print("Goal banner",nodes,flush=True)
target=next(int(re.search(r"21 of (\d+) photos marked",label)[1]) for label,_ in nodes if "21 of " in label and "photos marked" in label)
assert 27<=target<=36,target
def bounds_of(text):
    bounds=next(bounds for label,bounds in nodes if label==text)
    return list(map(int,re.findall(r"\d+",bounds)))
left,top,right,bottom=bounds_of(f"Well done!  ·  Next goal {target}")
ul,ut,ur,_=bounds_of("Undo")
assert abs((left+right)-(ul+ur))<=4 and bottom<ut, nodes
assert left>=35 and right<=1045 and 0<bottom-top<200, nodes
print("Centered single-line goal above Undo at 320dp",flush=True)
time.sleep(4)
assert not any("Well done!" in label for label,_ in screen())
find(f"21 of {target} photos marked")
shell("am","force-stop","app.swipeup")
shell("wm","density","reset")
time.sleep(2)
launch()
find(f"21 of {target} photos marked")
print("Cumulative 6 to 21 to saved random target verified",target,flush=True)
# The pending batch has only been marked. Undo must keep the random target.
find("Review deletion   ·   21")
tap("Undo")
find(f"20 of {target} photos marked")
tap("Mark")
find(f"21 of {target} photos marked")
find("Review deletion   ·   21")
print("Pending batch persisted and re-mark did not reroll the next goal",flush=True)
# Complete a round with a random target, retaining one unchecked photo.
tap("Review deletion")
find("21 photos selected")
keep=next(label for label,_ in screen() if label.startswith("Select goal"))
tap(keep)
find("20 photos selected")
tap("Delete")
find("0 of 6 photos marked")
find("Review deletion   ·   0")
assert keep.removeprefix("Select ") in shell("ls","/sdcard/Pictures").splitlines()
assert len([name for name in shell("ls","/sdcard/Pictures").splitlines() if name.startswith("goal")])==1
capture("reset")
shell("am","force-stop","app.swipeup")
launch()
find("0 of 6 photos marked")
assert not any("Well done!" in label for label,_ in screen())
tap("Mark")
find("1 of 6 photos marked")
tap("Undo")
find("0 of 6 photos marked")
print("Deletion reset the target and trophy count, kept unchecked media and persisted",flush=True)
# Inspect Android's own rendering of the adaptive launcher icon.
shell("input","keyevent","3")
time.sleep(1)
shell("input","swipe","540","1920","540","250","400")
time.sleep(1.5)
capture("launcher")
shell("am","start","-W","-a","android.settings.APPLICATION_DETAILS_SETTINGS","-d","package:app.swipeup")
time.sleep(1.5)
capture("appinfo")
print("Android review smoke test passed")
