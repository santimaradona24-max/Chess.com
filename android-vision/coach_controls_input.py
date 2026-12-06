from pathlib import Path
from PIL import Image
import struct,sys
r=Path(sys.argv[1])
sources=[
  r/'field-blind'/'spectator-ice',
  r/'field-blind'/'spectator-pink',
  r/'ground-witness'/'o0FU8YGOiNpFfT2mj',
  r/'ground-witness'/'hqqk7hcouiph1',
  r/'replay'/'map-synchronous',
]
frames=[f for p in sources for f in sorted(p.glob('*.png'))[::2]]
assert len(frames)>80
out=sys.stdout.buffer
out.write(struct.pack('>i',len(frames)))
for i,f in enumerate(frames):
 with Image.open(f) as im:
    assert im.size==(384,806)
    out.write(struct.pack('>H',i+1)+im.convert('RGB').tobytes())
