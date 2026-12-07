"""CI-only screenshot verification of the isolated lab's own Canvas."""
import io
import os
import re
import subprocess
import time
from pathlib import Path
from PIL import Image

D=Path(os.environ['ARENA_LAB_DIR'])
ADB=[os.environ['ARENA_LAB_ADB'],'-s',os.environ['ARENA_LAB_SERIAL']]
P='org.arena.defenselab'
GREEN=(118,255,150)

def adb(*a):
    return subprocess.check_output([*ADB,*a],timeout=25)

def screenshot():
    b=adb('exec-out','screencap','-p')
    return b,Image.open(io.BytesIO(b)).convert('RGB')

def start(example):
    adb('shell','am','force-stop',P)
    adb('logcat','-c')
    adb('shell','am','start','-W','-n',P+'/.LabActivity','--es','example',example)
    def visible_board():
        raw,im=screenshot()
        (D/'last-launch.png').write_bytes(raw)
        bg=(19,33,40)
        pixel=im.getpixel((im.width//2,im.height//7))
        return im.size if max(abs(a-b) for a,b in zip(pixel,bg))<10 else None
    w,h=wait(12,visible_board)
    assert 'RESULT ' not in log(),f'{example} fired before user action'
    adb('shell','input','tap',str(w//2),str(round(h*710/806)))

def log():
    return adb('logcat','-d','-s','ArenaStarterLab:I').decode(errors='replace')

def geometry(trace, im):
    match=re.search(r'GEOMETRY (\d+),(\d+),(\d+),(\d+)',trace)
    if not match:return None
    x,y,w,h=map(int,match.groups())
    assert w>0 and h>0 and x+w<=im.width and y+h<=im.height,(im.size,match.groups())
    assert w>=im.width*.9 and h>=im.height*.85,(im.size,match.groups())
    return (x+round(101*w/384),y+round(391*h/806))

def color_points(im,target,ink=GREEN,tolerance=20):
    cand=[]
    for y in range(target[1]-22,target[1]+23):
        for x in range(target[0]-24,target[0]+25):
            rgb=im.getpixel((x,y))
            if max(abs(u-v) for u,v in zip(rgb,ink))<=tolerance:cand.append((x,y))
    return target,cand

def wait(seconds,fn):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        v=fn()
        if v:return v
        time.sleep(.06)
    raise AssertionError('native observation timed out: '+fn.__name__)

found=False
for attempt in range(3):
    start('POSITIVE')
    end=time.monotonic()+5
    while time.monotonic()<end:
        b,im=screenshot()
        trace=log()
        target=geometry(trace,im)
        (D/f'positive-{attempt}-last.png').write_bytes(b)
        points=color_points(im,target)[1] if target else []
        if len(points)<25:
            if 'ERASE_AFTER_EXPIRY' in trace:break
            continue
        x=[q[0] for q in points];y=[q[1] for q in points]
        assert abs((min(x)+max(x))/2-target[0])<=4,(target,x)
        assert abs((min(y)+max(y))/2-target[1])<=4,(target,y)
        assert max(x)-min(x)<34 and max(y)-min(y)<29,(x,y)
        _,outline=color_points(im,target,(25,39,36),7)
        assert len(outline)>12,'visible outline not verified'
        sx,sy,sw,sh=map(int,re.search(r'GEOMETRY (\d+),(\d+),(\d+),(\d+)',trace).groups())
        left=sx+92*sw/384;right=sx+112*sw/384
        top=sy+384*sh/806;bottom=sy+400*sh/806
        assert all(left<=px+.5<right and top<=py+.5<bottom for px,py in points+outline),(target,points,outline)
        (D/'lab-marker.png').write_bytes(b)
        (D/'marker-details.txt').write_text(f'Expected center {target}. Pixels {len(points)}. Bounding box {min(x)},{min(y)} to {max(x)},{max(y)}. Outline and fill strictly inside synthetic cell.\n')
        found=True
        break
    if found:break
assert found, log()
wait(5,lambda:'ERASE_AFTER_EXPIRY' in log())
b,im=screenshot()
assert not color_points(im,target)[1]
(D/'lab-marker-erased.png').write_bytes(b)
(D/'lab-positive-logcat.txt').write_text(log())
for trial,state in {
    'WRONG_KEY':'EVIDENCE_MISMATCH','CAPTURE_PAUSED':'CAPTURE_INACTIVE',
    'ARCHIVE':'OBSERVED_BUT_NOT_LIVE','SELECTING':'HOLDING_CARD',
    'COMPETITION':'COMPETING_THREAT','WRONG_CARD':'HAND_UNKNOWN',
    'EXPIRED':'OUT_OF_TIME','UNSAFE_TILE':'TILE_UNPROVEN'
}.items():
    start(trial)
    wait(10,lambda:('RESULT '+state) in log())
    b,im=screenshot()
    trace=log()
    observed=geometry(trace,im)
    assert observed==target,(trial,observed,target)
    assert not color_points(im,observed)[1],trial
    assert 'PAINT ' not in log(),trial
    (D/f'lab-negative-{trial.lower()}.png').write_bytes(b)
    (D/f'lab-negative-{trial.lower()}.txt').write_text(log())
(D/'verified.txt').write_text('Separate synthetic Canvas: correct centered paint, expiry removed the actual pixels, eight negative scenarios never painted. No recording, overlay or real game proof.\n')
