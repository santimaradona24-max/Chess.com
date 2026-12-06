import json,struct,sys
from pathlib import Path
from PIL import Image
import numpy as np
root=Path(sys.argv[1])
labels=Path(__file__).resolve().parents[1]/"replay-qa"
spec=json.loads((labels/"player-hud.json").read_text())["p"]
cuts=spec if "--alternate" not in sys.argv else json.loads((labels/"new-gray-holdout.json").read_text())
aug="--early-gray" in sys.argv
first=min(map(int,spec["holdout"]))
cases=[(3 if aug else 0,"hands-p",int(i),s) for i,s in spec["reference"].items()]
assert max(i for _,_,i,_ in cases)<first
if aug:
    for i,s in spec["early_gray_examples"].items():
        assert (int(i)-1)/3 < (first-1)*5
        cases.append((0,"early-scan",int(i),"? "+s))
cases += [(1,"hands-p",int(i),s) for i,s in cuts["holdout"].items()]
cases += [(2,"hands-p",i,"? ? ? ? ?") for i in cuts["negative"]]
out=sys.stdout.buffer
out.write(struct.pack(">i",len(cases)))
for kind,folder,i,label in cases:
    data=label.encode("ascii")
    with Image.open(root/folder/f"{i:03d}.png") as im:
        pix=np.asarray(im.convert("RGB"),dtype=np.uint32)
    assert pix.shape==(175,480,3)
    out.write(struct.pack(">BH",kind,len(data)));out.write(data)
    out.write((pix[:,:,0]<<16|pix[:,:,1]<<8|pix[:,:,2]).astype(">u4").tobytes())
