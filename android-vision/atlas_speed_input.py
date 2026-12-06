from pathlib import Path
from PIL import Image, ImageDraw
import struct, sys

root=Path(sys.argv[1])
cases=[]
for d in sorted((root/'ground-witness').iterdir()):
    frames=sorted(d.glob('*.png'))
    cases.extend(frames)
    for f in frames[8::23]:
        with Image.open(f) as src:
            shifted=Image.new('RGB',(384,806))
            shifted.paste(src,(-4,5))
            cases.append(shifted)
            m=shifted.copy()
            ImageDraw.Draw(m).rectangle((127,318,248,525),fill=(120,120,120))
            cases.append(m)
for g in ('spectator-ice','spectator-pink'):
    cases.extend(sorted((root/'field-blind'/g).glob('*.png')))
out=sys.stdout.buffer
out.write(struct.pack('>I',len(cases)))
for item in cases:
    if isinstance(item,Path):
        with Image.open(item) as f:im=f.convert('RGB')
    else:im=item
    assert im.size==(384,806)
    out.write(im.tobytes())
