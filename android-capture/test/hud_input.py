"""Replay complete player frames as packed RGB; Java wraps the real padded RGBA path."""
import json
from pathlib import Path
import struct
import sys
from PIL import Image

root=Path(sys.argv[1])
folder=Path(__file__).resolve().parents[2]/'replay-qa'
spec=json.loads((folder/('new-gray-holdout.json' if '--alternate' in sys.argv else 'player-hud.json')).read_text())
spec=spec.get('p',spec)
metal='--metal' in sys.argv
if metal:spec=json.loads((folder.parent/'android-vision/metal-hud.json').read_text())
mode=sys.argv[2]
shape={'native':(384,806,384,806),'tall':(384,831,384,831),'redmi-ratio':(384,875,384,875),'redmi-480':(480,1093,480,1093),'redmi-letter':(384,875,384,805),
       'pillar':(384,768,366,768),'letter':(384,890,384,806)}[mode]
w,h,vw,vh=shape

def frame(k):
    # Resize the full frame once; do not use the cropped evaluation HUD.
    im=Image.open((root if metal else root/'map-synchronous')/f'{int(k):03}.png').convert('RGB')
    padded=Image.new('RGB',(w,h))
    padded.paste(im.resize((vw,vh),Image.Resampling.BILINEAR),((w-vw)//2,(h-vh)//2))
    return padded

# Printed values independently labeled in the sparse reel; 16/17 and
# alternate-only frames are not used to assert numeric accuracy here.
truth=dict(enumerate((6,7,9,6,8,2,1,3,7,3,6,5,9,2,2,5,1,3,7,6,2,2),18))
if metal:truth={int(k):v for k,v in spec['elixir'].items()}
cases=[(0,frame(k),v.replace(' ',''),truth.get(int(k),-1)) for k,v in spec['holdout'].items()]
cases += [(1,frame(k),'',-1) for k in spec['negative']]
cases += [(2,Image.new('RGB',(384,768)),'',-1),
          (2,Image.new('RGB',(384,680),'#854424'),'',-1)]
asym=Image.new('RGB',(384,806))
asym.paste(Image.new('RGB',(357,806),'#854424'),(27,0))
cases.append((2,asym,'',-1))
out=sys.stdout.buffer
out.write(struct.pack('>I',len(cases)))
for kind,im,label,expected in cases:
    out.write(struct.pack('>BHHH',kind,*im.size,len(label))+label.encode())
    out.write(im.tobytes())
    if kind==0:out.write(struct.pack('>b',expected))
