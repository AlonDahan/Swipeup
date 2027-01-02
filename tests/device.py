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
