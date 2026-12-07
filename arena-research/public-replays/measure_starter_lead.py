"""Timing witness: sample genuine replays at capture cadence, never grade a live recommendation."""
from pathlib import Path
from PIL import Image
import hashlib
import json
import subprocess
import runpy

import numpy as np

root = Path(__file__).resolve().parent
z = runpy.run_path(str(root / "evaluate_giant_appearance.py"))
locs, vec, score, threshold = (z[name] for name in ("badge_locs", "vec", "score", "threshold"))
cases = [
    # Sidecar accelerates these windows 4x; printed match clock agrees within 1s.
    ("20260730-165452_0101010101010101", 7.2, 8.34, 10.33, "RIGHT", "mixed threat; observed Mini"),
    ("20260730-170301_0101010101011101", 8.0, None, 11.8, "LEFT", "isolated early; Cage control, no Mini reference"),
    ("20260730-170926_0101010101011101", 7.5, 11.75, 12.4, "LEFT", "observed Mini already late"),
    ("20260730-170725_0101010101011101", 18.5, None, 21.9, "RIGHT", "Giant approach only"),
    ("20260730-171130_0101010101011101", 17.0, None, 20.0, "LEFT", "Giant approach only"),
]
fps = 24
size = 384 * 854 * 3
clock_multiplier = 4.0
periods = (200, 300, 380, 500)
# Approximate anchor-based conversion only across center grass, not a legal tile transform.
# Receiver has ~100 px extra upper board in TV UI.   bridge centers: TV about 462, Redmi about 350.
def on_redmi_y(y):
    return (y - 80.0) / 1.09

def frames(path, lo, hi, side):
    cmd = ["ffmpeg", "-hide_banner", "-loglevel", "error", "-ss", str(lo), "-i", str(path),
           "-t", str(hi-lo+0.10), "-vf", f"fps={fps},scale=384:854,format=rgb24", "-threads", "1",
           "-c:v", "rawvideo", "-f", "rawvideo", "-"]
    with subprocess.Popen(cmd, stdout=subprocess.PIPE) as p:
        out = []
        while (buf := p.stdout.read(size)):
            if len(buf) != size:
                raise ValueError("short frame")
            time_v = lo + len(out)/fps
            im = Image.frombytes("RGB", (384, 854), buf)
            raw = locs(np.asarray(im))
            selected = []
            for x, y in raw:
                if not ((36 <= x < 136) if side == "LEFT" else (248 <= x < 348)):
                    continue
                n_y = on_redmi_y(y)
                if 180 <= n_y <= 545:
                    selected.append((x, n_y, float(score(vec(im, (x, y))))))
            out.append((time_v, selected, raw))
        if p.wait() or not out:
            raise RuntimeError(path)
        return out

def sample(data, start, ms):
    # Milliseconds of actual gameplay, not raw times in accelerated replay.
    # When the recording offers less than one sample per cadence, discard any repeat.
    seen=set()
    for tick in range(2000):
        t = start + tick * ms / (1000*clock_multiplier)
        i = round((t-data[0][0])*fps)
        if i >= len(data):
            return
        if i>=0 and i not in seen:
            seen.add(i)
            yield data[i]

def gate(data, start, ms, old):
    prev=None
    run=0
    flags=0
    for t, cands, _ in sample(data,start,ms):
        valid = [a for a in cands if 265<=a[1]<403] if old else [
            a for a in cands if 180<=a[1]<445 and a[2]>=threshold]
        if len(valid)!=1:
            prev=None
            run=0
            continue
        x,y,conf=valid[0]
        if prev is None:
            run=1
        else:
            dt=(t-prev[0])*1000*clock_multiplier
            dx=abs(x-prev[1])
            dy=y-prev[2]
            run=run+1 if (100<=dt<=720 and dx<=13 and 2<=dy<=27) else 1
        prev=(t,x,y)
        flags+=1
        if run >= (3 if old else 2):
            return dict(t=round(t,4), world_x=x, world_y=round(y,2), evidence=flags,
                        crowd=len([a for a in cands if abs(a[0]-x)<=47 and abs(a[1]-y)<=75 and (a[0],a[1])!=(x,y)]))
    return None

registry = json.loads((root.parent / "real-replay-witnesses.json").read_text())
pinned = {Path(rec["path"]).name: rec["sha256"] for group in ("low_arena_sources", "additional_corpus_checks")
          for rec in registry[group]}
rows=[]
for stem,start,move,end,side,witness in cases:
    path = root / (stem + ".mp4")
    with path.open("rb") as handle:
        if hashlib.file_digest(handle, "sha256").hexdigest() != pinned[path.name]:
            raise ValueError(f"replay SHA256 mismatch: {path.name}")
    data=frames(path,start,end,side)
    for ms in periods:
        experiments=[]
        for phase in range(4):
            st=start+phase*ms/4000/clock_multiplier
            old=gate(data,st,ms,True)
            new=gate(data,st,ms,False)
            def lead(a):
                if move is None or a is None:
                    return None
                return round((move-a["t"])*1000*clock_multiplier)
            experiments.append(dict(phase=phase,old=old,identified=new,old_lead_ms=lead(old),identified_lead_ms=lead(new)))
        rows.append(dict(replay=stem,side=side,cadence_ms=ms,observed_mini_at_video_s=move,witness=witness,phases=experiments))
        prev=[e["old_lead_ms"] for e in experiments]
        new=[e["identified_lead_ms"] for e in experiments]
        print(stem[14:17],side,ms,"old",sum(e["old"] is not None for e in experiments),
              "typed",sum(e["identified"] is not None for e in experiments),"lead",prev,new,flush=True)
out=root.parent/"starter-timing-witness.json"
out.write_text(json.dumps({
    "scope":"Genuine historical TV footage, approximate board anchor conversion; no legal tile or live hardware proof",
    "capture_fps":fps,"game_speed":clock_multiplier,
    "leads":"Positive lead is before first visually observed Mini deployment; excludes render delay, human reaction, overlays, HUD registration. Groups/phases in each match are correlated.",
    "labels":"Old BridgeContact movement/zone conditions approximated, not the exact Android classifier; identified is offline appearance evidence plus same-lane movement, not advice.",
    "rows":rows
},separators=(",", ":"), sort_keys=True)+"\n")
