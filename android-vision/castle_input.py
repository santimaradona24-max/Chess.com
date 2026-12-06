from pathlib import Path
from PIL import Image
import struct,sys
d=Path(sys.argv[1])
frames=sorted(d.glob('[0-9][0-9][0-9][0-9].png'))
out=sys.stdout.buffer
out.write(struct.pack('>i',len(frames)))
for f in frames:
 with Image.open(f) as im:
    assert im.size==(384,806)
    out.write(struct.pack('>H',int(f.stem))+im.convert('RGB').tobytes())
