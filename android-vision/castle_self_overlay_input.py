"""Replay perturbation, not an Android screenshot: see whether our own mark hides witnesses."""
from pathlib import Path
from PIL import Image,ImageDraw
import struct,sys

root=Path(sys.argv[1])
p=sorted(root.glob('[0-9][0-9][0-9][0-9].png'))
out=sys.stdout.buffer
out.write(struct.pack('>i',len(p)))
for f in p:
    n=int(f.stem)
    with Image.open(f) as source:
        im=source.convert('RGBA')
        if n in (61,62,67,74,75,80,81):
            overlay=Image.new('RGBA',im.size)
            d=ImageDraw.Draw(overlay)
            x,y=283,418
            d.arc((x-14,y-14,x+14,y+14),180,360,fill=(18,22,36,178),width=5)
            d.arc((x-14,y-14,x+14,y+14),180,360,fill=(103,255,134,178),width=2)
            d.text((x-39,y-37),'Mago eléctrico',fill=(244,255,246,178))
            im=Image.alpha_composite(im,overlay)
        out.write(struct.pack('>H',n)+im.convert('RGB').tobytes())
