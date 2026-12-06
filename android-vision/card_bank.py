"""Pack only labeled pre-holdout player HUDs for the private Android diagnostic."""
import gzip
import json
from pathlib import Path
import struct
import sys
from PIL import Image

root = Path(sys.argv[1])
spec = json.loads((Path(__file__).resolve().parents[1] / 'replay-qa/player-hud.json').read_text())['p']
stop = (min(map(int, spec['holdout'])) - 1) * 5
refs = [(5*(int(k)-1), 'hands-p', k, v, True) for k,v in spec['reference'].items()]
refs += [((int(k)-1)/3, 'early-scan', k, '? '+v, False) for k,v in spec['early_gray_examples'].items()]
assert refs and all(t < stop for t, *_ in refs)
metal = None
if len(sys.argv)>3:
    metalroot = Path(sys.argv[3])
    metal=json.loads(Path(__file__).with_name('metal-hud.json').read_text())
    assert max(map(int,metal['reference']))+14 <= min(map(int,metal['holdout']))
    refs += [(0,metalroot, k, v, False) for k,v in metal['reference'].items()]
with gzip.open(sys.argv[2], 'wb') as out:
    out.write(b'AHUD' + struct.pack('>H', len(refs)))
    for _,folder,k,label,bridge in refs:
        with Image.open(root/folder/f'{k}.png') as img:
            if img.size != (480,175):
                # Registered from the panel at normalized Y=852 for the independent replay.
                # Align with the P reference origin Y=822; fill bottom outside camera with black.
                assert metal and isinstance(folder,Path)
                img=img.convert('RGB').resize((480,1006),Image.Resampling.BILINEAR).crop((0,835,480,1010))
            assert img.size == (480,175)
            stamps = label.split()
            assert len(stamps) == 5 and all(k == '?' or k in spec['key'] or (metal and k in metal['key']) for k in stamps)
            out.write(bytes([bridge])+''.join(stamps).encode('ascii')+img.convert('RGB').tobytes())
