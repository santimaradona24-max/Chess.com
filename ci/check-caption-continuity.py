"""Fail if an already painted caption flickers during a clean native renewal."""
import re
import sys
from pathlib import Path

EVENTS = re.compile(
    r"^(\d\d-\d\d \d\d:\d\d:\d\d\.\d+)\s+.*?ArenaCapture: "
    r"(COACH_RING_ON |COACH_RING_DRAW |COACH_RING_OFF|GUIDANCE |"
    r"FLOAT_HINT |FLOAT_PLACE |GUIDANCE_RENEWAL )(.*)$"
)

def timestamp_ms(stamp):
    h,m,rest=stamp.split()[1].split(":")
    s,ms=rest.split(".")
    return ((int(h)*60+int(m))*60+int(s))*1000+int(ms)

def segments(text):
    current=None
    for line in text.splitlines():
        hit=EVENTS.match(line)
        if hit is None:continue
        stamp,event,arg=hit.groups()
        now=timestamp_ms(stamp)
        event=event.rstrip()
        arg=arg.strip()
        if event=="COACH_RING_ON":
            if current is not None:raise AssertionError("marker replaced without removal")
            current={"drawn":False,"known":False,"region":None,"prior":None,"hints":[],"renewals":[],"pending_place":False}
            continue
        if current is None:continue
        if event=="COACH_RING_DRAW":
            current["drawn"]=True
        elif event=="GUIDANCE":
            if not current["drawn"]:raise AssertionError("actionable before Canvas")
            statement=arg.split(" | ")
            if len(statement)!=3 or not all(statement):
                raise AssertionError("incomplete card / context / tile caption")
            current["known"]=True
            current["action"],_,current["place"]=statement
        elif event=="FLOAT_PLACE":
            current["pending_place"]=current.get("place")==arg
        elif event=="FLOAT_HINT":
            if current["region"] is None and current["known"] and current["pending_place"] and arg==current["action"]:
                current["region"]=now
            if current["region"] is not None:
                current["hints"].append((now,arg))
        elif event=="GUIDANCE_RENEWAL":
            if not current["known"] or not current["drawn"]:
                raise AssertionError("caption held before first paint")
            left=int(arg.split("=",1)[1])
            if not 0<left<=680:
                raise AssertionError("caption held outside its original lease")
            if current["region"] is not None:current["renewals"].append(now)
        elif event=="COACH_RING_OFF":
            if current["region"] is not None and len(current["renewals"])>=5:
                start=current["region"]
                last=current["renewals"][-1]
                bad=[msg for t,msg in current["hints"] if start<=t<=last and msg!=current["action"]]
                if bad:
                    raise AssertionError("caption regressed while marker renewed: "+", ".join(bad))
                if last-start>=1100:
                    yield last-start,len(current["renewals"]),current["action"]
            current=None

def main():
    for name in sys.argv[1:]:
        proof=list(segments(Path(name).read_text()))
        if not proof:raise AssertionError(name+": no full renewal run of at least 1.1s")
        print(name+": "+", ".join(f"{n} renewals / {ms} ms / {what}" for ms,n,what in proof))

if __name__=="__main__":main()
