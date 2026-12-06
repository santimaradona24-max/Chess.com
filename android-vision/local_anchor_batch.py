"""Create private calibration bank and cross-language test cases from identical images."""
from pathlib import Path
import argparse,struct,sys
import numpy as np
from PIL import Image,ImageDraw
BASE=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(BASE/'replay-qa'))
from local_field import calibration
from audit_local_field import MARKS

p=argparse.ArgumentParser()
p.add_argument('castle',type=Path)
p.add_argument('recordings',type=Path)
p.add_argument('--bank',type=Path,required=True)
a=p.parse_args()
def load(file):
    with Image.open(file) as im:return im.convert('RGB')
ref=load(a.castle/'0038.png')
model=calibration(ref)
with a.bank.open("wb") as f:
    f.write(struct.pack(">I",0x41524c31))
    for patch in (*model.anchors,model.witness):
        f.write(struct.pack(">HH",patch.x,patch.y))
        f.write(patch.pixels.astype(np.uint8).tobytes())
cases=[load(a.castle/f'{n:04d}.png') for n in MARKS]
for dx,dy in ((4,-3),(-5,4),(2,2)):
    im=Image.new('RGB',ref.size)
    im.paste(ref,(dx,dy))
    cases.append(im)
occluded=ref.copy()
ImageDraw.Draw(occluded).rectangle((135,465,220,580),fill=(110,110,110))
cases.append(occluded)
for g in ('hqqk7hcouiph1','nYYv5k7fECu5PSiL0','o0FU8YGOiNpFfT2mj','spectator-ice',
          'spectator-pink','clip-frames','test-frames'):
    cases+=list(sorted((a.recordings/g).glob('*.png')))
out=sys.stdout.buffer
out.write(struct.pack(">i",len(cases)))
for item in cases:
    im=load(item) if isinstance(item,Path) else item
    match=model.register(im)
    pix=np.asarray(im.resize((384,806)),dtype=np.uint32)
    scores=pix[:,:,0]<<16|pix[:,:,1]<<8|pix[:,:,2]
    out.write(struct.pack(">ii",*(match if match else (-99,-99))))
    out.write(scores.astype('>u4').tobytes())
