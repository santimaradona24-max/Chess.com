"""Join actual onDraw and floating-panel logcat receipts from Android QA only."""
import pathlib
import re
import sys

CLOCK=re.compile(r"\b(\d\d):(\d\d):(\d\d)\.(\d{3})\b")
DAY=24*3600*1000
def stamp(l):
    m=CLOCK.search(l)
    if m is None:raise AssertionError("missing logcat wall timestamp: "+l)
    h,mi,sec,ms=map(int,m.groups())
    return ((h*60+mi)*60+sec)*1000+ms

def measure(path):
    ring=False
    awaiting={}
    verified=[]
    seen_here=set()
    for line in path.read_text(errors="replace").splitlines():
        if ": COACH_RING_ON " in line or ": COACH_RING_OFF" in line:
            ring=False
            awaiting.clear()
            seen_here.clear()
        elif ": COACH_RING_DRAW " in line:
            ring=True
        elif ": GUIDANCE " in line:
            assert ring, f"{path}: guidance without a marker at {line}"
            action=line.split(": GUIDANCE ",1)[1].split(" | ",1)[0]
            if action.startswith("Jugá "):awaiting.setdefault(action,stamp(line))
        elif ": FLOAT_HINT Jugá " in line:
            action=line.split(": FLOAT_HINT ",1)[1].strip()
            assert ring and (action in awaiting or action in seen_here), f"{path}: panel played without corresponding tile receipt: {line}"
            if action in seen_here:continue
            seen_here.add(action)
            delay=(stamp(line)-awaiting.pop(action))%DAY
            assert delay<6000, f"{path}: panel timed out after {delay} ms"
            verified.append((action,delay))
    if not verified:raise AssertionError(f"{path}: no paired panel receipt")
    return verified

if __name__=="__main__":
    assert len(sys.argv)>1
    for name in sys.argv[1:]:
        values=measure(pathlib.Path(name))
        print(f"{name}: paint → first panel update {values[0][1]} ms; "
              f"{len(values)} actual receipts; range {min(t for _,t in values)}–{max(t for _,t in values)} ms")
