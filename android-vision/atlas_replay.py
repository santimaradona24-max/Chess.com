import argparse
from pathlib import Path
from PIL import Image
import numpy as np
import struct,sys
ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/"replay-qa"))
from local_field import calibration
from build_local_profile import build,match,load

p=argparse.ArgumentParser()
p.add_argument("castle",type=Path)
p.add_argument("recordings",type=Path)
p.add_argument("bank",type=Path)
a=p.parse_args()
a.bank.mkdir(parents=True,exist_ok=True)
profile=calibration(Image.open(a.castle/"0038.png"))
atlas={"castle":(profile.anchors,profile.witness)}
groups={"dungeon":"hqqk7hcouiph1","metal":"o0FU8YGOiNpFfT2mj"}
for id,src in groups.items():
    atlas[id]=build([load(a.recordings/src/f"{k:03d}.png") for k in (1,2,3,4)])
    assert atlas[id] is not None,id
for id,(pats,other) in atlas.items():
    with (a.bank/f"{id}.bin").open("wb") as f:
        f.write(struct.pack(">I",0x41524c31))
        for q in (*pats,other):
            f.write(struct.pack(">HH",q.x,q.y));f.write(q.pixels.astype(np.uint8).tobytes())
cases=[("castle",f) for f in sorted(a.castle.glob("*.png")) if int(f.stem)>=153]
for id,g in groups.items():
    cases += [(id,f) for f in sorted((a.recordings/g).glob("*.png"))
              if f.stem.isdigit() and int(f.stem)>=11]
counts={id:[0,0] for id in atlas}
out=sys.stdout.buffer
out.write(struct.pack(">I",len(cases)))
for truth,f in cases:
    expected=[(name,disp) for name,p in atlas.items() if (disp:=match(load(f),p)) is not None]
    if len(expected)==1:
        name,disp=expected[0]
        assert name==truth,(f,name)
        counts[truth][0]+=1
    else:name,disp="",(-99,-99)
    counts[truth][1]+=1
    out.write(struct.pack(">H",len(name)));out.write(name.encode("ascii"));out.write(struct.pack(">ii",*disp))
    with Image.open(f) as im: pix=np.asarray(im.convert("RGB").resize((384,806)),dtype=np.uint32)
    out.write((pix[:,:,0]<<16|pix[:,:,1]<<8|pix[:,:,2]).astype(">u4").tobytes())
print(counts,file=sys.stderr)
