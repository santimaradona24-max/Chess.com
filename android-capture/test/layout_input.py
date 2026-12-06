from pathlib import Path
import struct
import sys
from PIL import Image
frames=sorted(Path(sys.argv[1]).glob('*.png'))
out=sys.stdout.buffer
assert frames
out.write(struct.pack('>I',len(frames)))
for f in frames:
    with Image.open(f) as img:
        im=img.convert('RGB')
        assert im.size==(384,806)
        out.write(im.tobytes())
