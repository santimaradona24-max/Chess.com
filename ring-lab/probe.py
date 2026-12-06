#!/usr/bin/env python3
from pathlib import Path
from PIL import Image
import io, math, os, re, subprocess, time
import xml.etree.ElementTree as ET

out=Path("ring-evidence")
a=[os.environ["RING_ADB"],"-s",os.environ["RING_SERIAL"]]
lab="org.arena.ringlab"
surface=lab+".target"

def raw(*args):
    return subprocess.check_output(a+list(map(str,args)),stderr=subprocess.STDOUT,timeout=15)

def cmd(*args):
    return raw("shell",*args).decode(errors="replace")

def log():
    return raw("logcat","-d","-v","brief","-s","ArenaRingLab:I","ArenaRingTarget:I","*:S").decode(errors="replace")

def wait(f,max_s=27):
    deadline=time.monotonic()+max_s
    while time.monotonic()<deadline:
        x=f()
        if x:
            return x
        time.sleep(.14)
    raise AssertionError("condition timed out")

def tap(x,y):
    cmd("input","tap",x,y)

def label_tap(title):
    def find():
        try:
            cmd("uiautomator","dump","/data/local/tmp/ring_lab.xml")
            for n in ET.fromstring(cmd("cat","/data/local/tmp/ring_lab.xml")).iter("node"):
                if n.get("text","").casefold()==title.casefold():
                    return list(map(int,re.findall(r"\d+",n.attrib["bounds"])))
        except (ET.ParseError, subprocess.SubprocessError):
            return None
    l,t,r,b=wait(find)
    tap((l+r)//2,(t+b)//2)

def capture(name=None):
    d=raw("exec-out","screencap","-p")
    if name:
        (out/(name+".png")).write_bytes(d)
    return Image.open(io.BytesIO(d)).convert("RGB")

def match(pattern):
    return re.search(pattern,log())

def arc_hits(im,x,y,r):
    assert 0<=x-r-7 and x+r+7<im.width and 0<=y-r-7 and y+r+7<im.height
    def green(p):
        red,g,b=p
        return g>=140 and g-red>=42 and g-b>=21
    hits=0
    for i in range(72):
        q=i*math.tau/72
        if any(green(im.getpixel((round(x+(r+d)*math.cos(q)),round(y+(r+d)*math.sin(q)))))
               for d in [-4,-2,0,2,4]):
            hits+=1
    return hits

def after(marker,n=1):
    return log().count(marker)>=n

def focus():
    return "".join(l for l in cmd("dumpsys","activity","activities").splitlines()
                   if "mResumedActivity" in l or "topResumedActivity" in l)

try:
    cmd("input","keyevent","KEYCODE_WAKEUP")
    cmd("wm","dismiss-keyguard")
    cmd("wm","size","480x1093")
    cmd("wm","density","240")
    cmd("cmd","appops","set",lab,"SYSTEM_ALERT_WINDOW","allow")
    raw("logcat","-c")
    cmd("am","start","-W","-n",lab+"/.MainActivity")
    label_tap("Preparar botón")
    xbtn,ybtn=map(int,wait(lambda:match(r"LAB_CONTROL (\d+),(\d+)")).groups())
    cmd("am","start","-W","-n",surface+"/.Pad")
    wait(lambda:after("TARGET_READY"))
    wait(lambda:surface in focus())
    capture("01-control-before")
    tap(xbtn,ybtn)
    x,y,r,delay=map(int,wait(lambda:match(r"LAB_DRAW (\d+),(\d+) radius=(\d+) delayMs=(\d+)")).groups())
    def visible():
        im=capture()
        return im if arc_hits(im,x,y,r)>=61 else None
    wait(visible,3)
    im=capture("02-full-ring")
    assert arc_hits(im,x,y,r)>=61
    assert surface in focus()
    tap(x+r,y)
    wait(lambda:after("TARGET_TAP 1"),3)
    assert not after("LAB_REMOVED"),"could not check touch-through before expiration"
    tap(xbtn,ybtn)
    wait(lambda:after("LAB_REMOVED manual"),3)
    wait(lambda:arc_hits(capture(),x,y,r)<=1,4)
    assert arc_hits(capture("03-hidden"),x,y,r)<=1
    tap(xbtn,ybtn)
    wait(lambda:after("LAB_DRAW ",2),4);wait(visible,3)
    wait(lambda:after("LAB_REMOVED timeout"),8)
    wait(lambda:arc_hits(capture(),x,y,r)<=1,4)
    tap(xbtn,ybtn)
    wait(lambda:after("LAB_DRAW ",3),4)
    cmd("input","swipe",xbtn,ybtn,xbtn,ybtn,800)
    wait(lambda:after("LAB_CLOSED"),4)
    wait(lambda:arc_hits(capture(),x,y,r)<=1,4)
    assert surface in focus()
    capture("04-closed")
    (out/"verified.txt").write_text(f"480x1093 test app, center {x},{y}, visible arc {arc_hits(im,x,y,r)}/72, draw delay {delay} ms; app under the ring got a touch; manual, timeout and closing removal passed.\n")
    print((out/"verified.txt").read_text(),end="")
finally:
    (out/"logcat.txt").write_text(log())
