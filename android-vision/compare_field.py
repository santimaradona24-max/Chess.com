"""Cross-check pixel-identical inputs to the Python and portable Android Java readers."""
from pathlib import Path
import struct,sys
import numpy as np
from PIL import Image
base=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(base))
from field_landmarks import landmarks
paths=[]
for group in ('clip-frames','test-frames','kzmtrkqn9m2f1','hqqk7hcouiph1','nYYv5k7fECu5PSiL0','o0FU8YGOiNpFfT2mj','spectator-ice','spectator-pink'):
    paths+=sorted((Path(sys.argv[1])/group).glob('*.png'))
assert len(paths)>80
out=sys.stdout.buffer
out.write(struct.pack('>i',len(paths)))
for path in paths:
    with Image.open(path) as im: frame=im.convert('RGB').resize((384,806),Image.Resampling.BILINEAR)
    found=landmarks(frame)
    features=(-1,-1,-1) if found is None else (found.divider_y,found.left_x,found.right_x)
    out.write(struct.pack('>3i',*features))
    a=np.asarray(frame,dtype=np.uint32)
    bits=(a[:,:,0]<<16)|(a[:,:,1]<<8)|a[:,:,2]
    out.write(bits.astype('>u4').tobytes())
