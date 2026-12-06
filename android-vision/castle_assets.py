"""Freeze art and a threat body reference before the castle QA window."""
from pathlib import Path
from PIL import Image
import struct,sys
import numpy as np

# The eye/brow and armor patch is relative to the left end of the magenta HP bar.
# The turret itself is excluded: it can point or recoil independently.
ROOT=Path(sys.argv[1]); OUT=Path(sys.argv[2]);OUT.mkdir(parents=True,exist_ok=True)
TRAIN=(35,37,53,54,56)
MARKS={35:(302,338),37:(302,338),53:(302,338),54:(302,338),56:(302,338)}
assert max(TRAIN)<58
with (OUT/'castle-giant.bin').open('wb') as f:
    f.write(b'CRG1'+bytes([len(TRAIN)]))
    for k in TRAIN:
        x,y=MARKS[k]
        with Image.open(ROOT/f'{k:04}.png') as im:
            p=im.convert('RGB').crop((x-13,y+6,x+13,y+30))
            assert p.size==(26,24)
            f.write(p.tobytes())
